// The Stories and Lobby tabs' 3D preview (2026-10-21): a story's or the lobby's props around the app's theater window,
// placed with the app's own rules (scene_math.js mirrors PropPlanner, and tests/test_scene_math.py checks it against
// the app's cases), in a neutral room at real scale, seen from where PICO opens the window. Like PICO, it cuts props
// at the window's box. The page keeps one WebGL renderer for every preview: a re-render moves its canvas into the new
// card, and releasePreview frees it when you leave the Stories and Lobby tabs. A prop with a swing (2026-10-22) has
// its part hung on a hinge as the app does; a story's Swing toggle shows the motion, which otherwise rests. A story's
// Room mode (branch room-stage-props, 2026-10-26) stands its props on an open floor around the window instead, at
// their room spots and the room's size (room_math.js mirrors the app's RoomPlanner), as they stand in Full Space. A
// prop without a slot (2026-10-28) stands only there; around the window the legend counts it.
import * as THREE from "three";
import { OrbitControls } from "three/addons/controls/OrbitControls.js";
import { api, assetUrl, mediaUrl } from "./api.js";
import { clear, h } from "./dom.js";
import { bus } from "./state.js";
import { blocksPanels, labelText, panelHalfWidthM, propLabel, roomPlacement, spotOf } from "./room_math.js";
import { depthFit, logLines, placement, slotOffsetsFor, swingAngle, swingOffsetS, theaterFor, windowLayout } from "./scene_math.js";
import { createEnvironment, createLoader, disposeTree, hangOnHinge } from "./three_common.js";

// Geometry this far past a wall counts as cut (the app logs bounds to the millimetre).
const CUT_EPSILON_M = 0.0005;
const ROOM_WALL = 0xbdb7ac;
const ROOM_FLOOR = 0x958b7b;
const ROOM_SKY = 0xb9b4ab;
const SCREEN_DARK = 0x121217;
const GLASS = 0xffffff;
const GLASS_EDGE = 0x6f6b78; // the panels' 1 dp border (PicoTheme's dividerLine)
const GUIDE = 0x3a8fd8;
const GRID_MAJOR = 0x8f8676;
const GRID_MINOR = 0x9f978a;
const AHEAD = 0xc99a2e; // Room mode's "props stay ahead of this line"
const MARK_LIFT_M = 0.002; // Room mode's floor marks sit this far above the floor
const FEET_RADIUS_M = 0.15; // Room mode's mark where you stand

let view = null; // the renderer and the scene, built once per page
let mount = null; // what's showing: {container, legend, note, owner, screen, facts, config, observer}
let listing = null; // a promise of the props listing (GET /api/props), fetched once per preview start
let lastOwner = null; // whose props the slots hold, so a re-render of the same story keeps them and the camera
const templates = new Map(); // model URL -> promise of its loaded scene; the most recently used last
// label -> {asset, slot, yawDeg, url, holder, result}: by the prop's slot, or ROOM_<k> for a room-only prop as the app
// logs it (2026-10-28). A swinging holder keeps its rig in userData.
const slots = new Map();
let syncQueued = false;
let renderQueued = false;
const epoch = Date.now(); // the thumbnails' version: a new page load fetches them again
let swingOn = false; // the Swing toggle (stories only)
let swingFrame = 0; // the animation frame while parts swing or settle; 0 when the preview renders on demand
let swingAmplitude = 0; // 0 at rest, 1 swinging, eased in and out over the app's SWING_START_S and SWING_SETTLE_S
let swingClock = 0; // when the swing started (ms)
let lastTick = 0;
let shownMoments = null; // the owner's swingDuring as the legend shows it
let mode = "window"; // the Window/Room switch (stories only): around the window, or in the room
let clipOn = true; // the "Cut at the window" toggle
let boxOn = false; // the "Window box" toggle
let screenSize = null; // the Screen size switch (2026-11-07); null is the app's default size

/**
 * Shows the preview in [container], with its legend in [legend], for [owner] (a story's data or the lobby file; the
 * preview reads its `props`). [screen] is {kind: "story", storyId} (null until the story is first saved) or
 * {kind: "lobby"}; [facts] and [config] are the page's facts and its `scene` block (config.PREVIEW).
 */
export function mountScene(container, legend, { owner, screen, facts: baseFacts, config }) {
  if (!document.body.contains(container)) return;
  if (mount) detach();
  const facts = sizedFacts(baseFacts);
  try {
    view ??= buildView(facts, config);
  } catch (e) {
    clear(container).append(h("p", { class: "scene-hint", text: `The 3D preview can't start in this browser (${e.message}).` }));
    return;
  }
  const note = h("div", { class: "scene-note", hidden: true });
  const newOwner = owner !== lastOwner;
  if (newOwner) {
    swingOn = false;
    swingAmplitude = 0;
  }
  container.append(view.renderer.domElement, tools(screen, facts), note);
  mount = { container, legend, note, owner, screen, facts, baseFacts, config, observer: new ResizeObserver(resize) };
  mount.observer.observe(container);
  resize();
  if (newOwner) {
    for (const entry of slots.values()) removeHolder(entry);
    slots.clear();
    lastOwner = owner;
    preset(roomMode() ? "top" : "eye");
  }
  setConsole(screen.kind === "lobby" ? config.consoleLobbyDp : config.consoleStoryDp);
  setScreen(screen);
  applyMode();
  bus.addEventListener("edited", queueSync);
  window.__adventioScene = { report };
  sync(true);
  if (swingOn || swingAmplitude > 0) runSwing();
}

/** Before the page re-renders: parks the preview, or frees it unless [keep] (you stay on Stories or Lobby). */
export function releasePreview(keep) {
  if (mount) detach();
  if (keep || !view) return;
  for (const entry of slots.values()) removeHolder(entry);
  slots.clear();
  lastOwner = null;
  swingOn = false;
  swingAmplitude = 0;
  mode = "window";
  clipOn = true;
  boxOn = false;
  screenSize = null;
  for (const promise of templates.values()) promise.then(disposeTree, () => {});
  templates.clear();
  view.disposing = true;
  disposeTree(view.fixed);
  view.screenTexture?.dispose();
  view.controls.dispose();
  view.loaders.dispose();
  view.environment.dispose();
  view.renderer.dispose();
  view.renderer.forceContextLoss();
  view = null;
  listing = null;
}

/** The page's facts at the Screen size switch's size: the theater laid out for it, and its slots' offsets. */
function sizedFacts(facts) {
  const size = screenSize ?? facts.theater.defaultScreenSize;
  if (!facts.theater.screenSizes || size === facts.theater.screenSize) return facts;
  const theater = theaterFor(facts.theater, size);
  return { ...facts, theater, slotOffsets: slotOffsetsFor(theater) };
}

/** The Screen size switch: the window's screen, console and slots take that size, so the scene is built again. */
function setScreenSize(value) {
  if (!mount || value === mount.facts.theater.screenSize) return;
  const { container, legend, owner, screen, baseFacts, config } = mount;
  releasePreview(false);
  screenSize = value;
  container.replaceChildren();
  mountScene(container, legend, { owner, screen, facts: baseFacts, config });
}

function detach() {
  bus.removeEventListener("edited", queueSync);
  mount.observer.disconnect();
  view?.renderer.domElement.remove();
  delete window.__adventioScene;
  if (swingFrame) cancelAnimationFrame(swingFrame);
  swingFrame = 0;
  lastTick = 0;
  shownMoments = null;
  mount = null;
}

// ---------- the scene ----------

function buildView(facts, config) {
  const renderer = new THREE.WebGLRenderer({ antialias: true });
  renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  renderer.localClippingEnabled = true;
  const scene = new THREE.Scene();
  scene.background = new THREE.Color(ROOM_SKY);
  const environment = createEnvironment(renderer);
  scene.environment = environment.texture;
  scene.environmentIntensity = 0.8;
  scene.add(new THREE.HemisphereLight(0xffffff, 0x8a8478, 0.35));

  const camera = new THREE.PerspectiveCamera(config.eyeFovDeg, 1, 0.01, 50);
  const controls = new OrbitControls(camera, renderer.domElement);
  // The wheel zooms only after a click in the view, so scrolling the page over it still scrolls the page.
  controls.enableZoom = false;
  controls.addEventListener("change", requestRender);
  renderer.domElement.addEventListener("pointerdown", () => (controls.enableZoom = true));
  renderer.domElement.addEventListener("pointerleave", () => (controls.enableZoom = false));
  renderer.domElement.addEventListener("webglcontextlost", (e) => {
    e.preventDefault();
    // A disposed renderer loses its context later, when the next view may already stand (the Screen size switch).
    if (view?.renderer === renderer && !view.disposing) lost();
  });

  const layout = windowLayout(facts.theater, config.metersPerDp, config.consoleStoryDp, themeGenre());
  const fixed = new THREE.Group(); // the room, the window's outline and box, the screen and the console
  const walls = walledRoom(config, layout);
  const floor = openFloor(config, facts);
  floor.visible = false;
  fixed.add(walls, floor);
  const frame = windowOutline(layout);
  const box = windowBox(layout);
  box.visible = false;
  fixed.add(frame, box);
  const screenShape = roundedShape(layout.screen.width, layout.screen.height, layout.screen.corner);
  const screen = new THREE.Mesh(shapeGeometry(screenShape, layout.screen.width, layout.screen.height), darkMaterial());
  screen.position.set(0, layout.screen.centerY, layout.screen.z);
  // The screen region's border, drawn while it's glass (the lobby); in a story the video panel fills it.
  const screenEdge = outline(screenShape);
  screenEdge.position.set(0, layout.screen.centerY, layout.screen.z + 0.0005);
  fixed.add(screen, screenEdge);
  const props = new THREE.Group();
  scene.add(fixed, props);
  return {
    renderer,
    scene,
    camera,
    controls,
    environment,
    loaders: createLoader(renderer),
    layout,
    planes: clipPlanes(layout),
    fixed,
    walls,
    floor,
    box,
    screen,
    screenEdge,
    console: null,
    screenTexture: null,
    screenToken: null,
    props,
    disposing: false,
  };
}

/** A neutral room: the floor below your eyes, a back wall behind the window and two side walls. */
function walledRoom(config, layout) {
  const group = new THREE.Group();
  const eyeY = config.eyeAboveCenterM;
  const floorY = eyeY - config.floorBelowEyeM;
  const width = config.roomHalfWidthM * 2;
  const depth = width; // from the back wall toward you, past your eyes
  const wall = new THREE.MeshStandardMaterial({ color: ROOM_WALL, roughness: 1 });
  const floor = new THREE.Mesh(new THREE.PlaneGeometry(width, depth), new THREE.MeshStandardMaterial({ color: ROOM_FLOOR, roughness: 1 }));
  floor.rotation.x = -Math.PI / 2;
  floor.position.set(0, floorY, -config.wallBehindM + depth / 2);
  const height = layout.halfHeightM * 2 + 1.6 + config.floorBelowEyeM;
  const back = new THREE.Mesh(new THREE.PlaneGeometry(width, height), wall);
  back.position.set(0, floorY + height / 2, -config.wallBehindM);
  const left = new THREE.Mesh(new THREE.PlaneGeometry(depth, height), wall);
  left.rotation.y = Math.PI / 2;
  left.position.set(-config.roomHalfWidthM, floorY + height / 2, -config.wallBehindM + depth / 2);
  const right = left.clone();
  right.rotation.y = -Math.PI / 2;
  right.position.x = config.roomHalfWidthM;
  const grid = new THREE.GridHelper(width, width * 2, 0x8f8676, 0x9f978a); // 0.5 m squares
  grid.position.set(0, floorY + 0.001, -config.wallBehindM + depth / 2);
  group.add(floor, back, left, right, grid);
  return group;
}

/**
 * Room mode's floor: open, as far as the Room card shows it, with a 1 m and 0.5 m grid, the wedge in front of the
 * screen and the console that the window draws over, the line props stay ahead of, and where you stand with the
 * clearance the app keeps around you.
 */
function openFloor(config, facts) {
  const extent = config.room;
  const room = facts.room;
  const y = config.eyeAboveCenterM - config.floorBelowEyeM;
  const group = new THREE.Group();
  const width = extent.halfWidthM * 2;
  const depth = extent.behindM + extent.frontM;
  const floor = new THREE.Mesh(new THREE.PlaneGeometry(width, depth), new THREE.MeshStandardMaterial({ color: ROOM_FLOOR, roughness: 1 }));
  floor.rotation.x = -Math.PI / 2;
  floor.position.set(0, y, (extent.frontM - extent.behindM) / 2);
  const lines = { major: [], minor: [] };
  const steps = (from, to) => {
    const out = [];
    for (let v = Math.ceil(from / extent.gridM) * extent.gridM; v <= to + 1e-9; v += extent.gridM) out.push(Math.round(v * 1000) / 1000);
    return out;
  };
  const mark = y + MARK_LIFT_M;
  for (const x of steps(-extent.halfWidthM, extent.halfWidthM)) lines[Number.isInteger(x) ? "major" : "minor"].push(new THREE.Vector3(x, mark, -extent.behindM), new THREE.Vector3(x, mark, extent.frontM));
  for (const z of steps(-extent.behindM, extent.frontM)) lines[Number.isInteger(z) ? "major" : "minor"].push(new THREE.Vector3(-extent.halfWidthM, mark, z), new THREE.Vector3(extent.halfWidthM, mark, z));
  const grid = (points, color) => new THREE.LineSegments(new THREE.BufferGeometry().setFromPoints(points), new THREE.LineBasicMaterial({ color }));
  const lift = y + MARK_LIFT_M * 2;
  const limit = panelHalfWidthM(facts.theater, config.metersPerDp) + room.panelMarginM;
  const wedge = new THREE.Mesh(
    new THREE.BufferGeometry().setFromPoints([new THREE.Vector3(-limit, lift, 0), new THREE.Vector3(0, lift, room.userDistanceM), new THREE.Vector3(limit, lift, 0)]),
    new THREE.MeshBasicMaterial({ color: GUIDE, transparent: true, opacity: 0.22, side: THREE.DoubleSide, depthWrite: false }),
  );
  const forward = room.userDistanceM - room.aheadMarginM;
  const ahead = new THREE.Line(
    new THREE.BufferGeometry().setFromPoints([new THREE.Vector3(-room.maxSideM, lift, forward), new THREE.Vector3(room.maxSideM, lift, forward)]),
    new THREE.LineDashedMaterial({ color: AHEAD, dashSize: 0.1, gapSize: 0.06 }),
  );
  ahead.computeLineDistances();
  const circle = (radius) => new THREE.EllipseCurve(0, 0, radius, radius).getPoints(48).map((q) => new THREE.Vector3(q.x, lift, room.userDistanceM + q.y));
  const clearance = new THREE.LineLoop(new THREE.BufferGeometry().setFromPoints(circle(room.userClearanceM)), new THREE.LineDashedMaterial({ color: GLASS_EDGE, dashSize: 0.05, gapSize: 0.05 }));
  clearance.computeLineDistances();
  const feet = new THREE.LineLoop(new THREE.BufferGeometry().setFromPoints(circle(FEET_RADIUS_M)), new THREE.LineBasicMaterial({ color: GLASS_EDGE }));
  group.add(floor, grid(lines.minor, GRID_MINOR), grid(lines.major, GRID_MAJOR), wedge, ahead, clearance, feet);
  return group;
}

/** The window's rectangle on its plane: the wings are transparent in the app, so it's only a faint guide here. */
function windowOutline(layout) {
  const { halfWidthM: w, halfHeightM: hgt } = layout;
  const points = [new THREE.Vector3(-w, -hgt, 0), new THREE.Vector3(w, -hgt, 0), new THREE.Vector3(w, hgt, 0), new THREE.Vector3(-w, hgt, 0)];
  const line = new THREE.LineLoop(new THREE.BufferGeometry().setFromPoints(points), new THREE.LineDashedMaterial({ color: GUIDE, dashSize: 0.04, gapSize: 0.03, transparent: true, opacity: 0.6 }));
  line.computeLineDistances();
  return line;
}

/** The box PICO clips the window's 3D content to: the window's rectangle, from its plane to its depth. */
function windowBox(layout) {
  const geometry = new THREE.EdgesGeometry(new THREE.BoxGeometry(layout.halfWidthM * 2, layout.halfHeightM * 2, layout.depthM));
  const lines = new THREE.LineSegments(geometry, new THREE.LineBasicMaterial({ color: GUIDE, transparent: true, opacity: 0.7 }));
  lines.position.z = layout.depthM / 2;
  return lines;
}

/** Six inward-facing planes: a prop's fragments outside the window's box aren't drawn, as on the device. */
function clipPlanes(layout) {
  return [
    new THREE.Plane(new THREE.Vector3(-1, 0, 0), layout.halfWidthM),
    new THREE.Plane(new THREE.Vector3(1, 0, 0), layout.halfWidthM),
    new THREE.Plane(new THREE.Vector3(0, -1, 0), layout.halfHeightM),
    new THREE.Plane(new THREE.Vector3(0, 1, 0), layout.halfHeightM),
    new THREE.Plane(new THREE.Vector3(0, 0, 1), 0),
    new THREE.Plane(new THREE.Vector3(0, 0, -1), layout.depthM),
  ];
}

/** A rounded rectangle centred on the origin, as the app's RoundedCornerShape draws it. */
function roundedShape(width, height, radius) {
  const x = -width / 2;
  const y = -height / 2;
  const r = Math.min(radius, width / 2, height / 2);
  const shape = new THREE.Shape();
  shape.moveTo(x + r, y);
  shape.lineTo(x + width - r, y);
  shape.absarc(x + width - r, y + r, r, -Math.PI / 2, 0, false);
  shape.lineTo(x + width, y + height - r);
  shape.absarc(x + width - r, y + height - r, r, 0, Math.PI / 2, false);
  shape.lineTo(x + r, y + height);
  shape.absarc(x + r, y + height - r, r, Math.PI / 2, Math.PI, false);
  shape.lineTo(x, y + r);
  shape.absarc(x + r, y + r, r, Math.PI, Math.PI * 1.5, false);
  return shape;
}

/** The shape's surface, with UVs from 0 to 1 across it (ShapeGeometry's own are its positions). */
function shapeGeometry(shape, width, height) {
  const geometry = new THREE.ShapeGeometry(shape, 8);
  const position = geometry.attributes.position;
  const uv = geometry.attributes.uv;
  for (let i = 0; i < uv.count; i++) uv.setXY(i, (position.getX(i) + width / 2) / width, (position.getY(i) + height / 2) / height);
  return geometry;
}

/** The shape's border line. */
function outline(shape) {
  return new THREE.LineLoop(new THREE.BufferGeometry().setFromPoints(shape.getPoints(8)), new THREE.LineBasicMaterial({ color: GLASS_EDGE, transparent: true, opacity: 0.9 }));
}

function darkMaterial() {
  return new THREE.MeshBasicMaterial({ color: SCREEN_DARK });
}

/** The system glass of the screen region (Material.Regular) and the console (Material.Thin), roughly. */
function glassMaterial(opacity) {
  return new THREE.MeshStandardMaterial({ color: GLASS, roughness: 0.9, metalness: 0, transparent: true, opacity, depthWrite: false, side: THREE.DoubleSide });
}

/** The story's genre, whose UI theme sets the screen's and the console's corners; null on the Lobby tab. */
function themeGenre() {
  return mount?.screen.kind === "story" ? mount.owner?.genre ?? null : null;
}

/** The console under the screen, [heightDp] tall (in the app it follows its text), with its border. */
function setConsole(heightDp) {
  const layout = windowLayout(mount.facts.theater, mount.config.metersPerDp, heightDp, themeGenre());
  if (view.console) {
    view.fixed.remove(view.console);
    disposeTree(view.console);
  }
  const { width, height, corner, top } = layout.console;
  const shape = roundedShape(width, height, corner);
  view.console = new THREE.Group();
  view.console.add(new THREE.Mesh(shapeGeometry(shape, width, height), glassMaterial(0.32)));
  const edge = outline(shape);
  edge.position.z = 0.0005;
  view.console.add(edge);
  view.console.position.set(0, top - height / 2, 0);
  view.fixed.add(view.console);
  requestRender();
}

/**
 * The screen region: a saved story's intro thumbnail (intro.jpg, else its labeled still), else a dark panel; the lobby
 * shows the region's glass, because the app hides the video panel there.
 */
function setScreen(screen) {
  const token = {};
  view.screenToken = token;
  const show = (material, texture, note) => {
    if (view?.screenToken !== token) {
      texture?.dispose();
      return;
    }
    view.screen.material.dispose();
    view.screenTexture?.dispose();
    view.screen.material = material;
    view.screenTexture = texture;
    setNote(note);
    requestRender();
  };
  view.screenEdge.visible = screen.kind === "lobby";
  if (screen.kind === "lobby") return show(glassMaterial(0.38), null, "");
  if (!screen.storyId) return show(darkMaterial(), null, "Save the story to see its intro thumbnail on the screen.");
  const urls = [`${screen.storyId}/intro.jpg`, `${screen.storyId}/PH_intro.jpg`].map((path) => mediaUrl(path, epoch));
  const loader = new THREE.TextureLoader();
  const attempt = (i) => {
    if (i >= urls.length) return show(darkMaterial(), null, "This story has no intro thumbnail yet.");
    loader.load(
      urls[i],
      (texture) => {
        texture.colorSpace = THREE.SRGBColorSpace;
        show(new THREE.MeshBasicMaterial({ map: texture, toneMapped: false }), texture, "");
      },
      undefined,
      () => attempt(i + 1),
    );
  };
  attempt(0);
}

function setNote(text) {
  if (!mount) return;
  mount.note.textContent = text;
  mount.note.hidden = !text;
}

// ---------- the camera and the tools ----------

/** Where the camera stands for each preset: your eyes as PICO opens the window, the right side, and above. */
function preset(name) {
  const { config } = mount;
  const { layout, camera, controls } = view;
  const eye = { position: [0, config.eyeAboveCenterM, config.eyeDistanceM], target: [0, config.eyeAboveCenterM, 0] };
  const floorY = config.eyeAboveCenterM - config.floorBelowEyeM;
  const middleZ = (config.room.frontM - config.room.behindM) / 2;
  // The tops look a little in front of straight down: OrbitControls can't look exactly along its up axis.
  const at = (
    roomMode()
      ? {
          eye,
          side: { position: [2.8, floorY + 2.6, config.eyeDistanceM + 2.4], target: [0, floorY + 0.6, -0.8] },
          top: { position: [0, floorY + 9.5, middleZ + 0.05], target: [0, floorY, middleZ] },
        }
      : {
          eye,
          side: { position: [layout.halfWidthM + 1.0, 0.45, 1.15], target: [layout.halfWidthM * 0.55, 0.05, 0.2] },
          top: { position: [0, 2.6, 0.5], target: [0, 0, 0.25] },
        }
  )[name];
  camera.position.set(...at.position);
  controls.target.set(...at.target);
  controls.update();
  requestRender();
}

function tools(screen, facts) {
  const button = (label, name) => h("button", { type: "button", class: "btn small", text: label, onclick: () => preset(name) });
  const toggle = (label, checked, apply, extra = "") => {
    const box = h("input", { type: "checkbox", checked });
    box.addEventListener("change", () => {
      apply(box.checked);
      requestRender();
    });
    return h("label", { class: `scene-toggle ${extra}` }, box, label);
  };
  const modeButton = (value, label, title) => h("button", { type: "button", class: "btn small", text: label, title, dataset: { mode: value }, onclick: () => setMode(value) });
  const setClip = (on) => {
    clipOn = on;
    applyMode();
  };
  const setBox = (on) => {
    boxOn = on;
    applyMode();
  };
  const sizes = Object.keys(facts.theater.screenSizes || {});
  const sizeButton = (value) =>
    h("button", {
      type: "button",
      class: "btn small",
      text: value[0] + value.slice(1).toLowerCase(),
      title: `The app's ${value.toLowerCase()} Screen size (Settings)`,
      dataset: { size: value },
      onclick: () => setScreenSize(value),
    });
  return h(
    "div",
    { class: "scene-tools" },
    // Only a story's props stand in the room.
    screen.kind === "story"
      ? h(
          "span",
          { class: "scene-modes" },
          modeButton("window", "Window", "Around the window, as in the lobby and when the room can't open"),
          modeButton("room", "Room", "Around you in Full Space, where the Room card puts them"),
        )
      : null,
    sizes.length > 1 ? h("span", { class: "scene-sizes scene-window-only" }, ...sizes.map(sizeButton)) : null,
    button("Eye", "eye"),
    button("Side", "side"),
    button("Top", "top"),
    toggle("Cut at the window", clipOn, setClip, "scene-window-only"),
    toggle("Window box", boxOn, setBox, "scene-window-only"),
    // The lobby has no moments, so its props never swing in the app.
    screen.kind === "story" ? toggle("Swing", swingOn, setSwingOn) : null,
  );
}

/** Whether the props stand in the room: a story's, with the switch on Room. */
function roomMode() {
  return mode === "room" && mount?.screen.kind === "story";
}

function setMode(value) {
  if (mode === value) return;
  mode = value;
  applyMode();
  preset(roomMode() ? "top" : "eye");
  sync(true);
}

/** The switch on the scene: the walled room or the open floor, the window's cut and box, and the tools that apply. */
function applyMode() {
  if (!view || !mount) return;
  const inRoom = roomMode();
  view.walls.visible = !inRoom;
  view.floor.visible = inRoom;
  view.renderer.localClippingEnabled = clipOn && !inRoom;
  view.box.visible = boxOn && !inRoom;
  for (const el of mount.container.querySelectorAll(".scene-window-only")) el.hidden = inRoom;
  for (const el of mount.container.querySelectorAll(".scene-modes .btn")) el.classList.toggle("active", el.dataset.mode === mode);
  for (const el of mount.container.querySelectorAll(".scene-sizes .btn")) el.classList.toggle("active", el.dataset.size === mount.facts.theater.screenSize);
  requestRender();
}

// ---------- swinging parts (2026-10-22) ----------

/** The Swing toggle: the parts ease into their swing, or back to rest, as in the app. */
function setSwingOn(on) {
  swingOn = on;
  if (on && swingAmplitude === 0) swingClock = performance.now();
  runSwing();
  drawLegend();
}

function runSwing() {
  if (!swingFrame && view && mount) swingFrame = requestAnimationFrame(swingTick);
}

/**
 * One frame of the swing: each swinging part at its angle (scene_math.swingAngle, from its set's offset), scaled by
 * the eased amplitude. The loop stops once the parts are back at rest with the toggle off.
 */
function swingTick(now) {
  swingFrame = 0;
  if (!view || !mount) return;
  const dt = lastTick ? (now - lastTick) / 1000 : 0;
  lastTick = now;
  const { swingStartS, swingSettleS } = mount.facts.theater;
  swingAmplitude = swingOn ? Math.min(1, swingAmplitude + dt / swingStartS) : Math.max(0, swingAmplitude - dt / swingSettleS);
  const t = (now - swingClock) / 1000;
  for (const { entry } of swinging()) {
    const s = entry.result.swing;
    entry.holder.userData.rig.hinge.rotation.x = THREE.MathUtils.degToRad(swingAmplitude * swingAngle(t, s.degrees, s.periodS, s.offsetS));
  }
  view.renderer.render(view.scene, view.camera);
  if (swingOn || swingAmplitude > 0) swingFrame = requestAnimationFrame(swingTick);
  else lastTick = 0;
}

/**
 * The placed props whose part swings, in the owner's order with their offsets (SwingControl.offsetS): the app
 * counts a set's swinging parts in its props' order.
 */
function swinging() {
  const out = [];
  const props = mount?.owner.props || [];
  props.forEach((ref, i) => {
    const entry = ref && slots.get(propLabel(props, i));
    if (entry?.result.state !== "ready" || !entry.result.swing) return;
    const s = entry.result.swing;
    s.offsetS = swingOffsetS(out.length, s.periodS, mount.facts.theater.swingPhaseStep);
    out.push({ ref, entry });
  });
  return out;
}

/** "Intro, Scene 2" from a story's swingDuring. */
function momentsText(moments) {
  const all = mount.facts.moments || [];
  return moments
    .map((m) => {
      const i = all.indexOf(m);
      return i === 0 ? "Intro" : i === all.length - 1 ? "Epilogue" : i > 0 ? `Scene ${i}` : m;
    })
    .join(", ");
}

function lost() {
  if (!mount) return;
  const restart = h("button", {
    type: "button",
    class: "btn small",
    text: "Restart preview",
    onclick: () => {
      const { container, legend, owner, screen, baseFacts, config } = mount;
      const size = screenSize;
      releasePreview(false);
      screenSize = size;
      clear(container);
      mountScene(container, legend, { owner, screen, facts: baseFacts, config });
    },
  });
  clear(mount.container).append(h("p", { class: "scene-hint", text: "The 3D preview stopped: the browser reset its graphics." }), restart);
}

function resize() {
  if (!mount || !view) return;
  const width = Math.max(mount.container.clientWidth, 1);
  const height = Math.max(mount.container.clientHeight, 1);
  view.renderer.setSize(width, height, false);
  view.camera.aspect = width / height;
  view.camera.updateProjectionMatrix();
  requestRender();
}

function requestRender() {
  if (renderQueued) return;
  renderQueued = true;
  requestAnimationFrame(() => {
    renderQueued = false;
    if (view && mount) view.renderer.render(view.scene, view.camera);
  });
}

// ---------- the props ----------

function queueSync() {
  if (syncQueued) return;
  syncQueued = true;
  requestAnimationFrame(() => {
    syncQueued = false;
    sync();
  });
}

/**
 * Brings the placed props in line with the owner's: only a prop whose asset, yaw or (in Room mode) spot changed is placed
 * again. Around the window only the slotted props stand. [force] redraws the legend anyway (a new mount has a new, empty
 * legend).
 */
function sync(force = false) {
  if (!mount) return;
  const wanted = new Map();
  const props = mount.owner.props || [];
  props.forEach((ref, i) => {
    if (ref && (ref.slot != null || roomMode())) wanted.set(propLabel(props, i), wantOf(ref));
  });
  // The legend says when the swinging props move, so a ticked moment redraws it.
  const moments = JSON.stringify(mount.owner.swingDuring || []);
  let changed = force || moments !== shownMoments;
  shownMoments = moments;
  for (const [label, entry] of [...slots]) {
    if (!wanted.has(label)) {
      removeHolder(entry);
      slots.delete(label);
      changed = true;
    }
  }
  for (const [label, want] of wanted) {
    const have = slots.get(label);
    if (have && have.key === want.key) continue;
    place(label, want);
    changed = true;
  }
  if (!changed) return;
  drawLegend();
  requestRender();
}

/**
 * What a prop shows: its asset at its window yaw in its slot, or in Room mode at its room spot (its own or its slot's
 * default, which follows the window yaw). [prop] is a copy of what the room placement reads, since the page edits the
 * original.
 */
function wantOf(ref) {
  const yawDeg = Number(ref.yawDeg) || 0;
  const slot = ref.slot ?? null;
  if (!roomMode()) return { asset: ref.asset, slot, yawDeg, prop: null, key: `window|${ref.asset}|${yawDeg}` };
  const prop = { slot, yawDeg, room: ref.room && typeof ref.room === "object" ? { ...ref.room } : ref.room };
  return { asset: ref.asset, slot, yawDeg, prop, key: `room|${ref.asset}|${JSON.stringify(spotOf(prop, mount.facts.room))}` };
}

function catalog() {
  listing ??= api.props().then((res) => {
    if (!res.ok) throw new Error(res.body.error || `HTTP ${res.status}`);
    return { byId: new Map(res.body.props.map((p) => [p.id, p])), minFit: res.body.limits?.minFit ?? 0.6 };
  });
  return listing;
}

/** Places one prop as the app does: its placement, then the depth fit from its measured bounds (PropRenderer). */
async function place(label, want) {
  const previous = slots.get(label);
  const entry = { ...want, url: null, holder: null, result: { state: "loading" } };
  slots.set(label, entry);
  const current = () => slots.get(label) === entry && mount && view;
  let props;
  try {
    props = await catalog();
  } catch (e) {
    if (current()) settle(entry, previous, { state: "failed", note: `the catalog didn't load: ${e.message}` });
    return;
  }
  if (!current()) return;
  const asset = props.byId.get(want.asset);
  const used = asset && (asset.final || asset.placeholder);
  if (!used) return settle(entry, previous, { state: "failed", note: asset ? "no model file" : "not in the catalog" });
  const { theater, room } = mount.facts;
  const inRoom = want.prop !== null;
  const p = inRoom ? null : placement({ slot: want.slot, yawDeg: want.yawDeg }, asset, theater, mount.facts.slotOffsets, mount.config.metersPerDp);
  const spot = inRoom ? roomPlacement(want.prop, asset, mount.config.metersPerDp, theater.scale, room) : null;
  if (!p && !spot) return settle(entry, previous, { state: "failed", note: inRoom ? "unknown slot, no room spot, or a spot that isn't numbers" : "unknown slot" });
  entry.url = assetUrl(used.path, used.version);
  // A yaw change keeps the clone already standing; a new asset loads (once per page) and clones its model.
  let holder = previous?.url === entry.url ? previous.holder : null;
  if (!holder) {
    let template;
    try {
      template = await loadTemplate(entry.url);
    } catch (e) {
      if (current()) settle(entry, previous, { state: "failed", note: `the model didn't load: ${e.message}` });
      return;
    }
    if (!current()) return;
    holder = new THREE.Group();
    holder.add(template.clone(true));
  }
  if (previous && previous.holder !== holder) removeHolder(previous);
  entry.holder = holder;
  view.props.add(holder);
  // A swinging part hangs on its hinge in every copy (PropRenderer); a copy kept for a yaw change keeps its own.
  if (asset.swing && holder.userData.rig === undefined) holder.userData.rig = hangOnHinge(holder.children[0], asset.swing.part);
  const rig = asset.swing ? holder.userData.rig : null;
  if (rig) rig.hinge.rotation.x = 0;
  const swingMissing = asset.swing && !rig ? asset.swing.part : null;
  if (spot) {
    // In the room: on the floor at its spot, the room's size, and nothing cuts it (the app has no box around it).
    holder.position.set(spot.x, mount.config.eyeAboveCenterM - mount.config.floorBelowEyeM, spot.z);
    holder.rotation.set(0, THREE.MathUtils.degToRad(spot.yawDeg), 0);
    holder.scale.setScalar(spot.heightM / theater.nominalHeightM);
    holder.updateMatrixWorld(true);
    const blocked = blocksPanels(spot, spot.r, panelHalfWidthM(theater, mount.config.metersPerDp), room);
    const swing = asset.swing && rig ? swingResult(asset.swing, rig, holder) : null;
    return settle(entry, null, { state: "ready", room: spot, blocked, bounds: new THREE.Box3().setFromObject(holder), cuts: [], swing, swingMissing, effect: asset.effect || null });
  }
  holder.position.set(p.position.x, p.position.y, p.position.z);
  holder.rotation.set(0, THREE.MathUtils.degToRad(p.yawDeg), 0);
  holder.scale.setScalar(p.scale);
  holder.updateMatrixWorld(true);
  // PICO's getVisualBounds is a box around the model's own box corners: Box3's default (not precise) matches it.
  const measured = new THREE.Box3().setFromObject(holder);
  let fit = { shiftM: 0, scale: 1 };
  if (!measured.isEmpty() && measured.max.z - measured.min.z > 0) {
    fit = depthFit(holder.position.z, measured.min.z, measured.max.z, view.layout.depthM, mount.facts.theater);
    holder.position.z += fit.shiftM;
    if (fit.scale < 1) holder.scale.setScalar(p.scale * fit.scale);
    holder.updateMatrixWorld(true);
  }
  const bounds = new THREE.Box3().setFromObject(holder);
  // Whether the real geometry, not just its box, crosses a wall: that's what PICO cuts.
  const geometry = new THREE.Box3().setFromObject(holder, true);
  const swing = asset.swing && rig ? swingResult(asset.swing, rig, holder) : null;
  // A Spatial Editor effect (2026-10-26) plays only in the app; the legend names it.
  settle(entry, null, { state: "ready", placement: p, fit, bounds, cuts: cuts(geometry), minFit: props.minFit, swing, swingMissing, effect: asset.effect || null });
}

/**
 * A placed prop's swing: the hinge's pivot (in the part's parent's frame, as the app logs it) and the walls the real
 * geometry crosses at either end of the swing. The depth fit, like the app's, measured the prop at rest.
 */
function swingResult(swing, rig, holder) {
  const reach = new Set();
  for (const sign of [-1, 1]) {
    rig.hinge.rotation.x = THREE.MathUtils.degToRad(sign * Number(swing.degrees));
    holder.updateMatrixWorld(true);
    for (const wall of cuts(new THREE.Box3().setFromObject(holder, true))) reach.add(wall);
  }
  rig.hinge.rotation.x = 0;
  holder.updateMatrixWorld(true);
  return { part: swing.part, degrees: Number(swing.degrees), periodS: Number(swing.periodS), offsetS: 0, pivot: rig.pivot, reach: [...reach] };
}

function settle(entry, previous, result) {
  if (previous && previous.holder !== entry.holder) removeHolder(previous);
  entry.result = result;
  drawLegend();
  requestRender();
}

function removeHolder(entry) {
  if (entry?.holder) view?.props.remove(entry.holder);
}

function loadTemplate(url) {
  let promise = templates.get(url);
  if (promise) {
    templates.delete(url);
    templates.set(url, promise);
    return promise;
  }
  promise = view.loaders.loader.loadAsync(url).then((gltf) => {
    // Every clone shares these materials, so the window's box cuts every placement of the model.
    gltf.scene.traverse((node) => {
      for (const material of [].concat(node.material || [])) material.clippingPlanes = view.planes;
    });
    return gltf.scene;
  });
  templates.set(url, promise);
  promise.catch(() => templates.delete(url));
  evict();
  return promise;
}

/** Frees the least recently used models beyond the cap, never one a placed prop shows. */
function evict() {
  const inUse = new Set([...slots.values()].map((entry) => entry.url));
  for (const [url, promise] of [...templates]) {
    if (templates.size <= mount.config.cacheMax) break;
    if (inUse.has(url)) continue;
    templates.delete(url);
    promise.then(disposeTree, () => {});
  }
}

/** The walls a prop's real geometry crosses. */
function cuts(geometry) {
  if (geometry.isEmpty()) return [];
  const { halfWidthM: w, halfHeightM: hgt, depthM } = view.layout;
  const e = CUT_EPSILON_M;
  return [
    geometry.min.x < -w - e && "left side",
    geometry.max.x > w + e && "right side",
    geometry.max.y > hgt + e && "top",
    geometry.min.y < -hgt - e && "bottom",
    geometry.min.z < -e && "back (the window plane)",
    geometry.max.z > depthM + e && "front",
  ].filter(Boolean);
}

// ---------- the legend ----------

const vec3 = (v) => ({ x: v.x, y: v.y, z: v.z });

/** The placed props in the owner's order, as PropRenderer logs them (by label: the slot, or ROOM_<k>). */
function placed() {
  swinging(); // the swinging parts' offsets, in the owner's order
  const list = [];
  const props = mount.owner.props || [];
  props.forEach((ref, i) => {
    const label = ref && propLabel(props, i);
    const entry = label && slots.get(label);
    if (entry?.result.state !== "ready") return;
    const s = entry.result.swing;
    list.push({
      assetId: ref.asset,
      slot: label,
      fit: entry.result.fit,
      bounds: { min: vec3(entry.result.bounds.min), max: vec3(entry.result.bounds.max) },
      swing: s ? { part: s.part, pivot: s.pivot, degrees: s.degrees, periodS: s.periodS, offsetS: s.offsetS } : null,
    });
  });
  return list;
}

/** The owner's props the window doesn't stand, as props_placed counts them: room-only props (2026-10-28), unknown slots. */
function skippedAroundTheWindow() {
  return (mount.owner.props || []).filter((ref) => !mount.facts.slotOffsets[ref?.slot]).length;
}

function depthText(fit) {
  const parts = [];
  if (fit.shiftM !== 0) parts.push(`${fit.shiftM > 0 ? "forward" : "back"} ${(Math.abs(fit.shiftM) * 100).toFixed(1)} cm`);
  if (fit.scale < 1) parts.push(`shrunk to ${fit.scale.toFixed(2)}`);
  return parts.join(", ") || "as placed";
}

function row(label, entry) {
  const r = entry.result;
  const cells = [h("td", { text: labelText(label) }), h("td", { text: entry.asset }), h("td", { text: `${entry.yawDeg}°` })];
  if (r.state !== "ready") {
    return h("tr", null, cells, h("td", { text: "—" }), h("td", { text: "—" }), h("td", { class: r.state === "loading" ? "muted" : "bad", text: r.note || "loading…" }));
  }
  const fit = r.placement.fit;
  const notes = [];
  if (r.cuts.length) notes.push(`PICO cuts it at the window's ${r.cuts.join(", ")}`);
  if (fit < r.minFit) notes.push(`width fit under ${r.minFit}`);
  if (r.swingMissing) notes.push(`the model has no part named ${r.swingMissing} to swing`);
  const reach = r.swing ? r.swing.reach.filter((wall) => !r.cuts.includes(wall)) : [];
  if (reach.length) notes.push(`its swing reaches past the window's ${reach.join(", ")}`);
  const info = r.swing ? [`swings ±${r.swing.degrees}° in ${r.swing.periodS} s`] : [];
  if (r.effect) info.push(`${r.effect} effect: plays in the app, not drawn here`);
  return h(
    "tr",
    null,
    cells,
    h("td", { class: fit < r.minFit ? "bad" : "", text: fit.toFixed(2) }),
    h("td", { text: depthText(r.fit) }),
    h("td", { class: notes.length ? "bad" : "muted", text: [...notes, ...info].join("; ") || "fits" }),
  );
}

/** A prop's row in Room mode: where it stands (after the app's push away from you), its turn and its height. */
function roomRow(label, entry) {
  const r = entry.result;
  const cells = [h("td", { text: labelText(label) }), h("td", { text: entry.asset })];
  if (r.state !== "ready") {
    return h("tr", null, cells, h("td", { text: "—" }), h("td", { text: "—" }), h("td", { text: "—" }), h("td", { class: r.state === "loading" ? "muted" : "bad", text: r.note || "loading…" }));
  }
  const spot = r.room;
  const notes = [];
  if (r.blocked) notes.push("in the app the screen or the console draws over it: it stands between you and them");
  if (spot.pushed) notes.push(`moved out to keep ${mount.facts.room.userClearanceM} m from you`);
  if (r.swingMissing) notes.push(`the model has no part named ${r.swingMissing} to swing`);
  const info = [entry.slot == null ? "only in the room" : spot.own ? "its own spot" : "its slot's default spot"];
  if (r.swing) info.push(`swings ±${r.swing.degrees}° in ${r.swing.periodS} s`);
  if (r.effect) info.push(`${r.effect} effect: plays in the app, not drawn here`);
  return h(
    "tr",
    null,
    cells,
    h("td", { text: `${spot.x.toFixed(2)}, ${spot.z.toFixed(2)}` }),
    h("td", { text: `${Math.round(spot.yawDeg)}°` }),
    h("td", { text: `${spot.heightM.toFixed(2)} m` }),
    h("td", { class: notes.length ? "bad" : "muted", text: [...notes, ...info].join("; ") }),
  );
}

/** Room mode's note under the table: what the preview shows, and what it can't. */
function roomNote() {
  const { room } = mount.facts;
  return h("p", {
    class: "muted",
    text:
      `In Full Space the story's props stand on your floor at ${room.scale}× their size, where the Room card puts them (x to the right of the screen, ` +
      "z from it toward you). Walls and the ceiling never cut them, but on the headset your real furniture and people hide the parts behind them. " +
      "The window draws over any prop between you and the screen or the console in the app; " +
      "here they're drawn by depth. The window stands where PICO opens it, 1.75 m ahead of you.",
  });
}

/** Around the window: how many of the owner's props stand only in the room (2026-10-28), which Room mode shows. */
function roomOnlyNote() {
  const count = (mount.owner.props || []).filter((ref) => ref && ref.slot == null).length;
  if (!count) return null;
  return h("p", { class: "muted", text: `${count} more prop${count === 1 ? " stands" : "s stand"} only in the room, without a slot here: switch to Room to see ${count === 1 ? "it" : "them"}.` });
}

/** When a story's swinging props move, under the table (the lobby's never do). */
function swingNote() {
  if (mount.screen.kind !== "story" || ![...slots.values()].some((entry) => entry.result.swing)) return null;
  const moments = Array.isArray(mount.owner.swingDuring) ? mount.owner.swingDuring : [];
  const text = moments.length
    ? `In the app they swing during ${momentsText(moments)}. ${swingOn ? "Swinging here now." : "Tick Swing to see it."}`
    : `No moment is ticked under "Swinging props move during", so in the app they hang still. ${swingOn ? "Swinging here anyway." : "Tick Swing to see the motion."}`;
  return h("p", { class: "muted", text });
}

function drawLegend() {
  if (!mount) return;
  const inRoom = roomMode();
  // The slotted props as the slots stand, then the room-only ones in order (Room mode only).
  const roomLabels = [...slots.keys()].filter((label) => !mount.facts.slots.includes(label)).sort((a, b) => Number(a.split("_")[1]) - Number(b.split("_")[1]));
  const labels = [...mount.facts.slots.filter((slot) => slots.has(slot)), ...roomLabels];
  const rows = labels.map((label) => (inRoom ? roomRow : row)(label, slots.get(label)));
  const head = (inRoom ? ["Name", "Prop", "Spot (x, z)", "Yaw", "Height", "Notes"] : ["Slot", "Prop", "Yaw", "Width fit", "Depth", "Notes"]).map((text) => h("th", { text }));
  clear(mount.legend).append(
    rows.length ? h("table", null, h("thead", null, h("tr", null, head)), h("tbody", null, rows)) : h("p", { class: "muted", text: "No props here yet: pick some in the slots." }),
    inRoom ? roomNote() : roomOnlyNote() || "",
    swingNote() || "",
    // The window's log lines; the room's placement logs only its summary (props_placed space=room).
    inRoom ? "" : h("details", { class: "scene-log" }, h("summary", { text: "As the app will log it" }), h("pre", { text: logLines(placed(), skippedAroundTheWindow()).join("\n") })),
  );
}

/** For checks from the browser's console: what the preview placed, its swing, and the lines the app would log. */
function report() {
  if (mount) swinging();
  return {
    screen: mount?.screen,
    mode: roomMode() ? "room" : "window",
    swingOn,
    swingDuring: (mount && mount.owner.swingDuring) || [],
    lines: mount ? logLines(placed(), roomMode() ? 0 : skippedAroundTheWindow()) : [],
    slots: [...slots].map(([label, entry]) => ({
      label,
      slot: entry.slot,
      asset: entry.asset,
      yawDeg: entry.yawDeg,
      state: entry.result.state,
      note: entry.result.note,
      fit: entry.result.fit,
      widthFit: entry.result.placement?.fit,
      cuts: entry.result.cuts,
      swing: entry.result.swing || null,
      swingMissing: entry.result.swingMissing || null,
      effect: entry.result.effect || null,
      room: entry.result.room || null,
      blocked: entry.result.blocked ?? null,
      position: entry.holder ? vec3(entry.holder.position) : null,
      scale: entry.holder?.scale.x ?? null,
      hingeDeg: entry.holder?.userData.rig ? THREE.MathUtils.radToDeg(entry.holder.userData.rig.hinge.rotation.x) : null,
    })),
  };
}
