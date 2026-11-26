package com.uaybalam.adventio.core.minigame.gate

import com.uaybalam.adventio.core.config.GateConfigCore
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.props.Vec3
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** A turn as a unit quaternion (x, y, z, w), right-handed like PICO's (F92). */
data class Quat4(val x: Float, val y: Float, val z: Float, val w: Float) {
    /** This turn after [o] (o first, then this). */
    operator fun times(o: Quat4): Quat4 =
        Quat4(
            w * o.x + x * o.w + y * o.z - z * o.y,
            w * o.y - x * o.z + y * o.w + z * o.x,
            w * o.z + x * o.y - y * o.x + z * o.w,
            w * o.w - x * o.x - y * o.y - z * o.z,
        )

    /** [v] turned by this. */
    fun rotate(v: Vec3): Vec3 {
        val p = this * Quat4(v.x, v.y, v.z, 0f) * Quat4(-x, -y, -z, w)
        return Vec3(p.x, p.y, p.z)
    }

    companion object {
        val IDENTITY = Quat4(0f, 0f, 0f, 1f)

        /** A turn of [deg] degrees about the unit axis ([ax], [ay], [az]). */
        fun axisAngle(
            ax: Float,
            ay: Float,
            az: Float,
            deg: Float,
        ): Quat4 {
            val h = (deg * PI / 360.0).toFloat()
            val s = sin(h)
            return Quat4(ax * s, ay * s, az * s, cos(h))
        }

        fun yaw(deg: Float): Quat4 = axisAngle(0f, 1f, 0f, deg)

        fun roll(deg: Float): Quat4 = axisAngle(0f, 0f, 1f, deg)

        /** The shortest way from [a] to [b], at [u] (0 to 1). */
        fun slerp(
            a: Quat4,
            b: Quat4,
            u: Float,
        ): Quat4 {
            var dot = a.x * b.x + a.y * b.y + a.z * b.z + a.w * b.w
            val sign = if (dot < 0f) -1f else 1f
            dot *= sign
            if (dot > NEAR_ONE) {
                val q = Quat4(a.x + (b.x * sign - a.x) * u, a.y + (b.y * sign - a.y) * u, a.z + (b.z * sign - a.z) * u, a.w + (b.w * sign - a.w) * u)
                val l = sqrt(q.x * q.x + q.y * q.y + q.z * q.z + q.w * q.w)
                return Quat4(q.x / l, q.y / l, q.z / l, q.w / l)
            }
            val theta = acos(dot.coerceIn(-1f, 1f))
            val sa = sin((1f - u) * theta) / sin(theta)
            val sb = sign * sin(u * theta) / sin(theta)
            return Quat4(a.x * sa + b.x * sb, a.y * sa + b.y * sb, a.z * sa + b.z * sb, a.w * sa + b.w * sb)
        }

        private const val NEAR_ONE = 0.9995f
    }
}

/** The prototype's easings. */
object Ease {
    fun inOutCubic(t: Float): Float = if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).pow(3) / 2f

    fun outCubic(t: Float): Float = 1f - (1f - t).pow(3)

    fun inCubic(t: Float): Float = t * t * t

    fun inQuad(t: Float): Float = t * t

    fun inOutSine(t: Float): Float = -(cos(PI.toFloat() * t) - 1f) / 2f

    fun outBack(t: Float): Float {
        val c1 = 1.70158f
        val c3 = c1 + 1f
        return 1f + c3 * (t - 1f).pow(3) + c1 * (t - 1f).pow(2)
    }
}

/** A key's place in the yard frame: where it stands (its blade's tip), its turn, its size (1 in the tray) and how opaque. */
data class KeyPose(val at: Vec3, val turn: Quat4, val scale: Float, val opacity: Float)

/**
 * The gate as the game has it at one moment, every node's offset from its rest (the models' own pose, the gate shut):
 * the leaves' yaw (degrees about +y; the left one turns negative to open toward the player), the drum's and the crank's
 * turn about their +z, how far the top bolt and the drawbar have slid (+x), each hasp's yaw, each padlock's lift and its
 * body's rise (negative: dropped, its shackle open), each floor bolt's rise and yaw, the keys that show, and the parts
 * whose beacons show, with the beacons' pulse.
 */
data class GatePose(
    val leafLDeg: Float,
    val leafRDeg: Float,
    val drumDeg: Float,
    val crankDeg: Float,
    val topBoltM: Float,
    val drawbarM: Float,
    val haspUDeg: Float,
    val haspLDeg: Float,
    val lockU: Vec3,
    val lockL: Vec3,
    val bodyUM: Float,
    val bodyLM: Float,
    val floorLM: Float,
    val floorLDeg: Float,
    val floorRM: Float,
    val floorRDeg: Float,
    val keys: Map<KeySymbol, KeyPose>,
    val beacons: List<GatePart>,
    val beaconScale: Float,
    val beaconOpacity: Float,
)

/** The gate's pose from the game's state: pure, so the renderer only copies it onto the nodes each frame. */
object GatePoses {
    fun of(
        state: GateState,
        setup: GateSetup,
    ): GatePose {
        val rig = setup.rig
        val open = openness(state)
        val crank = cranked(state)
        val pulse = sin(state.timeS * GateConfigCore.BEACON_PULSE_RATE)
        val (lockU, haspU, bodyU) = padlock(state, GatePart.PAD_UPPER, rig)
        val (lockL, haspL, bodyL) = padlock(state, GatePart.PAD_LOWER, rig)
        val (floorLM, floorLDeg) = floorBolt(state, GatePart.FLOOR_LEFT, -rig.boltTurnDeg, rig)
        val (floorRM, floorRDeg) = floorBolt(state, GatePart.FLOOR_RIGHT, rig.boltTurnDeg, rig)
        return GatePose(
            leafLDeg = -rig.leafOpenDeg * open,
            leafRDeg = rig.leafOpenDeg * open,
            drumDeg = GateConfigCore.DRUM_SIGN * state.wound * state.rules.windTurns * FULL_TURN,
            crankDeg = GateConfigCore.CRANK_SIGN * state.cranked * state.rules.crankTurns * FULL_TURN,
            topBoltM = rig.topBoltM * topBolt(state),
            drawbarM = rig.drawbarM * crank,
            haspUDeg = haspU,
            haspLDeg = haspL,
            lockU = lockU,
            lockL = lockL,
            bodyUM = bodyU,
            bodyLM = bodyL,
            floorLM = floorLM,
            floorLDeg = floorLDeg,
            floorRM = floorRM,
            floorRDeg = floorRDeg,
            keys = keys(state, setup),
            beacons = state.targets,
            beaconScale = 1f + GateConfigCore.BEACON_PULSE_SCALE * pulse,
            beaconOpacity = GateConfigCore.BEACON_OPACITY + GateConfigCore.BEACON_OPACITY_SWING * pulse,
        )
    }

    /** How open the leaves stand: 1 at the start, 0 shut; when the gate falls they burst open from where they were. */
    fun openness(state: GateState): Float {
        val breach = state.motion?.takeIf { it.motion == GateMotion.BREACH }
        return when {
            breach != null -> state.breachFrom + (1f - state.breachFrom) * Ease.outCubic(share(state, breach))
            state.result == MinigameResult.LOSE -> 1f
            else -> 1f - Ease.inOutSine(state.wound)
        }
    }

    /** The drawbar's share across, which the breach throws back. */
    private fun cranked(state: GateState): Float = state.cranked * barsKept(state)

    /** The top bolt's share slid home: eased while it slides, thrown back by the breach. */
    private fun topBolt(state: GateState): Float {
        val m = state.motion
        val slid =
            when {
                m?.motion == GateMotion.SLIDE_BOLT -> Ease.inOutCubic(share(state, m))
                state.stepIndex > GateStep.TOP_BOLT.ordinal -> 1f
                else -> 0f
            }
        return slid * barsKept(state)
    }

    /** 1 while the bars hold, falling to 0 over the breach's first BREACH_BARS_S. */
    private fun barsKept(state: GateState): Float {
        if (state.result != MinigameResult.LOSE) return 1f
        val since = state.timeS - (state.endedAtS ?: state.timeS)
        return 1f - Ease.outCubic((since / GateConfigCore.BREACH_BARS_S).coerceIn(0f, 1f))
    }

    /** A padlock's lift (offset), its hasp's yaw and its body's rise, as its step goes. */
    private fun padlock(
        state: GateState,
        lock: GatePart,
        rig: GateRig,
    ): Triple<Vec3, Float, Float> {
        val step = GateStep.of(lock)
        val done = state.stepIndex > step.ordinal
        val m = state.motion
        val dropped = -rig.latchDropM
        if (done) return Triple(Vec3.ZERO, 0f, 0f)
        if (m != null && m.part == lock && m.motion == GateMotion.CLOSE_HASP) {
            val t = state.timeS - m.atS
            val lift = GateConfigCore.LOCK_LIFT_S
            val close = GateConfigCore.HASP_CLOSE_S
            return when {
                t < lift -> Triple(scaled(rig.lockLift, Ease.outCubic(t / lift)), rig.haspOpenDeg, dropped)
                t < lift + close -> Triple(rig.lockLift, rig.haspOpenDeg * (1f - Ease.inOutCubic((t - lift) / close)), dropped)
                else -> Triple(scaled(rig.lockLift, 1f - Ease.inOutCubic(((t - lift - close) / GateConfigCore.LOCK_LOWER_S).coerceIn(0f, 1f))), 0f, dropped)
            }
        }
        if (m != null && m.part == lock && m.motion == GateMotion.INSERT_KEY) {
            val t = state.timeS - m.atS - (GateMotion.KEY_LATCH_S - GateConfigCore.LATCH_S)
            val rise = if (t <= 0f) 0f else Ease.outBack((t / GateConfigCore.LATCH_S).coerceAtMost(1f))
            return Triple(Vec3.ZERO, 0f, dropped * (1f - rise))
        }
        // The hasp stays shut once its padlock's tray has opened (and through a wrong key).
        val hasp = if (state.stepIndex == step.ordinal && state.tray?.lock == lock) 0f else rig.haspOpenDeg
        return Triple(Vec3.ZERO, hasp, dropped)
    }

    /** A floor bolt's rise and yaw: raised and turned [turned] until it drops, then home. */
    private fun floorBolt(
        state: GateState,
        bolt: GatePart,
        turned: Float,
        rig: GateRig,
    ): Pair<Float, Float> {
        val m = state.motion
        if (bolt in state.floorSet || state.stepIndex > GateStep.FLOOR.ordinal) return 0f to 0f
        if (m == null || m.part != bolt || m.motion != GateMotion.DROP_BOLT) return rig.floorRaiseM to turned
        val t = state.timeS - m.atS
        val lift = GateConfigCore.FLOOR_LIFT_S
        val turn = GateConfigCore.FLOOR_TURN_S
        val drop = GateConfigCore.FLOOR_DROP_S
        val top = rig.floorRaiseM + rig.floorLiftM
        return when {
            t < lift -> rig.floorRaiseM + rig.floorLiftM * Ease.outCubic(t / lift) to turned
            t < lift + turn -> top to turned * (1f - Ease.inOutCubic((t - lift) / turn))
            t < lift + turn + drop -> top * (1f - Ease.inQuad((t - lift - turn) / drop)) to 0f
            else -> GateConfigCore.FLOOR_BOUNCE_M * sin(PI.toFloat() * ((t - lift - turn - drop) / GateConfigCore.FLOOR_BOUNCE_S).coerceIn(0f, 1f)) to 0f
        }
    }

    /** The keys that show: in the tray (rising in, bobbing, a wrong one shaking), then the right one's flight and the others sinking. */
    private fun keys(
        state: GateState,
        setup: GateSetup,
    ): Map<KeySymbol, KeyPose> {
        val tray = state.tray ?: return emptyMap()
        val m = state.motion
        val out = LinkedHashMap<KeySymbol, KeyPose>()
        tray.order.forEachIndexed { slot, key ->
            if (tray.picked == key && m != null && m.motion == GateMotion.INSERT_KEY) {
                out[key] = flight(state, tray, slot, key, m, setup)
            } else if (tray.picked != null && m != null && m.motion == GateMotion.INSERT_KEY) {
                val t = state.timeS - m.atS
                if (t < GateConfigCore.KEY_LEAVE_S) out[key] = inTray(state, tray, slot, key, setup, risen = 1f - Ease.inCubic(t / GateConfigCore.KEY_LEAVE_S), atS = state.timeS)
            } else {
                out[key] = inTray(state, tray, slot, key, setup, risen = rise(state, tray, slot), atS = state.timeS)
            }
        }
        return out
    }

    /** How far key [slot] has risen into the tray: eased in, each after the one before. */
    private fun rise(
        state: GateState,
        tray: KeyTray,
        slot: Int,
    ): Float {
        val t = state.timeS - tray.openedAtS - slot * GateConfigCore.TRAY_STAGGER_S
        return Ease.outCubic((t / GateConfigCore.TRAY_KEY_S).coerceIn(0f, 1f))
    }

    /** A key in its tray slot at [atS]: [risen] of the way up, bobbing and turning a little, shaking if it was the wrong one. */
    private fun inTray(
        state: GateState,
        tray: KeyTray,
        slot: Int,
        key: KeySymbol,
        setup: GateSetup,
        risen: Float,
        atS: Float,
    ): KeyPose {
        val home = GateStaging.traySlot(setup.eye, setup.rig.keyhole(tray.lock), slot, setup.rig.keyHeightM, setup.trayOutM)
        val bob = GateConfigCore.TRAY_BOB_M * sin(atS * GateConfigCore.TRAY_BOB_RATE + slot * GateConfigCore.TRAY_BOB_PHASE)
        // By the lower padlock the tray stands low: a key rises from the floor at the lowest, never through it.
        val rise = GateConfigCore.TRAY_RISE_M.coerceAtMost(home.y.coerceAtLeast(0f))
        val at = Vec3(home.x, home.y - (1f - risen) * rise + bob, home.z)
        val wobble = Quat4.yaw(GateConfigCore.TRAY_WOBBLE_DEG * sin(atS * GateConfigCore.TRAY_WOBBLE_RATE + slot))
        val m = state.motion
        val shake =
            if (m != null && m.motion == GateMotion.WRONG_KEY && m.key == key) {
                val left = 1f - ((atS - m.atS) / GateConfigCore.WRONG_KEY_S).coerceIn(0f, 1f)
                GateConfigCore.KEY_SHAKE_DEG * sin(atS * GateConfigCore.KEY_SHAKE_RATE) * left
            } else {
                0f
            }
        return KeyPose(at, wobble * Quat4.roll(shake), 1f, 1f)
    }

    /**
     * The right key's flight, the prototype's: from its tray slot to just in front of the keyhole (the body dropped),
     * turning to go in bow out and growing to the gate's scale; in; a quarter turn; the body latches up, carrying it; it
     * turns back; it pulls out and fades.
     */
    private fun flight(
        state: GateState,
        tray: KeyTray,
        slot: Int,
        key: KeySymbol,
        m: GateAction,
        setup: GateSetup,
    ): KeyPose {
        val rig = setup.rig
        val t = state.timeS - m.atS
        val start = inTray(state, tray, slot, key, setup, risen = 1f, atS = m.atS)
        val hole = rig.keyhole(tray.lock).let { Vec3(it.x, it.y - rig.latchDropM, it.z) }
        val front = Vec3(hole.x, hole.y, hole.z + rig.keyFrontM)
        val inside = Vec3(hole.x, hole.y, hole.z - rig.keyInM)
        val turned = KEY_TURN * KEY_IN
        val fly = GateConfigCore.KEY_FLY_S
        val ins = fly + GateConfigCore.KEY_IN_S
        val turn = ins + GateConfigCore.KEY_TURN_S
        val latch = turn + GateConfigCore.LATCH_S
        val hold = latch + GateConfigCore.LATCH_HOLD_S
        val back = hold + GateConfigCore.KEY_BACK_S
        val big = rig.keyLockScale
        val raised = Vec3(inside.x, inside.y + rig.latchDropM, inside.z)
        return when {
            t < fly -> {
                val u = Ease.inOutCubic(t / fly)
                KeyPose(lerp(start.at, front, u), Quat4.slerp(start.turn, KEY_IN, u), 1f + (big - 1f) * u, 1f)
            }
            t < ins -> KeyPose(lerp(front, inside, Ease.inCubic((t - fly) / GateConfigCore.KEY_IN_S)), KEY_IN, big, 1f)
            t < turn -> KeyPose(inside, Quat4.slerp(KEY_IN, turned, Ease.inOutCubic((t - ins) / GateConfigCore.KEY_TURN_S)), big, 1f)
            t < latch -> {
                val u = Ease.outBack((t - turn) / GateConfigCore.LATCH_S)
                KeyPose(Vec3(inside.x, inside.y + rig.latchDropM * u, inside.z), turned, big, 1f)
            }
            t < hold -> KeyPose(raised, turned, big, 1f)
            t < back -> KeyPose(raised, Quat4.slerp(turned, KEY_IN, Ease.inOutCubic((t - hold) / GateConfigCore.KEY_BACK_S)), big, 1f)
            else -> {
                val u = Ease.inCubic(((t - back) / GateConfigCore.KEY_OUT_S).coerceIn(0f, 1f))
                KeyPose(Vec3(raised.x, raised.y, raised.z + rig.keyOutM * u), KEY_IN, big, 1f - u)
            }
        }
    }

    private fun share(
        state: GateState,
        action: GateAction,
    ): Float = ((state.timeS - action.atS) / action.motion.seconds).coerceIn(0f, 1f)

    private fun scaled(
        v: Vec3,
        k: Float,
    ) = Vec3(v.x * k, v.y * k, v.z * k)

    private fun lerp(
        a: Vec3,
        b: Vec3,
        u: Float,
    ) = Vec3(a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * u, a.z + (b.z - a.z) * u)

    private const val FULL_TURN = 360f

    /**
     * A key goes in bow out (the prototype's insertQuat): its +x to −y, its +y (blade to bow) to +z, toward the player, its
     * +z to −x. Then it turns a quarter about its blade (+z), clockwise as the player sees it.
     */
    val KEY_IN = Quat4(0.5f, -0.5f, -0.5f, 0.5f)
    val KEY_TURN = Quat4.roll(-90f)
}
