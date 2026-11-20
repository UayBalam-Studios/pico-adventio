"""The arcology of Arcology Nine (scifi-arcology-nine): the human's Tripo tower, modelled anew.

Runs inside Blender 5.2: through the Blender MCP bridge, or `blender --background --python tools/blender/build_a9_tower.py`.
It rebuilds the scene from nothing (it clears the open file first), then writes, in design/source/scifi-arcology-nine/:
  a9_tower.blend   the editable source: the tower, and the procedural materials of its two parts kept on the hidden
                   objects A9BodySource and A9CrownSource
  a9_tower.glb     one mesh on one node, 1.0 unit tall with its pivot at the bottom centre, in four primitives: the body
                   and the crown, each with its own baked textures, the screens (material a9_display, the eye) and their
                   halos (a9_display_glow); JPEGs, and the halo's alpha as a PNG; the content editor's Props tab adds it
                   to the catalog as assets/props/a9_tower.glb

Source. a9_tower_tripo.glb in the same folder (Tripo, 2026-11-09, from the human's concept of the arcology): one mesh of
78k triangles, 1.0 unit tall and centred, with 4096² textures. The build no longer uses its mesh: it models the tower
after it, with Tripo's measurements (its profile, storeys, spines and base) in the constants below.

The crown (the human: "help me improve the top side of my tower"). Above the turret band Tripo's crown was 263 loose
pieces: bent, uneven spikes, a melted lump under the central spire, turret blocks with smeared textures, and hooks
sticking out sideways, on the front half only. The build models a crown from CUT_Z up, after the concept: a collar over
the body, a two-stage drum of glass between steel floors and pilasters (the upper one stepped in behind a balcony), a
deck, four slender corner turrets (45° off the front) each with a corbel, a glass slit, a pyramid cap and three spires,
four rim spires between them carrying glowing beacons, and a tiered, finned central spire whose long needle clearly tops
everything (SPIRE_TIP_Z, a little above Tripo's top; the build then scales the tower back to 1.0 unit tall). Amber light
lines run under the floors, round the collar, the deck's rim and the spire's tiers. When the tower stands behind the
screen in the room, the window covers what's behind it (F45), so the crown, rising above the window, is what the user
sees from the seat.

The body (the human, once the crown was textured: "now do the rest of the structure"). Tripo's body was the same
patchwork under its baked lighting: wobbly frames, melted ledges, 70k triangles. The build models it after Tripo's: a
round podium; a ground-floor arcade of piers before glazing lit from inside, with the entrance at the front (a recess
between two portal piers under a canopy); a cornice with a light line; then a cone of STOREYS storeys, each a row of
giant screens under a steel band of small windows, between ledges with a light line under each; eight pilasters, four
of which carry the crown's turrets; and down each side a buttress spine (a plate between two rails that converge to a
finial, a channel of dark panes down its middle) on a stepped foot. Its parts are open where nothing can see in (the
glazing's inside, the podium's underside, the backs of the screens), so the atlas holds only what shows.

The screens (the human's correction: Tripo's large dark rectangles are giant electronic displays, not windows). Each is
one smooth, slightly curved display in a bright steel bezel, mounted proud of the storey's wall between the beams, its
face set back inside the bezel, with no divisions. They follow Tripo's rows (ROW_SCREENS): storeys with a screen in
every bay alternate with storeys where only the centre bays, front and back, have one, with a narrow screen beside each
and small windows elsewhere; under the crown, each centre bay has a stacked pair.

Nine's eye (the human, 2026-11-09: the screens show their eye image, glowing blue and slowly zooming, and shut down when
the player wins and the epilogue starts). Every screen shows the eye (a9_eye.png beside this script's output), cropped
to fill it and centred on its middle (the Display coordinates: Parts.screen), in their own material, a9_display: dark
like a switched-off screen, the eye in its emission. That's the GLB's still picture; in the app the screens take the
shader graph of the same name (assets/a9_display.bundle, Spatial Editor), which zooms the eye about each screen's middle
and dims it to the dark screen at the epilogue. The screens keep no room in the body's atlas (SCREEN_UV_SCALE).

Their glow (the human, 2026-11-10: "I don't see any glow coming from them"). PICO has no bloom, so each screen gets a
halo: a ring round its face (one round a stacked pair), just in front of its bezel, with rounded corners, whose blue
light fades outward (material a9_display_glow, GLOW_*). Its light is a constant colour and its alpha the falloff: the
app blends it additively, which in PICO adds the colour times the alpha, so it brightens the bezel and the facade round
the screen like light spilling off it, and dims it with the screens. The halos are built after the bake, so they cast
no shadow on what's behind.

Surfaces (the human, of a first flat crown: "I didn't like the low poly style"). Hard edges are bevelled under weighted
normals, so they catch the light (no Bevel shader node: stacked parts touch, and it rounded the normals against their
neighbours, F70), and round parts are smooth. Procedural Cycles materials give the tower its detail: glossy steel
plating in an aligned grid, with smaller plates set in or raised, rare small amber lights, grime and vertical streaks;
on the crown, glass in a grid of framed windows, some lit amber or white from inside; on the body, the screens' bright
bezels, steel bands with small windows punched in them, a few lit, and the arcade's glazing, all aglow; segmented
amber light lines. Every part carries a PATTERN_UV that runs round its own axis (arc length,
height) or across its faces, so panels stay upright and the same size everywhere, and the body's rows hold whole
windows. The build bakes each part's materials into its own atlas (Cycles: colour darkened by ambient occlusion,
roughness, a tangent-space normal map, emission), fills each atlas between its islands (fill_gaps), and gives each part
one textured material, since glTF carries only images (and the screens their own, a9_display). Colours are tuned on the emulator: PICO renders flat-lit colour
far darker than Blender (F69), and a body of dark glass rendered nearly black there (F71).

Frames. Blender is Z-up; the tower's entrance faces -Y, which glTF's +Y-up export turns into +Z, toward the user at
yaw 0. Sizes are in model units (Tripo's, the body 0.75 tall), and a room prop of heightDp h stands h x 0.0008 x 2.5 m
tall (1800 dp: 3.6 m).
"""

import math
from pathlib import Path

import bmesh
import bpy
import numpy as np
from mathutils import Matrix, Vector

REPO = Path(globals().get("REPO") or Path(__file__).resolve().parents[2])
OUT_DIR = REPO / "design" / "source" / "scifi-arcology-nine"
TEXTURE_SIZE = 2048  # the content editor warns above 2048 px (tools/content_editor/config.py MAX_TEXTURE_PX)
JPEG_QUALITY = 90

FRONT = -math.pi / 2  # the entrance's bearing (-Y)
BACK = FRONT + math.pi

CUT_Z = 0.75  # where the body ends and the crown begins (the bottom of Tripo's turret band)
DECK_Z = 0.835  # the deck's underside, on top of the upper drum
DECK_TOP = 0.841
TURRET_R = 0.104  # the corner turrets' axes from the tower's
# The central needle rises above Tripo's top (1.0): seen from a seat in the room the deck's rim hides the spire below
# about 0.89 (in Tripo's units), and the needle should clearly top the turrets' spires (0.975). The build then scales
# the tower back to 1.0 unit tall.
SPIRE_TIP_Z = 1.07

# The body, after Tripo's measurements: its footprint reaches 0.27-0.30, its arcade's glazing 0.24-0.25, and its storeys
# taper from 0.252 at the cornice to 0.108 under the crown (90th percentile radii, frames included).
PODIUM_R = 0.296
PODIUM_TOP = 0.012
ARCADE_R = 0.249  # the arcade's glazing
ARCADE_TOP = 0.100
CORNICE_TOP = 0.118
SHELL_R0, SHELL_R1 = 0.244, 0.100  # the storeys' glazing at CORNICE_TOP and at CUT_Z (the frames stand proud of it)
STOREYS = 7
STOREY_H = (CUT_Z - CORNICE_TOP) / STOREYS
# Of a storey's wall between its ledges, the screens' row; the small windows above it take the rest. Tripo's screens fill
# about 0.6 of a storey's height, its rows of small windows the rest.
PANE_SHARE = 0.64
LEDGE_H, LEDGE_OUT = 0.007, 0.010  # each storey's ledge, standing out from the glazing
LIGHT_H, LIGHT_OUT = 0.0018, 0.0016  # the light line under each ledge
SILL_H, SILL_OUT = 0.0025, 0.004  # between the screens and the small windows
# The screens: a bezel BEZEL_W wide standing BEZEL_OUT off the wall (inside the sill above, SILL_OUT), round a face set
# back to SCREEN_OUT. A bezel reaches BEZEL_TUCK into the beam beside it, so no gap shows. Each storey's row, from the
# bottom (after Tripo's): "full", a screen in every bay; "narrow", screens in the centre bays only, a narrow one
# (NARROW wide, at most NARROW_MAX of its bay) in the next bay beside each, and small windows elsewhere; "centre", a
# stacked pair in each centre bay and small windows elsewhere.
BEZEL_W, BEZEL_OUT, SCREEN_OUT = 0.0035, 0.0035, 0.0015
BEZEL_TUCK = 0.0008
NARROW, NARROW_MAX = math.radians(13), 0.7
ROW_SCREENS = ("full", "narrow", "full", "narrow", "full", "full", "centre")
SCREEN_COLUMN = math.radians(7.5)  # a screen's or a windows panel's facets round the axis, as the storeys' (BODY_SIDES)
BODY_SIDES = 48  # round the storeys
BASE_SIDES = 64  # round the podium and the cornice
# Pilasters 15° and 45° either side of the front and the back. Those at 45° keep their bearing and carry the crown's
# turrets; those beside the middle keep their distance from it instead (PILASTER_X0 at the cornice, PILASTER_X1 under the
# crown), so they stand nearly upright seen from the front, as Tripo's do, and come down to the ground as the entrance's
# portal piers.
PILASTERS = [(m, math.radians(a)) for m in (FRONT, BACK) for a in (-45, -15, 15, 45)]
PILASTER_X0, PILASTER_X1 = 0.064, 0.050
PILASTER_HW0, PILASTER_HW1, PILASTER_OUT = 0.0105, 0.0075, 0.0115
RIB_HW0, RIB_HW1, RIB_OUT = 0.0038, 0.0028, 0.015
# The arcade: a pier every 15° from the front, but none in the entrance (FRONT) or under a spine (FRONT ± 90°).
ARCADE_STEP = math.radians(15)
PIER_IN, PIER_OUT, PIER_HW = 0.240, 0.266, 0.0055
PORTAL_IN, PORTAL_OUT, PORTAL_HW = 0.236, 0.276, 0.0095
ENTRANCE_TOP = 0.080
RECESS_R = 0.212  # the entrance's back wall
# The spines, down the sides (Tripo's ends 0.62 up): plate half-widths along the tangent (to the rails' axes) and
# stand-offs from the glazing, at the cornice and at SPINE_TOP, where the rails meet under a finial.
SPINE_BEARINGS = (0.0, math.pi)
SPINE_TOP = CORNICE_TOP + 6 * STOREY_H
SPINE_HW0, SPINE_HW1 = 0.066, 0.012
SPINE_OUT0, SPINE_OUT1 = 0.022, 0.012
RAIL_HW, RAIL_OUT = 0.0055, 0.006
CHANNEL_SHARE, CHANNEL_DEPTH = 0.4, 0.006
FINIAL_H = 0.042
FOOT_IN = 0.236
# The spine's foot, two steps down to the floor: (z0, z1, half-width, outer radius at z0, at z1).
SPINE_FEET = [(0.0, 0.050, 0.055, 0.312, 0.306), (0.050, ARCADE_TOP, 0.050, 0.300, 0.290)]

BEVEL = 0.0007  # the chamfer on every crown edge sharper than BEVEL_ANGLE (2.5 mm in the room)
BODY_BEVEL = 0.001  # the body's parts are bigger
BEVEL_ANGLE = math.radians(35)
SHARP_ANGLE = math.radians(60)  # edges sharper than this stay sharp after the bevel; the chamfers shade smoothly

# Each part's baked atlas: colour, normal and emission (the lit windows) at TEXTURE_SIZE, the rest at AUX_SIZE.
AUX_SIZE = 1024
BAKE_MARGIN = 8
# Horizontal faces (ledges, rings, decks) are seen edge-on or hidden between stacked parts, but smart UV projection gives
# them a share of the atlas by area: they get this share of it, and the walls the rest.
CAP_UV_SCALE = 0.35
# Ambient occlusion reaches AO_DISTANCE model units (2 cm in the room): the crown's parts stand millimetres apart, and
# a wider reach (0.02) called nearly every wall occluded and halved the crown's colour, which rendered charcoal in PICO.
AO_DISTANCE = 0.006
AO_SAMPLES = 32
OCCLUSION_FLOOR = 0.8  # the darkest the baked occlusion makes the colour
METALLIC = 0.08  # Tripo's body was a dielectric (median metal 0.04); the steel a little more
# The steel's roughness, clean to grimy, near Tripo's light frames (median 0.11): in PICO's lighting much of their
# brightness is reflection, and a satin crown (0.42-0.58) rendered darker beside them on the emulator.
ROUGH_LO, ROUGH_HI = 0.12, 0.26

PATTERN_UV = "Pattern"  # the procedural materials' coordinates; removed before export
BAKE_UV = "UVMap"  # each part's atlas (glTF TEXCOORD_0)
DISPLAY_UV = "Display"  # each screen's crop of the eye (Parts.screen); the screens' UVMap after the join
# The screens' islands in the body's atlas, shrunk to specks before packing: the screens take the eye, not the atlas,
# but stay in the bake so the bezels' occlusion sees them.
SCREEN_UV_SCALE = 0.04

# Linear colours, tuned on the emulator (F69): the steel's two tones are light, since the tower has no baked highlights.
STEEL_A = (0.53, 0.54, 0.56)
STEEL_B = (0.66, 0.67, 0.69)
SEAM = (0.03, 0.034, 0.04)
GLASS_DARK = (0.010, 0.013, 0.018)
GLASS_ROOM = (0.04, 0.042, 0.048)
# The spines' channels of glass, deep to sheen per pane: lighter than the windows', which PICO rendered black on the body.
PANE_DEEP = (0.03, 0.035, 0.045)
PANE_SHEEN = (0.11, 0.12, 0.14)
# The screens, off, after Tripo's (the median of its screens' texels: sRGB 0.115, 0.148, 0.169, linear 0.0125, 0.0191,
# 0.0243; roughness 0.55, no metal). In Tripo's colour the emulator drew them at sRGB 0.065, holes rather than screens
# (PICO draws flat colour at about 0.3 of it, F69, and adds little reflection to dark glass), so they're lifted to show
# near-black there, glossier, with a faint sheen toward their tops (SCREEN_SHEEN, bottom to top) for the reflection.
SCREEN_DARK = (0.034, 0.040, 0.050)
SCREEN_ROUGH = (0.22, 0.34)
SCREEN_SHEEN = (0.88, 1.22)
BEZEL_COLOR = (0.70, 0.71, 0.73)
# Nine's eye on the screens (the human, 2026-11-09). The GLB's still picture: the screens dark like a switched-off screen
# (DISPLAY_OFF), the eye in their emission at DISPLAY_GLOW (at most 1, so glTF needs no KHR_materials_emissive_strength).
# In the app the shader graph of the same name (assets/a9_display.bundle) takes their place: the same dark base and the
# eye's emission, which it zooms (uv_scale) and dims (power).
DISPLAY_NAME = "a9_display"  # the screens' material; the catalog's "display" and the bundle's material share it
EYE_IMAGE = "a9_eye.png"  # the human's eye, in OUT_DIR
EYE_SIZE = (1024, 512)  # the GLB's copy: a screen spans a few hundred pixels at most from a seat in the room
EYE_ASPECT = 2.0  # the eye's width over its height (1774 x 887)
DISPLAY_OFF = SCREEN_DARK
DISPLAY_GLOW = 0.85
DISPLAY_ROUGH = 0.28
# The screens' halos (2026-11-10): a ring round each screen's face, from GLOW_INSET inside its edge to GLOW_REACH outside,
# GLOW_LIFT in front of its bezel, its corners quarter circles of GLOW_CORNER segments. Its light is GLOW_COLOR (linear),
# constant, and its alpha (the base colour texture's, linear) the falloff: rising from 0 at the inner edge to 1 at the
# face's edge, so the ring's inner edge never shows over the picture, then falling to 0 at the outer as
# (1 - s) ** GLOW_FALLOFF. The app scales it (DisplayConfig.HALO) and puts its shader graph a9_display_glow (Spatial
# Editor) in its place, which nudges the ring toward the eye so that it lies over the ledges and pilasters round the
# screen like bloom (they stand out in front of it and hid most of it) while furniture in front still hides it. That
# graph repeats this falloff along the ring's v, a rise of v * (GLOW_INSET + GLOW_REACH) / GLOW_INSET and a fall of
# ((1 - v) * (GLOW_INSET + GLOW_REACH) / GLOW_REACH) ** GLOW_FALLOFF: change both together. The first two rings put the
# falloff in an emissive texture as well, which glTF decodes as sRGB and PICO's additive blend multiplies by the alpha:
# their light fell as (1 - t) ** 4.5 and only tinted the bezels on the emulator.
GLOW_NAME = DISPLAY_NAME + "_glow"  # the app finds it by name, beside the display's material
GLOW_REACH = 0.024  # 8.6 cm in the room
GLOW_INSET = 0.002
GLOW_LIFT = 0.0008
GLOW_CORNER = 6
GLOW_COLOR = (0.06, 0.30, 1.0)  # nearly pure blue: on the light steel, a paler blue (0.40, 0.65, 1.0) added up to white
GLOW_FALLOFF = 1.6
GLOW_TEXTURE = 128  # the falloff's pixels, along the ring's width
FRAME = (0.24, 0.25, 0.27)
AMBER = (1.0, 0.5, 0.16)
WINDOW_WARM = (1.0, 0.52, 0.16)
WINDOW_COOL = (0.86, 0.84, 0.78)
# Grid cells (width, height): the small windows, the curtain walls' panes, the arcade's panes.
WINDOW_CELL = (0.0085, 0.0072)
PANE_CELL = (0.016, 0.021)
LOBBY_CELL = (0.0075, 0.011)
PANE_FRAME = 0.0012  # the curtain walls' steel frames
PUNCH_WALL = 0.0024  # the steel between the punched windows (of a 0.0085 x 0.0072 cell)
BODY_LIT_FROM = 0.86  # the body's small windows: about 14% lit (the crown's, from 0.74: about a quarter), so its walls don't speckle
# The body's glazing: its frames' relief, and its glass's roughness (the crown's: 0.6, 0.05). Its atlas is coarser, and
# sharper frames glinted in Blender's sun.
BODY_BUMP, BODY_GLOSS = 0.35, 0.08

# Material slots while the parts are built. The crown uses the first three; the body's GLASS slot holds its rows of
# punched windows (windows_material), the crown's its glazed drums (glass_material).
STEEL, GLASS, LIGHT, PANE, LOBBY, SCREEN, BEZEL = 0, 1, 2, 3, 4, 5, 6

TURRET_BEARINGS = [FRONT + math.radians(a) for a in (45, -45, 135, -135)]
RIM_BEARINGS = [FRONT + math.radians(a) for a in (0, 90, 180, 270)]


# --------------------------------------------------------------------------------------------------------------------
# Scene


def reset_scene():
    if bpy.context.object and bpy.context.object.mode != "OBJECT":
        bpy.ops.object.mode_set(mode="OBJECT")
    for o in list(bpy.data.objects):
        bpy.data.objects.remove(o, do_unlink=True)
    for coll in (bpy.data.meshes, bpy.data.materials, bpy.data.cameras, bpy.data.lights, bpy.data.images):
        for block in list(coll):
            coll.remove(block)
    for c in list(bpy.data.collections):
        bpy.data.collections.remove(c)
    scene = bpy.context.scene
    scene.unit_settings.system = "METRIC"
    scene.unit_settings.scale_length = 1.0
    if scene.world is None:
        scene.world = bpy.data.worlds.new("World")


def select_only(obj):
    for o in bpy.context.scene.objects:
        o.select_set(o == obj)
    bpy.context.view_layer.objects.active = obj


# --------------------------------------------------------------------------------------------------------------------
# Procedural materials (Cycles), read only by the bake


class Shader:
    def __init__(self, name):
        self.mat = bpy.data.materials.new(name)
        self.mat.use_nodes = True
        self.mat.use_backface_culling = True
        self.tree = self.mat.node_tree
        self.bsdf = self.tree.nodes["Principled BSDF"]
        uv = self.tree.nodes.new("ShaderNodeUVMap")
        uv.uv_map = PATTERN_UV
        self.uv = uv.outputs["UV"]
        self.geometry_normal = self.tree.nodes.new("ShaderNodeNewGeometry").outputs["Normal"]

    def put(self, value, socket):
        if isinstance(value, bpy.types.NodeSocket):
            self.tree.links.new(value, socket)
        elif socket.type == "RGBA" and len(value) == 3:
            socket.default_value = (*value, 1.0)
        else:
            socket.default_value = value

    def node(self, kind, inputs=(), **props):
        n = self.tree.nodes.new(kind)
        for key, value in props.items():
            setattr(n, key, value)
        for key, value in inputs:
            self.put(value, n.inputs[key])
        return n

    def math(self, op, a, b=0.0):
        return self.node("ShaderNodeMath", [(0, a), (1, b)], operation=op).outputs[0]

    def vmath(self, op, a, b=(0.0, 0.0, 0.0), scale=None):
        n = self.node("ShaderNodeVectorMath", [(0, a), (1, b)], operation=op)
        if scale is not None:
            self.put(scale, n.inputs["Scale"])
        return n.outputs["Value" if op == "DOT_PRODUCT" else "Vector"]

    def shade(self, color, factor):
        return self.vmath("SCALE", color, scale=factor)

    def lerp(self, a, b, f):
        return self.vmath("ADD", a, self.vmath("SCALE", self.vmath("SUBTRACT", b, a), scale=f))

    def ramp(self, value, lo, hi, to_lo=0.0, to_hi=1.0):
        return self.node("ShaderNodeMapRange", [("Value", value), ("From Min", lo), ("From Max", hi), ("To Min", to_lo),
                                                ("To Max", to_hi)], clamp=True).outputs["Result"]

    def stretch(self, sx, sy):
        return self.vmath("MULTIPLY", self.uv, (sx, sy, 1.0))

    def noise(self, vector, scale, detail=4.0, roughness=0.55):
        return self.node("ShaderNodeTexNoise", [("Vector", vector), ("Scale", scale), ("Detail", detail),
                                                ("Roughness", roughness)]).outputs["Fac"]

    def brick(self, width, height, mortar, offset, c1=(0.0, 0.0, 0.0, 1.0), c2=(1.0, 1.0, 1.0, 1.0), vector=None):
        """A brick grid in pattern units: its Color varies per cell between [c1] and [c2]; Fac is 1 on the mortar."""
        n = self.node("ShaderNodeTexBrick", [("Vector", self.uv if vector is None else vector), ("Scale", 1.0),
                                             ("Mortar Size", mortar), ("Mortar Smooth", 0.15), ("Bias", 0.0),
                                             ("Brick Width", width), ("Row Height", height), ("Color1", c1), ("Color2", c2)],
                      offset=offset, offset_frequency=2)
        return n.outputs["Color"], n.outputs["Fac"]

    def grey(self, color):
        return self.node("ShaderNodeRGBToBW", [("Color", color)]).outputs["Val"]

    def finish(self, color, roughness, height, strength, distance, normal=None, emission=None):
        self.put(color, self.bsdf.inputs["Base Color"])
        self.put(roughness, self.bsdf.inputs["Roughness"])
        self.put(METALLIC, self.bsdf.inputs["Metallic"])
        bump = self.node("ShaderNodeBump", [("Strength", strength), ("Distance", distance), ("Height", height)])
        if normal is not None:
            self.put(normal, bump.inputs["Normal"])
        self.put(bump.outputs["Normal"], self.bsdf.inputs["Normal"])
        if emission is not None:
            self.put(emission, self.bsdf.inputs["Emission Color"])
            self.put(1.0, self.bsdf.inputs["Emission Strength"])
        return self.mat


def steel_material():
    """Hull plating: an aligned grid of panels in two tones with fine seams, a few smaller plates set into it or raised
    from it (each with its own outline), rare tiny amber lights like those on Tripo's body, light grime and streaks
    down the walls. Glossy like Tripo's body (ROUGH_LO..ROUGH_HI); a staggered grid read as masonry."""
    sh = Shader("A9_Steel")
    panel_color, seam = sh.brick(0.036, 0.018, 0.0004, 0.0, (*STEEL_A, 1.0), (*STEEL_B, 1.0))
    plate, plate_line = sh.brick(0.009, 0.006, 0.0003, 0.0)
    pick = sh.grey(plate)  # a random value per small plate
    inset = sh.ramp(pick, 0.75, 0.76)
    raised = sh.math("SUBTRACT", 1.0, sh.ramp(pick, 0.10, 0.11))
    dot, dot_line = sh.brick(0.004, 0.003, 0.0012, 0.0)  # tiny lights, as on Tripo's body
    lamp = sh.math("MULTIPLY", sh.ramp(sh.grey(dot), 0.988, 0.992), sh.math("SUBTRACT", 1.0, dot_line))
    flat = sh.math("ABSOLUTE", sh.vmath("DOT_PRODUCT", sh.geometry_normal, (0.0, 0.0, 1.0)))  # 1 on decks and caps
    outlined = sh.math("MULTIPLY", plate_line, sh.math("MINIMUM", sh.math("ADD", inset, raised), 1.0))
    grime = sh.ramp(sh.noise(sh.uv, 140.0, 5.0, 0.6), 0.6, 0.88)
    streak = sh.ramp(sh.noise(sh.stretch(1.0, 0.06), 90.0, 4.0, 0.55), 0.58, 0.88)
    streak = sh.math("MULTIPLY", streak, sh.ramp(flat, 0.5, 0.8, 1.0, 0.0))  # rain streaks only run down walls
    broad = sh.ramp(sh.noise(sh.uv, 6.0, 2.0, 0.5), 0.3, 0.7, 0.95, 1.05)
    color = sh.shade(panel_color, broad)
    color = sh.shade(color, sh.ramp(inset, 0.0, 1.0, 1.0, 0.74))
    color = sh.shade(color, sh.ramp(raised, 0.0, 1.0, 1.0, 1.1))
    color = sh.shade(color, sh.ramp(grime, 0.0, 1.0, 1.0, 0.86))
    color = sh.shade(color, sh.ramp(streak, 0.0, 1.0, 1.0, 0.92))
    color = sh.lerp(color, SEAM, sh.math("MULTIPLY", seam, 0.5))
    color = sh.lerp(color, SEAM, sh.math("MULTIPLY", outlined, 0.45))
    roughness = sh.math("ADD", sh.ramp(grime, 0.0, 1.0, ROUGH_LO, ROUGH_HI), sh.math("MULTIPLY", inset, 0.04))
    height = sh.math("SUBTRACT", 1.0, seam)
    height = sh.math("SUBTRACT", height, sh.math("MULTIPLY", outlined, 0.5))
    height = sh.math("SUBTRACT", height, sh.math("MULTIPLY", inset, 0.35))
    height = sh.math("ADD", height, sh.math("MULTIPLY", raised, 0.25))
    return sh.finish(color, roughness, height, strength=0.9, distance=0.0005, emission=sh.shade(AMBER, lamp))


def glass_material():
    """The crown's windows: a grid of dark panes in steel frames; some show a dim room, some are lit amber or white."""
    sh = Shader("A9_Glass")
    cell, frame = sh.brick(*WINDOW_CELL, 0.0009, 0.0)
    r = sh.grey(cell)
    glass = sh.lerp(GLASS_DARK, GLASS_ROOM, sh.ramp(r, 0.35, 0.70))
    color = sh.lerp(glass, FRAME, frame)
    lit = sh.math("MULTIPLY", sh.ramp(r, 0.74, 0.97), sh.math("SUBTRACT", 1.0, frame))
    tint = sh.ramp(sh.noise(sh.uv, 30.0, 2.0, 0.5), 0.45, 0.62)
    emission = sh.shade(sh.lerp(WINDOW_WARM, WINDOW_COOL, sh.math("MULTIPLY", tint, 0.45)), lit)
    roughness = sh.ramp(frame, 0.0, 1.0, 0.05, 0.35)
    return sh.finish(color, roughness, frame, strength=0.6, distance=0.0004, emission=emission)


def light_material():
    """The amber light lines, in short segments, and the beacons."""
    sh = Shader("A9_Light")
    _, gap = sh.brick(0.012, 1.0, 0.0006, 0.0)
    glow = sh.math("SUBTRACT", 1.0, sh.math("MULTIPLY", gap, 0.75))
    glow = sh.math("MULTIPLY", glow, sh.ramp(sh.noise(sh.uv, 40.0, 2.0, 0.5), 0.3, 0.7, 0.85, 1.0))
    return sh.finish(AMBER, 0.5, gap, strength=0.3, distance=0.0003, emission=sh.shade(AMBER, glow))


def pane_material():
    """The spines' channels: tall panes of tinted glass in steel frames, each catching a slightly different reflection,
    a few lit dimly from inside."""
    sh = Shader("A9_Pane")
    cell, frame = sh.brick(*PANE_CELL, PANE_FRAME, 0.0)
    r = sh.grey(cell)
    glass = sh.lerp(PANE_DEEP, PANE_SHEEN, sh.ramp(r, 0.15, 0.9))
    color = sh.lerp(glass, sh.shade(STEEL_A, 0.85), frame)
    lit = sh.math("MULTIPLY", sh.ramp(r, 0.93, 0.98), sh.math("SUBTRACT", 1.0, frame))
    emission = sh.shade(WINDOW_WARM, sh.math("MULTIPLY", lit, 0.7))
    roughness = sh.ramp(frame, 0.0, 1.0, BODY_GLOSS, 0.35)
    return sh.finish(color, roughness, frame, strength=BODY_BUMP, distance=0.0004, emission=emission)


def windows_material():
    """The body's rows of small windows, after Tripo's light rows between its big panels: a steel wall with windows
    punched in it, mostly dark, a few lit, so the storeys read light and dark in turn rather than as one dark cone."""
    sh = Shader("A9_Windows")
    cell, wall = sh.brick(*WINDOW_CELL, PUNCH_WALL, 0.0)
    r = sh.grey(cell)
    glass = sh.lerp(GLASS_DARK, GLASS_ROOM, sh.ramp(r, 0.35, 0.70))
    steel = sh.shade(sh.lerp(STEEL_A, STEEL_B, sh.ramp(sh.noise(sh.uv, 60.0, 3.0, 0.5), 0.3, 0.7)),
                     sh.ramp(sh.noise(sh.uv, 140.0, 5.0, 0.6), 0.6, 0.88, 1.0, 0.86))
    color = sh.lerp(glass, steel, wall)
    lit = sh.math("MULTIPLY", sh.ramp(r, BODY_LIT_FROM, 0.97), sh.math("SUBTRACT", 1.0, wall))
    tint = sh.ramp(sh.noise(sh.uv, 30.0, 2.0, 0.5), 0.45, 0.62)
    emission = sh.shade(sh.lerp(WINDOW_WARM, WINDOW_COOL, sh.math("MULTIPLY", tint, 0.45)), lit)
    roughness = sh.ramp(wall, 0.0, 1.0, BODY_GLOSS, ROUGH_HI)
    return sh.finish(color, roughness, wall, strength=BODY_BUMP, distance=0.0005, emission=emission)


def screen_material():
    """A giant screen, switched off like an LED billboard: one smooth, near-black surface in Tripo's blue-grey, with a
    faint sheen toward its top and faint smudges in its colour and gloss; no image, no light, no divisions. Its pattern
    coordinates run from the screen's bottom (Parts.screen), so the sheen sits alike on every screen."""
    sh = Shader("A9_Screen")
    height = sh.node("ShaderNodeSeparateXYZ", [("Vector", sh.uv)]).outputs["Y"]
    color = sh.shade(SCREEN_DARK, sh.ramp(height, 0.0, 0.05, *SCREEN_SHEEN))
    color = sh.shade(color, sh.ramp(sh.noise(sh.uv, 40.0, 3.0, 0.5), 0.3, 0.7, 0.92, 1.08))
    roughness = sh.ramp(sh.noise(sh.uv, 22.0, 2.0, 0.5), 0.3, 0.7, *SCREEN_ROUGH)
    return sh.finish(color, roughness, 0.5, strength=0.0, distance=0.0001)


def bezel_material():
    """The screens' bezels: clean, bright steel with a fine grain, glossier than the hull's plating."""
    sh = Shader("A9_Bezel")
    grain = sh.noise(sh.uv, 260.0, 4.0, 0.6)
    color = sh.shade(BEZEL_COLOR, sh.ramp(grain, 0.3, 0.7, 0.93, 1.05))
    roughness = sh.ramp(grain, 0.3, 0.7, ROUGH_LO, ROUGH_LO + 0.08)
    return sh.finish(color, roughness, grain, strength=0.15, distance=0.0002)


def eye_image():
    """The human's eye (EYE_IMAGE) at EYE_SIZE, packed into the .blend; the GLB carries it as a JPEG."""
    img = bpy.data.images.load(str(OUT_DIR / EYE_IMAGE))
    w, h = img.size
    if abs(w / h - EYE_ASPECT) > 0.01:
        raise ValueError(f"{EYE_IMAGE} is {w}x{h}; the screens' crops expect a width {EYE_ASPECT} times its height")
    img.name = "A9_Eye"
    img.scale(*EYE_SIZE)
    img.pack()
    return img


def display_material(eye):
    """The screens in the GLB: dark like a switched-off screen, the eye glowing in their emission. It's the still
    picture (Blender, the content editor's preview, and the app when the shader graph doesn't load); in the app the
    shader graph of the same name takes its place, zooming the eye and dimming it."""
    mat = bpy.data.materials.new(DISPLAY_NAME)
    mat.use_nodes = True
    mat.use_backface_culling = True
    nodes, links = mat.node_tree.nodes, mat.node_tree.links
    bsdf = nodes["Principled BSDF"]
    bsdf.inputs["Base Color"].default_value = (*DISPLAY_OFF, 1.0)
    bsdf.inputs["Roughness"].default_value = DISPLAY_ROUGH
    bsdf.inputs["Metallic"].default_value = 0.0
    tex = nodes.new("ShaderNodeTexImage")
    tex.image = eye
    tex.extension = "EXTEND"  # glTF CLAMP_TO_EDGE, as the shader graph's image
    links.new(tex.outputs["Color"], bsdf.inputs["Emission Color"])
    bsdf.inputs["Emission Strength"].default_value = DISPLAY_GLOW
    return mat


def glow_profile():
    """The halo's alpha across its ring, at each of GLOW_TEXTURE pixels from the inner edge (v 0) to the outer (v 1):
    rising smoothly from 0 to 1 over GLOW_INSET, to the face's edge, then falling to 0 over GLOW_REACH."""
    d = -GLOW_INSET + (np.arange(GLOW_TEXTURE) + 0.5) / GLOW_TEXTURE * (GLOW_INSET + GLOW_REACH)
    rise = np.clip(d / GLOW_INSET + 1.0, 0.0, 1.0)
    fall = np.clip(1.0 - d / GLOW_REACH, 0.0, 1.0) ** GLOW_FALLOFF
    return np.where(d < 0.0, rise * rise * (3.0 - 2.0 * rise), fall)


def srgb(c):
    """A linear colour channel, encoded as an 8-bit image stores it (glTF decodes a colour texture as sRGB)."""
    return 12.92 * c if c <= 0.0031308 else 1.055 * c ** (1 / 2.4) - 0.055


def glow_material():
    """The screens' halos in the GLB: their light GLOW_COLOR in the emission and the base colour, their falloff in the
    base colour texture's alpha (glTF BLEND), along v. Previews blend it as a soft blue glow; the app blends it
    additively, dark and unlit, its light times the alpha, and dims it with the screens."""
    img = bpy.data.images.new("A9_Glow", 4, GLOW_TEXTURE, alpha=True)
    a = np.ones((GLOW_TEXTURE, 4, 4), np.float32)
    a[..., :3] = [srgb(c) for c in GLOW_COLOR]
    a[..., 3] = glow_profile()[:, None]
    img.pixels.foreach_set(a.ravel())
    img.pack()
    mat = bpy.data.materials.new(GLOW_NAME)
    mat.use_nodes = True
    mat.use_backface_culling = True
    mat.surface_render_method = "BLENDED"
    nodes, links = mat.node_tree.nodes, mat.node_tree.links
    bsdf = nodes["Principled BSDF"]
    tex = nodes.new("ShaderNodeTexImage")
    tex.image = img
    tex.extension = "EXTEND"
    links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
    links.new(tex.outputs["Alpha"], bsdf.inputs["Alpha"])
    bsdf.inputs["Emission Color"].default_value = (*GLOW_COLOR, 1.0)
    bsdf.inputs["Emission Strength"].default_value = 1.0
    bsdf.inputs["Roughness"].default_value = 1.0
    bsdf.inputs["Metallic"].default_value = 0.0
    return mat


def glow_object(quads, mat):
    """The screens' halos as an object of their own, joined into the tower after the bake."""
    bm = bmesh.new()
    uv = bm.loops.layers.uv.new(BAKE_UV)
    for points, vs in quads:
        if newell(points).dot(outward_point(points)) < 0.0:
            points, vs = points[::-1], vs[::-1]
        f = bm.faces.new([bm.verts.new(p) for p in points])
        for loop, v in zip(f.loops, vs):
            loop[uv].uv = (0.5, v)
    me = bpy.data.meshes.new("A9Glow")
    bm.to_mesh(me)
    bm.free()
    me.materials.append(mat)
    obj = bpy.data.objects.new("A9Glow", me)
    bpy.context.scene.collection.objects.link(obj)
    return obj


def outward_point(points):
    c = sum(points, Vector((0.0, 0.0, 0.0))) / len(points)
    return Vector((c.x, c.y, 0.0))


def lobby_material():
    """The arcade's glazing, lit from inside like Tripo's: a grid of panes that all glow, some brighter than others, so
    the ground floor reads as one warm band under the storeys."""
    sh = Shader("A9_Lobby")
    cell, frame = sh.brick(*LOBBY_CELL, 0.0007, 0.0)
    r = sh.grey(cell)
    glass = sh.lerp(GLASS_DARK, GLASS_ROOM, sh.ramp(r, 0.2, 0.5))
    color = sh.lerp(glass, FRAME, frame)
    lit = sh.math("MULTIPLY", sh.ramp(r, 0.1, 0.9, 0.3, 0.75), sh.math("SUBTRACT", 1.0, frame))
    tint = sh.ramp(sh.noise(sh.uv, 25.0, 2.0, 0.5), 0.4, 0.65)
    emission = sh.shade(sh.lerp(WINDOW_WARM, WINDOW_COOL, sh.math("MULTIPLY", tint, 0.5)), lit)
    roughness = sh.ramp(frame, 0.0, 1.0, BODY_GLOSS, 0.35)
    return sh.finish(color, roughness, frame, strength=BODY_BUMP, distance=0.0004, emission=emission)


# --------------------------------------------------------------------------------------------------------------------
# Parts, built into a part's own bmesh with their material slot and pattern coordinates


def cylinder_uv(cx, cy, radius=None, z0=0.0, su=1.0, sv=1.0):
    """Arc length round the axis (cx, cy) and height: panels keep their size and stand upright on round parts. On a
    tapering part, [radius] fixes the arc's radius, so its panels' sides follow the bearing and stand upright instead
    of leaning; [z0], [su] and [sv] fit a whole number of cells to a part (body_cells)."""
    def uv(verts):
        out, t0 = [], None
        for v in verts:
            r = math.hypot(v.co.x - cx, v.co.y - cy) if radius is None else radius
            t = math.atan2(v.co.y - cy, v.co.x - cx)
            if t0 is None:
                t0 = t
            t += 2 * math.pi * round((t0 - t) / (2 * math.pi))
            out.append((t * r * su, (v.co.z - z0) * sv))
        return out
    return uv


def body_cells(length, height, cell):
    """Scales for a panel [length] long and [height] tall that fit whole cells of the size [cell] (width, height) of
    its material's grid: windows end at the ledges and sills instead of being cut."""
    if cell is None:
        return 1.0, 1.0
    w, h = cell
    return max(1, round(length / w)) * w / length, max(1, round(height / h)) * h / height


def polar_uv(cx, cy):
    """Arc length round the axis (cx, cy) and distance from it: a cap's or a deck's panels lie in rings."""
    cyl = cylinder_uv(cx, cy)
    return lambda verts: [(u, math.hypot(v.co.x - cx, v.co.y - cy)) for (u, _), v in zip(cyl(verts), verts)]


def plane_uv(a, b):
    """Coordinates along two directions; a direction of None means height."""
    def coord(v, d):
        return v.co.z if d is None else v.co.dot(d)
    return lambda verts: [(coord(v, a), coord(v, b)) for v in verts]


def swapped(uv):
    """The same coordinates, turned a quarter: a light strip's segments run along it, not across."""
    return lambda verts: [(v, u) for u, v in uv(verts)]


X_AXIS = Vector((1.0, 0.0, 0.0))
UP, DOWN = Vector((0.0, 0.0, 1.0)), Vector((0.0, 0.0, -1.0))


def radial(bearing):
    return Vector((math.cos(bearing), math.sin(bearing), 0.0))


def tangent(bearing):
    return Vector((-math.sin(bearing), math.cos(bearing), 0.0))


def point(bearing, r, z):
    return (r * math.cos(bearing), r * math.sin(bearing), z)


def spread(a, b, n):
    return [a + (b - a) * k / n for k in range(n + 1)]


def centre_of(verts):
    return sum((v.co for v in verts), Vector((0.0, 0.0, 0.0))) / len(verts)


def outward(verts):
    c = centre_of(verts)
    return Vector((c.x, c.y, 0.0))


def newell(points):
    """A polygon's normal from its winding."""
    n = Vector((0.0, 0.0, 0.0))
    for p, q in zip(points, points[1:] + points[:1]):
        n.x += (p.y - q.y) * (p.z + q.z)
        n.y += (p.z - q.z) * (p.x + q.x)
        n.z += (p.x - q.x) * (p.y + q.y)
    return n


def shell_r(z):
    """The storeys' glazing radius at height z: Tripo's taper, straightened."""
    return SHELL_R0 + (SHELL_R1 - SHELL_R0) * (z - CORNICE_TOP) / (CUT_Z - CORNICE_TOP)


def ledge_z(k):
    return CORNICE_TOP + k * STOREY_H


def body_lerp(lo, hi, z):
    """From [lo] at the cornice to [hi] under the crown."""
    return lo + (hi - lo) * (z - CORNICE_TOP) / (CUT_Z - CORNICE_TOP)


class Parts:
    def __init__(self):
        self.bm = bmesh.new()
        self.uv = self.bm.loops.layers.uv.new(PATTERN_UV)
        self.display = self.bm.loops.layers.uv.new(DISPLAY_UV)
        self.glow = []  # the screens' halos: (points, v per point), made into their own object after the bake

    def face(self, verts, mat, uv, smooth=False, toward=None):
        """A face; [toward], when given, is the side it faces (the body's parts are open, so normals can't be
        recalculated from the outside)."""
        if toward is not None and newell([v.co for v in verts]).dot(toward) < 0.0:
            verts = verts[::-1]
        f = self.bm.faces.new(verts)
        f.material_index = mat
        f.smooth = smooth
        for loop, coords in zip(f.loops, uv([loop.vert for loop in f.loops])):
            loop[self.uv].uv = coords
        return f

    def glow_ring(self, lower, upper, za, zb, n):
        """A screen's halo: a ring round its face, or round both faces of a stacked pair (their outer edges are columns
        1..n+1 of [lower] at za and of [upper] at zb), from GLOW_INSET inside their edge to GLOW_REACH outside it,
        GLOW_LIFT in front of the bezel; v runs from 0 at the inner edge to 1 at the outer. Its long sides follow the
        face's columns, so it curves with it, and its corners are quarter circles about the ring's inner corners."""
        def radius(z):
            return shell_r(z) + BEZEL_OUT + GLOW_LIFT

        def pt(bearing, z):
            return Vector(point(bearing, radius(z), z))

        width = GLOW_INSET + GLOW_REACH
        za_in, zb_in = za + GLOW_INSET, zb - GLOW_INSET
        bottom, top = list(lower[1 : n + 2]), list(upper[1 : n + 2])
        for row, z in ((bottom, za), (top, zb)):
            row[0] += GLOW_INSET / radius(z)
            row[-1] -= GLOW_INSET / radius(z)
        rim = (0.0, 0.0, 1.0, 1.0)
        for row, z, s in ((bottom, za_in, -1.0), (top, zb_in, 1.0)):
            for k in range(n):
                self.glow.append(([pt(row[k], z), pt(row[k + 1], z), pt(row[k + 1], z + s * width), pt(row[k], z + s * width)], rim))
        for edge, side in ((0, -1.0), (-1, 1.0)):
            a, b = bottom[edge], top[edge]
            self.glow.append(([pt(a, za_in), pt(b, zb_in), pt(b + side * width / radius(zb_in), zb_in),
                               pt(a + side * width / radius(za_in), za_in)], rim))
            for c, z, s in ((a, za_in, -1.0), (b, zb_in, 1.0)):
                arc = []
                for t in np.linspace(0.0, math.pi / 2, GLOW_CORNER + 1):
                    zt = z + s * width * math.sin(t)
                    arc.append(pt(c + side * width * math.cos(t) / radius(zt), zt))
                for p, q in zip(arc, arc[1:]):
                    self.glow.append(([pt(c, z), p, q], (0.0, 1.0, 1.0)))

    def ring(self, cx, cy, z, r, n, phase):
        if r <= 0.0:
            return [self.bm.verts.new((cx, cy, z))]
        return [self.bm.verts.new((cx + r * math.cos(phase + 2 * math.pi * i / n), cy + r * math.sin(phase + 2 * math.pi * i / n), z))
                for i in range(n)]

    # The crown's parts: closed shells, whose normals build_crown recalculates.

    def frustum(self, z0, z1, r0, r1, mat, n=8, phase=0.0, at=(0.0, 0.0), cap_mat=None, smooth=False):
        """A closed n-sided frustum about (at, z); r1 = 0 makes a pointed spire."""
        cx, cy = at
        a = self.ring(cx, cy, z0, r0, n, phase)
        b = self.ring(cx, cy, z1, r1, n, phase)
        side, cap = cylinder_uv(cx, cy), polar_uv(cx, cy)
        cap_mat = mat if cap_mat is None else cap_mat
        for i in range(n):
            j = (i + 1) % n
            if len(b) == 1:
                self.face([a[i], a[j], b[0]], mat, side, smooth)
            else:
                self.face([a[i], a[j], b[j], b[i]], mat, side, smooth)
        self.face(list(reversed(a)), cap_mat, cap)
        if len(b) > 1:
            self.face(b, cap_mat, cap)

    def band(self, z0, z1, r, mat, n=32, at=(0.0, 0.0)):
        """A round ring (a floor slab, a light line, a collar): smooth sides, flat caps. A light line glows only round
        its side: its caps are steel, so it shows as a line from any angle, not as an amber disc from above."""
        self.frustum(z0, z1, r, r, mat, n=n, phase=math.pi / n, at=at, smooth=True, cap_mat=STEEL if mat == LIGHT else None)

    def spire(self, z0, z1, r0, r1, at=(0.0, 0.0)):
        """A spire or a needle: 12 smooth sides."""
        self.frustum(z0, z1, r0, r1, STEEL, n=12, phase=math.pi / 12, at=at, smooth=True)

    def light_ring(self, z0, z1, r, at=(0.0, 0.0), n=8):
        """A light line round a spire or a turret, glowing on its sides only."""
        self.frustum(z0, z1, r, r, LIGHT, n=n, phase=math.pi / n, at=at, cap_mat=STEEL, smooth=n > 8)

    def block(self, bearing, r0, r1, half_width, z0, z1, mat):
        """A box standing radially at [bearing]: from radius r0 to r1, [half_width] each way along the tangent."""
        u = Vector((math.cos(bearing), math.sin(bearing), 0.0))
        t = Vector((-u.y, u.x, 0.0))
        corners = [u * r + t * s * half_width for r in (r0, r1) for s in (-1, 1)]  # inner-left, inner-right, outer-left, outer-right
        lo = [self.bm.verts.new((c.x, c.y, z0)) for c in corners]
        hi = [self.bm.verts.new((c.x, c.y, z1)) for c in corners]
        il, ir, ol, orr = 0, 1, 2, 3
        flat, front, side = plane_uv(t, u), plane_uv(t, None), plane_uv(u, None)
        self.face([lo[il], lo[ol], lo[orr], lo[ir]], mat, flat)
        self.face([hi[il], hi[ir], hi[orr], hi[ol]], mat, flat)
        self.face([lo[ol], hi[ol], hi[orr], lo[orr]], mat, front)
        self.face([lo[il], lo[ir], hi[ir], hi[il]], mat, front)
        self.face([lo[il], hi[il], hi[ol], lo[ol]], mat, side)
        self.face([lo[ir], lo[orr], hi[orr], hi[ir]], mat, side)

    def fin(self, bearing, profile, half_thickness, mat):
        """A flat buttress at [bearing]: [profile] is its outline as (radius, z) points, counter-clockwise."""
        u = Vector((math.cos(bearing), math.sin(bearing), 0.0))
        t = Vector((-u.y, u.x, 0.0))
        sides = []
        for s in (-1, 1):
            sides.append([self.bm.verts.new(tuple(u * r + t * s * half_thickness + Vector((0, 0, z)))) for r, z in profile])
        left, right = sides
        n = len(profile)
        flank = plane_uv(u, None)
        self.face(list(reversed(left)), mat, flank)
        self.face(right, mat, flank)
        for i in range(n):
            j = (i + 1) % n
            self.face([left[i], left[j], right[j], right[i]], mat, plane_uv(t, None))

    def diamond(self, center, r, half_height, mat, n=4):
        cx, cy, cz = center
        mid = self.ring(cx, cy, cz, r, n, math.pi / 4)
        top = self.bm.verts.new((cx, cy, cz + half_height))
        bottom = self.bm.verts.new((cx, cy, cz - half_height))
        uv = plane_uv(X_AXIS, None)
        for i in range(n):
            j = (i + 1) % n
            self.face([mid[i], mid[j], top], mat, uv)
            self.face([mid[j], mid[i], bottom], mat, uv)

    # The body's parts: each face says which way it faces, and faces nobody sees are left out.

    def shell(self, z0, z1, mat, cell=None, n=BODY_SIDES):
        """A storey's row of glazing: the cone between z0 and z1, sides only, holding whole cells of its material's grid
        (round it, the seam falls under the spine at the back of the +X axis, bearing 180°)."""
        a, b = self.ring(0.0, 0.0, z0, shell_r(z0), n, 0.0), self.ring(0.0, 0.0, z1, shell_r(z1), n, 0.0)
        r = (shell_r(z0) + shell_r(z1)) / 2
        su, sv = body_cells(2 * math.pi * r, z1 - z0, cell)
        side = cylinder_uv(0.0, 0.0, r, z0, su, sv)
        for i in range(n):
            j = (i + 1) % n
            quad = [a[i], a[j], b[j], b[i]]
            self.face(quad, mat, side, True, toward=outward(quad))

    def ring_band(self, z0, z1, rin0, rout0, rin1, rout1, mat, n, side_mat=None, top=True, bottom=True):
        """A ring round the body (a ledge, a sill, a light line, a cornice, a podium step): its outer side from rout0 to
        rout1, smooth, and its top and bottom out from the radius rin, which is buried in the body; no inner side."""
        ob, ot = self.ring(0.0, 0.0, z0, rout0, n, 0.0), self.ring(0.0, 0.0, z1, rout1, n, 0.0)
        ib = self.ring(0.0, 0.0, z0, rin0, n, 0.0) if bottom else None
        it = self.ring(0.0, 0.0, z1, rin1, n, 0.0) if top else None
        side, cap = cylinder_uv(0.0, 0.0, (rout0 + rout1) / 2), polar_uv(0.0, 0.0)
        for i in range(n):
            j = (i + 1) % n
            quad = [ob[i], ob[j], ot[j], ot[i]]
            self.face(quad, mat if side_mat is None else side_mat, side, True, toward=outward(quad))
            if top:
                self.face([it[i], it[j], ot[j], ot[i]], mat, cap, toward=UP)
            if bottom:
                self.face([ib[i], ib[j], ob[j], ob[i]], mat, cap, toward=DOWN)

    def strut(self, lo, hi, mat, skip=(), mats=None, uvs=None):
        """A box standing on the body from the cross-section [lo] to [hi], each (bearing, z, half-width along the tangent,
        inner radius, outer radius): a pilaster, a rail, a pier, a foot (an outer radius that shrinks upward makes a
        wedge). [skip] leaves out faces that nothing sees (inner, outer, left, right, top, bottom); [mats] and [uvs] give
        a face its own material or coordinates."""
        def section(bearing, z, hw, rin, rout):
            u, t = radial(bearing), tangent(bearing)
            return [self.bm.verts.new(tuple(u * r + t * s * hw + Vector((0.0, 0.0, z)))) for r in (rin, rout) for s in (-1, 1)]
        a, b = section(*lo), section(*hi)  # inner-left, inner-right, outer-left, outer-right
        centre = centre_of(a + b)
        mid = (lo[0] + hi[0]) / 2
        u, t = radial(mid), tangent(mid)
        faces = {
            "bottom": ([a[0], a[1], a[3], a[2]], plane_uv(t, u)),
            "top": ([b[0], b[1], b[3], b[2]], plane_uv(t, u)),
            "outer": ([a[2], a[3], b[3], b[2]], plane_uv(t, None)),
            "inner": ([a[0], a[1], b[1], b[0]], plane_uv(t, None)),
            "left": ([a[0], a[2], b[2], b[0]], plane_uv(u, None)),
            "right": ([a[1], a[3], b[3], b[1]], plane_uv(u, None)),
        }
        for kind, (verts, uv) in faces.items():
            if kind not in skip:
                self.face(verts, (mats or {}).get(kind, mat), (uvs or {}).get(kind, uv), toward=centre_of(verts) - centre)
        for v in a + b:
            if not v.link_faces:
                self.bm.verts.remove(v)

    def patch(self, lo, hi, mat, cols, inward=False, cell=None):
        """A curved panel round the axis, from the arc [lo] to the arc [hi], each (bearing0, bearing1, z, radius), in
        [cols] columns; it faces out, or toward the axis, and holds whole cells of the size [cell], if given."""
        (a0, a1, z0, r0), (b0, b1, z1, r1) = lo, hi
        bottom = [self.bm.verts.new(point(b, r0, z0)) for b in spread(a0, a1, cols)]
        top = [self.bm.verts.new(point(b, r1, z1)) for b in spread(b0, b1, cols)]
        r = (r0 + r1) / 2
        su, sv = body_cells(abs(a1 - a0) * r, z1 - z0, cell)
        uv = cylinder_uv(0.0, 0.0, r, z0, su, sv)
        for k in range(cols):
            quad = [bottom[k], bottom[k + 1], top[k + 1], top[k]]
            out = outward(quad)
            self.face(quad, mat, uv, True, toward=-out if inward else out)

    def sector(self, a0, a1, r0, r1, z, mat, cols, up):
        """A flat sector of a ring at height z, facing up or down."""
        inner = [self.bm.verts.new(point(b, r0, z)) for b in spread(a0, a1, cols)]
        outer = [self.bm.verts.new(point(b, r1, z)) for b in spread(a0, a1, cols)]
        for k in range(cols):
            self.face([inner[k], inner[k + 1], outer[k + 1], outer[k]], mat, polar_uv(0.0, 0.0), toward=UP if up else DOWN)

    def radial_wall(self, bearing, r0, r1, z0, z1, mat, toward):
        """A wall in the radial plane at [bearing], from radius r0 to r1."""
        quad = [self.bm.verts.new(point(bearing, r, z)) for r, z in ((r0, z0), (r1, z0), (r1, z1), (r0, z1))]
        self.face(quad, mat, plane_uv(radial(bearing), None), toward=toward)

    def sector_band(self, a0, a1, z0, z1, rin, rout, mat, cols, side_mat=None, top=True, bottom=True, ends=True):
        """A slab on part of a ring (a canopy): its outer side, top, bottom and ends."""
        self.patch((a0, a1, z0, rout), (a0, a1, z1, rout), mat if side_mat is None else side_mat, cols)
        if top:
            self.sector(a0, a1, rin, rout, z1, mat, cols, up=True)
        if bottom:
            self.sector(a0, a1, rin, rout, z0, mat, cols, up=False)
        if ends:
            self.radial_wall(a0, rin, rout, z0, z1, mat, -tangent(a0))
            self.radial_wall(a1, rin, rout, z0, z1, mat, tangent(a1))

    def screen(self, left, right, z0, z1, splits=1, exposed=()):
        """A screen mounted on the storey's wall from z0 to z1, its left edge running from bearing left[0] at z0 to
        left[1] at z1, its right edge likewise: a bezel BEZEL_W wide, standing BEZEL_OUT off the wall, round [splits]
        faces stacked one above another (a bar of bezel between them) and set back to SCREEN_OUT. The bezel's outer
        sides meet a beam, a ledge and a sill, so they're left out, except those named in [exposed] ("left", "right"),
        which face small windows."""
        w = BEZEL_W
        face_h = (z1 - z0 - (splits + 1) * w) / splits
        rows = [z0]
        for _ in range(splits):
            rows += [rows[-1] + w, rows[-1] + w + face_h]
        rows.append(z1)
        n = max(2, math.ceil(((right[0] - left[0]) + (right[1] - left[1])) / 2 / SCREEN_COLUMN))

        def columns(z):  # the bezel's outer edge, the faces' edges and the columns between them, the other outer edge
            f = (z - z0) / (z1 - z0)
            a, b = left[0] + (left[1] - left[0]) * f, right[0] + (right[1] - right[0]) * f
            d = w / (shell_r(z) + BEZEL_OUT)
            return [a] + spread(a + d, b - d, n) + [b]

        cols = [columns(z) for z in rows]
        front = [[self.bm.verts.new(point(cols[j][i], shell_r(z) + BEZEL_OUT, z)) for j, z in enumerate(rows)]
                 for i in range(n + 3)]
        openings = {(i, j) for i in range(1, n + 1) for j in range(1, len(rows) - 1, 2)}
        back = {}
        for i, j in openings:
            for p in ((i, j), (i + 1, j), (i + 1, j + 1), (i, j + 1)):
                if p not in back:
                    z = rows[p[1]]
                    back[p] = self.bm.verts.new(point(cols[p[1]][p[0]], shell_r(z) + SCREEN_OUT, z))
        r = (shell_r(z0) + shell_r(z1)) / 2
        bezel_uv, face_uv = cylinder_uv(0.0, 0.0, r + BEZEL_OUT, z0), cylinder_uv(0.0, 0.0, r + SCREEN_OUT, z0)
        flat = polar_uv(0.0, 0.0)

        def crop(j):
            """The eye's crop for the face between rows j and j+1 (Display coordinates): the eye fills the face, its
            middle on the face's middle, cut at the sides or the top and bottom as the face's shape needs. The radius
            is fixed, as the pattern's (F72), so the eye stands upright; the wider of the face's two edges sets the
            width, so no corner reaches past the image."""
            a0, b0, a1, b1 = cols[j][1], cols[j][n + 1], cols[j + 1][1], cols[j + 1][n + 1]
            mid, zmid, radius = (a0 + b0 + a1 + b1) / 4, (rows[j] + rows[j + 1]) / 2, r + SCREEN_OUT
            wc = max(max(b0 - a0, b1 - a1) * radius, EYE_ASPECT * (rows[j + 1] - rows[j]))
            hc = wc / EYE_ASPECT

            def uv(verts):
                out = []
                for v in verts:
                    t = math.atan2(v.co.y, v.co.x)
                    t += 2 * math.pi * round((mid - t) / (2 * math.pi))
                    out.append((0.5 + (t - mid) * radius / wc, 0.5 + (v.co.z - zmid) / hc))
                return out
            return uv

        crops = {j: crop(j) for j in range(1, len(rows) - 1, 2)}
        self.glow_ring(cols[1], cols[-2], rows[1], rows[-2], n)  # one halo round the faces: a pair's would cross
        for i in range(n + 2):
            for j in range(len(rows) - 1):
                if (i, j) not in openings:
                    quad = [front[i][j], front[i + 1][j], front[i + 1][j + 1], front[i][j + 1]]
                    self.face(quad, BEZEL, bezel_uv, True, toward=outward(quad))
                    continue
                quad = [back[i, j], back[i + 1, j], back[i + 1, j + 1], back[i, j + 1]]
                f = self.face(quad, SCREEN, face_uv, True, toward=outward(quad))
                for loop, coords in zip(f.loops, crops[j]([loop.vert for loop in f.loops])):
                    loop[self.display].uv = coords
                # The bezel's inner sides, round the face.
                self.face([front[i][j], front[i + 1][j], back[i + 1, j], back[i, j]], BEZEL, flat, toward=UP)
                self.face([front[i][j + 1], front[i + 1][j + 1], back[i + 1, j + 1], back[i, j + 1]], BEZEL, flat, toward=DOWN)
                for k, s in ((i, 1), (i + 1, -1)):  # the face's left edge, facing right; its right edge, facing left
                    if (k == 1 and s > 0) or (k == n + 1 and s < 0):
                        b = cols[j][k]
                        self.face([front[k][j], front[k][j + 1], back[k, j + 1], back[k, j]], BEZEL,
                                  plane_uv(radial(b), None), toward=s * tangent(b))
        for side, k, s in (("left", 0, -1), ("right", n + 2, 1)):
            if side not in exposed:
                continue
            foot = [self.bm.verts.new(point(cols[j][k], shell_r(z) - 0.001, z)) for j, z in enumerate(rows)]
            for j in range(len(rows) - 1):
                b = cols[j][k]
                self.face([foot[j], foot[j + 1], front[k][j + 1], front[k][j]], BEZEL, plane_uv(radial(b), None),
                          toward=s * tangent(b))


def polar(r, bearing):
    return (r * math.cos(bearing), r * math.sin(bearing))


# --------------------------------------------------------------------------------------------------------------------
# The crown


def collar_and_drums(c, body_r):
    z = CUT_Z
    # The collar over the body's top, its light line, and the lower drum's base slab.
    c.band(z - 0.010, z + 0.004, body_r + 0.006, STEEL)
    c.band(z + 0.004, z + 0.007, body_r + 0.003, LIGHT)
    c.band(z + 0.007, z + 0.012, 0.106, STEEL)
    # Lower drum: glass between floors, pilasters, a light line under each floor.
    c.band(z + 0.012, 0.796, 0.098, GLASS)
    for floor in (0.776, 0.796):
        c.band(floor - 0.0018, floor, 0.0995, LIGHT)
        c.band(floor, floor + 0.004, 0.104, STEEL)
    for k in range(16):
        c.block(FRONT + math.radians(11.25 + 22.5 * k), 0.095, 0.1025, 0.0033, z + 0.012, 0.796, STEEL)
    # The balcony between the drums, its light line, then the upper drum stepped in.
    c.band(0.800, 0.805, 0.106, STEEL)
    c.band(0.8008, 0.8028, 0.1062, LIGHT)
    c.band(0.805, DECK_Z, 0.085, GLASS)
    c.band(0.8195 - 0.0018, 0.8195, 0.0865, LIGHT)
    c.band(0.8195, 0.8235, 0.090, STEEL)
    for k in range(16):
        c.block(FRONT + math.radians(22.5 * k), 0.082, 0.0895, 0.0028, 0.805, DECK_Z, STEEL)
    # The deck and its light line round the rim.
    c.band(DECK_Z, DECK_TOP, 0.093, STEEL)
    c.band(DECK_Z + 0.0013, DECK_Z + 0.0040, 0.0934, LIGHT)


def turret(c, bearing):
    """A slender corner turret: corbel, shaft with a glass slit and two light lines, cornice, cap, and three spires."""
    oct_ = math.pi / 8
    at = polar(TURRET_R, bearing)
    out = Vector((math.cos(bearing), math.sin(bearing), 0.0))
    side = Vector((-out.y, out.x, 0.0))
    c.frustum(0.730, 0.748, 0.008, 0.017, STEEL, phase=oct_, at=at)  # corbel
    c.frustum(0.748, 0.858, 0.017, 0.017, STEEL, phase=oct_, at=at)  # shaft
    c.block(bearing, TURRET_R + 0.0150, TURRET_R + 0.0172, 0.0032, 0.760, 0.846, GLASS)  # slit facing out
    for z in (0.788, 0.826):
        c.light_ring(z, z + 0.0022, 0.0177, at=at)
    c.frustum(0.858, 0.863, 0.020, 0.020, STEEL, phase=oct_, at=at)  # cornice
    c.frustum(0.863, 0.878, 0.017, 0.006, STEEL, phase=oct_, at=at)  # cap
    c.spire(0.878, 0.975, 0.005, 0.0, at=at)  # main spire
    c.frustum(0.895, 0.8975, 0.0072, 0.0072, STEEL, n=12, phase=math.pi / 12, at=at, smooth=True)
    for s in (-1, 1):
        p = Vector((at[0], at[1], 0.0)) + side * s * 0.0125
        c.spire(0.863, 0.915, 0.0035, 0.0, at=(p.x, p.y))
        c.frustum(0.874, 0.876, 0.0048, 0.0048, STEEL, n=12, phase=math.pi / 12, at=(p.x, p.y), smooth=True)


def rim_spire(c, bearing):
    """A needle on the deck's rim between two turrets, carrying a glowing beacon."""
    at = polar(0.084, bearing)
    c.block(bearing, 0.079, 0.089, 0.0045, DECK_TOP, DECK_TOP + 0.011, STEEL)
    c.spire(DECK_TOP + 0.011, 0.925, 0.0042, 0.0, at=at)
    c.diamond((at[0], at[1], 0.877), 0.0062, 0.0095, LIGHT)


def central_spire(c):
    """Tiers that narrow from the deck (a finned glass plinth, a finned steel tier) to a long needle above the rest."""
    oct_ = math.pi / 8
    c.frustum(DECK_TOP, 0.853, 0.040, 0.034, STEEL, phase=oct_)  # plinth
    c.light_ring(0.853, 0.856, 0.033)
    c.frustum(0.856, 0.880, 0.022, 0.022, GLASS, phase=oct_)  # tier 1
    for k in range(8):
        c.fin(oct_ + k * math.pi / 4, [(0.018, 0.856), (0.038, 0.856), (0.038, 0.860), (0.024, 0.880), (0.018, 0.880)], 0.0019, STEEL)
    c.frustum(0.880, 0.884, 0.027, 0.027, STEEL, phase=oct_)  # cornice
    c.light_ring(0.884, 0.887, 0.019)
    c.frustum(0.887, 0.912, 0.016, 0.011, STEEL, phase=oct_)  # tier 2
    for k in range(4):
        c.fin(oct_ + k * math.pi / 2, [(0.010, 0.887), (0.023, 0.887), (0.023, 0.890), (0.013, 0.909), (0.010, 0.909)], 0.0015, STEEL)
    c.frustum(0.912, 0.915, 0.014, 0.014, STEEL, n=12, phase=math.pi / 12, smooth=True)  # collar
    c.light_ring(0.915, 0.917, 0.0105, n=12)
    c.spire(0.917, 1.045, 0.0085, 0.0030)  # needle
    c.frustum(0.950, 0.952, 0.0072, 0.0072, STEEL, n=12, phase=math.pi / 12, smooth=True)
    c.frustum(1.000, 1.002, 0.0052, 0.0052, STEEL, n=12, phase=math.pi / 12, smooth=True)
    c.diamond((0.0, 0.0, 0.983), 0.0056, 0.0062, LIGHT)
    c.spire(1.045, SPIRE_TIP_Z, 0.0030, 0.0)  # tip


# --------------------------------------------------------------------------------------------------------------------
# The body


def body_ring(c, z0, z1, inset, out, mat, **kw):
    """A ring that follows the storeys' taper: from [inset] inside the glazing to [out] beyond it."""
    c.ring_band(z0, z1, shell_r(z0) - inset, shell_r(z0) + out, shell_r(z1) - inset, shell_r(z1) + out, mat, BODY_SIDES, **kw)


def podium(c):
    """Two round steps under the tower. Their tops reach in under the arcade, where the entrance's floor shows."""
    c.ring_band(0.0, 0.006, PODIUM_R - 0.008, PODIUM_R, PODIUM_R - 0.008, PODIUM_R - 0.001, STEEL, BASE_SIDES, bottom=False)
    c.ring_band(0.006, PODIUM_TOP, RECESS_R - 0.006, PODIUM_R - 0.007, RECESS_R - 0.006, PODIUM_R - 0.008, STEEL, BASE_SIDES,
                bottom=False)


def arcade(c):
    """The ground floor: piers on sloping feet before glazing lit from inside, the entrance's portal piers either side
    of the front, and none under the spines, whose feet stand there."""
    for k in range(24):
        b = FRONT + k * ARCADE_STEP
        if k in (0, 6, 18):
            continue
        if k in (1, 23):  # the entrance's portal piers, under the front pilasters
            c.strut((b, PODIUM_TOP, PORTAL_HW, PORTAL_IN, PORTAL_OUT), (b, ARCADE_TOP, PORTAL_HW, PORTAL_IN, PORTAL_OUT), STEEL,
                    skip=("inner", "bottom", "top"))
            c.strut((b, PODIUM_TOP, PORTAL_HW + 0.003, PORTAL_IN, 0.283), (b, 0.030, PORTAL_HW + 0.003, PORTAL_IN, 0.283), STEEL,
                    skip=("inner", "bottom"))
            c.strut((b, 0.086, PORTAL_HW + 0.003, PORTAL_IN, 0.281), (b, ARCADE_TOP, PORTAL_HW + 0.003, PORTAL_IN, 0.281), STEEL,
                    skip=("inner",))
        else:
            c.strut((b, PODIUM_TOP, PIER_HW, PIER_IN, PIER_OUT), (b, ARCADE_TOP, PIER_HW, PIER_IN, PIER_OUT), STEEL,
                    skip=("inner", "bottom", "top"))
            c.strut((b, PODIUM_TOP, PIER_HW + 0.0017, PIER_IN, 0.282), (b, PODIUM_TOP + 0.024, PIER_HW, PIER_IN, PIER_OUT), STEEL,
                    skip=("inner", "bottom", "top"))
    for k in range(24):
        if k in (23, 0):  # the entrance
            continue
        b0 = FRONT + k * ARCADE_STEP
        c.patch((b0, b0 + ARCADE_STEP, PODIUM_TOP, ARCADE_R), (b0, b0 + ARCADE_STEP, ARCADE_TOP, ARCADE_R - 0.002), LOBBY, cols=2,
                cell=LOBBY_CELL)
    entrance(c)


def entrance(c):
    """A recess between the portal piers, its back wall lit, under a lintel and a canopy with a light line."""
    side = ARCADE_STEP - PORTAL_HW / ARCADE_R  # the portal piers' inner faces
    lo, hi = FRONT - side, FRONT + side
    c.patch((lo, hi, PODIUM_TOP, RECESS_R), (lo, hi, ENTRANCE_TOP, RECESS_R), LOBBY, cols=4, cell=LOBBY_CELL)
    for s in (-1, 1):
        b = FRONT + s * side
        c.radial_wall(b, RECESS_R, ARCADE_R + 0.001, PODIUM_TOP, ENTRANCE_TOP, STEEL, -s * tangent(b))
    c.sector(lo, hi, RECESS_R, ARCADE_R - 0.001, ENTRANCE_TOP, STEEL, 4, up=False)  # meets the canopy's underside
    c.patch((FRONT - ARCADE_STEP, FRONT + ARCADE_STEP, ENTRANCE_TOP, ARCADE_R),
            (FRONT - ARCADE_STEP, FRONT + ARCADE_STEP, ARCADE_TOP, ARCADE_R - 0.002), STEEL, cols=4)
    c.sector_band(lo, hi, ENTRANCE_TOP, ENTRANCE_TOP + 0.007, ARCADE_R - 0.001, 0.279, STEEL, 4)
    c.sector_band(lo, hi, ENTRANCE_TOP - LIGHT_H, ENTRANCE_TOP, 0.270, 0.278, STEEL, 4, side_mat=LIGHT, top=False)


def cornice(c):
    """Over the arcade: a band, a light line set back, a band set back again; the storeys stand on it."""
    z = ARCADE_TOP
    c.ring_band(z, z + 0.009, FOOT_IN, 0.273, FOOT_IN, 0.273, STEEL, BASE_SIDES)
    c.ring_band(z + 0.009, z + 0.0115, FOOT_IN, 0.2675, FOOT_IN, 0.2675, STEEL, BASE_SIDES, side_mat=LIGHT, bottom=False)
    c.ring_band(z + 0.0115, CORNICE_TOP, FOOT_IN, 0.265, FOOT_IN, 0.263, STEEL, BASE_SIDES, bottom=False)


def off_axis(bearing):
    """How far [bearing] is from the front or the back (0 to π/2)."""
    d = (bearing - FRONT) % math.pi
    return min(d, math.pi - d)


def bays(z):
    """The bays between the beams at height z (the pilasters, and below SPINE_TOP the spines' rails), in order of bearing
    round from the front: each the bearings of the beams' faces on its left and right, BEZEL_TUCK inside them."""
    r = shell_r(z)
    beams = []
    for base, a in PILASTERS:
        b, d = pilaster_bearing(base, a, z), math.atan2(body_lerp(PILASTER_HW0, PILASTER_HW1, z), r)
        beams.append((b - d, b + d))
    if z < SPINE_TOP:
        half, d = spine_at(z)[2], math.atan2(RAIL_HW, r)
        beams += [(centre - half - d, centre + half + d) for centre in SPINE_BEARINGS]
    beams = sorted((FRONT + ((lo + hi) / 2 - FRONT) % (2 * math.pi), (hi - lo) / 2) for lo, hi in beams)
    beams.append((beams[0][0] + 2 * math.pi, beams[0][1]))
    tuck = BEZEL_TUCK / r
    return [(m0 + h0 - tuck, m1 - h1 + tuck) for (m0, h0), (m1, h1) in zip(beams, beams[1:])]


def windows(c, left, right, z0, z1):
    """Small windows in a bay of a screens' row, where it has no screen; [left] and [right] as for Parts.screen."""
    span = max(right[0] - left[0], right[1] - left[1])
    c.patch((left[0], right[0], z0, shell_r(z0)), (left[1], right[1], z1, shell_r(z1)), GLASS,
            cols=max(1, math.ceil(span / SCREEN_COLUMN)), cell=WINDOW_CELL)


def screen_row(c, z0, z1, plan):
    """A storey's row of screens, one per bay as [plan] says (ROW_SCREENS). A centre bay faces the front or the back
    between the middle pilasters; the bays beside them reach to the pilasters at 45°, the rest to the spines."""
    for (a0, b0), (a1, b1) in zip(bays(z0), bays(z1)):
        middle = off_axis((a0 + b0) / 2)
        kind = "centre" if middle < math.radians(12) else "beside" if middle < math.radians(45) else "outer"
        if kind == "centre":
            c.screen((a0, a1), (b0, b1), z0, z1, splits=2 if plan == "centre" else 1)
        elif plan == "full":
            c.screen((a0, a1), (b0, b1), z0, z1)
        elif plan == "narrow" and kind == "beside":
            w0, w1 = (min(NARROW, NARROW_MAX * (b - a)) for a, b in ((a0, b0), (a1, b1)))
            if off_axis(a0) < off_axis(b0):  # the centre bay is on its left
                c.screen((a0, a1), (a0 + w0, a1 + w1), z0, z1, exposed=("right",))
                windows(c, (a0 + w0, a1 + w1), (b0, b1), z0, z1)
            else:
                windows(c, (a0, a1), (b0 - w0, b1 - w1), z0, z1)
                c.screen((b0 - w0, b1 - w1), (b0, b1), z0, z1, exposed=("left",))
        else:
            windows(c, (a0, a1), (b0, b1), z0, z1)


def storeys(c):
    """Each storey: a row of screens, a sill, a row of small windows, then a light line under the next ledge."""
    for k in range(STOREYS):
        lo = CORNICE_TOP if k == 0 else ledge_z(k) + LEDGE_H
        hi = ledge_z(k + 1) - LIGHT_H if k + 1 < STOREYS else CUT_Z - 0.008  # the crown's collar covers the top
        mid = lo + PANE_SHARE * (hi - lo)
        screen_row(c, lo, mid, ROW_SCREENS[k])
        body_ring(c, mid, mid + SILL_H, 0.002, SILL_OUT, STEEL)
        c.shell(mid + SILL_H, hi, GLASS, WINDOW_CELL)
        if k + 1 < STOREYS:
            z = ledge_z(k + 1)
            body_ring(c, z - LIGHT_H, z, 0.002, LIGHT_OUT, STEEL, side_mat=LIGHT, top=False)
            body_ring(c, z, z + LEDGE_H, 0.003, LEDGE_OUT, STEEL)


def pilaster_bearing(base, a, z):
    """Where a pilaster stands at height z (PILASTERS)."""
    if abs(a) < math.radians(30):
        f = (z - CORNICE_TOP) / (CUT_Z - CORNICE_TOP)
        return base + math.copysign(math.asin((PILASTER_X0 + (PILASTER_X1 - PILASTER_X0) * f) / shell_r(z)), a)
    return base + a


def pilasters(c):
    """Each a plate with a rib down its middle, from the cornice to under the crown's collar, in a piece per storey so
    it follows the taper."""
    zs = [CORNICE_TOP] + [ledge_z(k) for k in range(1, STOREYS)] + [CUT_Z - 0.006]
    hidden = ("inner", "bottom", "top")
    for base, a in PILASTERS:
        for z0, z1 in zip(zs, zs[1:]):
            b0, b1 = pilaster_bearing(base, a, z0), pilaster_bearing(base, a, z1)
            c.strut((b0, z0, body_lerp(PILASTER_HW0, PILASTER_HW1, z0), shell_r(z0) - 0.003, shell_r(z0) + PILASTER_OUT),
                    (b1, z1, body_lerp(PILASTER_HW0, PILASTER_HW1, z1), shell_r(z1) - 0.003, shell_r(z1) + PILASTER_OUT), STEEL,
                    skip=hidden)
            c.strut((b0, z0, body_lerp(RIB_HW0, RIB_HW1, z0), shell_r(z0) + PILASTER_OUT - 0.001, shell_r(z0) + RIB_OUT),
                    (b1, z1, body_lerp(RIB_HW0, RIB_HW1, z1), shell_r(z1) + PILASTER_OUT - 0.001, shell_r(z1) + RIB_OUT), STEEL,
                    skip=hidden)


def spine_at(z):
    """The spine's plate at height z: its half-width along the tangent, its radius, and its half-width in angle."""
    f = (z - CORNICE_TOP) / (SPINE_TOP - CORNICE_TOP)
    half = SPINE_HW0 + (SPINE_HW1 - SPINE_HW0) * f
    plate = shell_r(z) + SPINE_OUT0 + (SPINE_OUT1 - SPINE_OUT0) * f
    return half, plate, math.asin(half / plate)


def spine(c, centre):
    """A buttress spine down one side, after Tripo's: a plate standing off the glazing between two rails that converge
    from the cornice to SPINE_TOP, a channel of dark panes down its middle crossed by a rib at every ledge, a finial leaning on
    the storeys above, and a foot in two steps down to the floor, with a light strip down its face."""
    zs = [CORNICE_TOP] + [ledge_z(k) for k in range(1, STOREYS) if ledge_z(k) < SPINE_TOP - 1e-6] + [SPINE_TOP]
    for z0, z1 in zip(zs, zs[1:]):
        h0, p0, a0 = spine_at(z0)
        h1, p1, a1 = spine_at(z1)
        w0, w1 = a0 * CHANNEL_SHARE, a1 * CHANNEL_SHARE
        for s in (-1, 1):
            c.patch((centre + s * w0, centre + s * a0, z0, p0), (centre + s * w1, centre + s * a1, z1, p1), STEEL, cols=2)
            wall = [c.bm.verts.new(point(centre + s * w, r, z)) for w, r, z in
                    ((w0, p0, z0), (w0, p0 - CHANNEL_DEPTH, z0), (w1, p1 - CHANNEL_DEPTH, z1), (w1, p1, z1))]
            c.face(wall, STEEL, plane_uv(radial(centre), None), toward=-s * tangent(centre))
            c.strut((centre + s * a0, z0, RAIL_HW, shell_r(z0) - 0.002, p0 + RAIL_OUT),
                    (centre + s * a1, z1, RAIL_HW, shell_r(z1) - 0.002, p1 + RAIL_OUT), STEEL, skip=("inner", "bottom", "top"))
        c.patch((centre - w0, centre + w0, z0, p0 - CHANNEL_DEPTH), (centre - w1, centre + w1, z1, p1 - CHANNEL_DEPTH), PANE, cols=2,
                cell=PANE_CELL)
        if z1 < SPINE_TOP - 1e-6:  # a rib across the channel at the ledge
            hw = h1 * CHANNEL_SHARE + 0.001
            c.strut((centre, z1 - 0.002, hw, p1 - CHANNEL_DEPTH - 0.001, p1 + 0.002),
                    (centre, z1 + 0.003, hw, p1 - CHANNEL_DEPTH - 0.001, p1 + 0.002), STEEL, skip=("inner",))
    h, p, _ = spine_at(SPINE_TOP)
    zt = SPINE_TOP + FINIAL_H
    c.strut((centre, SPINE_TOP, h + RAIL_HW, shell_r(SPINE_TOP) - 0.002, p + RAIL_OUT),
            (centre, zt, 0.0016, shell_r(zt) - 0.002, shell_r(zt) + 0.004), STEEL, skip=("inner",))
    for z0, z1, hw, out0, out1 in SPINE_FEET:
        c.strut((centre, z0, hw, FOOT_IN, out0), (centre, z1, hw, FOOT_IN, out1), STEEL, skip=("inner", "bottom"))
    h0, p0, _ = spine_at(CORNICE_TOP)
    base_out = p0 + RAIL_OUT + 0.002
    c.strut((centre, ARCADE_TOP, h0 + RAIL_HW, FOOT_IN, base_out), (centre, CORNICE_TOP + 0.012, h0 + RAIL_HW, FOOT_IN, base_out),
            STEEL, skip=("inner",))
    z0, z1, _, out0, out1 = SPINE_FEET[1]
    face_at = lambda z: out0 + (out1 - out0) * (z - z0) / (z1 - z0)  # noqa: E731
    l0, l1 = z0 + 0.008, z1 - 0.008
    c.strut((centre, l0, 0.0042, face_at(l0) - 0.002, face_at(l0) + 0.0015), (centre, l1, 0.0042, face_at(l1) - 0.002, face_at(l1) + 0.0015),
            STEEL, skip=("inner",), mats={"outer": LIGHT}, uvs={"outer": swapped(plane_uv(tangent(centre), None))})


def build_body():
    c = Parts()
    podium(c)
    arcade(c)
    cornice(c)
    storeys(c)
    pilasters(c)
    for bearing in SPINE_BEARINGS:
        spine(c, bearing)
    return c


def body_radius():
    """The body's outer radius under the crown's collar: the top ledge's."""
    return shell_r(CUT_Z) + LEDGE_OUT


# --------------------------------------------------------------------------------------------------------------------
# Build


def finish_part(c, name, materials, bevel, unbevelled=()):
    """Bevels a part's hard edges (not those of faces in the slots [unbevelled]), shades it smooth under weighted
    normals, and makes it an object with its procedural materials."""
    bm = c.bm
    sharp = [e for e in bm.edges if len(e.link_faces) == 2 and e.calc_face_angle(0.0) > BEVEL_ANGLE
             and not any(f.material_index in unbevelled for f in e.link_faces)]
    bmesh.ops.bevel(bm, geom=sharp, offset=bevel, offset_type="OFFSET", segments=1, profile=0.5, affect="EDGES",
                    clamp_overlap=True, loop_slide=True)
    for f in bm.faces:
        f.smooth = True
    for e in bm.edges:
        e.smooth = not (len(e.link_faces) == 2 and e.calc_face_angle(0.0) > SHARP_ANGLE)
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    obj = bpy.data.objects.new(name, me)
    bpy.context.scene.collection.objects.link(obj)
    for mat in materials:
        me.materials.append(mat)
    weighted = obj.modifiers.new("WeightedNormal", "WEIGHTED_NORMAL")
    weighted.mode = "FACE_AREA"
    weighted.keep_sharp = True
    weighted.weight = 50
    apply_modifiers(obj)
    return obj


def build_crown(body_r, materials):
    """The crown as its own object: modelled, bevelled, weighted normals, its steel, glass and light materials."""
    c = Parts()
    collar_and_drums(c, body_r)
    for bearing in TURRET_BEARINGS:
        turret(c, bearing)
    for bearing in RIM_BEARINGS:
        rim_spire(c, bearing)
    central_spire(c)
    bmesh.ops.recalc_face_normals(c.bm, faces=c.bm.faces[:])
    return finish_part(c, "A9Crown", materials, BEVEL)


def apply_modifiers(obj):
    deps = bpy.context.evaluated_depsgraph_get()
    me = bpy.data.meshes.new_from_object(obj.evaluated_get(deps), preserve_all_data_layers=True, depsgraph=deps)
    old = obj.data
    obj.modifiers.clear()
    obj.data = me
    bpy.data.meshes.remove(old)
    me.name = obj.name


def image(name, size, color=True):
    img = bpy.data.images.new(name, size, size, alpha=False)
    if not color:
        img.colorspace_settings.name = "Non-Color"
    return img


def pixels(img, size=None):
    if size and img.size[0] != size:
        img = img.copy()
        img.scale(size, size)
        a = np.empty(size * size * 4, np.float32)
        img.pixels.foreach_get(a)
        bpy.data.images.remove(img)
        return a.reshape(size, size, 4)
    a = np.empty(img.size[0] * img.size[1] * 4, np.float32)
    img.pixels.foreach_get(a)
    return a.reshape(img.size[1], img.size[0], 4)


def fill_gaps(a, covered):
    """Fills every texel outside the UV islands from its neighbours (a push-pull pyramid), so a mip level never blends
    an island with empty black: PICO draws the tower small, from its smaller mips, and black gaps there darkened the
    colour and bent the normals."""
    color, weight = [a * covered[..., None]], [covered.astype(np.float32)]
    while color[-1].shape[0] > 1:
        c, w = color[-1], weight[-1]
        n = c.shape[0] // 2
        color.append(c.reshape(n, 2, n, 2, -1).sum(axis=(1, 3)))
        weight.append(w.reshape(n, 2, n, 2).sum(axis=(1, 3)))
    filled = color[-1] / np.maximum(weight[-1], 1e-8)[..., None]
    for c, w in zip(reversed(color[:-1]), reversed(weight[:-1])):
        up = filled.repeat(2, axis=0).repeat(2, axis=1)
        filled = np.where((w > 0)[..., None], c / np.maximum(w, 1e-8)[..., None], up)
    return np.where(covered[..., None], a, filled)


def coverage(obj, size, label):
    """Which texels of a part's atlas the UV islands cover: a white emission baked with no margin."""
    mask_mat = bpy.data.materials.new(f"A9_{label}_Mask")
    mask_mat.use_nodes = True
    bsdf = mask_mat.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Base Color"].default_value = (0.0, 0.0, 0.0, 1.0)
    bsdf.inputs["Emission Color"].default_value = (1.0, 1.0, 1.0, 1.0)
    bsdf.inputs["Emission Strength"].default_value = 1.0
    target = image(f"A9_{label}_Mask", size, color=False)
    node = mask_mat.node_tree.nodes.new("ShaderNodeTexImage")
    node.image = target
    mask_mat.node_tree.nodes.active = node
    saved = [slot.material for slot in obj.material_slots]
    for slot in obj.material_slots:
        slot.material = mask_mat
    bpy.context.scene.cycles.samples = 1
    bpy.ops.object.bake(type="EMIT", margin=0, use_clear=True)
    for slot, mat in zip(obj.material_slots, saved):
        slot.material = mat
    covered = pixels(target)[..., 0] > 0.5
    bpy.data.images.remove(target)
    bpy.data.materials.remove(mask_mat)
    return covered


def shrink_mask(covered, size):
    n = covered.shape[0] // size
    return covered.reshape(size, n, size, n).any(axis=(1, 3)) if n > 1 else covered


def bake_part(obj, label, size=TEXTURE_SIZE, aux=AUX_SIZE):
    """Unwraps a part into its own atlas and bakes its materials into images; returns them (colour already darkened by
    ambient occlusion, roughness and metal packed as glTF reads them)."""
    me = obj.data
    bake_uv = me.uv_layers.new(name=BAKE_UV)
    me.uv_layers.active = bake_uv
    bake_uv.active_render = True
    select_only(obj)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.smart_project(angle_limit=math.radians(66), island_margin=0.003)
    edit = bmesh.from_edit_mesh(me)
    uv = edit.loops.layers.uv[BAKE_UV]
    has_screens = len(me.materials) > SCREEN  # the body's slots; the crown has three
    for f in edit.faces:
        if has_screens and f.material_index == SCREEN:
            scale = SCREEN_UV_SCALE  # the screens show the eye (their own material, at the join), not the atlas
        elif abs(f.normal.z) > 0.9:
            scale = CAP_UV_SCALE
        else:
            continue
        center = sum((loop[uv].uv for loop in f.loops), Vector((0.0, 0.0))) / len(f.loops)
        for loop in f.loops:
            loop[uv].uv = center + (loop[uv].uv - center) * scale
    bmesh.update_edit_mesh(me)
    bpy.ops.uv.pack_islands(rotate=True, margin=0.002)
    bpy.ops.object.mode_set(mode="OBJECT")

    scene = bpy.context.scene
    engine = scene.render.engine
    scene.render.engine = "CYCLES"
    scene.cycles.device = "CPU"
    color, normal = image(f"A9_{label}_Color", size), image(f"A9_{label}_Normal", size, color=False)
    rough, emit = image(f"A9_{label}_Rough", aux, color=False), image(f"A9_{label}_Emission", size)
    ao = image(f"A9_{label}_AO", aux, color=False)
    targets = []
    for mat in me.materials:
        node = mat.node_tree.nodes.new("ShaderNodeTexImage")
        mat.node_tree.nodes.active = node
        targets.append((mat, node))

    def bake(img, kind, samples=4, **kw):
        scene.cycles.samples = samples
        for _, node in targets:
            node.image = img
        bpy.ops.object.bake(type=kind, margin=BAKE_MARGIN, use_clear=True, **kw)

    bake(color, "DIFFUSE", pass_filter={"COLOR"})
    bake(normal, "NORMAL", normal_space="TANGENT")
    bake(rough, "ROUGHNESS")
    bake(emit, "EMIT")
    scene.world.light_settings.distance = AO_DISTANCE
    bake(ao, "AO", samples=AO_SAMPLES)
    for mat, node in targets:
        mat.node_tree.nodes.remove(node)
    covered = coverage(obj, size, label)
    scene.render.engine = engine

    # Colour darkened in the crevices; roughness (G) and metal (B) in one image, as glTF's metallicRoughness reads them.
    small = shrink_mask(covered, aux)
    c = pixels(color)
    occlusion = pixels(ao, size)[..., 0]
    c[..., :3] *= (OCCLUSION_FLOOR + (1.0 - OCCLUSION_FLOOR) * occlusion)[..., None]
    color.pixels.foreach_set(fill_gaps(c, covered).ravel())
    normal.pixels.foreach_set(fill_gaps(pixels(normal), covered).ravel())
    mr = pixels(rough)
    mr[..., 0] = pixels(ao)[..., 0]
    mr[..., 2] = METALLIC
    mr[..., 3] = 1.0
    packed = image(f"A9_{label}_MetalRough", aux, color=False)
    packed.pixels.foreach_set(fill_gaps(mr, small).ravel())
    for img in (color, normal, emit, packed):
        img.pack()
    for img in (rough, ao):
        bpy.data.images.remove(img)
    return color, packed, normal, emit


def textured(label, color, metal_rough, normal, emission):
    """A part's one material: its baked images wired as the glTF exporter reads them."""
    mat = bpy.data.materials.new(f"A9_{label}")
    mat.use_nodes = True
    mat.use_backface_culling = True
    nodes, links = mat.node_tree.nodes, mat.node_tree.links
    bsdf = nodes["Principled BSDF"]

    def tex(img):
        n = nodes.new("ShaderNodeTexImage")
        n.image = img
        return n

    links.new(tex(color).outputs["Color"], bsdf.inputs["Base Color"])
    split = nodes.new("ShaderNodeSeparateColor")
    links.new(tex(metal_rough).outputs["Color"], split.inputs["Color"])
    links.new(split.outputs["Green"], bsdf.inputs["Roughness"])
    links.new(split.outputs["Blue"], bsdf.inputs["Metallic"])
    nmap = nodes.new("ShaderNodeNormalMap")
    links.new(tex(normal).outputs["Color"], nmap.inputs["Color"])
    links.new(nmap.outputs["Normal"], bsdf.inputs["Normal"])
    links.new(tex(emission).outputs["Color"], bsdf.inputs["Emission Color"])
    bsdf.inputs["Emission Strength"].default_value = 1.0
    return mat


def join_parts(parts, extra=()):
    """Joins a textured copy of each part into the tower; the procedural originals stay hidden in the .blend. A part
    given a [display] material keeps its screens on it, with their crops of the eye (Display) as their UVMap. The
    [extra] objects (the halos) join as they are."""
    copies = []
    for obj, mat, display in parts:
        copy = obj.copy()
        copy.data = obj.data.copy()
        bpy.context.scene.collection.objects.link(copy)
        me = copy.data
        screens = {p.index for p in me.polygons if p.material_index == SCREEN} if display else set()
        if screens:
            crops, atlas = me.uv_layers[DISPLAY_UV].data, me.uv_layers[BAKE_UV].data
            for i in screens:
                for li in me.polygons[i].loop_indices:
                    atlas[li].uv = crops[li].uv
        for name in (PATTERN_UV, DISPLAY_UV):
            if name in me.uv_layers:
                me.uv_layers.remove(me.uv_layers[name])
        me.materials.clear()
        me.materials.append(mat)
        if display:
            me.materials.append(display)
        for poly in me.polygons:
            poly.material_index = 1 if poly.index in screens else 0
        obj.name = obj.data.name = obj.name + "Source"
        obj.hide_set(True)
        obj.hide_render = True
        copies.append(copy)
    tower = copies[0]
    copies += list(extra)
    with bpy.context.temp_override(active_object=tower, selected_editable_objects=copies, selected_objects=copies):
        bpy.ops.object.join()
    tower.name = tower.data.name = "A9Tower"
    return tower


def export(obj):
    """Writes a9_tower.glb with every image at most TEXTURE_SIZE, then restores any it shrank."""
    images = [img for img in bpy.data.images if img.size[0] > TEXTURE_SIZE]
    for img in images:
        img.scale(TEXTURE_SIZE, TEXTURE_SIZE)
    select_only(obj)
    path = OUT_DIR / "a9_tower.glb"
    bpy.ops.export_scene.gltf(
        filepath=str(path),
        export_format="GLB",
        use_selection=True,
        export_yup=True,
        export_apply=True,
        export_normals=True,
        export_tangents=False,
        export_materials="EXPORT",
        export_image_format="JPEG",
        export_jpeg_quality=JPEG_QUALITY,
        export_image_quality=JPEG_QUALITY,
        export_extras=False,
        export_draco_mesh_compression_enable=False,
    )
    for img in images:
        img.reload()
    return path


def triangles(obj):
    return sum(len(p.vertices) - 2 for p in obj.data.polygons)


def build(stages=("bake", "export"), bake_size=TEXTURE_SIZE, aux_size=AUX_SIZE):
    reset_scene()
    steel, light = steel_material(), light_material()
    parts = build_body()
    halos = parts.glow
    body = finish_part(parts, "A9Body", [steel, windows_material(), light, pane_material(), lobby_material(),
                                         screen_material(), bezel_material()], BODY_BEVEL, unbevelled=(LIGHT, SCREEN))
    crown = build_crown(body_radius(), [steel, glass_material(), light])
    info = {"body_triangles": triangles(body), "crown_triangles": triangles(crown), "glow_triangles": sum(len(points) - 2 for points, _ in halos)}
    if "bake" not in stages:
        return info
    display = display_material(eye_image())
    body_mat = textured("Body", *bake_part(body, "Body", bake_size, aux_size))
    crown_mat = textured("Crown", *bake_part(crown, "Crown", bake_size, aux_size))
    glow = glow_object(halos, glow_material())  # after the bakes: the halos mustn't shade the bezels
    tower = join_parts([(body, body_mat, display), (crown, crown_mat, None)], extra=[glow])
    me = tower.data
    top = max(v.co.z for v in me.vertices)
    for mesh in (o.data for o in bpy.data.objects if o.type == "MESH"):
        mesh.transform(Matrix.Scale(1.0 / top, 4))
        mesh.update()
    zs = [v.co.z for v in me.vertices]
    radii = [math.hypot(v.co.x, v.co.y) for v in me.vertices]
    info.update(scaled_by=round(1.0 / top, 4), vertices=len(me.vertices), triangles=triangles(tower),
                z=(round(min(zs), 4), round(max(zs), 4)), max_radius=round(max(radii), 4), materials=[m.name for m in me.materials])
    bpy.ops.wm.save_as_mainfile(filepath=str(OUT_DIR / "a9_tower.blend"), compress=True)
    if "export" in stages:
        path = export(tower)
        info["glb_bytes"] = path.stat().st_size
        bpy.ops.wm.save_mainfile(compress=True)
    (OUT_DIR / "a9_tower.blend1").unlink(missing_ok=True)  # Blender's backup of the previous build
    return info


if __name__ == "__main__":
    build()
