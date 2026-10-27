// The Stories tab's Room card (branch room-stage-props, 2026-10-26): where a story's props stand around your room
// while it plays in Full Space, seen from above with the screen at the top and you at the bottom. Each prop may have a
// spot of its own (`room`: meters from the window and a turn); one without stands at its slot's default spot, drawn
// dashed. Drag a prop to move it or its handle to turn it, or type the numbers. The placement and the warnings are the
// app's (room_math.js mirrors RoomPlanner); the hard rules come back from validate.py like any other error.
import { api } from "./api.js";
import { fields, h } from "./dom.js";
import { bus, markEdited, state } from "./state.js";
import { facing, maxForwardM, panelHalfWidthM, roomPlacement, rounded, spotErrors, spotOf, warnings, yawToward } from "./room_math.js";

const SVG = "http://www.w3.org/2000/svg";
const U = 100; // SVG units per meter: the plan is drawn in centimetres
const SLOT_ORDER = ["LEFT_OUTER", "RIGHT_OUTER", "LEFT_FLANK", "RIGHT_FLANK", "LEFT_FRONT", "RIGHT_FRONT"];
const NOMINAL = { heightDp: 600, halfWidthFrac: 0.3 }; // a prop the catalog doesn't size (yet), drawn at about a bush's size
const HANDLE_M = 0.24; // how far past its footprint a prop's turning handle sits
const HANDLE_R = 11; // the handle's radius, and the larger circle that catches the pointer
const HANDLE_HIT_R = 24;
const LABEL_GAP = 20;

let listing = null; // a promise of the catalog's sizes (GET /api/props): id -> {heightDp, halfWidthFrac}
let mounted = null; // the card on the page: {refresh}

/** The Room card for story [s] (its fields report under `${base}.props[j].room`). */
export function roomCard(s, base) {
  if (mounted) bus.removeEventListener("edited", mounted.refresh);
  const room = state.facts.room;
  const theater = state.facts.theater;
  const metersPerDp = state.content.scene.metersPerDp;
  const extent = state.content.scene.room;
  const panelHalf = panelHalfWidthM(theater, metersPerDp);
  let sizes = null; // id -> catalog entry, once loaded
  let drag = null; // {slot, kind: "move" | "turn", offset}

  const svg = el("svg", {
    class: "room-plan",
    viewBox: [-extent.halfWidthM, -extent.behindM, 2 * extent.halfWidthM, extent.behindM + extent.frontM].map((v) => v * U).join(" "),
    role: "img",
    "aria-label": "Where the props stand around you, seen from above: the screen at the top, you at the bottom",
  });
  svg.append(fixedLayer(room, extent, panelHalf, theater, metersPerDp));
  const propsLayer = el("g");
  svg.append(propsLayer);
  const status = h("p", { class: "field-hint" });
  const rows = new Map(); // slot -> {row, inputs, def, notes, asset}
  const rowsBox = h("div", { class: "room-rows" });

  const propIn = (slot) => s.props.find((p) => p?.slot === slot);
  const assetOf = (prop) => sizes?.get(prop.asset) || NOMINAL;
  const placements = () => {
    const out = [];
    for (const slot of SLOT_ORDER) {
      const prop = propIn(slot);
      if (!prop) continue;
      const p = roomPlacement(prop, assetOf(prop), metersPerDp, theater.scale, room);
      if (p) out.push({ slot, prop, ...p });
    }
    return out;
  };

  /** Redraws the plan and the rows from the story's props; a field you're typing in keeps what you typed. */
  const draw = () => {
    const placed = placements();
    const warned = warnings(placed, panelHalf, room);
    while (propsLayer.firstChild) propsLayer.firstChild.remove();
    for (const p of placed) propsLayer.append(propShape(p, warned[p.slot]));
    for (const [slot, r] of rows) updateRow(slot, r, placed.find((p) => p.slot === slot), warned[slot]);
  };
  // Every edit redraws it (the Props card's too: an asset or a window yaw moves a default spot).
  const refresh = () => {
    if (svg.isConnected) draw();
  };

  const propShape = (p, warn) => {
    const spot = spotOf(p.prop, room).spot;
    const bad = spotErrors(spot, room).length > 0;
    const warned = warn.window || warn.close || warn.overlaps.length > 0;
    const classes = ["prop", p.own ? "" : "default", bad ? "error" : warned ? "warn" : "", drag?.slot === p.slot ? "dragging" : ""];
    const g = el("g", { class: classes.filter(Boolean).join(" ") });
    const cx = spot.x * U;
    const cy = spot.z * U;
    const r = p.r * U;
    const front = facing(p.yawDeg);
    const tip = (p.r + HANDLE_M) * U;
    if (p.pushed) g.append(el("circle", { class: "pushed", cx: p.x * U, cy: p.z * U, r }));
    const foot = el("circle", { class: "foot", cx, cy, r });
    const arrow = el("line", { class: "facing", x1: cx, y1: cy, x2: cx + front.x * (tip - HANDLE_R), y2: cy + front.z * (tip - HANDLE_R) });
    const handle = el("circle", { class: "handle", cx: cx + front.x * tip, cy: cy + front.z * tip, r: HANDLE_R });
    const hit = el("circle", { class: "handle-hit", cx: cx + front.x * tip, cy: cy + front.z * tip, r: HANDLE_HIT_R });
    // Above the footprint: the handles mostly point toward you, below it.
    const name = el("text", { class: "name", x: cx, y: cy - r - LABEL_GAP * 0.9 });
    name.textContent = p.prop.asset;
    const where = el("text", { class: "slot", x: cx, y: cy - r - LABEL_GAP * 0.2 });
    where.textContent = slotLabel(p.slot);
    const title = el("title");
    title.textContent = `${slotLabel(p.slot)}: ${p.prop.asset}. Drag to move it, drag the round handle to turn it.`;
    g.append(title, foot, arrow, handle, hit, name, where);
    foot.addEventListener("pointerdown", (e) => start(e, p.slot, "move", spot));
    hit.addEventListener("pointerdown", (e) => start(e, p.slot, "turn", spot));
    return g;
  };

  // ---------- dragging ----------

  const worldPoint = (e) => {
    const point = new DOMPoint(e.clientX, e.clientY).matrixTransform(svg.getScreenCTM().inverse());
    return { x: point.x / U, z: point.y / U };
  };

  const start = (e, slot, kind, spot) => {
    if (e.button !== 0) return;
    e.preventDefault();
    const at = worldPoint(e);
    drag = { slot, kind, offset: { x: at.x - spot.x, z: at.z - spot.z } };
    svg.setPointerCapture(e.pointerId);
    rows.get(slot)?.row.classList.add("active");
    refresh();
  };

  svg.addEventListener("pointermove", (e) => {
    if (!drag) return;
    const prop = propIn(drag.slot);
    if (!prop) return;
    const spot = spotOf(prop, room).spot;
    const at = worldPoint(e);
    const next =
      drag.kind === "move"
        ? { x: clamp(at.x - drag.offset.x, -room.maxSideM, room.maxSideM), z: clamp(at.z - drag.offset.z, -room.maxBehindM, maxForwardM(room)), yawDeg: spot.yawDeg }
        : { x: spot.x, z: spot.z, yawDeg: yawToward(spot, at) };
    prop.room = rounded(next);
    markEdited();
  });

  const stop = () => {
    if (!drag) return;
    rows.get(drag.slot)?.row.classList.remove("active");
    drag = null;
    refresh();
  };
  svg.addEventListener("pointerup", stop);
  svg.addEventListener("pointercancel", stop);
  svg.addEventListener("lostpointercapture", stop);

  // ---------- the rows ----------

  for (const slot of SLOT_ORDER) {
    const prop = propIn(slot);
    if (!prop) continue;
    const j = s.props.indexOf(prop);
    const input = (key, step, title) => {
      const box = h("input", { type: "number", step, title });
      box.addEventListener("input", () => edit(slot, key, box.value, false));
      box.addEventListener("change", () => edit(slot, key, box.value, true));
      return box;
    };
    const inputs = {
      x: input("x", "0.05", "Meters right of the screen's center line (negative: to the left)"),
      z: input("z", "0.05", `Meters from the screen toward you (negative: behind it); at most ${maxForwardM(room)}`),
      yawDeg: input("yawDeg", "5", "Degrees: 0 faces you, as the screen does"),
    };
    const def = h("button", {
      type: "button",
      class: "btn small",
      text: "Default",
      title: "Back to the slot's default spot",
      onclick: () => {
        delete prop.room;
        markEdited();
      },
    });
    const notes = h("div", { class: "notes" });
    const error = h("div", { class: "field-error" });
    const warn = h("div", { class: "field-warn" });
    const row = h(
      "div",
      { class: "room-row" },
      h("span", { class: "slot", text: slotLabel(slot) }),
      h("span", { class: "mono", text: prop.asset }),
      h(
        "div",
        { class: "spot" },
        h("label", null, "x", inputs.x),
        h("label", null, "z", inputs.z),
        h("label", null, "Yaw", inputs.yawDeg),
        def,
      ),
      notes,
      error,
      warn,
    );
    const path = `${base}.props[${j}].room`;
    fields.set(path, { wrap: row, error, warn, input: inputs.x });
    for (const key of ["x", "z", "yawDeg"]) fields.set(`${path}.${key}`, { wrap: row, error, warn, input: inputs[key] });
    rows.set(slot, { row, inputs, def, notes, asset: row.children[1] });
    rowsBox.append(row);
  }

  /** A typed number: the spot follows as you type, and is rounded when the field is done. */
  const edit = (slot, key, text, done) => {
    const prop = propIn(slot);
    const value = Number(text);
    if (!prop || text.trim() === "" || !Number.isFinite(value)) return;
    const next = { ...spotOf(prop, room).spot, [key]: value };
    prop.room = done ? rounded(next) : next;
    markEdited();
  };

  const updateRow = (slot, r, p, warn) => {
    const prop = propIn(slot);
    if (!prop) return;
    r.asset.textContent = prop.asset;
    const found = spotOf(prop, room);
    for (const key of ["x", "z", "yawDeg"]) {
      const box = r.inputs[key];
      box.classList.toggle("default", !found.own);
      if (document.activeElement !== box) box.value = Number.isFinite(found.spot[key]) ? String(found.spot[key]) : "";
    }
    r.def.disabled = !found.own;
    const notes = [];
    if (p) notes.push(`${p.heightM.toFixed(2)} m tall`);
    notes.push(found.own ? "its own spot" : "its slot's default spot");
    if (sizes && !sizes.has(prop.asset)) notes.push("not in the catalog: drawn at a nominal size");
    const warned = [];
    if (warn?.window) warned.push("the screen draws over it: it stands between you and the screen or the console");
    if (warn?.close) warned.push(`the app moves it out to keep ${room.userClearanceM} m from you`);
    if (warn?.overlaps.length) warned.push(`overlaps the ${warn.overlaps.map((other) => slotLabel(other).toLowerCase()).join(" and the ")}`);
    r.notes.replaceChildren(notes.join(" · "), ...warned.map((text) => h("div", { class: "warn", text })));
  };

  status.textContent = "Loading the props' sizes…";
  sizesFromCatalog()
    .then((map) => {
      sizes = map;
      status.textContent = "";
      draw();
    })
    .catch((e) => (status.textContent = `The props' sizes didn't load (${e.message}): they're drawn at a nominal size.`));

  mounted = { refresh };
  bus.addEventListener("edited", refresh);
  draw();
  return h(
    "section",
    { class: "card" },
    h("h2", { text: "Room (Full Space): where the props stand around you" }),
    h("p", {
      class: "field-hint",
      text:
        `While the story plays, its props stand on your floor, ${room.scale}× their size around the window, toward the screen and never behind you. ` +
        "Drag a prop to move it, or its round handle to turn it; a dashed prop stands at its slot's default spot until you move it. " +
        "The shaded wedge is where the screen and the console would draw over a prop.",
    }),
    h("div", { class: "room-layout" }, h("div", { class: "room-plan-box" }, svg, status), rowsBox),
    s.props.length ? null : h("p", { class: "muted", text: "No props yet: pick some in the Props card above." }),
  );
}

/** Before the view re-renders: stops the card following edits, and forgets the sizes unless [keep] (Stories again). */
export function releaseRoom(keep) {
  if (mounted) bus.removeEventListener("edited", mounted.refresh);
  mounted = null;
  if (!keep) listing = null;
}

function sizesFromCatalog() {
  listing ??= api.props().then((res) => {
    if (!res.ok) throw new Error(res.body.error || `HTTP ${res.status}`);
    return new Map(res.body.props.map((p) => [p.id, p]));
  });
  listing.catch(() => (listing = null));
  return listing;
}

/** The plan's fixed parts: the floor and its grid, the area spots may use, the window, the wedge it covers, and you. */
function fixedLayer(room, extent, panelHalf, theater, metersPerDp) {
  const g = el("g", { class: "fixed" });
  const left = -extent.halfWidthM * U;
  const top = -extent.behindM * U;
  const width = 2 * extent.halfWidthM * U;
  const height = (extent.behindM + extent.frontM) * U;
  g.append(el("rect", { class: "floor", x: left, y: top, width, height }));
  const steps = (from, to) => {
    const out = [];
    for (let v = Math.ceil(from / extent.gridM) * extent.gridM; v <= to + 1e-9; v += extent.gridM) out.push(Math.round(v * 1000) / 1000);
    return out;
  };
  for (const x of steps(-extent.halfWidthM, extent.halfWidthM)) {
    g.append(el("line", { class: Number.isInteger(x) ? "grid major" : "grid", x1: x * U, y1: top, x2: x * U, y2: top + height }));
  }
  for (const z of steps(-extent.behindM, extent.frontM)) {
    g.append(el("line", { class: Number.isInteger(z) ? "grid major" : "grid", x1: left, y1: z * U, x2: left + width, y2: z * U }));
  }
  const forward = maxForwardM(room);
  g.append(el("rect", { class: "allowed", x: -room.maxSideM * U, y: -room.maxBehindM * U, width: 2 * room.maxSideM * U, height: (room.maxBehindM + forward) * U }));
  // Where a prop would stand between you and the screen or the console, which the window draws over.
  const limit = (panelHalf + room.panelMarginM) * U;
  g.append(el("polygon", { class: "sightline", points: `${-limit},0 ${limit},0 0,${room.userDistanceM * U}` }));
  const windowHalf = (theater.windowWidthDp / 2) * metersPerDp * theater.scale * U;
  g.append(el("line", { class: "window", x1: -windowHalf, y1: 0, x2: windowHalf, y2: 0 }));
  g.append(el("line", { class: "screen", x1: -panelHalf * U, y1: 0, x2: panelHalf * U, y2: 0 }));
  g.append(label("Screen", 0, -14, "middle"));
  g.append(el("line", { class: "ahead", x1: -room.maxSideM * U, y1: forward * U, x2: room.maxSideM * U, y2: forward * U }));
  g.append(label("Props stay ahead of this line", room.maxSideM * U - 6, forward * U - 8, "end"));
  const you = room.userDistanceM * U;
  g.append(el("circle", { class: "clearance", cx: 0, cy: you, r: room.userClearanceM * U }));
  g.append(el("circle", { class: "user", cx: 0, cy: you, r: 15 }));
  g.append(el("polygon", { class: "user", points: `-9,${you - 13} 9,${you - 13} 0,${you - 30}` }));
  g.append(label("You", 0, you + room.userClearanceM * U + 20, "middle"));
  g.append(label(`${extent.gridM} m grid`, left + 10, top + height - 10, "start"));
  return g;
}

function label(text, x, y, anchor) {
  const t = el("text", { class: "label", x, y, "text-anchor": anchor });
  t.textContent = text;
  return t;
}

function el(tag, attrs = {}) {
  const node = document.createElementNS(SVG, tag);
  for (const [key, value] of Object.entries(attrs)) node.setAttribute(key, String(value));
  return node;
}

function slotLabel(slot) {
  const [side, kind] = slot.toLowerCase().split("_");
  return `${side[0].toUpperCase()}${side.slice(1)} ${kind}`;
}

function clamp(v, lo, hi) {
  return Math.min(hi, Math.max(lo, v));
}
