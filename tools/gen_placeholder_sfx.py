#!/usr/bin/env python3
"""Placeholder sounds for the room's positional audio (2026-11-18).

Writes `PH_<name>.wav` (mono, 22.05 kHz, 16-bit) into app/src/main/assets/sfx for every sound the app plays
(SoundConfigCore.names: the creature's `<model>_<kind>`, the swinging bell, the fireflies, the tower's hum and its
shutdown) that has neither a final file (`<name>.mp3|ogg|wav`) nor a placeholder yet. They mark where a sound comes
from and when; they are not the final sounds, which replace them under their own names.

Stdlib only. Run from the repo root:
    python3.11 -I -B tools/gen_placeholder_sfx.py            # missing placeholders only
    python3.11 -I -B tools/gen_placeholder_sfx.py --force    # rewrite every placeholder
    python3.11 -I -B tools/gen_placeholder_sfx.py --self-test
"""

import argparse
import math
import random
import struct
import sys
import tempfile
import wave
from pathlib import Path

RATE = 22050
PEAK = 0.8
FINAL_EXTENSIONS = (".mp3", ".ogg", ".wav")
DEFAULT_OUT = Path("app/src/main/assets/sfx")

# Mirrors SoundConfigCore.names(listOf("rukul")) in :core; SfxFilesTest fails if they drift apart.
CREATURES = ["rukul"]
CREATURE_KINDS = ["wings", "roar", "fire", "thud"]
PROP_SOUNDS = ["swing_bell", "fireflies", "a9_hum", "a9_power_down"]
# The ballista mini-game (2026-11-23; SoundConfigCore.MINIGAME_SOUNDS).
MINIGAME_SOUNDS = ["ballista_click", "ballista_lock", "ballista_load", "ballista_twang", "bolt_head", "bolt_chest", "fireball_flight", "fireball_burst"]
# Gatehouse Lockdown, the gate mini-game (2026-11-25; SoundConfigCore.GATE_SOUNDS).
GATE_SOUNDS = ["gate_tick", "gate_click", "gate_clunk", "gate_latch", "gate_buzz", "gate_thud", "gate_chime", "gate_drums"]
# Hold the Gate, the breach mini-game (2026-11-27; SoundConfigCore.BREACH_SOUNDS), after the web prototype's synthesised ones.
BREACH_SOUNDS = ["breach_ram", "breach_crack", "breach_creak", "breach_clink", "breach_knock", "breach_chop", "breach_burst"]
# The Last Word, Arcology Nine's console game (2026-11-29; SoundConfigCore.STOPWORD_SOUNDS).
STOPWORD_SOUNDS = [
    "stopword_pick", "stopword_wrong", "stopword_scan", "stopword_silence", "stopword_cable", "stopword_lunge", "stopword_glass", "stopword_slam",
]

# Loops start and end near silence, or repeat whole cycles, so they repeat without a click.
LOOPS = {"wings", "fire", "swing_bell", "fireflies", "a9_hum", "fireball_flight", "gate_drums"}


def names():
    return [f"{model}_{kind}" for model in CREATURES for kind in CREATURE_KINDS] + PROP_SOUNDS + MINIGAME_SOUNDS + GATE_SOUNDS + BREACH_SOUNDS + STOPWORD_SOUNDS


def seconds(n):
    return int(n * RATE)


def lowpass(samples, cutoff_hz):
    """A one-pole low-pass, enough to turn white noise into a rush."""
    a = math.exp(-2 * math.pi * cutoff_hz / RATE)
    out, y = [], 0.0
    for x in samples:
        y = (1 - a) * x + a * y
        out.append(y)
    return out


def noise(rng, n):
    return [rng.uniform(-1, 1) for _ in range(n)]


def raised_cosine(i, n):
    return 0.5 - 0.5 * math.cos(2 * math.pi * i / n)


def wings(rng):
    """Two wingbeats a loop: a low rush on each downstroke, with a soft thump."""
    n = seconds(1.6)
    out = [0.0] * n
    beat = n // 2
    rush = lowpass(noise(rng, n), 650)
    for b in range(2):
        start = b * beat
        for i in range(beat):
            env = raised_cosine(i, beat) ** 1.5
            thump = math.sin(2 * math.pi * 70 * i / RATE) * math.exp(-i / (0.06 * RATE)) * 0.6
            out[start + i] += rush[start + i] * 2.2 * env + thump * env
    return out


def roar(rng):
    """A growl falling from 110 to 70 Hz, with a 6 Hz waver and breath."""
    n = seconds(1.8)
    out = []
    phase = 0.0
    breath = lowpass(noise(rng, n), 900)
    for i in range(n):
        t = i / RATE
        f = 110 - 40 * (t / 1.8) + 6 * math.sin(2 * math.pi * 6 * t)
        phase += f / RATE
        saw = 2 * (phase % 1.0) - 1
        env = min(1.0, t / 0.15) * min(1.0, (1.8 - t) / 0.6)
        out.append(math.tanh(1.8 * (0.7 * saw + 1.6 * breath[i])) * env)
    return out


def fire(rng):
    """A roaring rush with crackles; its ends crossfade so it loops."""
    n, fade = seconds(2.0), seconds(0.3)
    total = n + fade
    rush = lowpass(noise(rng, total), 2500)
    out = []
    for i in range(total):
        t = i / RATE
        flutter = 0.75 + 0.25 * math.sin(2 * math.pi * 7.3 * t) * math.sin(2 * math.pi * 1.1 * t)
        crackle = rng.uniform(-1, 1) * 3.0 if rng.random() < 0.002 else 0.0
        out.append(rush[i] * 2.5 * flutter + crackle)
    for i in range(fade):
        k = i / fade
        out[i] = out[i] * k + out[n + i] * (1 - k)
    return out[:n]


def thud(rng):
    """A low drop from 55 to 40 Hz with a short knock."""
    n = seconds(0.7)
    out = []
    phase = 0.0
    knock = lowpass(noise(rng, n), 400)
    for i in range(n):
        t = i / RATE
        f = 55 - 15 * min(1.0, t / 0.3)
        phase += f / RATE
        body = math.sin(2 * math.pi * phase) * math.exp(-t / 0.25)
        hit = knock[i] * 3.0 * math.exp(-t / 0.03)
        out.append(body + hit)
    return out


def bell(rng):
    """One strike a loop: a bell's inharmonic partials, each fading at its own rate."""
    n = seconds(2.0)
    f0 = 523.0
    partials = [(0.5, 0.35, 1.6), (1.0, 1.0, 1.2), (1.183, 0.5, 0.9), (1.506, 0.45, 0.7), (2.0, 0.4, 0.6), (2.514, 0.25, 0.4), (2.662, 0.2, 0.35), (3.011, 0.15, 0.3)]
    out = []
    for i in range(n):
        t = i / RATE
        s = sum(a * math.sin(2 * math.pi * f0 * r * t) * math.exp(-t / d) for r, a, d in partials)
        out.append(s * min(1.0, t / 0.003) * min(1.0, (2.0 - t) / 0.05))
    return out


def fireflies(rng):
    """Sparse, soft high chirps over a faint airy bed; none crosses the loop's ends."""
    n = seconds(3.0)
    air = lowpass(noise(rng, n), 4000)
    out = [a * 0.05 * raised_cosine(i, n) for i, a in enumerate(air)]
    for _ in range(14):
        length = seconds(rng.uniform(0.04, 0.08))
        start = rng.randrange(0, n - length)
        f = rng.uniform(2500, 4500)
        for i in range(length):
            out[start + i] += 0.35 * math.sin(2 * math.pi * f * i / RATE) * raised_cosine(i, length)
    return out


def hum(rng):
    """Mains hum: 60 Hz and its harmonics, swelling twice a loop (whole cycles, so it loops)."""
    n = seconds(4.0)
    out = []
    for i in range(n):
        t = i / RATE
        swell = 0.85 + 0.15 * math.sin(2 * math.pi * 0.5 * t)
        s = math.sin(2 * math.pi * 60 * t) + 0.5 * math.sin(2 * math.pi * 120 * t) + 0.25 * math.sin(2 * math.pi * 180 * t) + 0.12 * math.sin(2 * math.pi * 240 * t)
        out.append(s * swell)
    return out


def power_down(rng):
    """A falling sweep from 300 to 30 Hz that dies away, and a click as it stops."""
    n = seconds(1.4)
    out = []
    phase = 0.0
    for i in range(n):
        t = i / RATE
        f = 30 + 270 * (1 - t / 1.4) ** 2
        phase += f / RATE
        s = math.sin(2 * math.pi * phase) + 0.3 * math.sin(4 * math.pi * phase)
        out.append(s * (1 - t / 1.4) ** 1.5)
    for i in range(seconds(0.01)):
        out[n - seconds(0.05) + i] += 0.5 * (1 - i / seconds(0.01))
    return out


def tick(rng, n_s=0.3, f=2200.0):
    """A ratchet's click: a sharp noise tick and a short ring, then silence (every sound lasts at least 0.3 s)."""
    n = seconds(n_s)
    grit = noise(rng, n)
    return [grit[i] * math.exp(-(i / RATE) / 0.004) + 0.6 * math.sin(2 * math.pi * f * i / RATE) * math.exp(-(i / RATE) / 0.012) for i in range(n)]


def lock(rng):
    """The pawl dropping home: two clacks and a low knock."""
    out = tick(rng, 0.32, 1400.0)
    second = tick(rng, 0.12, 900.0)
    off = seconds(0.06)
    for i, s in enumerate(second):
        out[off + i] += 0.9 * s
    for i in range(len(out)):
        t = i / RATE
        out[i] += 0.5 * math.sin(2 * math.pi * 90 * t) * math.exp(-t / 0.05)
    return out


def load(rng):
    """A bolt laid in the groove: a wooden thunk, then a short slide."""
    n = seconds(0.35)
    slide = lowpass(noise(rng, n), 1500)
    out = []
    for i in range(n):
        t = i / RATE
        thunk = math.sin(2 * math.pi * 160 * t) * math.exp(-t / 0.04)
        rub = slide[i] * 0.4 * (t > 0.06) * math.exp(-(t - 0.06) / 0.12)
        out.append(thunk + rub)
    return out


def twang(rng):
    """The string let go: a deep pluck with its overtones, and the bolt's whoosh away."""
    n = seconds(0.7)
    air = lowpass(noise(rng, n), 2500)
    out = []
    for i in range(n):
        t = i / RATE
        pluck = sum(math.sin(2 * math.pi * 98 * k * t) / k * math.exp(-t * k / 0.25) for k in range(1, 6))
        whoosh = air[i] * 0.5 * math.sin(math.pi * min(1.0, t / 0.5)) * (t < 0.5)
        out.append(pluck + whoosh)
    return out


def hit_head(rng):
    """A bolt striking his head: a crunch and a deep thump."""
    n = seconds(0.45)
    crunch = lowpass(noise(rng, n), 1800)
    return [crunch[i] * 1.6 * math.exp(-(i / RATE) / 0.05) + math.sin(2 * math.pi * 70 * i / RATE) * math.exp(-(i / RATE) / 0.12) for i in range(n)]


def clang(rng):
    """A bolt glancing off his chest plates: a short metallic ring."""
    n = seconds(0.6)
    f0 = 740.0
    partials = [(1.0, 1.0, 0.18), (1.48, 0.6, 0.12), (2.13, 0.45, 0.09), (2.97, 0.3, 0.06), (3.8, 0.2, 0.05)]
    grit = noise(rng, n)
    return [sum(a * math.sin(2 * math.pi * f0 * r * i / RATE) * math.exp(-(i / RATE) / d) for r, a, d in partials) + grit[i] * 0.4 * math.exp(-(i / RATE) / 0.006) for i in range(n)]


def roar_loop(rng):
    """A fireball in flight: a low, rolling roar (it loops: it fades in and out at the ends)."""
    n = seconds(1.6)
    rumble = lowpass(noise(rng, n), 600)
    return [rumble[i] * (0.8 + 0.2 * math.sin(2 * math.pi * 5 * i / RATE)) * raised_cosine(i, n) for i in range(n)]


def burst(rng):
    """A fireball bursting: a boom and a wash of crackling fire."""
    n = seconds(1.0)
    wash = lowpass(noise(rng, n), 3000)
    out = []
    for i in range(n):
        t = i / RATE
        boom = math.sin(2 * math.pi * (60 - 25 * min(1.0, t / 0.4)) * t) * math.exp(-t / 0.3)
        out.append(boom + wash[i] * 0.8 * math.exp(-t / 0.35))
    return out


def gate_tick(rng):
    """The windlass's or the crank's ratchet: a dry wooden click."""
    return tick(rng, 0.3, 1500.0)


def gate_click(rng):
    """A small iron click: the top bolt starting, a key going in, a floor bolt lifting."""
    return tick(rng, 0.3, 3200.0)


def gate_clunk(rng):
    """Iron home: a heavy knock with a short ring (the drawbar, a bolt, a hasp)."""
    n = seconds(0.5)
    grit = lowpass(noise(rng, n), 2500)
    out = []
    for i in range(n):
        t = i / RATE
        knock = math.sin(2 * math.pi * 120 * t) * math.exp(-t / 0.07)
        ring = 0.35 * math.sin(2 * math.pi * 860 * t) * math.exp(-t / 0.09) + 0.2 * math.sin(2 * math.pi * 1290 * t) * math.exp(-t / 0.06)
        out.append(knock + ring + grit[i] * 1.2 * math.exp(-t / 0.01))
    return out


def gate_latch(rng):
    """A padlock's shackle snapping shut: two quick bright clicks."""
    out = tick(rng, 0.32, 4200.0)
    second = tick(rng, 0.1, 2600.0)
    off = seconds(0.045)
    for i, v in enumerate(second):
        out[off + i] += 0.8 * v
    return out


def gate_buzz(rng):
    """A wrong key: a low, rough buzz that stops short."""
    n = seconds(0.4)
    out = []
    for i in range(n):
        t = i / RATE
        wave = 1.0 if math.sin(2 * math.pi * 110 * t) >= 0 else -1.0
        env = min(1.0, t / 0.01) * (1.0 if t < 0.32 else max(0.0, 1 - (t - 0.32) / 0.08))
        out.append(0.5 * wave * env + 0.3 * math.sin(2 * math.pi * 55 * t) * env)
    return lowpass(out, 1800)


def gate_thud(rng):
    """The leaves banging shut (or bursting open): a deep wooden boom."""
    n = seconds(0.9)
    wood = lowpass(noise(rng, n), 900)
    out = []
    for i in range(n):
        t = i / RATE
        boom = math.sin(2 * math.pi * (58 - 18 * min(1.0, t / 0.5)) * t) * math.exp(-t / 0.28)
        out.append(boom + wood[i] * 1.5 * math.exp(-t / 0.06))
    return out


def gate_chime(rng):
    """The gate barred: three bright bell notes rising."""
    n = seconds(1.6)
    out = [0.0] * n
    for k, (f, at) in enumerate([(784.0, 0.0), (988.0, 0.18), (1175.0, 0.36)]):
        start = seconds(at)
        for i in range(start, n):
            t = (i - start) / RATE
            out[i] += sum(a * math.sin(2 * math.pi * f * r * t) for r, a in [(1.0, 1.0), (2.0, 0.35), (3.0, 0.15)]) * math.exp(-t / 0.5) * (1.0 - 0.15 * k)
    return out


def gate_drums(rng):
    """The goblin army's war drums (a loop): a low four-beat pattern, two seconds long, silent at its ends."""
    n = seconds(2.0)
    out = [0.0] * n
    hits = [(0.05, 1.0, 62.0), (0.55, 0.6, 70.0), (1.05, 0.9, 62.0), (1.3, 0.5, 74.0), (1.55, 0.7, 66.0)]
    skin = lowpass(noise(rng, n), 700)
    for at, gain, f in hits:
        start = seconds(at)
        for i in range(start, min(n, start + seconds(0.42))):
            t = (i - start) / RATE
            out[i] += gain * (math.sin(2 * math.pi * f * t) * math.exp(-t / 0.16) + skin[i] * 0.8 * math.exp(-t / 0.03))
    fade = seconds(0.04)
    for i in range(fade):
        out[i] *= i / fade
        out[n - 1 - i] *= i / fade
    return out


def sweep(f0, f1, t, length):
    """The phase of a sine sweeping exponentially from f0 to f1 Hz over [length] seconds, at time t."""
    k = math.log(f1 / f0) / length
    return 2 * math.pi * f0 * (math.exp(k * t) - 1) / k


def highpass(samples, cutoff_hz):
    low = lowpass(samples, cutoff_hz)
    return [a - b for a, b in zip(samples, low)]


def breach_ram(rng):
    """The battering ram's blow behind the gate: a deep thump sliding down, a wooden knock and a rumble."""
    n = seconds(0.9)
    rumble = lowpass(noise(rng, n), 350)
    wood = lowpass(highpass(noise(rng, n), 500), 1400)
    out = []
    for i in range(n):
        t = i / RATE
        thump = math.sin(sweep(58.0, 34.0, t, 0.75)) * math.exp(-t / 0.28)
        knock = 0.35 * math.sin(sweep(96.0, 50.0, t, 0.3)) * math.exp(-t / 0.08)
        out.append(thump + knock + rumble[i] * 1.6 * math.exp(-t / 0.18) + wood[i] * 0.8 * math.exp(-t / 0.04))
    return out


def breach_crack(rng):
    """Planks cracking: a bright splintering snap, then a shorter one."""
    n = seconds(0.32)
    grit = highpass(noise(rng, n), 900)
    out = []
    for i in range(n):
        t = i / RATE
        snap = math.exp(-t / 0.05) + 0.6 * math.exp(-max(0.0, t - 0.06) / 0.02) * (1 if t >= 0.06 else 0)
        out.append(grit[i] * snap)
    return out


def breach_creak(rng):
    """A hinge pin working loose: a low creak sliding down, with a little grit."""
    n = seconds(0.5)
    grit = lowpass(noise(rng, n), 900)
    out = []
    for i in range(n):
        t = i / RATE
        phase = sweep(190.0, 120.0, t, 0.45)
        saw = sum(math.sin(k * phase) / k for k in range(1, 7))
        env = math.sin(math.pi * min(1.0, t / 0.45)) * (0.7 + 0.3 * math.sin(2 * math.pi * 23 * t))
        out.append(0.4 * saw * env + grit[i] * 0.3 * env)
    return out


def breach_clink(rng):
    """The hammer striking iron or wood: a short bright clink."""
    n = seconds(0.3)
    click = highpass(noise(rng, n), 2500)
    out = []
    for i in range(n):
        t = i / RATE
        ring = math.sin(2 * math.pi * 2100 * t) * math.exp(-t / 0.02) + 0.3 * math.sin(2 * math.pi * 3300 * t) * math.exp(-t / 0.012)
        out.append(ring + click[i] * 1.4 * math.exp(-t / 0.006))
    return out


def breach_knock(rng):
    """A board knocked onto the planks: a hollow wooden knock."""
    n = seconds(0.3)
    grit = lowpass(noise(rng, n), 2000)
    out = []
    for i in range(n):
        t = i / RATE
        out.append(math.sin(sweep(300.0, 180.0, t, 0.12)) * math.exp(-t / 0.04) + grit[i] * 0.9 * math.exp(-t / 0.012))
    return out


def breach_chop(rng):
    """An axe biting into the planks: a dull chop with a splintering edge."""
    n = seconds(0.3)
    edge = highpass(noise(rng, n), 1500)
    out = []
    for i in range(n):
        t = i / RATE
        out.append(edge[i] * math.exp(-t / 0.035) + 0.6 * math.sin(2 * math.pi * 160 * t) * math.exp(-t / 0.05))
    return out


def breach_burst(rng):
    """The gate bursting open: a huge low boom, a wash of breaking wood, and splinters."""
    n = seconds(1.5)
    wash = lowpass(noise(rng, n), 700)
    splinters = highpass(noise(rng, n), 1800)
    out = []
    for i in range(n):
        t = i / RATE
        boom = math.sin(sweep(46.0, 26.0, t, 1.4)) * math.exp(-t / 0.5)
        late = max(0.0, t - 0.05)
        out.append(boom + wash[i] * 1.5 * math.exp(-t / 0.4) + splinters[i] * 0.5 * math.exp(-late / 0.2) * (1 if t >= 0.05 else 0))
    return out


def stopword_pick(rng):
    """A word chosen on Nine's screen: two soft glassy notes."""
    n = seconds(0.32)
    out = []
    for i in range(n):
        t = i / RATE
        late = t - 0.06
        out.append(math.sin(2 * math.pi * 880 * t) * math.exp(-t / 0.04) + (0.8 * math.sin(2 * math.pi * 1320 * late) * math.exp(-late / 0.05) if late > 0 else 0.0))
    return out


def stopword_wrong(rng):
    """Nine learns from a wrong word: a low voice-like growl sliding down under a shimmer."""
    n = seconds(1.1)
    grit = lowpass(noise(rng, n), 600)
    out = []
    for i in range(n):
        t = i / RATE
        phase = sweep(150.0, 62.0, t, 0.9)
        saw = sum(math.sin(k * phase) / k for k in range(1, 9))
        env = math.sin(math.pi * min(1.0, t / 1.1)) ** 0.7
        out.append(0.6 * saw * env * (0.75 + 0.25 * math.sin(2 * math.pi * 27 * t)) + grit[i] * 0.5 * env + 0.12 * math.sin(2 * math.pi * 1760 * t) * math.exp(-t / 0.3))
    return out


def stopword_scan(rng):
    """The scanner finding scratches under the glass: a rising sweep, then two scrapes."""
    n = seconds(0.9)
    scrape = highpass(noise(rng, n), 2200)
    out = []
    for i in range(n):
        t = i / RATE
        rise = 0.6 * math.sin(sweep(400.0, 1400.0, t, 0.4)) * max(0.0, 1.0 - t / 0.45)
        cut = sum(math.exp(-((t - at) / 0.045) ** 2) for at in (0.55, 0.74))
        out.append(rise + scrape[i] * cut)
    return out


def stopword_silence(rng):
    """The stop word: the console's current whining down to nothing, with a dull final thump."""
    n = seconds(1.6)
    out = []
    for i in range(n):
        t = i / RATE
        phase = sweep(520.0, 40.0, t, 1.3)
        whine = (math.sin(phase) + 0.4 * math.sin(2 * phase)) * max(0.0, 1.0 - t / 1.3)
        late = t - 1.2
        out.append(0.7 * whine + (math.sin(2 * math.pi * 52 * late) * math.exp(-late / 0.1) if late > 0 else 0.0))
    return out


def stopword_cable(rng):
    """One of Nine's cables rearing up: a servo's climbing whirr over metal links clicking past."""
    n = seconds(1.8)
    click = highpass(noise(rng, n), 1600)
    out = []
    for i in range(n):
        t = i / RATE
        phase = sweep(70.0, 190.0, t, 1.8)
        servo = sum(math.sin(k * phase) / k for k in range(1, 6))
        beat = (t * (9.0 + 5.0 * t)) % 1.0
        env = math.sin(math.pi * min(1.0, t / 1.8))
        out.append(0.45 * servo * env + click[i] * 0.9 * math.exp(-beat / 0.08) * env)
    return out


def stopword_lunge(rng):
    """The cables lunging: a rush of air and a hard metallic stop."""
    n = seconds(1.0)
    rush = lowpass(noise(rng, n), 1500)
    hit = highpass(noise(rng, n), 900)
    out = []
    for i in range(n):
        t = i / RATE
        late = t - 0.5
        out.append(rush[i] * 2.0 * math.exp(-((t - 0.42) / 0.16) ** 2) + ((math.sin(2 * math.pi * 74 * late) + hit[i] * 0.8) * math.exp(-late / 0.09) if late > 0 else 0.0))
    return out


def stopword_glass(rng):
    """The case's front pane breaking: a sharp crack and falling splinters."""
    n = seconds(1.2)
    bright = highpass(noise(rng, n), 2600)
    tinkles = [(rng.uniform(0.05, 0.8), rng.uniform(2400, 6200), rng.uniform(0.02, 0.07)) for _ in range(34)]
    out = []
    for i in range(n):
        t = i / RATE
        ring = sum(math.sin(2 * math.pi * f * (t - at)) * math.exp(-(t - at) / d) for at, f, d in tinkles if t > at)
        out.append(bright[i] * 1.6 * math.exp(-t / 0.05) + 0.28 * ring + bright[i] * 0.2 * math.exp(-t / 0.35))
    return out


def stopword_slam(rng):
    """The lever slammed home: a heavy iron bang, then sparks."""
    n = seconds(1.3)
    grit = lowpass(noise(rng, n), 2200)
    spark = highpass(noise(rng, n), 3000)
    out = []
    for i in range(n):
        t = i / RATE
        bang = math.sin(sweep(120.0, 48.0, t, 0.4)) * math.exp(-t / 0.14) + grit[i] * 1.4 * math.exp(-t / 0.03)
        buzz = spark[i] * 0.5 * math.exp(-t / 0.4) * (1.0 if math.sin(2 * math.pi * 31 * t + 3 * math.sin(2 * math.pi * 7 * t)) > 0.3 else 0.15)
        out.append(bang + buzz)
    return out


MAKERS = {
    "wings": wings,
    "roar": roar,
    "fire": fire,
    "thud": thud,
    "swing_bell": bell,
    "fireflies": fireflies,
    "a9_hum": hum,
    "a9_power_down": power_down,
    "ballista_click": tick,
    "ballista_lock": lock,
    "ballista_load": load,
    "ballista_twang": twang,
    "bolt_head": hit_head,
    "bolt_chest": clang,
    "fireball_flight": roar_loop,
    "fireball_burst": burst,
    "gate_tick": gate_tick,
    "gate_click": gate_click,
    "gate_clunk": gate_clunk,
    "gate_latch": gate_latch,
    "gate_buzz": gate_buzz,
    "gate_thud": gate_thud,
    "gate_chime": gate_chime,
    "gate_drums": gate_drums,
    "breach_ram": breach_ram,
    "breach_crack": breach_crack,
    "breach_creak": breach_creak,
    "breach_clink": breach_clink,
    "breach_knock": breach_knock,
    "breach_chop": breach_chop,
    "breach_burst": breach_burst,
    "stopword_pick": stopword_pick,
    "stopword_wrong": stopword_wrong,
    "stopword_scan": stopword_scan,
    "stopword_silence": stopword_silence,
    "stopword_cable": stopword_cable,
    "stopword_lunge": stopword_lunge,
    "stopword_glass": stopword_glass,
    "stopword_slam": stopword_slam,
}


def kind_of(name):
    for model in CREATURES:
        if name.startswith(model + "_"):
            return name[len(model) + 1:]
    return name


def render(name):
    rng = random.Random(name)
    samples = MAKERS[kind_of(name)](rng)
    peak = max(abs(s) for s in samples) or 1.0
    return [s * PEAK / peak for s in samples]


def write(path, samples):
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1.0, min(1.0, s)) * 32767)) for s in samples))


def has_final(out, name):
    return any((out / (name + ext)).exists() for ext in FINAL_EXTENSIONS)


def generate(out, force):
    out.mkdir(parents=True, exist_ok=True)
    written = []
    for name in names():
        target = out / f"PH_{name}.wav"
        if has_final(out, name) or (target.exists() and not force):
            continue
        write(target, render(name))
        written.append(target.name)
    return written


def self_test():
    problems = []
    with tempfile.TemporaryDirectory() as tmp:
        out = Path(tmp)
        written = generate(out, force=True)
        if sorted(written) != sorted(f"PH_{n}.wav" for n in names()):
            problems.append(f"wrote {written}")
        for name in names():
            with wave.open(str(out / f"PH_{name}.wav"), "rb") as w:
                if (w.getnchannels(), w.getsampwidth(), w.getframerate()) != (1, 2, RATE):
                    problems.append(f"{name}: format {w.getnchannels()}ch {w.getsampwidth() * 8}bit {w.getframerate()}Hz")
                frames = w.readframes(w.getnframes())
            samples = [v / 32767 for (v,) in struct.iter_unpack("<h", frames)]
            if not 0.3 <= len(samples) / RATE <= 5.0:
                problems.append(f"{name}: {len(samples) / RATE:.2f} s")
            if max(abs(s) for s in samples) > PEAK + 0.01:
                problems.append(f"{name}: clips")
            edge = max(abs(samples[0]), abs(samples[-1]))
            if kind_of(name) in LOOPS and edge > 0.05 and kind_of(name) not in {"fire", "a9_hum"}:
                problems.append(f"{name}: loop ends at {edge:.2f}")
            if kind_of(name) == "a9_hum" and abs(samples[0] - samples[-1]) > 0.1:
                problems.append(f"{name}: loop seam {abs(samples[0] - samples[-1]):.2f}")
        # A final file keeps its placeholder from being written.
        (out / "rukul_roar.mp3").write_bytes(b"")
        (out / "PH_rukul_roar.wav").unlink()
        if "PH_rukul_roar.wav" in generate(out, force=True):
            problems.append("a final file did not stop its placeholder")
        # The same name always makes the same sound.
        if render("swing_bell") != render("swing_bell"):
            problems.append("not deterministic")
    for p in problems:
        print("FAIL", p)
    print("self-test", "ok" if not problems else f"failed ({len(problems)})")
    return 0 if not problems else 1


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT)
    parser.add_argument("--force", action="store_true", help="rewrite placeholders that are already there")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        return self_test()
    written = generate(args.out, args.force)
    print(f"wrote {len(written)}: {', '.join(written) if written else '-'}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
