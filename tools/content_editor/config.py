"""Every tunable number and name of the content editor (CLAUDE.md: tunables live in a config object)."""

# Server. Dreadpick's editor uses 8765, so both tools can run at once.
HOST = "127.0.0.1"
# --lan: every interface, so other computers on the network can open the editor.
LAN_HOST = "0.0.0.0"
# A UDP socket "connected" here reveals the address of the default route (the LAN one); no packet is sent.
ROUTE_PROBE = ("10.255.255.255", 1)
DEFAULT_PORT = 8766
PORT_ATTEMPTS = 20
OPEN_BROWSER_DELAY_S = 0.4

# Repo paths, relative to the root (--root picks another checkout or a scratch copy).
DOCS_CONTENT = "docs/content"
ASSETS_CONTENT = "app/src/main/assets/content"
STORIES_DIR = "stories"
GENRES_FILE = "genres.json"
COMPANIONS_FILE = "companions.json"
# The lobby's props (every setup screen; a story's props replace them while it runs).
LOBBY_FILE = "lobby.json"
CATALOG = "app/src/main/assets/props/catalog.json"
PROPS_DIR = "app/src/main/assets/props"
# Spatial Editor bundles (`pico-cli editor pack`): a prop's effect is `<name>.bundle` here (2026-10-26).
ASSETS_DIR = "app/src/main/assets"
ART_DIR = "app/src/main/assets/art"
VIDEO_DIR = "app/src/main/assets/video"
# Voice narration (2026-10-27): `voice/<storyId>/<clip name>.mp3`, one track per beat at most.
VOICE_DIR = "app/src/main/assets/voice"
VOICE_EXT = ".mp3"
# Story scores (2026-10-28): `music/<name>.mp3`, named by a story's `music`; any story may use any score.
MUSIC_DIR = "app/src/main/assets/music"
MUSIC_EXT = ".mp3"
SHOTLIST = "docs/video/shotlist.csv"
PENDING = "docs/video/pending-clips.txt"
STILLS_SCRIPT = "tools/gen_placeholder_stills.ps1"
WORK_DIR = ".content-editor"
STAGING_DIR = "staging"
TRASH_DIR = "trash"

# The app's own definitions, read on every load so the editor can't drift from them.
CONTENT_LIMITS_KT = "core/src/main/kotlin/com/uaybalam/adventio/core/config/ContentLimits.kt"
CONTENT_VALIDATOR_KT = "core/src/main/kotlin/com/uaybalam/adventio/core/content/ContentValidator.kt"
THEATER_CONFIG_KT = "core/src/main/kotlin/com/uaybalam/adventio/core/config/TheaterConfigCore.kt"
ABILITY_KIND_KT = "core/src/main/kotlin/com/uaybalam/adventio/core/content/AbilityKind.kt"
DIFFICULTY_KT = "core/src/main/kotlin/com/uaybalam/adventio/core/run/Difficulty.kt"
STORY_KT = "core/src/main/kotlin/com/uaybalam/adventio/core/content/Story.kt"
CLIP_IDS_KT = "core/src/main/kotlin/com/uaybalam/adventio/core/content/ClipIds.kt"
VIDEO_CONFIG_KT = "app/src/main/java/com/uaybalam/adventio/config/VideoConfig.kt"
PROP_PLANNER_KT = "core/src/main/kotlin/com/uaybalam/adventio/core/props/PropPlanner.kt"
APP_THEATER_CONFIG_KT = "app/src/main/java/com/uaybalam/adventio/config/TheaterConfig.kt"
UI_CONFIG_KT = "app/src/main/java/com/uaybalam/adventio/config/UiConfig.kt"
UI_THEME_KT = "core/src/main/kotlin/com/uaybalam/adventio/core/theme/UiTheme.kt"
# Where a story's props stand around the user's room (branch room-stage-props, 2026-10-26): the default spots and the
# spots' limits, and the room size the app stands them at.
ROOM_CONFIG_CORE_KT = "core/src/main/kotlin/com/uaybalam/adventio/core/config/RoomConfigCore.kt"
APP_ROOM_CONFIG_KT = "app/src/main/java/com/uaybalam/adventio/config/RoomConfig.kt"

# Request and upload limits.
MAX_JSON_BODY = 8 * 1024 * 1024
MAX_VIDEO_BYTES = 4 * 1024 ** 3
MAX_IMAGE_BYTES = 16 * 1024 * 1024
MAX_MODEL_BYTES = 512 * 1024 * 1024
MAX_AUDIO_BYTES = 64 * 1024 * 1024
UPLOAD_CHUNK = 1024 * 1024
# Each media response reads at most this much, then closes the file (a held handle blocks replace on Windows).
MEDIA_RANGE_CAP = 2 * 1024 * 1024
STAGING_MAX_AGE_S = 24 * 3600

# Windows: replace/remove retry while another process (a player, Explorer, antivirus) holds the file.
LOCK_RETRIES = 8
LOCK_BACKOFF_S = 0.05
LOCK_BACKOFF_MAX_S = 0.8

# The placeholder stills script (PowerShell, System.Drawing).
STILLS_TIMEOUT_S = 300

# Thumbnails (PRD §6.5): the clip's first frame, 640x360 JPEG at quality 85.
THUMB_WIDTH = 640
THUMB_HEIGHT = 360
THUMB_QUALITY = 0.85
# A video counts as 16:9 when its aspect ratio is within this tolerance.
ASPECT_TOLERANCE = 0.02

# Ids of stories and companions: a lowercase slug. `companions` is the companion media folder, and Windows
# can't create files or folders named after its devices.
ID_PATTERN = r"^[a-z0-9]+(-[a-z0-9]+)*$"
ID_MIN_LENGTH = 3
ID_MAX_LENGTH = 40
RESERVED_IDS = frozenset(
    ["companions", "con", "prn", "aux", "nul"] + [f"com{i}" for i in range(10)] + [f"lpt{i}" for i in range(10)]
)

# Soft limits: the lobby lays companions out in one column and a genre's stories in one row.
SOFT_MAX_COMPANIONS = 4
SOFT_MAX_STORIES_PER_GENRE = 3

# Clip timing (PRD §6.5; the lengths widened on 2026-10-22): beat -> (loops, shortest seconds, target seconds). Generated
# clips vary in length, most are 10 s, and the app plays a clip to its real end, so the shot list asks for 10 s and any
# length from the PRD's old one up to 10 s passes. Since 2026-11-27 no clip loops: each plays once and the app holds its
# last frame, fading it to gray (the win's epilogue holds in colour), so the shot list's `loop` column reads "no".
BEAT_TIMING = {
    "SETTING": (False, 8, 10),
    "PRELUDE": (False, 8, 10),
    "SCENARIO": (False, 6, 10),
    "SAFE": (False, 6, 10),
    "DANGER": (False, 4, 10),
    "EPILOGUE": (False, 8, 10),
}
# A duration this many seconds outside its range still passes (info only; final clips may differ).
DURATION_TOLERANCE_S = 0.5

# Art (PRD §6.10): `art/companions/<id>.png` and `art/genres/<GENRE_ID>.png`, square, at most this many pixels a side.
ART_KINDS = {"companion": "companions", "genre": "genres"}
ART_MAX_PX = {"companion": 1024, "genre": 600}

# Prop models (PRD §6.6): `props/<id>.glb` beats `PH_<id>.glb`; 1.0 unit tall with the pivot at the bottom center.
# A model within this tolerance (height, bottom and center, in model units) is left as it is.
MODEL_FIT_TOLERANCE = 0.01
# How far a model's measured half-width may exceed the catalog's before the editor reports it (PRD §6.6 allows the
# placeholders ±0.02 against their table, and the fit rule keeps a 16 dp margin).
HALF_WIDTH_TOLERANCE = 0.02
# Warnings: PropPlannerAllStoriesTest's smallest fit, the PRD's Phase 4 triangle gate per story, and file and texture
# sizes worth a second look on the headset.
MIN_FIT = 0.6
MAX_STORY_TRIANGLES = 60_000
MODEL_WARN_BYTES = 10 * 1024 * 1024
MAX_TEXTURE_PX = 2048
FACINGS = (0, 90, 180, 270)
# A display height above this can't fit any slot (the window is 1800 dp tall).
MAX_PROP_HEIGHT_DP = 1800
# What the Props tab proposes for a new swing (2026-10-22): degrees each way and seconds for a swing there and back.
# The app's limits come from ContentLimits.kt.
SWING_DEFAULT = {"degrees": 15, "periodS": 3}

# The Stories and Lobby tabs' 3D preview of the props around the theater window (2026-10-21). The app's layout and
# prop rules come from the Kotlin sources (kotlin_facts); these are the numbers the app doesn't hold:
# - metersPerDp: what the app measures at run time (`meters_per_dp value=0.000800` on the emulator, CLAUDE.md).
# - The viewer: PICO opens a window about 1.75 m away, 2 degrees below the eye (the emulator's DefaultDistance and
#   ContainerPosition (0, -0.061, -1.749)); the emulator's screenshots cover about 54 degrees vertically.
# - The console follows its text: about 350 dp tall during a story's intro, 300 on the Title.
# - A neutral room around it, and how many loaded models the preview keeps.
PREVIEW = {
    "metersPerDp": 0.0008,
    "eyeDistanceM": 1.749,
    "eyeAboveCenterM": 0.061,
    "eyeFovDeg": 54,
    "consoleStoryDp": 350,
    "consoleLobbyDp": 300,
    "floorBelowEyeM": 1.6,
    "wallBehindM": 1.2,
    "roomHalfWidthM": 3.0,
    "cacheMax": 8,
    # The Stories tab's Room card and the 3D preview's Room mode (branch room-stage-props, 2026-10-26): how much floor
    # they show around the window, in meters (to either side, behind the screen and in front of it), and the grid's step.
    "room": {"halfWidthM": 4.5, "behindM": 4.5, "frontM": 2.5, "gridM": 0.5},
}

# tools/clips.py check (PERF-08): every clip and thumbnail together, and each clip's overall bitrate. Warnings
# unless --strict, because the final clips are 2K (2026-10-13).
VIDEO_BUDGET_BYTES = 150_000_000
MAX_CLIP_MBPS = 2.2
