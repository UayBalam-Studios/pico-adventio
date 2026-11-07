// The 3D preview's placement math, a mirror of the app's PropPlanner.kt (FR-24, and the depth fit of 2026-10-21),
// of props.py's fit and of a swinging part's hinge and motion (Swing.kt and PropRenderer, 2026-10-22). It has no
// imports, so tests/test_scene_math.py runs it in node against the app's own cases.
//
// Meters are the app's SpatialView meters: the origin at the window's centre, +x right, +y up, +z toward the viewer,
// and z = 0 on the window plane. x and y scale with k = metersPerDp × SCALE; z values never do.

/**
 * [theater] laid out for screen size [size] (TheaterLayout.kt, 2026-11-07), as kotlin_facts.theater_for does: the screen
 * centered across the window, the console under it after the gap (up to its cap where the window has the room), the two
 * centered top to bottom. The page's facts hold the default size's layout.
 */
export function theaterFor(theater, size) {
  const { widthDp, heightDp } = theater.screenSizes[size];
  const windowH = theater.windowHeightDp;
  const consoleHeightDp = Math.min(theater.consoleMaxHeightDp, windowH - heightDp - theater.consoleGapDp);
  const top = (windowH - (heightDp + theater.consoleGapDp + consoleHeightDp)) / 2;
  return {
    ...theater,
    screenSize: size,
    screenWidthDp: widthDp,
    screenHeightDp: heightDp,
    consoleHeightDp,
    screenCenterYDp: windowH / 2 - top - heightDp / 2,
    groundLineYDp: windowH / 2 - top - heightDp,
    frontFallbackDxDp: widthDp / 2 + theater.frontFallbackFromEdgeDp,
  };
}

/** Each slot's {dxDp, zM} for [theater]'s screen size (TheaterLayout.slotDxDp, kotlin_facts.slot_offsets_for). */
export function slotOffsetsFor(theater) {
  const edge = theater.screenWidthDp / 2;
  const distance = {
    FLANK: edge + theater.flankFromEdgeDp,
    FRONT: edge + theater.frontFromEdgeDp,
    OUTER: Math.max(theater.windowWidthDp / 2 - theater.outerFromWindowEdgeDp, edge + theater.outerMinFromEdgeDp),
  };
  return Object.fromEntries(Object.entries(theater.slotSpecs).map(([name, s]) => [name, { dxDp: s.side * distance[s.kind], zM: s.zM }]));
}

/** dx (dp) and z (m) of a slot under the shipped probe answers (PropPlanner.slotOffset); null for an unknown slot. */
export function slotOffset(slot, theater, offsets) {
  const base = offsets[slot];
  if (!base) return null;
  const { dxDp, zM } = base;
  if (theater.frontAllowed) {
    const outer = slot === "LEFT_OUTER" || slot === "RIGHT_OUTER";
    return { dxDp, zM: outer && !theater.behindAllowed ? theater.outerFallbackZM : zM };
  }
  if (slot === "LEFT_FLANK" || slot === "RIGHT_FLANK") return { dxDp, zM: theater.behindZM };
  if (slot === "LEFT_FRONT") return { dxDp: -theater.frontFallbackDxDp, zM: theater.behindZM };
  if (slot === "RIGHT_FRONT") return { dxDp: theater.frontFallbackDxDp, zM: theater.behindZM };
  return { dxDp, zM };
}

/** FR-24's width fit: how much a prop shrinks so its half-width stays inside the window, 1 at most. */
export function widthFit(dxDp, heightDp, halfWidthFrac, theater) {
  const room = theater.windowWidthDp / 2 - theater.edgeMarginDp - Math.abs(dxDp);
  const width = halfWidthFrac * heightDp;
  return width <= 0 ? 1 : Math.min(1, room / width);
}

/**
 * Where a prop reference ({asset, slot, yawDeg}) stands before the depth fit (PropPlanner.plan): its pivot (bottom
 * centre) on the ground line, its yaw and its scale (the model is 1.0 unit tall). Null when the slot or asset is unknown.
 */
export function placement(ref, asset, theater, offsets, metersPerDp) {
  const offset = slotOffset(ref.slot, theater, offsets);
  if (!offset || !asset) return null;
  const k = metersPerDp * theater.scale;
  const fit = widthFit(offset.dxDp, asset.heightDp, asset.halfWidthFrac, theater);
  return {
    assetId: asset.id,
    slot: ref.slot,
    position: { x: offset.dxDp * k, y: theater.groundLineYDp * k, z: offset.zM },
    yawDeg: Number(ref.yawDeg) || 0,
    scale: ((asset.heightDp * k) / theater.nominalHeightM) * fit,
    fit,
  };
}

/** The window's box, which PICO clips 3D content to: x and y from the window's size, z from its plane to its depth. */
export function boxDepthM(theater, metersPerDp) {
  return theater.windowDepthDp * metersPerDp;
}

/**
 * PropPlanner.depthFit: keeps a placed prop, whose bounds run from [backZ] to [frontZ] around its pivot at [pivotZ],
 * inside the box from the plane to [depthM]. It moves the prop forward or back, and shrinks it about its pivot only
 * when it's deeper than the box. Nothing changes while content behind the plane shows (behindAllowed).
 */
export function depthFit(pivotZ, backZ, frontZ, depthM, theater) {
  if (theater.behindAllowed) return { shiftM: 0, scale: 1 };
  const near = theater.planeClearanceM;
  const far = depthM - theater.planeClearanceM;
  const extent = frontZ - backZ;
  const scale = extent > far - near ? (far - near) / extent : 1;
  const back = pivotZ + (backZ - pivotZ) * scale;
  const front = pivotZ + (frontZ - pivotZ) * scale;
  const shiftM = back < near ? near - back : front > far ? far - front : 0;
  return { shiftM, scale };
}

/**
 * The window in meters (AdventioWindow.kt): the box, the screen region with its video panel, and the console centered
 * below it after the gap, consoleWidthDp wide and [consoleDp] tall (it follows its text in the app, up to consoleHeightDp). A story of [genre] takes its
 * UI theme's corners (UiTheme.forStory, 2026-10-23); the lobby and any genre without a theme keep the lobby's.
 */
export function windowLayout(theater, metersPerDp, consoleDp, genre = null) {
  const k = metersPerDp * theater.scale;
  const theme = (genre && theater.themeCorners?.[genre]) || null;
  const screenBottomDp = theater.screenCenterYDp - theater.screenHeightDp / 2;
  const consoleHeightDp = Math.min(consoleDp, theater.consoleHeightDp);
  return {
    halfWidthM: (theater.windowWidthDp / 2) * k,
    halfHeightM: (theater.windowHeightDp / 2) * k,
    depthM: boxDepthM(theater, metersPerDp),
    groundY: theater.groundLineYDp * k,
    screen: {
      centerY: theater.screenCenterYDp * k,
      width: theater.screenWidthDp * k,
      height: theater.screenHeightDp * k,
      corner: (theme ? theme.screenDp : theater.videoCornerDp) * k,
      z: theater.videoPlaneZM,
    },
    console: {
      top: (screenBottomDp - theater.consoleGapDp) * k,
      width: theater.consoleWidthDp * k,
      height: consoleHeightDp * k,
      corner: (theme ? theme.consoleDp : theater.consoleCornerDp) * k,
    },
  };
}

/** A swinging part's hinge (SwingControl.pivot): the top centre of its bounds, in its parent's frame. */
export function swingPivot(min, max) {
  return { x: (min.x + max.x) / 2, y: max.y, z: (min.z + max.z) / 2 };
}

/**
 * How far into its first sweep (half of [periodS]) a set's [index]th swinging part starts, in seconds
 * (SwingControl.offsetS): each one [step] of a sweep after the one before, so two bells don't swing in step.
 */
export function swingOffsetS(index, periodS, step) {
  return ((index * step) % 1) * (periodS / 2);
}

/**
 * A swinging part's angle about x in degrees, [t] seconds after it started (PropRenderer's tween: from -degrees to
 * +degrees in half of [periodS], eased in and out, then back, starting [offsetS] into the first sweep). PICO doesn't
 * document its EASE_INOUT curve, so this eases with a cosine: the same ends, a close middle.
 */
export function swingAngle(t, degrees, periodS, offsetS = 0) {
  return -degrees * Math.cos((2 * Math.PI * (t + offsetS)) / periodS);
}

const f2 = (value) => value.toFixed(2);
const f3 = (value) => value.toFixed(3);
const vec = (v) => `${f3(v.x)},${f3(v.y)},${f3(v.z)}`;

/**
 * The lines the app would log for a placed set, in its format (PropRenderer: prop_depth_fit when a prop moved or shrank,
 * then prop_bounds, then prop_swing_rig for a swinging part; props_placed last, with the [skipped] props the window
 * doesn't stand). [placed] is [{assetId, slot, fit: {shiftM, scale}, bounds: {min, max}, swing?: {part, pivot, degrees,
 * periodS, offsetS}}], where slot is the prop's label as the app logs it (its slot, or ROOM_<k>).
 */
export function logLines(placed, skipped = 0) {
  const lines = [];
  let moved = 0;
  for (const p of placed) {
    if (p.fit && (p.fit.shiftM !== 0 || p.fit.scale !== 1)) {
      moved += 1;
      lines.push(`prop_depth_fit asset=${p.assetId} slot=${p.slot} dz=${f3(p.fit.shiftM)} scale=${f3(p.fit.scale)}`);
    }
    if (p.bounds) lines.push(`prop_bounds asset=${p.assetId} slot=${p.slot} min=${vec(p.bounds.min)} max=${vec(p.bounds.max)}`);
    const s = p.swing;
    if (s) {
      lines.push(
        `prop_swing_rig asset=${p.assetId} slot=${p.slot} part=${s.part} pivot=${vec(s.pivot)} degrees=${f2(s.degrees)} ` +
          `period_s=${f2(s.periodS)} offset_s=${f2(s.offsetS)} moved=0.0000`,
      );
    }
  }
  lines.push(`props_placed count=${placed.length} skipped=${skipped} moved=${moved}`);
  return lines;
}
