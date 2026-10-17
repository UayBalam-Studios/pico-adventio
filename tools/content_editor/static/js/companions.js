// The Companions tab: the companions in app order (up/down), and an editor whose ability fields follow the kind.
import { api, assetUrl } from "./api.js";
import { clear, dialog, h, selectField, slug, textField, toast } from "./dom.js";
import { companionIndex, markStructure, state } from "./state.js";

// Text the user switched away from (e.g. GUARD -> REVEAL drops the rescue line); restored if they switch back.
const stash = new WeakMap();

/** Selects the companion with this id, if there is one (the view falls back to the first). */
export function selectCompanionById(id) {
  if (!state.model || !id) return;
  const found = state.model.companionsFile.companions.find((c) => state.companionOrigin.get(c) === id || c.id === id);
  if (found) state.selectedCompanion = found;
}

function label(companion) {
  return companion.name?.trim() || companion.id || "(unnamed companion)";
}

export function renderCompanions(view) {
  const companions = state.model.companionsFile.companions;
  if (!state.selectedCompanion || !companions.includes(state.selectedCompanion)) state.selectedCompanion = companions[0] || null;
  view.append(sidebar(companions), h("div", { class: "content" }, state.selectedCompanion ? editor(state.selectedCompanion) : h("p", { class: "empty", text: "No companions yet." })));
}

function sidebar(companions) {
  const side = h(
    "aside",
    { class: "sidebar" },
    h("button", { type: "button", class: "btn primary small", text: "+ New companion", onclick: () => newCompanion() }),
    h("div", { class: "group-title", text: "In the app's order" }),
  );
  companions.forEach((companion, i) => {
    const name = h("span", { "data-live-label": "" });
    const refresh = () => (name.textContent = label(companion));
    name.addEventListener("refresh", refresh);
    refresh();
    const move = (delta) => {
      const j = i + delta;
      if (j < 0 || j >= companions.length) return;
      [companions[i], companions[j]] = [companions[j], companions[i]];
      markStructure();
    };
    side.append(
      h(
        "div",
        { class: "companion-item" },
        h(
          "div",
          { class: "order-buttons" },
          h("button", { type: "button", text: "▲", title: "Move up", disabled: i === 0, onclick: () => move(-1) }),
          h("button", { type: "button", text: "▼", title: "Move down", disabled: i === companions.length - 1, onclick: () => move(1) }),
        ),
        h(
          "button",
          {
            type: "button",
            class: `list-item ${companion === state.selectedCompanion ? "active" : ""}`,
            onclick: () => {
              state.selectedCompanion = companion;
              import("./app.js").then((app) => app.renderView());
            },
          },
          h(
            "div",
            null,
            name,
            state.companionOrigin.get(companion) ? null : h("span", { class: "badge new", text: "new" }),
            h("span", { class: "badge", text: companion.ability?.kind || "?" }),
            h("span", { class: "badge error", hidden: true, "data-issues-for": `companions[${i}]` }),
          ),
          h("div", { class: "sub", text: companion.id || "(no id yet)" }),
        ),
      ),
    );
  });
  return side;
}

function editor(companion) {
  const index = companionIndex(companion);
  const base = `companions[${index}]`;
  const limits = state.facts.companionLimits;
  const saved = Boolean(state.companionOrigin.get(companion));
  const file = state.model.companionsFile;
  const heading = h("h1", { "data-live-label": "" });
  const refreshHeading = () => (heading.textContent = label(companion));
  heading.addEventListener("refresh", refreshHeading);
  refreshHeading();
  companion.personality ??= { tag: "", line: "" };
  companion.equipment ??= { name: "", visual: "" };
  companion.ability ??= { kind: state.facts.kinds[0], name: "" };
  const ability = companion.ability;
  const rescues = !state.facts.nonRescueKinds.includes(ability.kind);

  const out = [
    h(
      "div",
      { class: "editor-head" },
      saved ? portrait(state.companionOrigin.get(companion)) : null,
      heading,
      saved
        ? h("button", {
            type: "button",
            class: "btn small",
            text: "Portrait",
            title: "The portrait image (Art tab)",
            onclick: () => import("./app.js").then((app) => app.go("art", `companion/${state.companionOrigin.get(companion)}`)),
          })
        : null,
      saved
        ? h("button", {
            type: "button",
            class: "btn small",
            text: "Clips",
            onclick: () => import("./app.js").then((app) => app.go("clips", `companions/${state.companionOrigin.get(companion)}`)),
          })
        : null,
      h("button", { type: "button", class: "btn small danger", text: "Delete", onclick: () => deleteCompanion(companion) }),
    ),
  ];
  if (typeof file.draft === "string") {
    out.push(
      h(
        "div",
        { class: "banner warn" },
        h("div", { class: "grow" }, h("strong", { text: "companions.json is a draft. " }), file.draft),
        h("button", {
          type: "button",
          class: "btn small",
          text: "Mark reviewed",
          title: "Removes the draft note from companions.json",
          onclick: () => {
            delete file.draft;
            markStructure();
          },
        }),
      ),
    );
  }
  out.push(
    h(
      "section",
      { class: "card" },
      h("h2", { text: "Who they are" }),
      h(
        "div",
        { class: "grid2" },
        textField({ label: "Id", path: `${base}.id`, obj: companion, key: "id", readOnly: saved, hint: saved ? "Fixed after the first save (it names the media folder)." : "Lowercase letters, digits and hyphens." }),
        textField({ label: "Name", path: `${base}.name`, obj: companion, key: "name", max: limits.name }),
      ),
      textField({ label: "Title (e.g. “the Oathbound Knight”)", path: `${base}.title`, obj: companion, key: "title", max: limits.title }),
      textField({ label: "Backstory", path: `${base}.backstory`, obj: companion, key: "backstory", max: limits.backstory, multiline: true }),
      h(
        "div",
        { class: "grid2" },
        textField({ label: "Personality tag", path: `${base}.personality.tag`, obj: companion.personality, key: "tag", max: limits["personality.tag"] }),
        textField({ label: "Personality line", path: `${base}.personality.line`, obj: companion.personality, key: "line", max: limits["personality.line"] }),
      ),
      textField({ label: "Entrance line (shown when they join the story)", path: `${base}.presentation`, obj: companion, key: "presentation", max: limits.presentation, multiline: true }),
    ),
    h(
      "section",
      { class: "card" },
      h("h2", { text: "Equipment and look" }),
      textField({ label: "Equipment (shown as “Carries …”)", path: `${base}.equipment.name`, obj: companion.equipment, key: "name", max: limits["equipment.name"] }),
      h(
        "details",
        { class: "brief" },
        h("summary", { text: "Shot brief for the entrance clip (never shown to players)" }),
        textField({ label: "Look: how they appear on camera", path: `${base}.visual`, obj: companion, key: "visual", max: limits.visual, multiline: true, brief: true }),
        textField({ label: "Equipment on camera", path: `${base}.equipment.visual`, obj: companion.equipment, key: "visual", max: limits["equipment.visual"], multiline: true, brief: true }),
      ),
    ),
    abilityCard(companion, ability, base, limits, rescues),
  );
  return out;
}

/** The companion's portrait from the Art tab, if it has one (art/companions/<id>.png). */
function portrait(id) {
  const box = h("span", { class: "head-portrait" });
  const show = () => {
    const slot = state.art?.slots.find((s) => s.kind === "companion" && s.id === id);
    clear(box);
    if (slot?.file) box.append(h("img", { src: assetUrl(slot.file.path, slot.file.version), alt: "" }));
  };
  if (state.art) show();
  else
    api.art().then((res) => {
      if (!res.ok) return;
      state.art = res.body;
      show();
    });
  return box;
}

function abilityCard(companion, ability, base, limits, rescues) {
  const kinds = state.facts.kinds.map((kind) => [kind, kindLabel(kind)]);
  const fields = [
    h(
      "div",
      { class: "grid2" },
      selectField({
        label: "Kind",
        path: `${base}.ability.kind`,
        value: ability.kind,
        options: kinds,
        onChange: (kind) => switchKind(companion, kind),
      }),
      textField({ label: "Ability name", path: `${base}.ability.name`, obj: ability, key: "name", max: limits["ability.name"] }),
    ),
  ];
  if (rescues) {
    fields.push(textField({ label: "Rescue line (after “Or so you thought —”)", path: `${base}.ability.rescueLine`, obj: ability, key: "rescueLine", max: limits["ability.rescueLine"], multiline: true }));
    if (ability.kind === "GAMBLE") {
      fields.push(textField({ label: "Fail line (the 50/50 goes wrong)", path: `${base}.ability.failLine`, obj: ability, key: "failLine", max: limits["ability.failLine"], multiline: true }));
    }
    fields.push(
      h(
        "details",
        { class: "brief" },
        h("summary", { text: "Shot brief for the rescue clip" }),
        textField({ label: "Rescue clip action", path: `${base}.ability.videoCue`, obj: ability, key: "videoCue", max: limits["ability.videoCue"], multiline: true, brief: true }),
      ),
    );
  } else {
    fields.push(h("p", { class: "field-hint", text: "REVEAL marks the losing card; it has no rescue line and no rescue clip." }));
  }
  return h("section", { class: "card" }, h("h2", { text: "Ability" }), fields);
}

function kindLabel(kind) {
  return { REVEAL: "REVEAL: marks the losing card", GUARD: "GUARD: saves you from a losing choice", GAMBLE: "GAMBLE: a 50/50 chance to save you" }[kind] || kind;
}

function switchKind(companion, kind) {
  const ability = companion.ability;
  const kept = stash.get(companion) || {};
  for (const key of ["rescueLine", "failLine", "videoCue"]) {
    if (key in ability) kept[key] = ability[key];
    delete ability[key];
  }
  ability.kind = kind;
  const rescues = !state.facts.nonRescueKinds.includes(kind);
  if (rescues) {
    ability.rescueLine = kept.rescueLine ?? "";
    ability.videoCue = kept.videoCue ?? "";
    if (kind === "GAMBLE") ability.failLine = kept.failLine ?? "";
  }
  stash.set(companion, kept);
  if (state.companionOrigin.get(companion) && !rescues) {
    toast("On Save, this companion's rescue clip (if any) moves to the trash.", "", 6000);
  }
  markStructure();
}

async function newCompanion() {
  const name = h("input", { type: "text" });
  const id = h("input", { type: "text" });
  const kind = h("select", null, state.facts.kinds.map((k) => h("option", { value: k, text: kindLabel(k) })));
  let touched = false;
  name.addEventListener("input", () => {
    if (!touched) id.value = slug(name.value);
  });
  id.addEventListener("input", () => (touched = true));
  const body = h(
    "div",
    null,
    h("p", { text: "Creates an empty companion. Fill in every field, then Save; placeholder stills are drawn for their clips." }),
    h("label", { class: "field" }, h("span", { class: "field-label", text: "Name" }), name),
    h("label", { class: "field" }, h("span", { class: "field-label", text: "Id (fixed once saved)" }), id),
    h("label", { class: "field" }, h("span", { class: "field-label", text: "Ability" }), kind),
  );
  if ((await dialog("New companion", body, [["cancel", "Cancel"], ["ok", "Create", "primary"]])) !== "ok") return;
  const newId = id.value.trim();
  const companions = state.model.companionsFile.companions;
  if (!new RegExp(state.facts.idPattern).test(newId)) return toast("The id must be lowercase letters, digits and single hyphens.", "error");
  const used = new Set([...companions.map((c) => c.id), ...(state.content.companionsFile.companions || []).map((c) => c.id)]);
  if (used.has(newId)) return toast(`The id ${newId} is already used (or was just deleted; save first).`, "error");
  const ability = { kind: kind.value, name: "" };
  if (!state.facts.nonRescueKinds.includes(kind.value)) {
    ability.rescueLine = "";
    if (kind.value === "GAMBLE") ability.failLine = "";
    ability.videoCue = "";
  }
  const companion = {
    id: newId,
    name: name.value.trim(),
    title: "",
    backstory: "",
    personality: { tag: "", line: "" },
    equipment: { name: "", visual: "" },
    visual: "",
    presentation: "",
    ability,
  };
  companions.push(companion);
  state.selectedCompanion = companion;
  markStructure();
}

async function deleteCompanion(companion) {
  const origin = state.companionOrigin.get(companion);
  const text = origin
    ? `Remove ${label(companion)}? On Save they leave companions.json and their media folder (app/src/main/assets/video/companions/${origin}) moves to the editor's trash.`
    : `Discard the new companion ${label(companion)}? They were never saved.`;
  if ((await dialog("Remove companion", h("p", { text }), [["cancel", "Cancel"], ["delete", "Remove", "danger"]])) !== "delete") return;
  const companions = state.model.companionsFile.companions;
  const at = companions.indexOf(companion);
  companions.splice(at, 1);
  if (origin) state.model.deleted.companions.push(origin);
  state.selectedCompanion = companions[Math.min(at, companions.length - 1)] || null;
  markStructure();
}
