// The Stories tab: stories grouped by genre, and an editor for the selected one.
import { clear, dialog, fields, h, selectField, slug, textField, toast } from "./dom.js";
import { releaseRoom, roomCard } from "./room.js";
import { labelText, propLabel } from "./room_math.js";
import { genreOf, markEdited, markStructure, state, storyIndex } from "./state.js";

const LETTERS = "abcdefghijklmnopqrstuvwxyz";
let scene = null; // static/js/scene.js, the props' 3D preview, once it has loaded
const DIFFICULTY_LABELS = { EASY: "Easy", NORMAL: "Normal", HARD: "Hard" };
const SLOT_LAYOUT = [
  ["LEFT_OUTER", "RIGHT_OUTER", "Outer"],
  ["LEFT_FLANK", "RIGHT_FLANK", "Flank"],
  ["LEFT_FRONT", "RIGHT_FRONT", "Front"],
];
const FIELD_LABELS = {
  id: "Id",
  genre: "Genre",
  difficulty: "Difficulty",
  title: "Title",
  logline: "Logline",
  "setting.intro": "Introduction",
  "setting.anchor": "Anchor brief",
  "setting.video": "Intro clip brief",
  "setting.audio": "Ambience note",
  situation: "Situation",
  hint: "Hint",
  video: "Clip brief",
  text: "Card text",
  outcome: "Outcome",
  losing: "Losing",
  options: "Options",
  scenes: "Scenes",
  props: "Props",
  asset: "Asset",
  slot: "Slot",
  yawDeg: "Yaw",
  room: "Room spot",
  "room.x": "Room spot x",
  "room.z": "Room spot z",
  "room.yawDeg": "Room spot yaw",
  swingDuring: "Swing during",
  "epilogue.text": "Epilogue",
  "epilogue.video": "Epilogue clip brief",
  name: "Name",
  backstory: "Backstory",
  "personality.tag": "Personality tag",
  "personality.line": "Personality line",
  "equipment.name": "Equipment",
  presentation: "Entrance line",
  "ability.kind": "Ability kind",
  "ability.name": "Ability name",
  "ability.rescueLine": "Rescue line",
  "ability.failLine": "Fail line",
};

export function storyLabel(entry) {
  return entry.data.title?.trim() || entry.data.id || "(untitled story)";
}

/** "stories[2].scenes[0].options[1].outcome" -> "Red Dust Relay › Scene 1 › Option b › Outcome". */
export function describePath(path) {
  const parts = [];
  let rest = path;
  let entry = null;
  let props = null; // the props a `props[j]` path counts in
  let m = /^stories\[(\d+)\]\.?/.exec(rest);
  if (m) {
    entry = state.model.stories[Number(m[1])];
    parts.push(entry ? storyLabel(entry) : `Story ${Number(m[1]) + 1}`);
    props = entry?.data.props;
    rest = rest.slice(m[0].length);
  } else if ((m = /^companions\[(\d+)\]\.?/.exec(rest))) {
    const companion = state.model.companionsFile.companions[Number(m[1])];
    parts.push(companion?.name?.trim() || companion?.id || `Companion ${Number(m[1]) + 1}`);
    rest = rest.slice(m[0].length);
  } else if ((m = /^lobby\.?/.exec(rest))) {
    parts.push("Lobby");
    props = state.model.lobbyFile?.props;
    rest = rest.slice(m[0].length);
  } else {
    return path === "companions" ? "Companions" : path === "stories" ? "Stories" : path || "Content";
  }
  if ((m = /^scenes\[(\d+)\]\.?/.exec(rest))) {
    parts.push(`Scene ${Number(m[1]) + 1}`);
    rest = rest.slice(m[0].length);
    const scene = entry?.data.scenes?.[Number(m[1])];
    if ((m = /^options\[(\d+)\]\.?/.exec(rest))) {
      // Ids are stable (2026-10-20): the second choice of a scene without `b` is `c`.
      const id = scene?.options?.[Number(m[1])]?.id;
      parts.push(`Option ${typeof id === "string" ? id.split("-").pop() : LETTERS[Number(m[1])]}`);
      rest = rest.slice(m[0].length);
    }
  } else if ((m = /^props\[(\d+)\]\.?/.exec(rest))) {
    parts.push(propName(props, Number(m[1])));
    rest = rest.slice(m[0].length);
  }
  if (rest) parts.push(FIELD_LABELS[rest] || rest);
  return parts.join(" › ");
}

/** "Left flank prop", or "Room prop 2" for the second prop without a slot (2026-10-28); "Prop 3" when it's gone. */
function propName(props, j) {
  if (!Array.isArray(props) || !props[j]) return `Prop ${j + 1}`;
  const label = propLabel(props, j);
  return props[j].slot == null ? labelText(label) : `${labelText(label)} prop`;
}

/** Selects the story with this id, if there is one (the view falls back to the first story). */
export function selectStoryById(id) {
  if (!state.model || !id) return;
  const found = state.model.stories.find((e) => e.origin === id || e.data.id === id);
  if (found) state.selectedStory = found;
}

export function renderStories(view) {
  if (!state.selectedStory || !state.model.stories.includes(state.selectedStory)) state.selectedStory = state.model.stories[0] || null;
  view.append(sidebar(), h("div", { class: "content" }, state.selectedStory ? editor(state.selectedStory) : h("p", { class: "empty", text: "No stories yet." })));
}

function sidebar() {
  const side = h("aside", { class: "sidebar" }, h("button", { type: "button", class: "btn primary small", text: "+ New story", onclick: () => newStory() }));
  for (const genre of state.genres) {
    const entries = state.model.stories
      .filter((e) => e.data.genre === genre.id)
      .sort((a, b) => (a.data.id || "").localeCompare(b.data.id || ""));
    const dot = h("span", { class: "dot" });
    dot.style.background = genre.accent;
    side.append(h("div", { class: "group-title" }, dot, `${genre.name} · ${entries.length}`));
    if (!entries.length) side.append(h("div", { class: "list-item sub", text: "No stories: the lobby shows Coming soon" }));
    for (const entry of entries) side.append(listItem(entry));
  }
  const orphans = state.model.stories.filter((e) => !genreOf(e.data.genre));
  if (orphans.length) {
    side.append(h("div", { class: "group-title", text: "Unknown genre" }));
    for (const entry of orphans) side.append(listItem(entry));
  }
  return side;
}

function listItem(entry) {
  const index = storyIndex(entry);
  const title = h("span", { "data-live-label": "" });
  const refresh = () => (title.textContent = storyLabel(entry));
  title.addEventListener("refresh", refresh);
  refresh();
  const issues = h("span", { class: "badge error", hidden: true, "data-issues-for": `stories[${index}]` });
  return h(
    "button",
    {
      type: "button",
      class: `list-item ${entry === state.selectedStory ? "active" : ""}`,
      onclick: () => {
        state.selectedStory = entry;
        markStructureless();
      },
    },
    h("div", null, title, entry.origin ? null : h("span", { class: "badge new", text: "new" }), entry.data.draft ? h("span", { class: "badge draft", text: "draft" }) : null, issues),
    h("div", { class: "sub", text: entry.data.id || "(no id yet)" }),
  );
}

// Selecting another story only changes the view, not the content.
function markStructureless() {
  import("./app.js").then((app) => app.renderView());
}

function issueSlot(path) {
  const error = h("div", { class: "field-error" });
  const warn = h("div", { class: "field-warn" });
  const wrap = h("div", null, error, warn);
  fields.set(path, { wrap, error, warn, input: null });
  return wrap;
}

function briefDetails(summary, ...children) {
  return h("details", { class: "brief" }, h("summary", { text: summary }), children);
}

function editor(entry) {
  const s = entry.data;
  const index = storyIndex(entry);
  const base = `stories[${index}]`;
  const limits = state.facts.storyLimits;
  const heading = h("h1", { "data-live-label": "" });
  const refreshHeading = () => (heading.textContent = storyLabel(entry));
  heading.addEventListener("refresh", refreshHeading);
  refreshHeading();

  const genreOptions = state.genres.map((g) => [g.id, g.name]);
  if (!genreOf(s.genre)) genreOptions.unshift([s.genre ?? "", `${s.genre ?? "?"} (unknown)`]);
  const difficulties = state.facts.difficulties;
  const difficultyOptions = difficulties.map((d) => [d, DIFFICULTY_LABELS[d] || d]);
  const difficulty = s.difficulty ?? state.facts.defaultDifficulty;
  if (!difficulties.includes(difficulty)) difficultyOptions.unshift([difficulty, `${difficulty} (unknown)`]);

  const out = [
    h(
      "div",
      { class: "editor-head" },
      heading,
      entry.origin
        ? h("button", {
            type: "button",
            class: "btn small",
            text: "Clips",
            title: "This story's videos and thumbnails",
            onclick: () => import("./app.js").then((app) => app.go("clips", entry.origin)),
          })
        : null,
      h("button", { type: "button", class: "btn small", text: "Duplicate", onclick: () => newStory(entry) }),
      h("button", { type: "button", class: "btn small danger", text: "Delete", onclick: () => deleteStory(entry) }),
    ),
  ];
  if (typeof s.draft === "string") {
    out.push(
      h(
        "div",
        { class: "banner warn" },
        h("div", { class: "grow" }, h("strong", { text: "Draft. " }), s.draft),
        h("button", {
          type: "button",
          class: "btn small",
          text: "Mark reviewed",
          title: "Removes the draft note from the file",
          onclick: () => {
            delete s.draft;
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
      h("h2", { text: "Story" }),
      h(
        "div",
        { class: "grid3" },
        textField({
          label: "Id",
          path: `${base}.id`,
          obj: s,
          key: "id",
          readOnly: Boolean(entry.origin),
          hint: entry.origin ? "Fixed after the first save; use Duplicate to make a copy under a new id." : "Lowercase letters, digits and hyphens; usually starts with the genre.",
        }),
        selectField({
          label: "Genre",
          path: `${base}.genre`,
          value: s.genre,
          options: genreOptions,
          onChange: (value) => {
            s.genre = value;
            markStructure();
          },
        }),
        selectField({
          label: "Difficulty",
          path: `${base}.difficulty`,
          value: difficulty,
          options: difficultyOptions,
          hint: "The story's own: it sets the ability uses, the hints and Hard's timer. The story card shows it.",
          onChange: (value) => {
            s.difficulty = value;
            markEdited();
          },
        }),
      ),
      textField({ label: "Title", path: `${base}.title`, obj: s, key: "title", max: limits.title }),
      textField({ label: "Logline (story card)", path: `${base}.logline`, obj: s, key: "logline", max: limits.logline, multiline: true }),
    ),
    h(
      "section",
      { class: "card" },
      h("h2", { text: "Setting" }),
      textField({ label: "Introduction", path: `${base}.setting.intro`, obj: s.setting, key: "intro", max: limits["setting.intro"], multiline: true }),
      briefDetails(
        "Shot brief for the intro clip (never shown to players)",
        textField({ label: "Anchor: the place every clip of this story shows", path: `${base}.setting.anchor`, obj: s.setting, key: "anchor", max: limits["setting.anchor"], multiline: true, brief: true }),
        textField({ label: "Intro clip action", path: `${base}.setting.video`, obj: s.setting, key: "video", max: limits["setting.video"], multiline: true, brief: true }),
        textField({ label: "Ambience note (clip audio is never played)", path: `${base}.setting.audio`, obj: s.setting, key: "audio", max: limits["setting.audio"], multiline: true }),
      ),
    ),
    propsCard(s, base, { kind: "story", storyId: entry.origin }),
    roomCard(s, base),
  );
  s.scenes.forEach((scene, k) => out.push(sceneCard(s, scene, k, base, limits)));
  out.push(
    h(
      "section",
      { class: "card" },
      h("h2", { text: "Epilogue" }),
      textField({ label: "Epilogue (shown after a win)", path: `${base}.epilogue.text`, obj: s.epilogue, key: "text", max: limits["epilogue.text"], multiline: true }),
      briefDetails("Shot brief for the epilogue clip", textField({ label: "Epilogue clip action", path: `${base}.epilogue.video`, obj: s.epilogue, key: "video", max: limits["epilogue.video"], multiline: true, brief: true })),
    ),
  );
  return out;
}

/**
 * The six-slot prop picker of a story or of the lobby ([s] holds `props`; errors are reported under `${base}.props`),
 * with the 3D preview of how they'll stand around the window. [screen] says what the preview's screen shows:
 * {kind: "story", storyId} (null until the story is saved) or {kind: "lobby"}. A story's further props stand only in
 * the room (2026-10-28): the Room card adds them, and a story full to its cap takes no more here either.
 */
export function propsCard(s, base, screen) {
  if (!Array.isArray(s.props)) s.props = [];
  const assets = [["", "— none —"], ...state.catalogIds.map((id) => [id, id])];
  const story = screen.kind === "story";
  const full = story && s.props.length >= state.facts.maxStoryProps;
  const row = (slot, label) => {
    const prop = s.props.find((p) => p.slot === slot);
    const index = prop ? s.props.indexOf(prop) : -1;
    const select = h("select", null, assets.map(([value, text]) => h("option", { value, text })));
    select.value = prop?.asset ?? "";
    if (!prop && full) {
      select.disabled = true;
      select.title = `This story has ${state.facts.maxStoryProps} props, the most it can have: remove one in the Room card to use this slot`;
    }
    const yaw = h("input", { type: "number", step: "5", value: String(prop?.yawDeg ?? 0), disabled: !prop, title: "Yaw in degrees" });
    select.addEventListener("change", () => {
      const current = s.props.find((p) => p.slot === slot);
      if (!select.value && current) {
        s.props.splice(s.props.indexOf(current), 1);
        markStructure();
      } else if (select.value && current) {
        current.asset = select.value;
        markEdited();
      } else if (select.value) {
        s.props.push({ asset: select.value, slot, yawDeg: 0 });
        markStructure();
      }
    });
    yaw.addEventListener("input", () => {
      const current = s.props.find((p) => p.slot === slot);
      if (!current) return;
      const value = Number(yaw.value || 0);
      current.yawDeg = Number.isFinite(value) ? value : 0;
      markEdited();
    });
    const error = h("div", { class: "field-error" });
    const warn = h("div", { class: "field-warn" });
    const container = h("div", { class: "field" }, h("div", { class: "prop-row" }, h("span", { class: "slot", text: label }), select, yaw), error, warn);
    if (index >= 0) {
      for (const key of ["asset", "slot", "yawDeg"]) fields.set(`${base}.props[${index}].${key}`, { wrap: container, error, warn, input: select });
    }
    return container;
  };
  const left = SLOT_LAYOUT.map(([l, , label]) => row(l, `Left ${label.toLowerCase()}`));
  const right = SLOT_LAYOUT.map(([, r, label]) => row(r, `Right ${label.toLowerCase()}`));
  return h(
    "section",
    { class: "card" },
    h("h2", { text: story ? `Props around the window (${state.facts.maxWindowProps} slots)` : `Props (up to ${state.facts.maxWindowProps}, standing around the screen)` }),
    story
      ? h("p", {
          class: "field-hint",
          text: `In Full Space these stand in your room too. Up to ${state.facts.maxStoryProps} props in all: the Room card's + Add prop stands more, only in the room.`,
        })
      : null,
    h(
      "div",
      { class: "props-layout" },
      h("div", null, h("div", { class: "props-grid" }, h("div", null, left), h("div", null, right)), screen.kind === "story" ? swingDuring(s, base) : null),
      previewPane(s, screen),
    ),
    issueSlot(`${base}.props`),
  );
}

/**
 * When the story's swinging props move (2026-10-22): a tick per moment, written in the moments' order as
 * `swingDuring`, and left out when none is ticked. A prop swings when the Props tab gives it a swing.
 */
function swingDuring(s, base) {
  const moments = state.facts.moments;
  const label = (moment, i) => (i === 0 ? "Intro" : i === moments.length - 1 ? "Epilogue" : `Scene ${i}`);
  const boxes = moments.map((moment, i) => {
    const box = h("input", { type: "checkbox", checked: (s.swingDuring || []).includes(moment) });
    box.addEventListener("change", () => {
      const chosen = new Set(Array.isArray(s.swingDuring) ? s.swingDuring : []);
      if (box.checked) chosen.add(moment);
      else chosen.delete(moment);
      const list = moments.filter((m) => chosen.has(m));
      if (list.length) s.swingDuring = list;
      else delete s.swingDuring;
      markEdited();
    });
    return h("label", { class: "swing-moment" }, box, label(moment, i));
  });
  const error = h("div", { class: "field-error" });
  const warn = h("div", { class: "field-warn" });
  const wrap = h(
    "div",
    { class: "field swing-during" },
    h("span", { class: "field-label", text: "Swinging props move during" }),
    h("div", { class: "row wrap" }, boxes),
    h("p", { class: "field-hint", text: "A prop swings when the Props tab gives it a swing (the bell tower's bell). It hangs still at other times, on the results and with Reduce Motion." }),
    error,
    warn,
  );
  fields.set(`${base}.swingDuring`, { wrap, error, warn, input: boxes[0]?.firstChild });
  return wrap;
}

/**
 * The props in 3D, beside the picker: scene.js loads on first use, and if it can't start here the picker still works.
 * It follows the picker's edits live (they're `edited` events), and a re-render of the page mounts it again.
 */
function previewPane(s, screen) {
  const stage = h("div", { class: "scene-preview" });
  const legend = h("div", { class: "scene-legend" });
  import("./scene.js")
    .then((module) => {
      scene = module;
      module.mountScene(stage, legend, { owner: s, screen, facts: state.facts, config: state.content.scene });
    })
    .catch((e) => clear(stage).append(h("p", { class: "scene-hint", text: `The 3D preview can't start in this browser (${e.message}).` })));
  return h("div", { class: "scene-pane" }, stage, legend);
}

/** Before the view re-renders (app.js): parks the 3D preview, or frees it unless [keep] (Stories or Lobby again). */
export function releasePreview(keep) {
  scene?.releasePreview(keep);
  releaseRoom(keep);
}

function sceneCard(s, scene, k, base, limits) {
  const spath = `${base}.scenes[${k}]`;
  const hintField = textField({ label: "Hint (shown on Easy stories; warns off a losing card)", path: `${spath}.hint`, obj: scene, key: "hint", max: limits["scene.hint"] });
  const hintInput = hintField.querySelector("input");
  const quote = h("button", {
    type: "button",
    class: "btn small",
    text: "“ ”",
    title: "Wrap the hint in curly quotes",
    onclick: () => {
      const text = (scene.hint || "").replace(/^[“"]+|[”"]+$/g, "");
      scene.hint = `“${text}”`;
      hintInput.value = scene.hint;
      hintInput.dispatchEvent(new Event("input"));
    },
  });
  const hintRow = h("div", { class: "hint-row" });
  hintInput.before(hintRow);
  hintRow.append(hintInput, quote);
  const facts = state.facts;
  const removable = scene.options.length > facts.minOptions;
  const options = scene.options.map((option, j) => optionCard(scene, option, j, spath, limits, removable));
  const add =
    scene.options.length < facts.maxOptions
      ? h("button", { type: "button", class: "btn small add-choice", text: "+ Add choice", title: "A scene has 2 or 3 choices", onclick: () => addOption(s, scene, k) })
      : null;
  return h(
    "section",
    { class: "card" },
    h("h2", { text: `Scene ${k + 1}` }),
    textField({ label: "Situation (introduces the choices)", path: `${spath}.situation`, obj: scene, key: "situation", max: limits["scene.situation"], multiline: true }),
    hintField,
    briefDetails(`Shot brief for the ${scene.id} clip`, textField({ label: "Scene clip action", path: `${spath}.video`, obj: scene, key: "video", max: limits["scene.video"], multiline: true, brief: true })),
    h("h3", { text: `Choices (${facts.minOptions} or ${facts.maxOptions}, shuffled in the app; at least one safe and one losing)` }),
    h("div", { class: "grid3" }, options, add),
    issueSlot(`${spath}.options`),
  );
}

function optionCard(scene, option, j, spath, limits, removable) {
  const opath = `${spath}.options[${j}]`;
  const losing = h("input", { type: "checkbox", checked: option.losing === true });
  losing.addEventListener("change", () => {
    option.losing = losing.checked;
    markStructure();
  });
  const remove = removable
    ? h("button", { type: "button", class: "btn small danger", text: "Remove", title: "Remove this choice", onclick: () => removeOption(scene, option) })
    : null;
  return h(
    "div",
    { class: `option ${option.losing ? "losing" : ""}` },
    h(
      "div",
      { class: "option-head" },
      h("span", { text: `Option ${option.id}` }),
      h("span", { class: "option-tools" }, h("label", { class: "losing-toggle" }, losing, option.losing ? "Losing card" : "Losing?"), remove),
    ),
    textField({ label: "Card text", path: `${opath}.text`, obj: option, key: "text", max: limits["option.text"] }),
    textField({ label: option.losing ? "Outcome (the danger, before any rescue)" : "Outcome", path: `${opath}.outcome`, obj: option, key: "outcome", max: limits["option.outcome"], multiline: true }),
    briefDetails(`Shot brief (${option.losing ? "DANGER, 4 s, plays once" : "SAFE, 6 s loop"})`, textField({ label: "Clip action", path: `${opath}.video`, obj: option, key: "video", max: limits["option.video"], multiline: true, brief: true })),
  );
}

/**
 * Adds a choice under the first free letter, in letter order (ids are stable, so each choice keeps its clip). A letter
 * whose choice was removed since the last save stays taken until Save trashes that choice's media.
 */
function addOption(s, scene, k) {
  const ids = new Set(scene.options.map((o) => o.id));
  const saved = state.content?.stories.find((e) => e.origin && e.origin === s.id)?.data.scenes?.[k]?.options?.map((o) => o.id) || [];
  const letters = state.facts.optionLetters;
  const id = letters.map((l) => `${scene.id}-${l}`).find((candidate) => !ids.has(candidate) && !saved.includes(candidate));
  if (!id) return toast(`Save first: a choice of ${scene.id} was just removed, and Save moves its clip to the trash.`, "error");
  const option = { id, text: "", losing: false, outcome: "", video: "" };
  const at = scene.options.findIndex((o) => typeof o.id === "string" && o.id > id);
  scene.options.splice(at < 0 ? scene.options.length : at, 0, option);
  markStructure();
}

async function removeOption(scene, option) {
  const text = `Remove choice ${option.id} (“${option.text?.trim() || "untitled"}”)? On Save its clip and thumbnail move to the editor's trash; the other choices keep their ids and clips.`;
  if ((await dialog("Remove choice", h("p", { text }), [["cancel", "Cancel"], ["remove", "Remove", "danger"]])) !== "remove") return;
  scene.options.splice(scene.options.indexOf(option), 1);
  markStructure();
}

function blankStory(id, genre, title) {
  const facts = state.facts;
  return {
    version: 1,
    id,
    genre,
    difficulty: facts.defaultDifficulty,
    title,
    logline: "",
    setting: { intro: "", anchor: "", video: "", audio: "" },
    props: [],
    scenes: facts.sceneIds.map((sid) => ({
      id: sid,
      situation: "",
      video: "",
      hint: "",
      options: facts.optionLetters.map((letter) => ({ id: `${sid}-${letter}`, text: "", losing: false, outcome: "", video: "" })),
    })),
    epilogue: { text: "", video: "" },
  };
}

function usedStoryIds() {
  return new Set([...state.model.stories.map((e) => e.data.id), ...state.content.stories.map((e) => e.origin)]);
}

async function newStory(from) {
  const genre = h("select", null, state.genres.map((g) => h("option", { value: g.id, text: g.name })));
  genre.value = from?.data.genre || state.selectedStory?.data.genre || state.genres[0]?.id;
  const title = h("input", { type: "text", value: from ? `${from.data.title} (copy)` : "" });
  const id = h("input", { type: "text" });
  let idTouched = false;
  const suggest = () => {
    if (!idTouched) id.value = `${genre.value.toLowerCase()}-${slug(title.value) || "new-story"}`;
  };
  title.addEventListener("input", suggest);
  genre.addEventListener("change", suggest);
  id.addEventListener("input", () => (idTouched = true));
  suggest();
  const body = h(
    "div",
    null,
    from ? h("p", { text: `Copies the text of “${storyLabel(from)}” into a new story (no media, no draft note).` }) : h("p", { text: "Creates an empty Normal story with 3 scenes of 3 choices. Fill in every field, mark the losing cards (one or two a scene), set the difficulty, then Save. A scene can drop to 2 choices." }),
    h("label", { class: "field" }, h("span", { class: "field-label", text: "Genre" }), genre),
    h("label", { class: "field" }, h("span", { class: "field-label", text: "Title" }), title),
    h("label", { class: "field" }, h("span", { class: "field-label", text: "Id (fixed once saved; names the media folder)" }), id),
  );
  if ((await dialog(from ? "Duplicate story" : "New story", body, [["cancel", "Cancel"], ["ok", from ? "Duplicate" : "Create", "primary"]])) !== "ok") return;
  const newId = id.value.trim();
  if (!new RegExp(state.facts.idPattern).test(newId)) return toast("The id must be lowercase letters, digits and single hyphens.", "error");
  if (usedStoryIds().has(newId)) return toast(`The id ${newId} is already used (or was just deleted; save first).`, "error");
  const data = from ? structuredClone(from.data) : blankStory(newId, genre.value, title.value.trim());
  delete data.draft;
  data.id = newId;
  data.genre = genre.value;
  data.title = title.value.trim();
  const entry = { origin: null, data };
  state.model.stories.push(entry);
  state.selectedStory = entry;
  markStructure();
}

async function deleteStory(entry) {
  const name = storyLabel(entry);
  const text = entry.origin
    ? `Delete “${name}”? On Save its two JSON files are deleted and its media folder (app/src/main/assets/video/${entry.origin}) moves to the editor's trash. git keeps the history.`
    : `Discard the new story “${name}”? It was never saved.`;
  if ((await dialog("Delete story", h("p", { text }), [["cancel", "Cancel"], ["delete", "Delete", "danger"]])) !== "delete") return;
  const list = state.model.stories;
  const at = list.indexOf(entry);
  list.splice(at, 1);
  if (entry.origin) state.model.deleted.stories.push(entry.origin);
  state.selectedStory = list[Math.min(at, list.length - 1)] || null;
  markStructure();
}
