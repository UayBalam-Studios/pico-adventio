// Where a story's props stand around the user's room (branch room-stage-props, 2026-10-26), for the Stories tab's Room
// card and the 3D preview's Room mode. The app's rules (RoomConfigCore and RoomPlanner in Kotlin; `room` below is the
// page's facts.room, which kotlin_facts reads from them), with the window where PICO opens it: in the window's frame on
// the floor, x meters right of the screen's center line and z meters from the screen plane toward the user, who stands
// at z = room.userDistanceM. No imports, so tests/test_room_math.py runs it in node against the app's own cases.

const EPSILON_M = 0.001;
const HALF_TURN = 180;
const FULL_TURN = 360;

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

/** A prop's spot, and whether it's its own (`room`) or its slot's default; null for a prop in an unknown slot. */
export function spotOf(prop, room) {
  if (!defaultSpot(prop?.slot, 0, room)) return null;
  const own = prop.room;
  if (own && typeof own === "object") return { spot: { x: Number(own.x), z: Number(own.z), yawDeg: Number(own.yawDeg ?? 0) }, own: true };
  return { spot: defaultSpot(prop.slot, prop.yawDeg, room), own: false };
}

/** How far toward the user a spot may stand: room.aheadMarginM ahead of where they stand. */
export function maxForwardM(room) {
  return Math.round((room.userDistanceM - room.aheadMarginM) * 1000) / 1000;
}

/** The screen's and the console's half-width in meters: the window column a prop mustn't stand in front of. */
export function panelHalfWidthM(theater, metersPerDp) {
  return (theater.screenWidthDp / 2) * metersPerDp * theater.scale;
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
 * for a prop in an unknown slot, or with a spot that isn't numbers.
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

/** Whether two placed footprints overlap. */
export function overlaps(a, b) {
  return Math.hypot(a.x - b.x, a.z - b.z) < a.r + b.r - EPSILON_M;
}

/**
 * Each placed prop's warnings ([{slot, x, z, r, pushed}], from roomPlacement): `window` (the window would draw over
 * it), `close` (the app pushes it out from the user) and the slots it `overlaps`. A map slot -> {window, close, overlaps}.
 */
export function warnings(placements, panelHalfWidth, room) {
  const out = {};
  for (const p of placements) out[p.slot] = { window: blocksPanels(p, p.r, panelHalfWidth, room), close: p.pushed, overlaps: [] };
  placements.forEach((a, i) => {
    for (const b of placements.slice(i + 1)) {
      if (!overlaps(a, b)) continue;
      out[a.slot].overlaps.push(b.slot);
      out[b.slot].overlaps.push(a.slot);
    }
  });
  return out;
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
