"""A labeled PH_ still for one clip, in gen_placeholder_stills.ps1's look, rendered by background Blender (F140): for a
machine without PowerShell (the Mac), or a clip that script doesn't list (a gate's two clips, a prelude). 640x360, JPEG
quality 85, the genre's accent at 60%, a "PH" tag, the clip id and its beat line.

    /Applications/Blender.app/Contents/MacOS/Blender --background --factory-startup --python tools/blender/ph_still.py -- \
        app/src/main/assets/video/<story>/PH_<name>.jpg <story>/<name> "<BEAT> · <loop|once> · 10s" <r> <g> <b>

<r> <g> <b> is the genre's accent at 60% (FANTASY's #E4B750 gives 136 109 48). The beat line names the shot list's beat
and the clip's target length.
"""
import sys

import bpy

out, clip_id, label, r, g, b = sys.argv[sys.argv.index("--") + 1 :]
r, g, b = int(r), int(g), int(b)


def linear(c):
    c /= 255.0
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4


bpy.ops.wm.read_homefile(use_empty=True)
scene = bpy.context.scene
scene.render.engine = "BLENDER_WORKBENCH"
scene.display.shading.light = "FLAT"
scene.display.shading.color_type = "OBJECT"
scene.view_settings.view_transform = "Standard"
scene.render.resolution_x, scene.render.resolution_y, scene.render.resolution_percentage = 640, 360, 100
scene.render.image_settings.file_format = "JPEG"
scene.render.image_settings.quality = 85
scene.render.film_transparent = False
world = bpy.data.worlds.new("bg")
world.color = (linear(r), linear(g), linear(b))
scene.world = world

cam_data = bpy.data.cameras.new("cam")
cam_data.type = "ORTHO"
cam_data.ortho_scale = 6.4  # 1 unit = 100 px
cam = bpy.data.objects.new("cam", cam_data)
cam.location = (0, 0, 10)
scene.collection.objects.link(cam)
scene.camera = cam


def px(x, y):
    return (x / 100.0 - 3.2, 1.8 - y / 100.0)


def text(body, size_px, center_px):
    curve = bpy.data.curves.new(body, type="FONT")
    curve.body = body
    curve.align_x, curve.align_y = "CENTER", "CENTER"
    curve.size = size_px / 100.0
    obj = bpy.data.objects.new(body, curve)
    obj.location = (*px(*center_px), 0.1)
    obj.color = (1, 1, 1, 1)
    scene.collection.objects.link(obj)
    return obj


# The "PH" tag: a dark box (black at 110/255 over the background) with white text.
mesh = bpy.data.meshes.new("tag")
x0, y0 = px(16, 16)
x1, y1 = px(60, 44)
mesh.from_pydata([(x0, y0, 0), (x1, y0, 0), (x1, y1, 0), (x0, y1, 0)], [], [(0, 1, 2, 3)])
tag = bpy.data.objects.new("tag", mesh)
k = 1 - 110 / 255
tag.color = (linear(r * k), linear(g * k), linear(b * k), 1)
scene.collection.objects.link(tag)
text("PH", 16, (38, 30))
# The clip id shrinks to fit the width.
size = 40
while size > 20 and len(clip_id) * size * 0.56 > 640 - 64:
    size -= 2
text(clip_id, size, (320, 145))
text(label, 32, (320, 215))
scene.render.filepath = out
bpy.ops.render.render(write_still=True)
print("ph_still", out)
