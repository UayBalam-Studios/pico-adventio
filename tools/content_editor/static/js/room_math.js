// Where a story's props stand around the user's room (branch room-stage-props, 2026-10-26), for the Stories tab's Room
// card and the 3D preview's Room mode. The app's rules (RoomConfigCore and RoomPlanner in Kotlin; `room` below is the
// page's facts.room, which kotlin_facts reads from them), with the window where PICO opens it: in the window's frame on
// the floor, x meters right of the screen's center line and z meters from the screen plane toward the user, who stands
// at z = room.userDistanceM. A prop without a slot (2026-10-28) stands only in the room, at its own spot. No imports, so
// tests/test_room_math.py runs it in node against the app's own cases.

const EPSILON_M = 0.001;
const HALF_TURN = 180;
const FULL_TURN = 360;
// Where freeSpot looks for a new prop's spot: rings around the screen's foot, at these angles from the screen's line
// (positive: behind the screen), keeping this gap from the other props.
const FREE_RINGS_M = { from: 1.5, to: 4, step: 0.25 };
const FREE_ANGLES_DEG = [0, 15, -15, 30, -30, 45, -45, 60, 75];
const FREE_GAP_M = 0.1;

/**
 * What the app's logs and the page call a set's prop [index] (PropPlanner.propLabel): its slot, or `ROOM_<k>` for the
 * k-th prop without a slot in the list (a room-only prop), so adding or removing a slotted prop doesn't renumber them.
 */
export function propLabel(props, index) {
  const slot = props[index]?.slot;
  return slot != null ? String(slot) : `ROOM_${props.slice(0, index + 1).filter((p) => p?.slot == null).length}`;
}

/** How the page names a prop by its label: "Left flank", or "Room prop 2" for ROOM_2. */
export function labelText(label) {
  const [first, ...rest] = String(label).toLowerCase().split("_");
  if (first === "room" && rest.length === 1) return `Room prop ${rest[0]}`;
  return [`${first.charAt(0).toUpperCase()}${first.slice(1)}`, ...rest].join(" ");
}

/** A slot's side (−1 left, 1 right) and kind (FLANK, OUTER or FRONT), from its name; null for an unknown name. */
export function slotKind(slot) {
  const [side, kind, ...rest] = String(slot).split("_");
  if ((side !== "LEFT" && side !== "RIGHT") || rest.length) return null;
  return { side: side === "LEFT" ? -1 : 1, kind };
}

/** Where a prop without a spot of its own stands: its slot's default spot (a left slot mirrored), turned by its window yaw. */
export function defaultSpot(slot, yawDeg, room) {
  const k = slotKind(slot);
  const spot = k && room.spots[k.kind];
  if (!spot) return null;
  return { x: k.side * spot[0], z: spot[1], yawDeg: Number(yawDeg) || 0 };
}

/**
 * A prop's spot, and whether it's its own (`room`) or its slot's default (RoomPlanner.spotOf). A room-only prop (no
 * slot) has only its own; null for one without a spot, or for a prop in an unknown slot.
 */
export function spotOf(prop, room) {
  const own = prop?.room && typeof prop.room === "object" ? { x: Number(prop.room.x), z: Number(prop.room.z), yawDeg: Number(prop.room.yawDeg ?? 0) } : null;
  if (prop?.slot == null) return own && { spot: own, own: true };
  if (!defaultSpot(prop.slot, 0, room)) return null;
  return own ? { spot: own, own: true } : { spot: defaultSpot(prop.slot, prop.yawDeg, room), own: false };
}

/** How far toward the user a spot may stand: room.aheadMarginM ahead of where they stand. */
export function maxForwardM(room) {
  return Math.round((room.userDistanceM - room.aheadMarginM) * 1000) / 1000;
}

/**
 * The screen's half-width in meters at its largest size (the console is narrower): the window column a prop mustn't stand
 * in front of, whichever Screen size the user picks (2026-11-07).
 */
export function panelHalfWidthM(theater, metersPerDp) {
  const widest = Math.max(theater.screenWidthDp, ...Object.values(theater.screenSizes || {}).map((s) => s.widthDp));
  return (widest / 2) * metersPerDp * theater.scale;
}

/** How tall a catalog prop stands in the room, in meters: its height at the window's meters per dp and scale, times the room size. */
export function heightM(asset, metersPerDp, theaterScale, room) {
  return Number(asset.heightDp) * metersPerDp * theaterScale * room.scale;
}

/** The app's rules for a spot (ContentValidator.roomSpot), as [field, message] pairs; none for a spot that passes. */
export function spotErrors(spot, room) {
  const bad = ["x", "z", "yawDeg"].filter((key) => !Number.isFinite(spot[key]));
  if (bad.length) return bad.map((key) => [key, "must be a number"]);
  const out = [];
  if (Math.abs(spot.x) > room.maxSideM) out.push(["x", `at most ${room.maxSideM} m to either side of the screen`]);
  if (spot.z < -room.maxBehindM) out.push(["z", `at most ${room.maxBehindM} m behind the screen`]);
  if (spot.z > maxForwardM(room)) out.push(["z", `must stay ahead of you: at most ${maxForwardM(room)} m in front of the screen`]);
  return out;
}

/** A yaw in (−180, 180], as the app keeps it. */
export function normalizedYaw(deg) {
  const d = deg % FULL_TURN;
  return d > HALF_TURN ? d - FULL_TURN : d <= -HALF_TURN ? d + FULL_TURN : d;
}

/**
 * Where the app stands [prop] (RoomPlanner.plan with the window where PICO opens it): at its spot, no nearer the user
 * than room.aheadMarginM ahead of them, then pushed straight out from their feet to keep the user clearance. Its size
 * is its height (the models are 1.0 unit tall) and its footprint the radius its halfWidthFrac covers at any yaw. Null
 * for a prop in an unknown slot, without a slot or a spot, or with a spot that isn't numbers.
 */
export function roomPlacement(prop, asset, metersPerDp, theaterScale, room) {
  const found = spotOf(prop, room);
  if (!found || spotErrors(found.spot, room).some(([, message]) => message === "must be a number")) return null;
  const height = heightM(asset, metersPerDp, theaterScale, room);
  const r = Number(asset.halfWidthFrac) * height;
  const ahead = { x: found.spot.x, z: Math.min(found.spot.z, maxForwardM(room)) };
  const at = keepClear(ahead, r, room);
  return { x: at.x, z: at.z, yawDeg: normalizedYaw(found.spot.yawDeg), heightM: height, r, own: found.own, pushed: at !== ahead };
}

/** Moves [spot] straight away from the user's feet until a footprint of radius [r] keeps the user clearance. */
function keepClear(spot, r, room) {
  const dx = spot.x;
  const dz = spot.z - room.userDistanceM;
  const distance = Math.hypot(dx, dz);
  const needed = room.userClearanceM + r;
  if (distance >= needed) return spot;
  const [ux, uz] = distance > EPSILON_M ? [dx / distance, dz / distance] : [0, -1];
  return { x: ux * needed, z: room.userDistanceM + uz * needed };
}

/**
 * Whether the window would draw over a prop of footprint radius [r] standing at [at] (RoomPlanner.blocksPanels). The
 * window draws over room content even when it's nearer, so a prop mustn't stand between the user and the screen or
 * the console: the window's middle column, [panelHalfWidth] each side of its center line. The footprint's part in
 * front of the window plane is projected from the user onto the plane.
 */
export function blocksPanels(at, r, panelHalfWidth, room) {
  const userDepth = room.userDistanceM;
  const near = Math.min(at.z + r, userDepth - EPSILON_M);
  const far = Math.max(at.z - r, 0);
  if (near <= far) return false;
  const projected = [at.x - r, at.x + r].flatMap((x) => [far, near].map((d) => (x * userDepth) / (userDepth - d)));
  const limit = panelHalfWidth + room.panelMarginM;
  return Math.min(...projected) < limit && Math.max(...projected) > -limit;
}

/**
 * Whether any of a footprint of radius [r] at [at], seen from the user, falls in the window's middle column: in front of
 * the window plane the window draws over it (blocksPanels), behind the plane the screen or the console hides it.
 */
export function inPanelColumn(at, r, panelHalfWidth, room) {
  const userDepth = room.userDistanceM;
  const near = Math.min(at.z + r, userDepth - EPSILON_M);
  const far = at.z - r;
  if (near <= far) return false;
  const projected = [at.x - r, at.x + r].flatMap((x) => [far, near].map((d) => (x * userDepth) / (userDepth - d)));
  const limit = panelHalfWidth + room.panelMarginM;
  return Math.min(...projected) < limit && Math.max(...projected) > -limit;
}

/** Whether two placed footprints overlap. */
export function overlaps(a, b) {
  return Math.hypot(a.x - b.x, a.z - b.z) < a.r + b.r - EPSILON_M;
}

/**
 * Each placed prop's warnings ([{label, x, z, r, pushed}], from roomPlacement): `window` (the window would draw over
 * it), `close` (the app pushes it out from the user) and the labels of the props it `overlaps`. A map label -> {window,
 * close, overlaps}.
 */
export function warnings(placements, panelHalfWidth, room) {
  const out = {};
  for (const p of placements) out[p.label] = { window: blocksPanels(p, p.r, panelHalfWidth, room), close: p.pushed, overlaps: [] };
  placements.forEach((a, i) => {
    for (const b of placements.slice(i + 1)) {
      if (!overlaps(a, b)) continue;
      out[a.label].overlaps.push(b.label);
      out[b.label].overlaps.push(a.label);
    }
  });
  return out;
}

/**
 * A spot for a new room-only prop of footprint radius [r] (the Room card's + Add prop), clear of the props already
 * standing ([placed]: {x, z, r}, where they stand). It tries rings around the screen's foot, FREE_RINGS_M from the
 * nearest out, at FREE_ANGLES_DEG from the screen's line (beside it first, then behind and ahead), on the side with
 * fewer props first. It takes the first spot that keeps the spot rules, stays out of the window's middle column, needs
 * no push away from the user and keeps FREE_GAP_M from every prop; failing that, the one farthest from its nearest
 * prop. Rounded as the page writes spots, turned as the screen is (yaw 0).
 */
export function freeSpot(placed, r, panelHalfWidth, room) {
  const left = placed.filter((p) => p.x < 0).length;
  const sides = left <= placed.length - left ? [-1, 1] : [1, -1];
  let best = null;
  for (let ring = FREE_RINGS_M.from; ring <= FREE_RINGS_M.to + EPSILON_M; ring += FREE_RINGS_M.step) {
    for (const angle of FREE_ANGLES_DEG) {
      const t = (angle * Math.PI) / HALF_TURN;
      for (const side of sides) {
        const spot = rounded({ x: side * ring * Math.cos(t), z: -ring * Math.sin(t), yawDeg: 0 });
        if (spotErrors(spot, room).length || inPanelColumn(spot, r, panelHalfWidth, room)) continue;
        if (Math.hypot(spot.x, spot.z - room.userDistanceM) < room.userClearanceM + r) continue;
        const gap = Math.min(Infinity, ...placed.map((p) => Math.hypot(p.x - spot.x, p.z - spot.z) - p.r - r));
        if (gap >= FREE_GAP_M) return spot;
        if (!best || gap > best.gap + EPSILON_M) best = { spot, gap };
      }
    }
  }
  return best.spot;
}

/** The front's direction for a yaw, as (x, z): +z (toward the user) at 0, turning counterclockwise seen from above. */
export function facing(yawDeg) {
  const t = (yawDeg * Math.PI) / HALF_TURN;
  return { x: Math.sin(t), z: Math.cos(t) };
}

/** The yaw that points a prop's front from [from] toward [to] (its handle, dragged in the top-down view). */
export function yawToward(from, to) {
  return (Math.atan2(to.x - from.x, to.z - from.z) * HALF_TURN) / Math.PI;
}

/** A spot as the editor writes it: x and z to the centimetre, the yaw to the degree in (−180, 180]. */
export function rounded(spot) {
  const cm = (v) => Math.round(v * 100) / 100 || 0;
  return { x: cm(spot.x), z: cm(spot.z), yawDeg: normalizedYaw(Math.round(spot.yawDeg)) || 0 };
}
