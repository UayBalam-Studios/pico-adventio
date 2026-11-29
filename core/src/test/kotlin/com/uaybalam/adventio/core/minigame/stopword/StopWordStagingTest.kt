package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.config.StopWordConfigCore
import com.uaybalam.adventio.core.minigame.gate.GateStaging
import com.uaybalam.adventio.core.minigame.gate.Quat4
import com.uaybalam.adventio.core.minigame.length
import com.uaybalam.adventio.core.minigame.minus
import com.uaybalam.adventio.core.props.RoomPlanner
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/** Where The Last Word's pieces stand (2026-11-29): before the player, within reach of their eyes, hiding nothing they need. */
class StopWordStagingTest {
    private val window = TheaterPose(Vec3(0f, 1.4f, -1.75f), Vec3(1f, 0f, 0f), Vec3(0f, 0f, 1f), RoomPlanner.SOURCE_WINDOW)
    private val eyes = StopWordConfigCore.EYES_M.map { Vec3(0f, it, StopWordConfigCore.AHEAD_M) }

    @Test
    fun theConsole_standsAhead_towardWhereTheWindowStood() {
        val place = StopWordStaging.place(window, Vec3(0f, 1.5f, 0f))
        assertEquals(0f, (place.origin - Vec3(0f, 0f, -StopWordConfigCore.AHEAD_M)).length(), 1e-5f)
        assertEquals(0f, (place.back - Vec3(0f, 0f, 1f)).length(), 1e-5f)
        assertEquals(Vec3(0f, 1.5f, StopWordConfigCore.AHEAD_M), place.eye)
    }

    /** The desk's edge is far enough to stand at, near enough to lean on. */
    @Test
    fun theDesk_leavesThePlayerRoom() {
        val gap = StopWordConfigCore.AHEAD_M - StopWordConfigCore.DESK_FRONT_M
        assertTrue("$gap m", gap in 0.6f..1.2f)
    }

    @Test
    fun theWords_faceThePlayer_andAreReadable() {
        for (eye in eyes) {
            val toEye = eye - StopWordStaging.screenMiddle
            val n = StopWordStaging.screenNormal
            val cos = (toEye.x * n.x + toEye.y * n.y + toEye.z * n.z) / toEye.length()
            assertTrue("from ${eye.y} m: cos $cos", cos > 0.8f)
            val corners = listOf(-1f to 1f, 1f to 1f, -1f to -1f, 1f to -1f).map { (x, y) -> StopWordStaging.onScreen(ScreenPoint(x * StopWordConfigCore.SCREEN_W_M / 2f, y * StopWordConfigCore.SCREEN_H_M / 2f)) }
            for (c in corners) {
                val side = Math.toDegrees(atan2(abs(c.x - eye.x).toDouble(), (eye.z - c.z).toDouble()))
                assertTrue("from ${eye.y} m: $side degrees to the side", side < 30.0)
            }
        }
    }

    @Test
    fun aPointOnTheScreen_isSeenWhereItIs() {
        for (eye in eyes) {
            for (p in listOf(ScreenPoint(0f, 0f), ScreenPoint(0.3f, -0.1f), ScreenPoint(-0.5f, 0.2f))) {
                val at = StopWordStaging.onScreen(p)
                val halfway = Vec3((at.x + eye.x) / 2f, (at.y + eye.y) / 2f, (at.z + eye.z) / 2f)
                val seen = StopWordStaging.seenOnScreen(eye, halfway)
                assertNotNull(seen)
                assertEquals(p.x, seen!!.x, 1e-3f)
                assertEquals(p.y, seen.y, 1e-3f)
            }
            assertNull("behind the screen", StopWordStaging.seenOnScreen(eye, Vec3(0f, 1.1f, -1.2f)))
            assertNull("behind the player", StopWordStaging.seenOnScreen(eye, Vec3(0f, eye.y, 3f)))
        }
    }

    /** The words' panel lies on the screen's face, just in front of it, turned as the screen is. */
    @Test
    fun theWordsPanel_liesOnTheScreen() {
        val out = StopWordStaging.wordsPanel - StopWordStaging.screenMiddle
        assertEquals(StopWordConfigCore.WORDS_PANEL_OUT_M, out.length(), 1e-5f)
        val faces = Quat4.axisAngle(1f, 0f, 0f, StopWordStaging.SCREEN_PITCH_DEG).rotate(Vec3(0f, 0f, 1f))
        assertEquals(0f, (faces - StopWordStaging.screenNormal).length(), 1e-4f)
    }

    /** Each target is clear of the others from the player's eyes: a ray at the glass meets the pane before the lever behind it. */
    @Test
    fun theGlass_isBetweenThePlayerAndTheLever() {
        for (eye in eyes) {
            val strike = StopWordStaging.fromLever(Vec3(StopWordConfigCore.STRIKE_X_M, StopWordConfigCore.STRIKE_Y_M, StopWordConfigCore.STRIKE_Z_M))
            val handle = StopWordStaging.fromLever(StopWordStaging.handle(StopWordConfigCore.LEVER_REST_DEG))
            assertTrue((strike - eye).length() < (handle - eye).length())
        }
    }

    /** The scanner hangs above the screen: none of it lies over the words or the rest of the screen. */
    @Test
    fun theScanner_hidesNothing_andIsInView() {
        for (eye in eyes) {
            val hud = Vec3(StopWordConfigCore.HUD_X_M, StopWordConfigCore.HUD_Y_M, StopWordConfigCore.HUD_Z_M)
            val corners = GateStaging.hudCorners(eye, hud, StopWordConfigCore.HUD_HALF_WIDTH_M, StopWordConfigCore.HUD_HALF_HEIGHT_M, StopWordConfigCore.HUD_SCALE)
            for (c in corners) {
                val seen = StopWordStaging.seenOnScreen(eye, c)
                assertTrue("from ${eye.y} m: $seen", seen == null || !StopWordStaging.overWords(seen) && seen.y > StopWordConfigCore.SCREEN_H_M / 2f)
                val away = sqrt((c.x - eye.x) * (c.x - eye.x) + (c.z - eye.z) * (c.z - eye.z))
                val up = Math.toDegrees(atan2((c.y - eye.y).toDouble(), away.toDouble()))
                assertTrue("from ${eye.y} m: $up degrees up", up < 35.0)
            }
        }
    }

    /** The lever's pedestal stands clear of the console's desk, and the player can see and point at the glass and the handle. */
    @Test
    fun theLever_standsBesideTheConsole_inView() {
        val at = StopWordStaging.lever()
        val (body, hoses) = StopWordConfigCore.PEDESTAL_HALF_W_M to StopWordConfigCore.PEDESTAL_HOSES_HALF_W_M
        val corners = listOf(-hoses to -StopWordConfigCore.PEDESTAL_BACK_M, -hoses to StopWordConfigCore.PEDESTAL_HOSES_Z_M, -body to StopWordConfigCore.PEDESTAL_FRONT_M)
        for (c in corners.map { (x, z) -> StopWordStaging.fromLever(Vec3(x, 0f, z)) }) assertTrue("$c", c.x > StopWordConfigCore.CONSOLE_HALF_W_M)
        for (eye in eyes) {
            val side = Math.toDegrees(atan2((at.x - eye.x).toDouble(), (eye.z - at.z).toDouble()))
            assertTrue("$side degrees to the side", side in 30.0..60.0)
            // The front pane faces the player: they see its outside.
            val strike = StopWordStaging.fromLever(Vec3(StopWordConfigCore.STRIKE_X_M, StopWordConfigCore.STRIKE_Y_M, StopWordConfigCore.STRIKE_Z_M))
            val out = StopWordStaging.fromLever(Vec3(0f, 0f, 1f)) - at
            val toEye = eye - strike
            val cos = (out.x * toEye.x + out.z * toEye.z) / sqrt(toEye.x * toEye.x + toEye.z * toEye.z)
            assertTrue("$cos", cos > 0.8f)
        }
    }

    /** Pulled down, the handle comes toward the player and stays in its glass case's footprint's height. */
    @Test
    fun theHandle_comesDownTowardThePlayer() {
        val rest = StopWordStaging.handle(StopWordConfigCore.LEVER_REST_DEG)
        val thrown = StopWordStaging.handle(StopWordConfigCore.LEVER_THROW_DEG)
        assertTrue(thrown.y < rest.y - 0.15f)
        assertTrue(thrown.z > rest.z + 0.15f)
        val restFar = (StopWordStaging.fromLever(rest) - eyes[1]).length()
        val thrownFar = (StopWordStaging.fromLever(thrown) - eyes[1]).length()
        assertTrue("$restFar to $thrownFar m away", thrownFar < restFar + 0.05f)
    }

    @Test
    fun theWordsArea_isTheScreensMiddle() {
        assertTrue(StopWordStaging.overWords(ScreenPoint(0f, 0f)))
        assertFalse(StopWordStaging.overWords(ScreenPoint(0f, StopWordConfigCore.WORDS_TOP_M + 0.01f)))
        assertFalse(StopWordStaging.overWords(ScreenPoint(StopWordConfigCore.WORDS_HALF_W_M + 0.01f, 0f)))
    }
}
