package com.uaybalam.adventio.ecs.book

import android.content.res.Resources
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.annotation.MainThread
import androidx.annotation.WorkerThread
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BoxOption
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialViewAttachments
import com.uaybalam.adventio.config.BookConfig
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.book.BookGeometry
import com.uaybalam.adventio.core.book.BookMotion
import com.uaybalam.adventio.core.book.BookPage
import com.uaybalam.adventio.core.book.BookPlan
import com.uaybalam.adventio.core.book.BookPose
import com.uaybalam.adventio.core.book.BookSize
import com.uaybalam.adventio.core.book.BookSpread
import com.uaybalam.adventio.core.book.BookView
import com.uaybalam.adventio.core.book.PageCurl
import com.uaybalam.adventio.core.config.BookConfigCore
import com.uaybalam.adventio.core.config.TheaterLayout
import com.uaybalam.adventio.ecs.animateFrames
import com.uaybalam.adventio.ecs.awaitFrameNanos
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.ui.theme.Storybook
import com.uaybalam.adventio.ui.windows.theater.book.PageSide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The storybook in the theater window (2026-11-16, Claude Design's prototype): a navy hardcover whose cover opens onto
 * spreads, whose pages turn with a curl, and which lies down and slides below the window while a story runs.
 *
 * Entities follow BookGeometry's chain: the root at the book's top edge (it tips back and scales to lie down), a hang
 * half a page below it, the spine (the closed book's yaw), then the right half (back board, block, page) and the left
 * half (front board with the cover, block, page), which swings about the spine. Each half's page is blank paper under
 * an attachment panel that carries the live Compose page ([panelState], [layers]); the turning leaf is a strip rebuilt every
 * frame along PageCurl's profile, textured with snapshots of the outgoing and incoming pages. Every motion is stepped
 * once per frame from BookGeometry's poses, which the core tests keep inside the window's box. Main thread only.
 */
@MainThread
class BookRenderer(
    private val content: SpatialViewContent,
    private val attachments: SpatialViewAttachments?,
    private val resources: Resources,
    private val scope: CoroutineScope,
    metersPerDp: Float,
    layout: TheaterLayout,
    private val title: String,
    private val subtitle: String,
    private val layers: BookPageLayers,
    private val panelState: MutableStateFlow<BookPanels>,
    private val movingState: MutableStateFlow<Boolean>,
) {
    private val lying = MutableStateFlow(false)

    /** Where the book stands, or where its last motion left it. */
    var view: BookView = BookView.COVER
        private set

    /** Reduce motion (D-23): shorter motions, and pages crossfade instead of turning. */
    var reduceMotion = false

    /** DBG `book_curl off`: the leaf turns as blank paper, without the pages' snapshots. */
    var curl = true

    val built: Boolean get() = root != null

    private val k = metersPerDp * TheaterConfig.SCALE
    private val size = BookSize(k)
    private var layout = layout

    private data class Request(val view: BookView, val jump: Boolean, val seq: Long)

    private val requests = MutableStateFlow(Request(BookView.COVER, jump = true, seq = 0))
    private var seq = 0L
    private var job: Job? = null

    private var root: Entity? = null
    private var spine: Entity? = null
    private var leftHalf: Entity? = null
    private var ribbons: Entity? = null
    private var leaf: ModelEntity? = null
    private var leafMesh: MeshResource? = null
    private var leafMaterial: UnlitMaterial? = null
    private var spineStrip: ModelEntity? = null
    private var spineMesh: MeshResource? = null
    private var paperAtlas: TextureResource? = null
    private var leafTexture: TextureResource? = null
    private var lastSpineOpen = Float.NaN
    private val panelEntities = mutableListOf<Entity>()
    private val closeables = mutableListOf<AutoCloseable>()
    private val profile = FloatArray((BookConfigCore.CURL_SEGMENTS + 1) * 3)

    /** Paints the textures off the main thread, builds the book, then follows [go] and [jump] one request at a time. */
    fun build() {
        if (job != null) return
        job =
            scope.launch {
                val started = SystemClock.elapsedRealtime()
                val textures =
                    runCatching { withContext(Dispatchers.Default) { makeTextures() } }
                        .onFailure { CyLog.evt("book_fallback", "reason" to "textures", "error" to it.javaClass.simpleName, "message" to it.message) }
                        .getOrNull()
                val ok = runCatching { assemble(textures) }.onFailure { CyLog.evt("book_build_failed", "error" to it.javaClass.simpleName, "message" to it.message) }.isSuccess
                if (!ok) return@launch
                CyLog.evt("book_built", "ms" to SystemClock.elapsedRealtime() - started, "panels" to panelEntities.size, "textures" to (textures != null), "m_per_dp" to String.format(Locale.US, "%.6f", k))
                // Nothing moved before the book stood, so the latest request is where it starts.
                val first = requests.value
                snap(first.view)
                requests.collect { if (it.seq != first.seq) process(it) }
            }
    }

    /** Moves the book to [target] with BookPlan's motions; a request made while it moves runs after them. */
    fun go(target: BookView) {
        requests.value = Request(target, jump = false, seq = ++seq)
    }

    /** Puts the book at [target] at once (the window opening, DBG `book_jump`). */
    fun jump(target: BookView) {
        requests.value = Request(target, jump = true, seq = ++seq)
    }

    /** The Screen size setting: the book stands centred on the screen's new place. */
    fun setLayout(next: TheaterLayout) {
        layout = next
        if (built && !movingState.value) applyPose(restPose(view))
    }

    /**
     * Begin story: turns to the blank spread and lays the book down. True once it lies (the run starts then, and the
     * screen fades in while the book slides away), false if it didn't within its motions' time.
     */
    suspend fun layDown(): Boolean {
        if (!built) return false
        if (view == BookView.AWAY || lying.value) return true
        val plan = BookPlan.motions(view, BookView.AWAY, reduceMotion)
        val budget = plan.sumOf { BookPlan.durationMs(it, reduceMotion) } + BookConfig.LAY_DOWN_SLACK_MS
        go(BookView.AWAY)
        return withTimeoutOrNull(budget) { lying.first { it } } != null
    }

    /** `dump_state`'s book: the view, moving or still, and whether turns curl the pages' snapshots. */
    val summary: String
        get() = listOf(view.name.lowercase(), if (movingState.value) "moving" else "still", if (curl) "curl" else "plain").joinToString(",")

    fun dispose() {
        job?.cancel()
        job = null
        panelEntities.forEach { panel -> panel.getParent()?.removeChild(panel) }
        panelEntities.clear()
        root?.destroy(recursively = true)
        root = null
        closeables.forEach { runCatching { it.close() } }
        closeables.clear()
        leafTexture?.takeIf { it !== paperAtlas }?.let { runCatching { it.close() } }
        leafTexture = null
    }

    private suspend fun process(request: Request) {
        if (request.jump) {
            snap(request.view)
            return
        }
        val plan = BookPlan.motions(view, request.view, reduceMotion)
        if (plan.isEmpty()) {
            applyPose(restPose(view))
            return
        }
        movingState.value = true
        CyLog.evt("book_view", "from" to view.name, "to" to request.view.name, "motions" to plan.joinToString("+") { it.name }, "reduce" to reduceMotion)
        try {
            for (motion in plan) {
                val planned = BookPlan.durationMs(motion, reduceMotion)
                val started = SystemClock.elapsedRealtime()
                play(motion, planned)
                view = BookPlan.endsAt(view, listOf(motion))
                CyLog.evt("book_motion", "kind" to motion.name, "ms" to SystemClock.elapsedRealtime() - started, "planned_ms" to planned)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CyLog.evt("book_error", "to" to request.view.name, "error" to e.javaClass.simpleName, "message" to e.message)
            snap(request.view)
        } finally {
            if (requests.value.seq == request.seq) movingState.value = false
        }
    }

    private suspend fun play(
        motion: BookMotion,
        ms: Long,
    ) {
        when (motion) {
            is BookMotion.Open -> open(motion.to, ms)
            is BookMotion.Close -> {
                movePose(BookGeometry.open(layout, k), BookGeometry.closed(layout, k), ms)
                panelState.value = BookPanels()
            }
            is BookMotion.Turn -> turn(motion, ms)
            is BookMotion.Crossfade -> crossfade(motion.to, ms)
            BookMotion.LayDown -> {
                // The blank paper under the panels takes over, so nothing but models tips and slides.
                panelState.value = BookPanels()
                settle()
                movePose(BookGeometry.open(layout, k), BookGeometry.lying(layout, k), ms)
                lying.value = true
            }
            BookMotion.SlideAway -> movePose(BookGeometry.lying(layout, k), BookGeometry.away(k), ms)
            BookMotion.SlideBack -> {
                // The screen fades out first (TheaterSession.leaveStory), then the book comes back up under it.
                delay(BookPlan.screenFadeMs(fadeIn = false, reduceMotion = reduceMotion))
                movePose(BookGeometry.away(k), BookGeometry.lying(layout, k), ms)
            }
            BookMotion.StandUp -> {
                lying.value = false
                movePose(BookGeometry.lying(layout, k), BookGeometry.open(layout, k), ms)
                panelState.value = BookPanels(left = BookPage.BLANK, right = BookPage.BLANK)
            }
        }
    }

    /** The cover swings open; the spread's pages are on their panels from the start, hidden under the cover until it lifts. */
    private suspend fun open(
        to: BookView,
        ms: Long,
    ) {
        val spread = requireNotNull(BookSpread.of(to))
        panelState.value = BookPanels(left = spread.left, right = spread.right)
        settle()
        movePose(BookGeometry.closed(layout, k), BookGeometry.open(layout, k), ms)
    }

    /** Reduce motion's page turn: the panels fade to the new spread. */
    private suspend fun crossfade(
        to: BookView,
        ms: Long,
    ) {
        val spread = requireNotNull(BookSpread.of(to))
        panelState.value = BookPanels(left = spread.left, right = spread.right, fade = true)
        delay(ms)
        panelState.update { it.copy(fade = false) }
    }

    /**
     * A page turn. The leaf takes the outgoing page's place (a forward turn starts on the right page, a backward one on
     * the left), the page under it switches to the new spread's, and the leaf curls over the spine with the outgoing page
     * on one face and the incoming page on the other; where it lands, that page switches too and the leaf goes.
     */
    private suspend fun turn(
        motion: BookMotion.Turn,
        ms: Long,
    ) {
        val from = requireNotNull(BookSpread.of(motion.from))
        val to = requireNotNull(BookSpread.of(motion.to))
        val leaf = leaf
        val material = leafMaterial
        if (leaf == null || material == null) {
            CyLog.evt("book_fallback", "reason" to "no_leaf")
            crossfade(motion.to, ms)
            return
        }
        val forward = motion.forward
        val texture = leafTexture(from, to, forward)
        material.setBaseColorTexture(texture)
        leafTexture?.takeIf { it !== paperAtlas && it !== texture }?.let { runCatching { it.close() } }
        leafTexture = texture
        setLeaf(if (forward) 0f else 1f)
        leaf.enabled = true
        settle()
        panelState.value = if (forward) BookPanels(left = from.left, right = to.right) else BookPanels(left = to.left, right = from.right)
        awaitDrawn(if (forward) PageSide.RIGHT else PageSide.LEFT, if (forward) to.right else to.left)
        val started = SystemClock.elapsedRealtime()
        var frames = 0
        animateFrames(ms) { t ->
            setLeaf(if (forward) t else 1f - t)
            frames++
        }
        CyLog.evt("book_curl", "frames" to frames, "ms" to SystemClock.elapsedRealtime() - started, "forward" to forward, "snapshots" to (texture !== paperAtlas))
        panelState.value = BookPanels(left = to.left, right = to.right)
        awaitDrawn(if (forward) PageSide.LEFT else PageSide.RIGHT, if (forward) to.left else to.right)
        settle()
        leaf.enabled = false
    }

    /**
     * The leaf's faces: the outgoing page (drawn live) and the incoming one (staged on its side's panel until drawn),
     * captured into one texture, front on its left half and back on its right. Blank paper when the curl is off or a
     * capture fails.
     */
    private suspend fun leafTexture(
        from: BookSpread,
        to: BookSpread,
        forward: Boolean,
    ): TextureResource {
        val paper = requireNotNull(paperAtlas)
        if (!curl) return paper
        val liveSide = if (forward) PageSide.RIGHT else PageSide.LEFT
        val livePage = if (forward) from.right else from.left
        val stagedSide = if (forward) PageSide.LEFT else PageSide.RIGHT
        val stagedPage = if (forward) to.left else to.right
        panelState.update { if (forward) it.copy(stagedLeft = stagedPage) else it.copy(stagedRight = stagedPage) }
        try {
            val drawn =
                withTimeoutOrNull(BookConfig.STAGE_TIMEOUT_MS) {
                    while (layers.stagedDrawn(stagedSide) != stagedPage || layers.liveDrawn(liveSide) != livePage) awaitFrameNanos()
                    // Its pictures come from the bitmap cache a moment after its first draw.
                    repeat(BookConfig.STAGE_SETTLE_FRAMES) { awaitFrameNanos() }
                    true
                } ?: false
            val liveLayer = layers.live(liveSide)
            val stagedLayer = layers.staged(stagedSide)
            if (!drawn || liveLayer == null || stagedLayer == null) {
                CyLog.evt("book_fallback", "reason" to "stage_timeout", "staged" to layers.stagedDrawn(stagedSide)?.name, "live" to layers.liveDrawn(liveSide)?.name)
                return paper
            }
            return runCatching { if (forward) capture(front = liveLayer, back = stagedLayer) else capture(front = stagedLayer, back = liveLayer) }
                .onFailure { CyLog.evt("book_fallback", "reason" to "capture", "error" to it.javaClass.simpleName, "message" to it.message) }
                .getOrDefault(paper)
        } finally {
            panelState.update { it.copy(stagedLeft = null, stagedRight = null) }
        }
    }

    /** Snapshots two page layers into the leaf's texture; the bitmaps are copied, scaled and uploaded off the main thread. */
    private suspend fun capture(
        front: GraphicsLayer,
        back: GraphicsLayer,
    ): TextureResource {
        val started = SystemClock.elapsedRealtime()
        val frontImage = front.toImageBitmap().asAndroidBitmap()
        val backImage = back.toImageBitmap().asAndroidBitmap()
        val captured = SystemClock.elapsedRealtime()
        val texture = withContext(Dispatchers.Default) { TextureResource.create(BookArt.atlas(software(frontImage), software(backImage))) }
        CyLog.evt(
            "book_turn_ready",
            "capture_ms" to captured - started,
            "texture_ms" to SystemClock.elapsedRealtime() - captured,
            "size" to "${frontImage.width}x${frontImage.height}",
        )
        return texture
    }

    /** A HARDWARE bitmap can't make a texture (F90), so it is copied first. */
    private fun software(bitmap: Bitmap): Bitmap = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap

    private suspend fun awaitDrawn(
        side: PageSide,
        page: BookPage,
    ) {
        withTimeoutOrNull(BookConfig.STAGE_TIMEOUT_MS) { while (layers.liveDrawn(side) != page) awaitFrameNanos() }
    }

    private suspend fun settle() = repeat(BookConfig.SETTLE_FRAMES) { awaitFrameNanos() }

    private suspend fun movePose(
        from: BookPose,
        to: BookPose,
        ms: Long,
    ) = animateFrames(ms) { t -> applyPose(BookGeometry.lerp(from, to, PageCurl.ease(t))) }

    private fun snap(target: BookView) {
        leaf?.enabled = false
        if (built) applyPose(restPose(target))
        val spread = BookSpread.of(target)
        panelState.value = if (spread != null) BookPanels(left = spread.left, right = spread.right) else BookPanels()
        lying.value = target == BookView.AWAY
        if (view != target) CyLog.evt("book_view", "from" to view.name, "to" to target.name, "motions" to "jump")
        view = target
    }

    private fun restPose(target: BookView): BookPose =
        when (target) {
            BookView.COVER -> BookGeometry.closed(layout, k)
            BookView.AWAY -> BookGeometry.away(k)
            else -> BookGeometry.open(layout, k)
        }

    private fun applyPose(pose: BookPose) {
        val root = root ?: return
        transformOf(root).apply {
            position = Vector3(pose.rootX, pose.topY, size.spineZ)
            eulerAngles = euler(pitch = BookGeometry.tiltDeg(pose.tilt))
            scaleVector = Vector3(pose.scale, pose.scale, pose.scale)
        }
        spine?.let { transformOf(it).eulerAngles = euler(yaw = BookGeometry.yawDeg(pose.open)) }
        leftHalf?.let { transformOf(it).eulerAngles = euler(yaw = BookGeometry.leftSwingDeg(pose.open)) }
        // The ribbons hang straight down whatever the book's tilt (it only tips with the book open, its yaw then 0).
        ribbons?.let { transformOf(it).eulerAngles = euler(pitch = -BookGeometry.tiltDeg(pose.tilt)) }
        if (pose.open != lastSpineOpen) {
            lastSpineOpen = pose.open
            val mesh = spineMesh
            val strip = spineStrip
            if (mesh != null && strip != null) {
                mesh.replaceWithMeshModel(spineModel(pose.open), spineBounds())
                strip.components.get<ModelComponent>()?.mesh = mesh
            }
        }
    }

    /** BookGeometry's right-handed angles as PICO EulerAngles (F92: PICO turns the other way). */
    private fun euler(
        pitch: Float = 0f,
        yaw: Float = 0f,
        roll: Float = 0f,
    ) = EulerAngles(BookConfig.PITCH_SIGN * pitch, BookConfig.YAW_SIGN * yaw, BookConfig.ROLL_SIGN * roll)

    private fun setLeaf(p: Float) {
        val mesh = leafMesh ?: return
        mesh.replaceWithMeshModel(leafModel(p), leafBounds())
        leaf?.components?.get<ModelComponent>()?.mesh = mesh
    }

    private class Textures(
        val cover: TextureResource,
        val metal: TextureResource,
        val rough: TextureResource,
        val cloth: TextureResource,
        val paperLeft: TextureResource,
        val paperRight: TextureResource,
        val paperAtlas: TextureResource,
    )

    @WorkerThread
    private fun makeTextures(): Textures {
        val art = BookArt(resources)
        val maps = art.cover(title, subtitle)
        val left = art.paper(spineOnRight = true)
        val right = art.paper(spineOnRight = false)
        return Textures(
            cover = TextureResource.create(maps.color),
            metal = TextureResource.create(maps.metal),
            rough = TextureResource.create(maps.rough),
            cloth = TextureResource.create(art.cloth()),
            paperLeft = TextureResource.create(left),
            paperRight = TextureResource.create(right),
            // The blank leaf: a right page on its front, a left page on its back.
            paperAtlas = TextureResource.create(BookArt.atlas(right, left)),
        )
    }

    /** The hierarchy, the panels on their pages, and (with [textures]) the boards, blocks, paper, leaf, spine and ribbons. */
    private fun assemble(textures: Textures?) {
        val rootEntity = entity("book_root")
        val hang = entity("book_hang").also { transformOf(it).position = Vector3(0f, -size.pageH / 2, 0f) }
        val spineEntity = entity("book_spine")
        val right = entity("book_right")
        val left = entity("book_left")
        rootEntity.addChild(hang)
        hang.addChild(spineEntity)
        spineEntity.addChild(right)
        spineEntity.addChild(left)
        for ((id, half, x) in listOf(Triple(BOOK_PAGE_LEFT, left, -size.pageW / 2), Triple(BOOK_PAGE_RIGHT, right, size.pageW / 2))) {
            val panel = attachments?.entity(id) ?: continue
            transformOf(panel).position = Vector3(x, 0f, size.panelLift)
            half.addChild(panel)
            panelEntities += panel
        }
        if (textures != null) {
            textures.run { listOf(cover, metal, rough, cloth, paperLeft, paperRight, paperAtlas) }.forEach(closeables::add)
            dress(right, left, spineEntity, textures)
            paperAtlas = textures.paperAtlas
        }
        root = rootEntity
        spine = spineEntity
        leftHalf = left
        content.addEntity(rootEntity)
        applyPose(restPose(view))
    }

    private fun dress(
        right: Entity,
        left: Entity,
        spineEntity: Entity,
        textures: Textures,
    ) {
        val cloth =
            PhysicallyBasedMaterial.create().also {
                it.setBaseColorTexture(textures.cloth)
                it.setMetallic(0f)
                it.setRoughness(BookConfig.CLOTH_ROUGHNESS)
                it.setCullingMode(MaterialCullingMode.NONE)
            }
        val cover =
            PhysicallyBasedMaterial.create().also {
                it.setBaseColorTexture(textures.cover)
                it.setMetallicTexture(textures.metal)
                it.setRoughnessTexture(textures.rough)
                it.setMetallic(1f)
                it.setRoughness(1f)
            }
        val edge =
            PhysicallyBasedMaterial.create().also {
                it.setBaseColor(color4(Storybook.Edge))
                it.setMetallic(0f)
                it.setRoughness(BookConfig.EDGE_ROUGHNESS)
            }
        val boardH = size.pageH + 2 * size.overhang
        val boardZ = -(size.block + size.board / 2)
        // Split faces are +X, −X, +Y, −Y, +Z, −Z: the front board's outer face (−Z) faces the user once it closes.
        right.addChild(box("book_back_board", Vector3(size.halfW, boardH, size.board), Array(FACES) { cloth }, Vector3(size.halfW / 2, 0f, boardZ)))
        left.addChild(box("book_front_board", Vector3(size.halfW, boardH, size.board), Array(FACES) { if (it == FACE_BACK) cover else cloth }, Vector3(-size.halfW / 2, 0f, boardZ)))
        right.addChild(box("book_right_block", Vector3(size.pageW, size.pageH, size.block), Array(FACES) { edge }, Vector3(size.pageW / 2, 0f, -size.block / 2)))
        left.addChild(box("book_left_block", Vector3(size.pageW, size.pageH, size.block), Array(FACES) { edge }, Vector3(-size.pageW / 2, 0f, -size.block / 2)))
        val pageZ = BookConfig.PAGE_Z_DP * k
        right.addChild(quadEntity("book_right_page", size.pageW, size.pageH, unlit(textures.paperRight), Vector3(size.pageW / 2, 0f, pageZ)))
        left.addChild(quadEntity("book_left_page", size.pageW, size.pageH, unlit(textures.paperLeft), Vector3(-size.pageW / 2, 0f, pageZ)))

        val leafMat = unlit(textures.paperAtlas)
        val mesh = MeshResource.createWithMeshModel(leafModel(0f), leafBounds(), "book_leaf").also(closeables::add)
        leaf =
            ModelEntity(mesh, leafMat).also {
                it.setName("book_leaf")
                transformOf(it).position = Vector3(0f, 0f, size.leafLift)
                it.enabled = false
                spineEntity.addChild(it)
            }
        leafMesh = mesh
        leafMaterial = leafMat

        val spineM = MeshResource.createWithMeshModel(spineModel(0f), spineBounds(), "book_spine_cloth").also(closeables::add)
        spineStrip = ModelEntity(spineM, cloth).also { strip ->
            strip.setName("book_spine_cloth")
            spineEntity.addChild(strip)
        }
        spineMesh = spineM

        val group = entity("book_ribbons")
        transformOf(group).position = Vector3(BookConfig.RIBBON_X_DP * k, -size.pageH / 2 + BookConfig.RIBBON_TOP_DP * k, BookConfig.RIBBON_Z_DP * k)
        val ribbonsSpec =
            listOf(
                Triple(GENRE_FANTASY, -1, BookConfig.RIBBON_LONG_DP),
                Triple(GENRE_SCIFI, 0, BookConfig.RIBBON_MID_DP),
                Triple(GENRE_ACTION, 1, BookConfig.RIBBON_SHORT_DP),
            )
        ribbonsSpec.forEachIndexed { i, (genre, side, length) ->
            val material =
                UnlitMaterial.create().also {
                    it.setBaseColor(color4(Storybook.ribbon(genre)))
                    it.setCullingMode(MaterialCullingMode.NONE)
                    it.setApplyToneMapping(false)
                }
            val ribbonMesh = MeshResource.createWithMeshModel(ribbonModel(BookConfig.RIBBON_W_DP * k, length * k), ribbonBounds(length * k), "book_ribbon_$i").also(closeables::add)
            val ribbon = ModelEntity(ribbonMesh, material)
            ribbon.setName("book_ribbon_${genre.lowercase()}")
            transformOf(ribbon).apply {
                position = Vector3(side * BookConfig.RIBBON_SPREAD_DP * k, 0f, -i * BookConfig.RIBBON_STEP_DP * k)
                // RH roll: a negative roll swings the left ribbon's tip outward (the prototype's fan).
                eulerAngles = euler(roll = side * BookConfig.RIBBON_FAN_DEG)
            }
            group.addChild(ribbon)
        }
        spineEntity.addChild(group)
        ribbons = group
    }

    private fun unlit(texture: TextureResource): UnlitMaterial =
        UnlitMaterial.create().also {
            it.setBaseColorTexture(texture)
            it.setCullingMode(MaterialCullingMode.NONE)
            // The pages keep the panels' own colours: no tone mapping, no light (the panels are unlit UI).
            it.setApplyToneMapping(false)
        }

    private fun box(
        name: String,
        extent: Vector3,
        materials: Array<Material>,
        at: Vector3,
    ): ModelEntity {
        val mesh = MeshResource.createBox(BoxOption(extent).setSplitFaces(true)).also(closeables::add)
        return ModelEntity(mesh, materials).also {
            it.setName(name)
            transformOf(it).position = at
        }
    }

    private fun quadEntity(
        name: String,
        w: Float,
        h: Float,
        material: Material,
        at: Vector3,
    ): ModelEntity {
        val model =
            MeshModel(
                positions = listOf(Vector3(-w / 2, -h / 2, 0f), Vector3(w / 2, -h / 2, 0f), Vector3(-w / 2, h / 2, 0f), Vector3(w / 2, h / 2, 0f)),
                triangleIndices = listOf(0, 1, 2, 2, 1, 3),
                normals = List(QUAD_VERTICES) { Vector3(0f, 0f, 1f) },
                tangents = null,
                uv0 = listOf(Vector2(0f, V_BOTTOM), Vector2(1f, V_BOTTOM), Vector2(0f, V_TOP), Vector2(1f, V_TOP)),
            )
        val mesh = MeshResource.createWithMeshModel(model, BoundingBox(center = Vector3(0f, 0f, 0f), halfExtent = Vector3(w / 2, h / 2, EPSILON_M)), name).also(closeables::add)
        return ModelEntity(mesh, material).also {
            it.setName(name)
            transformOf(it).position = at
        }
    }

    /**
     * The leaf at progress [p]: PageCurl's profile across the page, as two layers a hair apart along its normal: the
     * front (the right page's face) and the back (the left page's), so each side shows its own half of the texture
     * whatever the renderer's face culling.
     */
    private fun leafModel(p: Float): MeshModel {
        val segments = BookConfigCore.CURL_SEGMENTS
        PageCurl.profile(p, width = size.pageW, out = profile)
        val n = segments + 1
        val h = size.pageH / 2
        val gap = BookConfig.LEAF_LAYER_DP * k
        val positions = ArrayList<Vector3>(n * 4)
        val normals = ArrayList<Vector3>(n * 4)
        val uvs = ArrayList<Vector2>(n * 4)
        for (layer in 0..1) {
            val sign = if (layer == 0) 1f else -1f
            for (i in 0 until n) {
                val angle = profile[i * 3 + 2]
                val nx = -sin(angle)
                val nz = cos(angle)
                val x = profile[i * 3] + sign * gap * nx
                val z = profile[i * 3 + 1] + sign * gap * nz
                val s = i.toFloat() / segments
                val u = if (layer == 0) HALF * s else HALF + HALF * (1f - s)
                positions += Vector3(x, -h, z)
                positions += Vector3(x, h, z)
                normals += Vector3(sign * nx, 0f, sign * nz)
                normals += Vector3(sign * nx, 0f, sign * nz)
                uvs += Vector2(u, V_BOTTOM)
                uvs += Vector2(u, V_TOP)
            }
        }
        return MeshModel(positions = positions, triangleIndices = strip(n, layers = 2), normals = normals, tangents = null, uv0 = uvs)
    }

    private fun leafBounds() = BoundingBox(center = Vector3(0f, 0f, 0f), halfExtent = Vector3(size.pageW, size.pageH / 2, size.pageW))

    /** The spine's cloth (the prototype's `writeSpine`): an arc round the hinge joining the boards' outer faces. */
    private fun spineModel(open: Float): MeshModel {
        val segments = BookConfig.SPINE_SEGMENTS
        val r = size.thick
        val h = size.pageH / 2 + size.overhang
        val sweep = PI.toFloat() * (1f - open)
        val positions = ArrayList<Vector3>((segments + 1) * 2)
        val normals = ArrayList<Vector3>((segments + 1) * 2)
        val uvs = ArrayList<Vector2>((segments + 1) * 2)
        for (i in 0..segments) {
            val w = sweep * i / segments
            val nx = -sin(w)
            val nz = -cos(w)
            positions += Vector3(r * nx, -h, r * nz)
            positions += Vector3(r * nx, h, r * nz)
            normals += Vector3(nx, 0f, nz)
            normals += Vector3(nx, 0f, nz)
            val u = i.toFloat() / segments
            uvs += Vector2(u, V_BOTTOM)
            uvs += Vector2(u, V_TOP)
        }
        return MeshModel(positions = positions, triangleIndices = strip(segments + 1, layers = 1), normals = normals, tangents = null, uv0 = uvs)
    }

    private fun spineBounds() = BoundingBox(center = Vector3(0f, 0f, 0f), halfExtent = Vector3(size.thick, size.pageH / 2 + size.overhang, size.thick))

    /** A ribbon hanging from its top centre, its end notched (the prototype's shape). */
    private fun ribbonModel(
        w: Float,
        length: Float,
    ): MeshModel {
        val positions =
            listOf(
                Vector3(-w / 2, 0f, 0f),
                Vector3(w / 2, 0f, 0f),
                Vector3(w / 2, -length, 0f),
                Vector3(0f, -length + w * BookConfig.RIBBON_NOTCH, 0f),
                Vector3(-w / 2, -length, 0f),
            )
        return MeshModel(
            positions = positions,
            triangleIndices = listOf(0, 1, 2, 0, 2, 3, 0, 3, 4),
            normals = List(positions.size) { Vector3(0f, 0f, 1f) },
            tangents = null,
            uv0 = positions.map { Vector2(it.x / w + HALF, -it.y / length) },
        )
    }

    private fun ribbonBounds(length: Float) = BoundingBox(center = Vector3(0f, -length / 2, 0f), halfExtent = Vector3(BookConfig.RIBBON_W_DP * k, length / 2, EPSILON_M))

    /** Triangles for [layers] strips of [columns] bottom/top vertex pairs each. */
    private fun strip(
        columns: Int,
        layers: Int,
    ): List<Int> {
        val indices = ArrayList<Int>((columns - 1) * STRIP_INDICES * layers)
        for (layer in 0 until layers) {
            val base = layer * columns * 2
            for (i in 0 until columns - 1) {
                val a = base + i * 2
                indices += listOf(a, a + 2, a + 1, a + 1, a + 2, a + 3)
            }
        }
        return indices
    }

    private fun entity(name: String): Entity = Entity().also { it.setName(name) }

    private fun transformOf(entity: Entity): TransformComponent = entity.components.get<TransformComponent>() ?: TransformComponent().also { entity.components.set(it) }

    private fun color4(color: Color): Color4 = Color4(color.red, color.green, color.blue, color.alpha)

    private companion object {
        const val FACES = 6
        const val FACE_BACK = 5
        const val QUAD_VERTICES = 4
        const val STRIP_INDICES = 6
        const val HALF = 0.5f

        // A texture's v runs up from its bottom row on PICO (the first build showed the pages upside down, F93).
        const val V_BOTTOM = 0f
        const val V_TOP = 1f
        const val EPSILON_M = 0.001f
        const val GENRE_FANTASY = "FANTASY"
        const val GENRE_SCIFI = "SCIFI"
        const val GENRE_ACTION = "ACTION"
    }
}
