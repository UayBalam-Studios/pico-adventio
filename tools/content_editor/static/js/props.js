// The Props tab (PRD §6.6, FR-24): the prop catalog and its models. The app loads props/<id>.glb when it's there and
// the PH_ placeholder otherwise, scaled as if the model were 1.0 unit tall with its pivot at the bottom center. An
// uploaded .glb is fitted to that on the server (only its root changes), measured, and previewed in 3D before it's
// applied. A part of the model can swing (2026-10-22), during the moments each story picks. A prop can carry a Spatial
// Editor particle effect (2026-10-26), which this page can't draw, and props can share a model file. A prop's screens
// can be a display (2026-11-09): a material of its model that the app swaps for a Spatial Editor shader graph. Catalog
// changes apply at once, not with Save; a replaced model goes to .content-editor/trash.
import { api, assetUrl, stagedUrl } from "./api.js";
import { clear, dialog, formatBytes, h, modal, pick, toast } from "./dom.js";
import { state } from "./state.js";

const GLB = ".glb,model/gltf-binary";
let side = null;
let content = null;
let viewer = null;

async function makeViewer(container) {
  try {
    const { createViewer } = await import("./viewer.js");
    return createViewer(container);
  } catch (e) {
    container.append(h("p", { class: "field-hint", text: `The 3D view can't start in this browser (${e.message}).` }));
    return null;
  }
}

/** Stops the 3D view when the tab is left (a WebGL context per view is a scarce resource). */
export function disposePropsView() {
  viewer?.dispose();
  viewer = null;
}

export function renderProps(view) {
  side = h("aside", { class: "sidebar" });
  content = h("div", { class: "content" }, h("p", { class: "empty", text: "Loading props…" }));
  // Dropping a .glb on the pane replaces the shown prop's model.
  content.addEventListener("dragover", (e) => {
    e.preventDefault();
    content.classList.add("dragover");
  });
  content.addEventListener("dragleave", () => content.classList.remove("dragover"));
  content.addEventListener("drop", (e) => {
    e.preventDefault();
    content.classList.remove("dragover");
    const file = e.dataTransfer.files[0];
    const prop = state.props && selected();
    if (file && prop) uploadModel(prop, file);
  });
  view.append(side, content);
  refresh();
}

async function refresh() {
  const res = await api.props();
  if (!res.ok) {
    clear(content).append(h("p", { class: "empty", text: `Couldn't list the props: ${res.body.error}` }));
    return;
  }
  apply(res.body);
  if (!document.body.contains(content)) return;
  draw();
}

function apply(listing) {
  state.props = listing;
  state.catalogIds = listing.catalogIds;
}

function selected() {
  const list = state.props.props;
  return list.find((p) => p.id === state.propFocus) || list[0] || null;
}

function usesBadge(prop) {
  if (prop.uses === "final") return h("span", { class: "badge ok", text: "final" });
  if (prop.uses === "placeholder") return h("span", { class: "badge warn", text: "placeholder" });
  return h("span", { class: "badge error", text: "no model" });
}

function draw() {
  disposePropsView();
  const data = state.props;
  const prop = selected();
  clear(side).append(
    h("button", { type: "button", class: "btn primary small", text: "+ New prop", onclick: () => pick(GLB, (f) => uploadModel(null, f)) }),
    h("div", { class: "group-title", text: "Catalog" }),
  );
  for (const p of data.props) {
    side.append(
      h(
        "button",
        {
          type: "button",
          class: `list-item ${p === prop ? "active" : ""}`,
          onclick: () => {
            state.propFocus = p.id;
            import("./app.js").then((app) => app.renderView());
          },
        },
        h("div", null, p.id, usesBadge(p), p.errors.length ? h("span", { class: "badge error", text: `${p.errors.length} to fix` }) : null),
        h("div", { class: "sub", text: `${p.heightDp} dp · ${p.placements.length} placement${p.placements.length === 1 ? "" : "s"}` }),
      ),
    );
  }
  side.append(h("div", { class: "group-title", text: "Triangles per story" }));
  for (const s of [...data.stories, ...(data.lobby ? [data.lobby] : [])]) {
    side.append(h("div", { class: `story-tri ${s.over ? "over" : ""}`, title: s.id }, h("span", { class: "grow", text: s.title || s.id }), h("span", { text: s.triangles.toLocaleString() })));
  }
  side.append(h("p", { class: "field-hint", text: `The PRD's gate is ${data.limits.maxStoryTriangles.toLocaleString()} per story.` }));

  clear(content);
  if (data.orphans.length || data.wrongCase.length) {
    const paths = [...data.wrongCase.map((n) => `app/src/main/assets/props/${n}`), ...data.orphans];
    content.append(
      h(
        "section",
        { class: "card" },
        h("h2", { text: `Unused or misnamed models (${paths.length})` }),
        h("p", { class: "field-hint", text: "No catalog entry uses these (or their letter case doesn't match), so the app never loads them." }),
        paths.map((path) => h("div", { class: "row" }, h("span", { class: "mono grow", text: path }), h("button", { type: "button", class: "btn small", text: "Move to trash", onclick: () => trashOrphan(path) }))),
      ),
    );
  }
  if (!prop) {
    content.append(h("p", { class: "empty", text: "The catalog is empty." }));
    return;
  }
  content.append(...pane(prop, data.limits).filter(Boolean));
}

function pane(prop, limits) {
  const used = prop.final || prop.placeholder;
  const probe = prop.probe || {};
  const stage = h("div", { class: "viewer" });
  const caption = h("p", { class: "field-hint", text: used ? `Showing ${used.name}.` : "No model to show." });
  const swing = swingFields(prop, limits);
  const effect = effectFields(prop, state.props.effects);
  const display = displayFields(prop, state.props.effects);
  if (used) {
    makeViewer(stage).then((v) => {
      if (!v) return;
      if (!document.body.contains(stage)) return v.dispose();
      viewer = v;
      v.setRing(Number(prop.halfWidthFrac));
      v.setSwing(prop.swing);
      v.load(assetUrl(used.path, used.version)).catch((e) => (caption.textContent = `three.js couldn't show ${used.name}: ${e.message}`));
    });
  }
  const height = h("input", { type: "number", min: 1, max: limits.maxHeightDp, step: 10, value: prop.heightDp });
  const saveHeight = h("button", { type: "button", class: "btn small", text: "Set height", onclick: () => setHeight(prop, height.value) });
  // A room-only prop (2026-10-28) has no slot and no fit: nothing bounds it in the room.
  const placementRows = prop.placements.map((p) =>
    h(
      "tr",
      { class: p.fit != null && (p.fit < limits.minFit || (p.lobby && p.topDp > limits.headroomDp)) ? "bad" : "" },
      h("td", { text: p.title || p.story }),
      h("td", { class: "mono", text: p.label }),
      h("td", { text: `${p.yawDeg}°` }),
      h("td", { text: p.fit != null ? p.fit.toFixed(2) : "—" }),
      h("td", { text: p.topDp != null ? `${Math.round(p.topDp)} dp` : "—" }),
    ),
  );
  return [
    h(
      "div",
      { class: "editor-head" },
      h("h1", { text: prop.id }),
      usesBadge(prop),
      h("button", { type: "button", class: "btn small", text: prop.final ? "Replace model…" : "Upload model…", onclick: () => pick(GLB, (f) => uploadModel(prop, f)) }),
      // A shared model can't go: the other props use it too.
      prop.final && prop.placeholder && !prop.sharedWith.length ? h("button", { type: "button", class: "btn small", text: "Back to placeholder", onclick: () => removeFinal(prop) }) : null,
      h("button", { type: "button", class: "btn small danger", text: "Delete prop", onclick: () => deleteProp(prop) }),
    ),
    h(
      "div",
      { class: "prop-layout" },
      h("div", null, stage, caption, h("p", { class: "field-hint", text: "Gold: 1.0 unit and the pivot. Blue ring: the catalog's half-width. Arrow: where the viewer stands at yaw 0. Drag to orbit, scroll to zoom." })),
      h(
        "section",
        { class: "card" },
        h("h2", { text: "Model" }),
        facts([
          ["File", used ? `${used.name} · ${formatBytes(used.size)}` : "none"],
          ["Final", prop.sharedWith.length ? `${prop.file} (also ${prop.sharedWith.join(", ")}'s; a new model changes theirs too)` : prop.file],
          ["Placeholder", prop.ph || "none (added in the editor)"],
          ["Height", probe.height != null ? `${probe.height} unit${probe.fits ? "" : " (not fitted)"}` : "—"],
          ["Pivot", probe.bottom != null ? `bottom ${probe.bottom}, center ${probe.center.join(", ")}` : "—"],
          ["Half-width", probe.halfWidthAsIs != null ? `${probe.halfWidthAsIs} measured${probe.exact === false ? " (from bounds)" : ""}` : "—"],
          ["Triangles", probe.triangles != null ? probe.triangles.toLocaleString() : "—"],
          ["Textures", probe.textures?.length ? `${probe.textures.length}, largest ${probe.maxTexture} px` : "none"],
          ["Extensions", probe.extensionsUsed?.length ? probe.extensionsUsed.join(", ") : "none"],
        ]),
        h("h3", { text: "Catalog" }),
        h("label", { class: "field" }, h("span", { class: "field-label", text: "Display height (dp, before the fit rule)" }), h("div", { class: "row" }, height, saveHeight)),
        facts([
          ["Half-width", `${prop.halfWidthFrac}${prop.table != null && prop.table !== prop.halfWidthFrac ? ` (placeholder table ${prop.table})` : ""}`],
        ]),
        swing,
        effect,
        display,
      ),
    ),
    prop.errors.length || prop.warnings.length || prop.info.length
      ? h(
          "ul",
          { class: "notes card" },
          prop.errors.map((t) => h("li", { class: "error", text: t })),
          prop.warnings.map((t) => h("li", { class: "warn", text: t })),
          prop.info.map((t) => h("li", { class: "info", text: t })),
        )
      : null,
    h(
      "section",
      { class: "card" },
      h("h2", { text: `Placements (${prop.placements.length})` }),
      prop.placements.length
        ? h("table", { class: "placements" }, h("tr", null, ["Story", "Slot", "Yaw", "Fit", "Top"].map((t) => h("th", { text: t }))), placementRows)
        : h("p", { class: "field-hint", text: "No saved story or the lobby uses this prop. Pick it in a story's Props card or on the Lobby tab." }),
      h("p", { class: "field-hint", text: `Fit: how much FR-24 shrinks it to stay inside the window (under ${limits.minFit} fails the app's tests). Top: its height after the fit (the window allows ${Math.round(limits.headroomDp)} dp; a story's prop may stand taller, since it stands in the room, but the lobby's may not). A ROOM_ prop stands only in the room, where neither applies.` }),
    ),
  ];
}

function facts(rows) {
  return h("dl", { class: "facts" }, rows.map(([k, v]) => [h("dt", { text: k }), h("dd", { text: v ?? "—" })]));
}

/**
 * The prop's swing (2026-10-22): which part of the model swings, how far each way and how long a swing there and back
 * takes. The viewer previews an edit at once; Set swing writes it to the catalog. A story picks when it moves.
 */
function swingFields(prop, limits) {
  const parts = prop.probe?.parts || [];
  const current = prop.swing;
  const part = h("select", null, h("option", { value: "", text: "— none —" }), parts.map((name) => h("option", { value: name, text: name })));
  if (current?.part && !parts.includes(current.part)) part.append(h("option", { value: current.part, text: `${current.part} (not in the model)` }));
  part.value = current?.part ?? "";
  const degrees = h("input", { type: "number", min: 1, max: limits.swing.maxDegrees, step: 1, value: current?.degrees ?? limits.swingDefault.degrees, title: "Degrees each way" });
  const period = h("input", { type: "number", min: limits.swing.minPeriodS, max: limits.swing.maxPeriodS, step: 0.5, value: current?.periodS ?? limits.swingDefault.periodS, title: "Seconds for a swing there and back" });
  const note = h("p", { class: "field-hint" });
  const wanted = () => (part.value ? { part: part.value, degrees: Number(degrees.value), periodS: Number(period.value) } : null);
  const preview = () => {
    degrees.disabled = period.disabled = !part.value;
    const found = viewer ? viewer.setSwing(wanted()) : true;
    note.textContent = !part.value
      ? "Nothing swings. Pick a part of the model (the bell tower's bell, say) to make it swing during the moments a story picks."
      : found
        ? `It pivots on the top centre of ${part.value} and swings toward and away from you, ${degrees.value}° each way, ${period.value} s there and back.`
        : `The model has no part named ${part.value}.`;
  };
  for (const input of [part, degrees, period]) input.addEventListener(input === part ? "change" : "input", preview);
  preview();
  const set = h("button", { type: "button", class: "btn small", text: "Set swing", onclick: () => setSwing(prop, wanted()) });
  return h(
    "div",
    { class: "field prop-swing" },
    h("span", { class: "field-label", text: `Swing (up to ${limits.swing.maxDegrees}° each way, ${limits.swing.minPeriodS}–${limits.swing.maxPeriodS} s)` }),
    h("div", { class: "row wrap" }, part, h("label", { class: "row" }, degrees, "°"), h("label", { class: "row" }, period, "s"), set),
    note,
  );
}

/**
 * The prop's effect (2026-10-26): a Spatial Editor particle effect from the bundles in the app's assets, which the app
 * puts at the prop's base and scale. This page can't play PICO particles, so it only names it.
 */
function effectFields(prop, effects) {
  const choice = h("select", null, h("option", { value: "", text: "— none —" }), effects.map((name) => h("option", { value: name, text: name })));
  if (prop.effect && !effects.includes(prop.effect)) choice.append(h("option", { value: prop.effect, text: `${prop.effect} (no bundle)` }));
  choice.value = prop.effect ?? "";
  const set = h("button", { type: "button", class: "btn small", text: "Set effect", onclick: () => setEffect(prop, choice.value) });
  const hint = effects.length
    ? "Made in Spatial Editor around a 1.0-unit-tall prop and packed into app/src/main/assets; the app plays it around each copy, and this page doesn't draw it."
    : "No Spatial Editor bundle in app/src/main/assets yet: pack one with pico-cli editor pack.";
  return h("div", { class: "field prop-effect" }, h("span", { class: "field-label", text: "Effect" }), h("div", { class: "row wrap" }, choice, set), h("p", { class: "field-hint", text: hint }));
}

/**
 * The prop's display (2026-11-09): a material of its model (the screens) that the app swaps, in every copy, for the
 * Spatial Editor shader graph of the same name, whose picture zooms and whose power the story switches. Only bundles
 * named like one of the model's materials can be chosen. This page shows the model's own material, a still picture.
 */
function displayFields(prop, bundles) {
  const materials = prop.probe?.materialNames || [];
  const usable = bundles.filter((name) => materials.includes(name));
  const choice = h("select", null, h("option", { value: "", text: "— none —" }), usable.map((name) => h("option", { value: name, text: name })));
  if (prop.display && !usable.includes(prop.display)) {
    const why = bundles.includes(prop.display) ? "not a material of the model" : "no bundle";
    choice.append(h("option", { value: prop.display, text: `${prop.display} (${why})` }));
  }
  choice.value = prop.display ?? "";
  const set = h("button", { type: "button", class: "btn small", text: "Set display", onclick: () => setDisplay(prop, choice.value) });
  const hint = usable.length
    ? "The app gives this material the Spatial Editor shader graph of the same name: its picture zooms, and it switches off when a won story reaches its epilogue."
    : "No bundle in app/src/main/assets is named like one of this model's materials: name the screens' material in Blender and pack a shader graph of that name.";
  return h("div", { class: "field prop-display" }, h("span", { class: "field-label", text: "Display" }), h("div", { class: "row wrap" }, choice, set), h("p", { class: "field-hint", text: hint }));
}

/** Upload, fit, preview and apply a model: for [prop], or a new prop when it's null. */
async function uploadModel(prop, file) {
  if (!/\.glb$/i.test(file.name)) return toast("Choose a .glb file (binary glTF with everything embedded).", "error");
  const limits = state.props.limits;
  const bar = h("div");
  const status = h("p", { class: "field-hint", text: "Uploading and measuring…" });
  const stage = h("div", { class: "viewer" });
  const table = h("div");
  const notes = h("ul", { class: "notes" });
  const facing = h("select", null, limits.facings.map((d) => h("option", { value: d, text: d ? `Turn ${d}° (counterclockwise from above)` : "As exported" })));
  const idInput = h("input", { type: "text", placeholder: "e.g. stone_arch" });
  const heightInput = h("input", { type: "number", min: 1, max: limits.maxHeightDp, step: 10, value: prop ? prop.heightDp : 400 });
  const body = h(
    "div",
    { class: "model-dialog" },
    h("p", { class: "mono", text: `${prop ? prop.file : "new prop"}  ←  ${file.name} (${formatBytes(file.size)})` }),
    h("div", { class: "progress" }, bar),
    status,
    h(
      "div",
      { class: "prop-layout" },
      h("div", null, stage, h("p", { class: "field-hint", text: "Turn it until its front faces the arrow (the viewer at yaw 0)." })),
      h(
        "div",
        null,
        prop ? null : h("label", { class: "field" }, h("span", { class: "field-label", text: "Prop id (lowercase, underscores)" }), idInput),
        h("label", { class: "field" }, h("span", { class: "field-label", text: "Display height (dp)" }), heightInput),
        h("label", { class: "field" }, h("span", { class: "field-label", text: "Facing" }), facing),
        table,
        notes,
      ),
    ),
  );
  let preview = null;
  const m = modal(prop ? `Model for ${prop.id}` : "New prop", body, prop ? "Apply" : "Add prop", () => preview?.dispose());
  let upload = null;
  let usable = null; // the measured model once it's known to be usable
  let cancelled = false;
  // The viewer (a lazy import) and the upload finish in either order; the second one shows the model.
  const showStaged = () => {
    if (!preview || !usable) return;
    preview.setRing(usable.halfWidthFrac);
    preview.setFacing(Number(facing.value));
    preview.load(stagedUrl(upload.uploadId)).catch((e) => notes.append(h("li", { class: "warn", text: `three.js couldn't show it: ${e.message}` })));
  };
  makeViewer(stage).then((v) => {
    if (cancelled) return v?.dispose();
    preview = v;
    showStaged();
  });
  facing.addEventListener("change", () => preview?.setFacing(Number(facing.value)));
  api.upload(file, file.name, null, (f) => (bar.style.width = `${Math.round(f * 100)}%`)).then(async (res) => {
    if (!res.ok) {
      status.textContent = `Upload failed: ${res.body.error}`;
      return;
    }
    if (cancelled) {
      api.discard(res.body.uploadId);
      return;
    }
    upload = res.body;
    bar.style.width = "100%";
    if (upload.kind !== "model") {
      status.textContent = "That isn't a .glb model.";
      return;
    }
    const before = upload.before;
    const after = upload.after || before;
    clear(table).append(
      h(
        "table",
        { class: "placements" },
        h("tr", null, h("th"), h("th", { text: "As exported" }), h("th", { text: upload.after ? "Fitted" : "Used as is" })),
        [
          ["Height", (p) => p.height],
          ["Bottom", (p) => p.bottom],
          ["Center x, z", (p) => p.center?.join(", ")],
          ["Half-width", (p) => p.halfWidthFrac],
          ["Triangles", (p) => p.triangles?.toLocaleString()],
          ["Size", (p) => formatBytes(p.size)],
        ].map(([label, get]) => h("tr", null, h("td", { text: label }), h("td", { text: get(before) ?? "—" }), h("td", { text: get(after) ?? "—" }))),
      ),
    );
    for (const t of after.errors || []) notes.append(h("li", { class: "error", text: t }));
    for (const t of after.warnings || []) notes.append(h("li", { class: "warn", text: t }));
    for (const t of after.info || []) notes.append(h("li", { class: "info", text: t }));
    if (after.error) {
      status.textContent = "The app can't use this model; fix it in your 3D tool and upload it again.";
      return;
    }
    status.textContent = upload.after
      ? "Fitted to 1.0 unit tall with its pivot at the bottom center (one root node added; meshes and textures untouched)."
      : "Already 1.0 unit tall with its pivot at the bottom center.";
    m.apply.disabled = false;
    usable = after;
    showStaged();
  });
  while (true) {
    const choice = await m.result;
    if (choice !== "apply") {
      cancelled = true;
      m.close();
      if (upload) api.discard(upload.uploadId);
      return;
    }
    const propId = prop ? prop.id : idInput.value.trim();
    if (!prop && !new RegExp(limits.idPattern).test(propId)) {
      toast("The id is lowercase letters and digits joined by single underscores (e.g. stone_arch).", "error");
      m.result = waitApply(m);
      continue;
    }
    const res = prop
      ? await api.propApply(prop.id, upload.uploadId, Number(heightInput.value), Number(facing.value))
      : await api.propCreate(propId, Number(heightInput.value), upload.uploadId, Number(facing.value));
    if (!res.ok) {
      toast(res.body.error, "error", 9000);
      m.result = waitApply(m);
      continue;
    }
    m.close();
    apply(res.body.props);
    state.propFocus = propId;
    const errors = res.body.prop?.errors || [];
    toast(`${prop ? "Updated" : "Added"} ${propId}.${errors.length ? ` Check: ${errors[0]}` : ""}`, errors.length ? "error" : "ok", 9000);
    draw();
    return;
  }
}

/** A fresh wait for Apply or Cancel after a refused Apply (the modal stays open). */
function waitApply(m) {
  return new Promise((resolve) => {
    const dlg = m.apply.closest("dialog");
    const onApply = () => done("apply");
    const onCancel = (e) => {
      e?.preventDefault?.();
      done("cancel");
    };
    const cancelButton = dlg.querySelector(".actions .btn:not(.primary)");
    function done(value) {
      m.apply.removeEventListener("click", onApply);
      cancelButton.removeEventListener("click", onCancel);
      dlg.removeEventListener("cancel", onCancel);
      resolve(value);
    }
    m.apply.addEventListener("click", onApply);
    cancelButton.addEventListener("click", onCancel);
    dlg.addEventListener("cancel", onCancel);
  });
}

async function setHeight(prop, value) {
  const res = await api.propHeight(prop.id, Number(value));
  if (!res.ok) return toast(res.body.error, "error");
  apply(res.body.props);
  toast(`${prop.id} is ${res.body.prop.heightDp} dp tall now.`, res.body.prop.errors.length ? "error" : "ok");
  draw();
}

async function setSwing(prop, swing) {
  const res = await api.propSwing(prop.id, swing);
  if (!res.ok) return toast(res.body.error, "error", 9000);
  apply(res.body.props);
  const set = res.body.prop.swing;
  toast(set ? `${prop.id}'s ${set.part} swings ${set.degrees}° each way, ${set.periodS} s there and back.` : `Nothing on ${prop.id} swings now.`, res.body.prop.errors.length ? "error" : "ok");
  draw();
}

async function setEffect(prop, effect) {
  const res = await api.propEffect(prop.id, effect || null);
  if (!res.ok) return toast(res.body.error, "error", 9000);
  apply(res.body.props);
  const set = res.body.prop.effect;
  toast(set ? `${prop.id} carries ${set} now.` : `${prop.id} has no effect now.`, res.body.prop.errors.length ? "error" : "ok");
  draw();
}

async function setDisplay(prop, display) {
  const res = await api.propDisplay(prop.id, display || null);
  if (!res.ok) return toast(res.body.error, "error", 9000);
  apply(res.body.props);
  const set = res.body.prop.display;
  toast(set ? `${prop.id}'s ${set} screens take the shader graph now.` : `${prop.id} has no display now.`, res.body.prop.errors.length ? "error" : "ok");
  draw();
}

async function removeFinal(prop) {
  const text = `Use ${prop.ph} for ${prop.id} again? ${prop.file} goes to the editor's trash and the half-width goes back to the placeholder's.`;
  if ((await dialog("Back to the placeholder", h("p", { text }), [["cancel", "Cancel"], ["ok", "Use the placeholder", "danger"]])) !== "ok") return;
  const res = await api.propRemove(prop.id);
  if (!res.ok) return toast(res.body.error, "error");
  apply(res.body.props);
  toast(`${prop.id} uses its placeholder again.`, "ok");
  draw();
}

async function deleteProp(prop) {
  const unsaved = (state.model?.stories || []).filter((e) => (e.data.props || []).some((p) => p.asset === prop.id)).map((e) => e.data.id || "(new story)");
  if ((state.model?.lobbyFile?.props || []).some((p) => p.asset === prop.id)) unsaved.push("the lobby");
  if (prop.placements.length || unsaved.length) {
    const users = [...new Set([...prop.placements.map((p) => (p.lobby ? "the lobby" : p.story)), ...unsaved])];
    return toast(`${prop.id} is used by ${users.join(", ")}. Take it out of those (and save) first.`, "error", 9000);
  }
  // A model another prop uses stays (the server keeps it too).
  const shared = new Set(state.props.props.filter((p) => p.id !== prop.id).flatMap((p) => [p.file, p.ph]));
  const files = [prop.final?.name, prop.placeholder?.name].filter((name) => name && !shared.has(name));
  const text = `Delete ${prop.id} from the catalog?${files.length ? ` ${files.join(" and ")} ${files.length > 1 ? "go" : "goes"} to the editor's trash.` : ""}`;
  if ((await dialog("Delete prop", h("p", { text }), [["cancel", "Cancel"], ["delete", "Delete", "danger"]])) !== "delete") return;
  const res = await api.propDelete(prop.id);
  if (!res.ok) return toast(res.body.error, "error", 9000);
  apply(res.body.props);
  state.propFocus = null;
  toast(`Deleted ${prop.id}.`, "ok");
  draw();
}

async function trashOrphan(path) {
  const res = await api.trashOrphan(path);
  if (!res.ok) return toast(res.body.error, "error");
  toast(`Moved ${path.split("/").pop()} to the trash.`, "ok");
  refresh();
}
