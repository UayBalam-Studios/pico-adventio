// The Stories tab's Room card (branch room-stage-props, 2026-10-26): where a story's props stand around your room
// while it plays in Full Space, seen from above with the screen at the top and you at the bottom. Each prop may have a
// spot of its own (`room`: meters from the window and a turn); one without stands at its slot's default spot, drawn
// dashed. + Add prop (2026-10-28) stands more props only in the room: no slot, a spot of their own, up to the story's
// cap in all. Drag a prop to move it or its handle to turn it, or type the numbers. The placement and the warnings are
// the app's (room_math.js mirrors RoomPlanner); the hard rules come back from validate.py like any other error.
import { api } from "./api.js";
import { fields, h } from "./dom.js";
import { bus, markEdited, markStructure, state } from "./state.js";
import {
  facing,
  freeSpot,
  heightM,
  labelText,
  maxForwardM,
  panelHalfWidthM,
  propLabel,
  roomPlacement,
  rounded,
  spotErrors,
  spotOf,
  warnings,
  yawToward,
} from "./room_math.js";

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
  const max = state.facts.maxStoryProps;
  let sizes = null; // id -> catalog entry, once loaded
  let drag = null; // {label, kind: "move" | "turn", offset}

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
  const rows = new Map(); // label -> {row, inputs, action, notes, model, roomOnly}
  const rowsBox = h("div", { class: "room-rows" });

  // A prop by its label: its slot, or ROOM_<k> for the k-th prop without one (as the app logs them).
  const propIn = (label) => s.props.find((_, i) => propLabel(s.props, i) === label);
  const assetOf = (prop) => sizes?.get(prop.asset) || NOMINAL;
  /** The labels in the card's order: the slotted props as the slots stand, then the room-only props in the story's order. */
  const order = () => {
    const labels = s.props.map((_, i) => propLabel(s.props, i));
    return [...SLOT_ORDER.filter((slot) => labels.includes(slot)), ...labels.filter((label, i) => s.props[i] && s.props[i].slot == null)];
  };
  const placements = () => {
    const out = [];
    for (const label of order()) {
      const prop = propIn(label);
      const p = roomPlacement(prop, assetOf(prop), metersPerDp, theater.scale, room);
      if (p) out.push({ label, prop, ...p });
    }
    return out;
  };

  /** Redraws the plan and the rows from the story's props; a field you're typing in keeps what you typed. */
  const draw = () => {
    const placed = placements();
    const warned = warnings(placed, panelHalf, room);
    while (propsLayer.firstChild) propsLayer.firstChild.remove();
    for (const p of placed) propsLayer.append(propShape(p, warned[p.label]));
    for (const [label, r] of rows) updateRow(label, r, placed.find((p) => p.label === label), warned[label]);
    updateAdd();
  };
  // Every edit redraws it (the Props card's too: an asset or a window yaw moves a default spot).
  const refresh = () => {
    if (svg.isConnected) draw();
  };

  const propShape = (p, warn) => {
    const spot = spotOf(p.prop, room).spot;
    const bad = spotErrors(spot, room).length > 0;
    const warned = warn.window || warn.close || warn.overlaps.length > 0;
    const classes = ["prop", p.own ? "" : "default", bad ? "error" : warned ? "warn" : "", drag?.label === p.label ? "dragging" : ""];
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
    where.textContent = labelText(p.label);
    const title = el("title");
    title.textContent = `${labelText(p.label)}: ${p.prop.asset}. Drag to move it, drag the round handle to turn it.`;
    g.append(title, foot, arrow, handle, hit, name, where);
    foot.addEventListener("pointerdown", (e) => start(e, p.label, "move", spot));
    hit.addEventListener("pointerdown", (e) => start(e, p.label, "turn", spot));
    return g;
  };

  // ---------- dragging ----------

  const worldPoint = (e) => {
    const point = new DOMPoint(e.clientX, e.clientY).matrixTransform(svg.getScreenCTM().inverse());
    return { x: point.x / U, z: point.y / U };
  };

  const start = (e, label, kind, spot) => {
    if (e.button !== 0) return;
    e.preventDefault();
    const at = worldPoint(e);
    drag = { label, kind, offset: { x: at.x - spot.x, z: at.z - spot.z } };
    svg.setPointerCapture(e.pointerId);
    rows.get(label)?.row.classList.add("active");
    refresh();
  };

  svg.addEventListener("pointermove", (e) => {
    if (!drag) return;
    const prop = propIn(drag.label);
    const spot = prop && spotOf(prop, room)?.spot;
    if (!spot) return;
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
    rows.get(drag.label)?.row.classList.remove("active");
    drag = null;
    refresh();
  };
  svg.addEventListener("pointerup", stop);
  svg.addEventListener("pointercancel", stop);
  svg.addEventListener("lostpointercapture", stop);

  // ---------- the rows ----------

  // ---------- adding ----------

  // + Add prop: a room-only prop of the picked model at a free spot beside the others (freeSpot), up to the story's cap.
  const addModel = assetSelect(state.catalogIds[0] ?? "", () => updateAdd());
  const add = h("button", {
    type: "button",
    class: "btn small",
    text: "+ Add prop",
    title: "Stands another prop, only in the room, at a free spot; then move it where you want it",
    onclick: () => {
      if (add.disabled) return;
      const size = assetOf({ asset: addModel.value });
      const r = Number(size.halfWidthFrac) * heightM(size, metersPerDp, theater.scale, room);
      s.props.push({ asset: addModel.value, room: freeSpot(placements(), r, panelHalf, room) });
      markStructure();
    },
  });
  const count = h("span", { class: "field-hint" });
  const updateAdd = () => {
    const slotted = s.props.filter((p) => p?.slot != null).length;
    count.textContent = `${s.props.length} of ${max} props: ${slotted} in window slots, ${s.props.length - slotted} only in the room`;
    add.disabled = !sizes || !addModel.value || s.props.length >= max;
    add.title = s.props.length >= max ? `This story has ${max} props, the most it can have` : !sizes ? "Waiting for the props' sizes" : "Stands another prop, only in the room, at a free spot; then move it where you want it";
  };
  rowsBox.append(h("div", { class: "room-add" }, addModel, add, count));

  // ---------- the rows ----------

  for (const label of order()) {
    const prop = propIn(label);
    const j = s.props.indexOf(prop);
    const roomOnly = prop.slot == null;
    const input = (key, step, title) => {
      const box = h("input", { type: "number", step, title });
      box.addEventListener("input", () => edit(label, key, box.value, false));
      box.addEventListener("change", () => edit(label, key, box.value, true));
      return box;
    };
    const inputs = {
      x: input("x", "0.05", "Meters right of the screen's center line (negative: to the left)"),
      z: input("z", "0.05", `Meters from the screen toward you (negative: behind it); at most ${maxForwardM(room)}`),
      yawDeg: input("yawDeg", "5", "Degrees: 0 faces you, as the screen does"),
    };
    // A slotted prop can go back to its slot's default spot; a room-only prop has no other place, so it can only go.
    const action = roomOnly
      ? h("button", {
          type: "button",
          class: "btn small danger",
          text: "Remove",
          title: "Takes this prop out of the story",
          onclick: () => {
            s.props.splice(s.props.indexOf(prop), 1);
            markStructure();
          },
        })
      : h("button", {
          type: "button",
          class: "btn small",
          text: "Default",
          title: "Back to the slot's default spot",
          onclick: () => {
            delete prop.room;
            markEdited();
          },
        });
    // A slotted prop's model is picked in the Props card; a room-only prop's here.
    const model = roomOnly
      ? assetSelect(prop.asset, (value) => {
          prop.asset = value;
          markEdited();
        })
      : h("span", { class: "mono", text: prop.asset });
    const notes = h("div", { class: "notes" });
    const error = h("div", { class: "field-error" });
    const warn = h("div", { class: "field-warn" });
    const row = h(
      "div",
      { class: "room-row" },
      h("span", { class: "slot", text: labelText(label) }),
      model,
      h(
        "div",
        { class: "spot" },
        h("label", null, "x", inputs.x),
        h("label", null, "z", inputs.z),
        h("label", null, "Yaw", inputs.yawDeg),
        action,
      ),
      notes,
      error,
      warn,
    );
    const path = `${base}.props[${j}]`;
    fields.set(`${path}.room`, { wrap: row, error, warn, input: inputs.x });
    for (const key of ["x", "z", "yawDeg"]) fields.set(`${path}.room.${key}`, { wrap: row, error, warn, input: inputs[key] });
    if (roomOnly) fields.set(`${path}.asset`, { wrap: row, error, warn, input: model });
    rows.set(label, { row, inputs, action, notes, model, roomOnly });
    rowsBox.append(row);
  }

  /** A typed number: the spot follows as you type, and is rounded when the field is done. */
  const edit = (label, key, text, done) => {
    const prop = propIn(label);
    const value = Number(text);
    if (!prop || text.trim() === "" || !Number.isFinite(value)) return;
    const next = { x: 0, z: 0, yawDeg: 0, ...spotOf(prop, room)?.spot, [key]: value };
    prop.room = done ? rounded(next) : next;
    markEdited();
  };

  const updateRow = (label, r, p, warn) => {
    const prop = propIn(label);
    if (!prop) return;
    if (!r.roomOnly) r.model.textContent = prop.asset;
    else if (document.activeElement !== r.model) r.model.value = prop.asset;
    const found = spotOf(prop, room);
    for (const key of ["x", "z", "yawDeg"]) {
      const box = r.inputs[key];
      box.classList.toggle("default", found?.own === false);
      if (document.activeElement !== box) box.value = Number.isFinite(found?.spot[key]) ? String(found.spot[key]) : "";
    }
    if (!r.roomOnly) r.action.disabled = !found?.own;
    const notes = [];
    if (p) notes.push(`${p.heightM.toFixed(2)} m tall`);
    notes.push(r.roomOnly ? "only in the room" : found?.own ? "its own spot" : "its slot's default spot");
    if (sizes && !sizes.has(prop.asset)) notes.push("not in the catalog: drawn at a nominal size");
    const warned = [];
    if (warn?.window) warned.push("the screen draws over it: it stands between you and the screen or the console");
    if (warn?.close) warned.push(`the app moves it out to keep ${room.userClearanceM} m from you`);
    if (warn?.overlaps.length) warned.push(`overlaps the ${warn.overlaps.map((other) => labelText(other).toLowerCase()).join(" and the ")}`);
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
        `+ Add prop stands more props only in the room, up to ${max} in all: around the window there are only the six slots. ` +
        "The shaded wedge is where the screen and the console would draw over a prop.",
    }),
    h("div", { class: "room-layout" }, h("div", { class: "room-plan-box" }, svg, status), rowsBox),
    s.props.length ? null : h("p", { class: "muted", text: "No props yet: pick some in the Props card above, or add one here." }),
  );
}

/** A catalog model picker showing [value]; [onPick] gets the new id. */
function assetSelect(value, onPick) {
  const select = h("select", { title: "The prop's model" }, state.catalogIds.map((id) => h("option", { value: id, text: id })));
  select.value = value;
  select.addEventListener("change", () => onPick(select.value));
  return select;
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

function clamp(v, lo, hi) {
  return Math.min(hi, Math.max(lo, v));
}
