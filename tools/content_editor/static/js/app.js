// Boot, routing, validation, Save and Revert. The tabs render themselves (stories.js, companions.js, lobby.js, clips.js,
// art.js, props.js).
import { api } from "./api.js";
import { applyReport, clear, dialog, formatBytes, h, resetFields, toast, fields } from "./dom.js";
import { on, state } from "./state.js";
import { describePath, releasePreview, renderStories, selectStoryById, storyLabel } from "./stories.js";
import { renderCompanions, selectCompanionById } from "./companions.js";
import { renderLobby } from "./lobby.js";
import { renderClips } from "./clips.js";
import { renderArt } from "./art.js";
import { disposePropsView, renderProps } from "./props.js";

const view = document.getElementById("view");
const pill = document.getElementById("pill");
const panel = document.getElementById("panel");
const saveButton = document.getElementById("save");
const revertButton = document.getElementById("revert");
const banners = document.getElementById("banners");
let validateTimer = null;
let validateSeq = 0;

// ----- loading -----

async function boot() {
  // Keep the selection across reloads (after Save the objects are new, and a new story's hash had no id yet).
  const keepStory = state.selectedStory?.data?.id;
  const keepCompanion = state.selectedCompanion?.id;
  const res = await api.content();
  if (!res.ok) {
    clear(view).append(h("p", { class: "empty", text: `Couldn't load the content: ${res.body.error}` }));
    return;
  }
  const content = res.body;
  state.content = content;
  state.facts = content.facts;
  // genres.json: the editor changes only a genre's `hidden` (2026-11-27). state.genres holds the same objects, sorted.
  const genresFile = structuredClone(content.genresFile || { version: 1, genres: content.genres });
  if (!Array.isArray(genresFile.genres)) genresFile.genres = [];
  state.genres = [...genresFile.genres].sort((a, b) => a.order - b.order);
  state.catalogIds = content.catalogIds;
  state.companionOrigin = new WeakMap();
  const companionsFile = structuredClone(content.companionsFile);
  for (const companion of companionsFile.companions || []) state.companionOrigin.set(companion, companion.id);
  state.model = {
    fingerprint: content.fingerprint,
    companionsFile,
    lobbyFile: structuredClone(content.lobbyFile || { version: 1, props: [] }),
    genresFile,
    stories: content.stories.map((entry) => ({ origin: entry.origin, data: structuredClone(entry.data) })),
    deleted: { stories: [], companions: [] },
  };
  state.dirty = false;
  state.serverErrors = [];
  state.selectedStory = null;
  state.selectedCompanion = null;
  applyHash();
  if (!state.selectedStory && keepStory) selectStoryById(keepStory);
  if (!state.selectedCompanion && keepCompanion) selectCompanionById(keepCompanion);
  renderBanners();
  renderView();
  scheduleValidate(0);
}

export function payload() {
  const companions = state.model.companionsFile.companions;
  return {
    fingerprint: state.model.fingerprint,
    companionsFile: state.model.companionsFile,
    companionOrigins: companions.map((c) => state.companionOrigin.get(c) ?? null),
    lobbyFile: state.model.lobbyFile,
    genresFile: state.model.genresFile,
    stories: state.model.stories,
    deleted: state.model.deleted,
  };
}

// ----- view and routing -----

export function renderView() {
  for (const button of document.querySelectorAll("#tabs button")) button.classList.toggle("active", button.dataset.tab === state.tab);
  resetFields();
  disposePropsView();
  releasePreview(state.tab === "stories" || state.tab === "lobby");
  clear(view);
  if (!state.model) return;
  if (state.tab === "stories") renderStories(view);
  else if (state.tab === "companions") renderCompanions(view);
  else if (state.tab === "lobby") renderLobby(view);
  else if (state.tab === "art") renderArt(view);
  else if (state.tab === "props") renderProps(view);
  else renderClips(view);
  applyReport(state.report);
  updateHash();
  updateButtons();
}

export function go(tab, id) {
  state.tab = tab;
  if (tab === "stories" && id) selectStoryById(id);
  if (tab === "companions" && id) selectCompanionById(id);
  if (tab === "clips") state.clipFocus = id || null;
  if (tab === "art") state.artFocus = id || null;
  if (tab === "props") state.propFocus = id || null;
  renderView();
}

function updateHash() {
  let hash = `#${state.tab}`;
  if (state.tab === "stories" && state.selectedStory?.origin) hash += `/${state.selectedStory.origin}`;
  if (state.tab === "companions" && state.selectedCompanion && state.companionOrigin.get(state.selectedCompanion)) {
    hash += `/${state.companionOrigin.get(state.selectedCompanion)}`;
  }
  if (state.tab === "clips" && state.clipFocus) hash += `/${state.clipFocus}`;
  if (state.tab === "art" && state.artFocus) hash += `/${state.artFocus}`;
  if (state.tab === "props" && state.propFocus) hash += `/${state.propFocus}`;
  if (location.hash !== hash) history.replaceState(null, "", hash);
}

function applyHash() {
  const [tab, ...rest] = location.hash.replace(/^#/, "").split("/");
  const id = decodeURIComponent(rest.join("/"));
  if (["stories", "companions", "lobby", "clips", "art", "props"].includes(tab)) state.tab = tab;
  if (state.tab === "stories") selectStoryById(id);
  if (state.tab === "companions") selectCompanionById(id);
  if (state.tab === "clips") state.clipFocus = id || null;
  if (state.tab === "art") state.artFocus = id || null;
  if (state.tab === "props") state.propFocus = id || null;
}

window.addEventListener("hashchange", () => {
  applyHash();
  renderView();
});

for (const button of document.querySelectorAll("#tabs button")) {
  button.addEventListener("click", () => go(button.dataset.tab));
}

// ----- validation -----

function validatePayload() {
  return {
    companionsFile: state.model.companionsFile,
    lobbyFile: state.model.lobbyFile,
    genresFile: state.model.genresFile,
    stories: state.model.stories.map((entry) => entry.data),
  };
}

export function scheduleValidate(delay = 350) {
  clearTimeout(validateTimer);
  validateTimer = setTimeout(runValidate, delay);
}

async function runValidate() {
  const seq = ++validateSeq;
  const res = await api.validate(validatePayload());
  if (seq !== validateSeq) return; // an older answer arrived late
  state.report = res.ok ? res.body : { errors: [{ path: "", message: res.body.error }], warnings: [], briefs: {} };
  applyReport(state.report);
  renderPill();
  if (!panel.hidden) renderPanel();
  if (state.tab === "stories" || state.tab === "companions" || state.tab === "lobby") refreshBadges();
  updateButtons();
}

function refreshBadges() {
  for (const el of document.querySelectorAll("[data-issues-for]")) {
    const prefix = el.dataset.issuesFor;
    const count = state.report.errors.filter((e) => e.path === prefix || e.path.startsWith(`${prefix}.`)).length;
    el.textContent = count ? `${count}` : "";
    el.hidden = count === 0;
  }
}

function renderPill() {
  const errors = state.report.errors.length;
  const warnings = state.report.warnings.length;
  pill.className = `pill ${errors ? "bad" : warnings ? "warn" : "ok"}`;
  pill.textContent = errors ? `${errors} problem${errors === 1 ? "" : "s"}` : warnings ? `✓ ${warnings} warning${warnings === 1 ? "" : "s"}` : "✓ Ready";
}

function updateButtons() {
  saveButton.disabled = !state.dirty || state.report.errors.length > 0;
  saveButton.textContent = state.dirty ? "Save •" : "Save";
  revertButton.disabled = !state.dirty;
}

function renderPanel() {
  clear(panel);
  const section = (title, items, kind) => {
    if (!items.length) return null;
    return [
      h("h3", { text: `${title} (${items.length})` }),
      items.map((item) =>
        h(
          "div",
          { class: `issue ${kind}`, onclick: () => reveal(item.path) },
          h("span", { class: "issue-dot", text: "●" }),
          h("span", { class: "issue-where", text: describePath(item.path) }),
          h("span", { text: item.message }),
        ),
      ),
    ];
  };
  const content = [section("Problems", state.report.errors, "error"), section("Warnings", state.report.warnings, "warning")].filter(Boolean);
  panel.append(...(content.length ? content.flat() : [h("p", { class: "empty", text: "Nothing to fix." })]));
}

function reveal(path) {
  const story = /^stories\[(\d+)\]/.exec(path);
  const companion = /^companions\[(\d+)\]/.exec(path);
  if (story) {
    state.tab = "stories";
    state.selectedStory = state.model.stories[Number(story[1])] ?? state.selectedStory;
  } else if (companion) {
    state.tab = "companions";
    state.selectedCompanion = state.model.companionsFile.companions[Number(companion[1])] ?? state.selectedCompanion;
  } else if (/^lobby\b/.test(path)) {
    state.tab = "lobby";
  }
  renderView();
  const entry = fields.get(path);
  if (entry) {
    entry.wrap.closest("details")?.setAttribute("open", "");
    entry.wrap.scrollIntoView({ block: "center", behavior: "smooth" });
    entry.input?.focus({ preventScroll: true });
  }
}

pill.addEventListener("click", () => {
  panel.hidden = !panel.hidden;
  if (!panel.hidden) renderPanel();
});

on("edited", () => {
  updateButtons();
  scheduleValidate();
  if (state.tab === "stories" || state.tab === "companions") {
    for (const el of document.querySelectorAll("[data-live-label]")) el.dispatchEvent(new Event("refresh"));
  }
});
on("structure", () => {
  renderView();
  scheduleValidate(0);
});

// ----- banners -----

export function renderBanners() {
  clear(banners);
  const content = state.content;
  if (!content) return;
  if (content.loadErrors.length) {
    banners.append(h("div", { class: "banner error" }, h("div", { class: "grow" }, h("strong", { text: "The content files can't be loaded cleanly; saving is blocked: " }), content.loadErrors.join(" · "))));
  }
  if (content.attention.length) {
    banners.append(h("div", { class: "banner error" }, h("div", { class: "grow", text: `A save failed half-way and these files couldn't be restored: ${content.attention.join(", ")}. Fix them (git can help), then restart the editor.` })));
  }
  if (content.diverged.length) {
    banners.append(
      h(
        "div",
        { class: "banner warn" },
        h("div", { class: "grow", text: `docs/content and the app's copy (app/src/main/assets/content) differ: ${content.diverged.join(", ")}. Saving is blocked until they match.` }),
        h("button", { type: "button", class: "btn small", text: "Copy docs to the app", onclick: () => sync(true) }),
      ),
    );
  }
  const stale = [];
  if (content.derived.shotlistStale) stale.push("docs/video/shotlist.csv");
  if (content.derived.pendingStale) stale.push("docs/video/pending-clips.txt");
  if (stale.length) {
    banners.append(
      h(
        "div",
        { class: "banner warn" },
        h("div", { class: "grow", text: `${stale.join(" and ")} ${stale.length > 1 ? "are" : "is"} out of date (changed outside the editor).` }),
        h("button", { type: "button", class: "btn small", text: "Sync", onclick: () => sync(false) }),
      ),
    );
  }
  for (const warning of content.loadWarnings) banners.append(h("div", { class: "banner warn", text: warning }));
}

async function sync(mirror) {
  if (state.dirty && (await dialog("Sync", h("p", { text: "Syncing reloads the content and drops your unsaved edits." }), [["cancel", "Cancel"], ["ok", "Sync", "primary"]])) !== "ok") return;
  const res = await api.sync(mirror);
  if (!res.ok) return toast(res.body.error, "error");
  toast(res.body.written.length ? `Wrote ${res.body.written.join(", ")}` : "Everything was up to date", "ok");
  await boot();
}

// ----- save and revert -----

async function save() {
  if (!state.dirty) return;
  if (state.report.errors.length) {
    panel.hidden = false;
    renderPanel();
    toast("Fix the problems listed first.", "error");
    return;
  }
  const body = payload();
  const dry = await api.save(body, true);
  if (!dry.ok) return saveFailed(dry);
  const plan = dry.body.plan;
  if (plan.deletes.length || plan.trash.length || plan.phDeletes.length || plan.warnings.length) {
    if (!(await confirmPlan(plan))) return;
  }
  saveButton.disabled = true;
  const res = await api.save(body, false);
  if (!res.ok) {
    updateButtons();
    return saveFailed(res);
  }
  const result = res.body;
  const lines = [`Saved: ${result.written.length} file${result.written.length === 1 ? "" : "s"} written${result.deleted.length ? `, ${result.deleted.length} deleted` : ""}.`];
  if (result.trashed.length) lines.push(`Moved to trash: ${result.trashed.join(", ")}`);
  if (result.stills) lines.push(result.stills.ok ? `Placeholder stills drawn: ${result.stills.written}` : "Placeholder stills failed; use Retry stills in the Clips tab.");
  for (const warning of result.warnings) lines.push(`⚠ ${warning}`);
  lines.push("Check: gradlew testDebugUnitTest :core:test");
  toast(lines.join("\n"), result.warnings.length || (result.stills && !result.stills.ok) ? "error" : "ok", 9000);
  state.clips = null;
  state.music = null; // which saved stories use each score
  await boot();
}

async function confirmPlan(plan) {
  const list = (items) => h("ul", null, items.map((text) => h("li", { text })));
  const body = h(
    "div",
    null,
    plan.deletedStories.length ? [h("p", { text: "Stories deleted (both JSON copies):" }), list(plan.deletedStories)] : null,
    plan.deletedCompanions.length ? [h("p", { text: "Companions removed:" }), list(plan.deletedCompanions)] : null,
    plan.trash.length ? [h("p", { text: "Media moved to the editor's trash (.content-editor/trash):" }), list(plan.trash.map((t) => `${t.path} — ${t.files} file${t.files === 1 ? "" : "s"}, ${formatBytes(t.bytes)}`))] : null,
    plan.phDeletes.length ? [h("p", { text: "Placeholder stills deleted (redrawn where the clip still exists):" }), list(plan.phDeletes)] : null,
    plan.warnings.length ? [h("p", { text: "Warnings:" }), list(plan.warnings)] : null,
  );
  return (await dialog("Save these changes?", body, [["cancel", "Cancel"], ["ok", "Save", "primary"]])) === "ok";
}

async function saveFailed(res) {
  const body = res.body || {};
  if (res.status === 409 && body.code === "stale") {
    const choice = await dialog("The files changed on disk", h("p", { text: `${body.error} Reloading drops your unsaved edits.` }), [["cancel", "Keep editing"], ["reload", "Reload", "danger"]]);
    if (choice === "reload") await boot();
    return;
  }
  if (res.status === 422) {
    state.report = { ...state.report, errors: body.errors || [] };
    applyReport(state.report);
    renderPill();
    panel.hidden = false;
    renderPanel();
    toast(body.error, "error");
    return;
  }
  if (res.status === 409 && body.code === "diverged") {
    state.content.diverged = body.files || [];
    renderBanners();
  }
  toast(body.error || `Save failed (HTTP ${res.status})`, "error", 10000);
}

saveButton.addEventListener("click", save);
revertButton.addEventListener("click", async () => {
  if (state.dirty && (await dialog("Revert", h("p", { text: "Drop every unsaved edit and reload from disk?" }), [["cancel", "Cancel"], ["revert", "Revert", "danger"]])) !== "revert") return;
  await boot();
  toast("Reloaded from disk.");
});
document.addEventListener("keydown", (e) => {
  if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "s") {
    e.preventDefault();
    save();
  }
});
window.addEventListener("beforeunload", (e) => {
  if (state.dirty) e.preventDefault();
});

export { boot, storyLabel };
boot();
