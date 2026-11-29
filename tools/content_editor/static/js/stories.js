// The Stories tab: stories grouped by genre, and an editor for the selected one.
import { api, musicUrl } from "./api.js";
import { applyReport, clear, dialog, fields, formatBytes, h, pick, selectField, slug, textField, toast } from "./dom.js";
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
  "prelude.text": "Prelude",
  "prelude.video": "Prelude clip brief",
  "gate.kind": "Gate game",
  "gate.offer": "Gate offer",
  "gate.offerVideo": "Gate offer clip brief",
  "gate.outcome": "Gate loss outcome",
  "gate.video": "Gate loss clip brief",
  breach: "Hold the Gate",
  "breach.kind": "Hold the Gate game",
  "breach.after": "Hold the Gate after scene",
  "breach.offer": "Hold the Gate offer",
  "breach.offerVideo": "Hold the Gate offer clip brief",
  "breach.outcome": "Hold the Gate loss outcome",
  "breach.video": "Hold the Gate loss clip brief",
  console: "The Last Word",
  "console.kind": "The Last Word game",
  "console.after": "The Last Word after scene",
  "console.offer": "The Last Word offer",
  "console.offerVideo": "The Last Word offer clip brief",
  "console.cut": "The Last Word cut",
  "console.cutVideo": "The Last Word cut clip brief",
  "console.win": "The Last Word win",
  "console.winVideo": "The Last Word win clip brief",
  "console.lose": "The Last Word loss",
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
  music: "Music",
  openingMusic: "Opening music",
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
    side.append(
      h(
        "div",
        { class: "group-title" },
        dot,
        `${genre.name} · ${entries.length}`,
        genre.hidden === true ? h("span", { class: "badge hidden-tag", text: "hidden", title: "Hidden on the Lobby tab: the lobby leaves this genre and its stories out" }) : null,
      ),
    );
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
    h(
      "div",
      null,
      title,
      entry.origin ? null : h("span", { class: "badge new", text: "new" }),
      entry.data.draft ? h("span", { class: "badge draft", text: "draft" }) : null,
      entry.data.hidden === true ? h("span", { class: "badge hidden-tag", text: "hidden", title: "Hidden from players: the lobby leaves it out" }) : null,
      issues,
    ),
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

/** Hidden from players (2026-11-27): the lobby leaves the story out; it stays in the files and the checks. */
function hiddenField(s, base) {
  const genre = genreOf(s.genre);
  const box = h("input", { type: "checkbox", checked: s.hidden === true });
  box.addEventListener("change", () => {
    if (box.checked) s.hidden = true;
    else delete s.hidden;
    markStructure();
  });
  const hint =
    genre?.hidden === true
      ? `Its genre, ${genre.name}, is hidden on the Lobby tab, so the lobby leaves this story out either way.`
      : "The lobby leaves a hidden story out. It stays here, in the checks and in the app's files.";
  return h("div", { class: "field" }, h("label", { class: "losing-toggle" }, box, "Hidden from players"), h("div", { class: "field-hint", text: hint }), issueSlot(`${base}.hidden`));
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
      hiddenField(s, base),
      textField({ label: "Title", path: `${base}.title`, obj: s, key: "title", max: limits.title }),
      textField({ label: "Logline (story card)", path: `${base}.logline`, obj: s, key: "logline", max: limits.logline, multiline: true }),
    ),
    h(
      "section",
      { class: "card" },
      h("h2", { text: "Setting" }),
      textField({ label: "Introduction", path: `${base}.setting.intro`, obj: s.setting, key: "intro", multiline: true }),
      briefDetails(
        "Shot brief for the intro clip (never shown to players)",
        textField({ label: "Anchor: the place every clip of this story shows", path: `${base}.setting.anchor`, obj: s.setting, key: "anchor", max: limits["setting.anchor"], multiline: true, brief: true }),
        textField({ label: "Intro clip action", path: `${base}.setting.video`, obj: s.setting, key: "video", max: limits["setting.video"], multiline: true, brief: true }),
        textField({ label: "Ambience note (clip audio is never played)", path: `${base}.setting.audio`, obj: s.setting, key: "audio", max: limits["setting.audio"], multiline: true }),
      ),
    ),
    gateCard(s, base, limits),
    preludeCard(s, base, limits),
    breachCard(s, base, limits),
    consoleCard(s, base, limits),
    musicCard(s, base),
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
 * A story's prelude (2026-11-25): an optional beat between the intro and scene 1, with its own text (no limit, like the
 * introduction) and clip. Adding one gives the shot list a `prelude` clip; removing it also drops its swing moment.
 */
/**
 * The story's gate (2026-11-25): an optional opening mini-game after the intro and before the prelude, Gatehouse Lockdown.
 * The console shows its offer with "Bar the gate" over its own clip (`gate-offer`, looping like a scene's); a win goes on
 * to the story, and a loss plays its outcome and its clip (`gate`) like a losing choice's danger, and the story ends there,
 * whoever the companion is (nobody rescues after a danger since 2026-11-28).
 */
function gateCard(s, base, limits) {
  const card = h("section", { class: "card gate-card" }, h("h2", { text: "Gate" }));
  if (!s.gate) {
    card.append(
      h("p", { class: "field-hint", text: "An optional mini-game after the intro and before the prelude: the player bars the castle gate in the room. Losing it ends the story, whoever the companion is." }),
      h("button", {
        type: "button",
        class: "btn small",
        text: "+ Add the gate",
        onclick: () => {
          s.gate = { kind: "GATE", offer: "", offerVideo: "", outcome: "", video: "" };
          markStructure();
        },
      }),
    );
    return card;
  }
  card.append(
    textField({ label: "Offer (the console's text with \u201cBar the gate\u201d)", path: `${base}.gate.offer`, obj: s.gate, key: "offer", max: limits["gate.offer"], multiline: true }),
    briefDetails(
      "Shot brief for the gate's offer clip",
      textField({ label: "Gate offer clip action", path: `${base}.gate.offerVideo`, obj: s.gate, key: "offerVideo", max: limits["gate.offerVideo"], multiline: true, brief: true }),
    ),
    textField({ label: "Outcome when the gate falls (like a losing choice's)", path: `${base}.gate.outcome`, obj: s.gate, key: "outcome", max: limits["gate.outcome"], multiline: true }),
    briefDetails(
      "Shot brief for the gate's loss clip",
      textField({ label: "Gate loss clip action", path: `${base}.gate.video`, obj: s.gate, key: "video", max: limits["gate.video"], multiline: true, brief: true }),
    ),
    h("button", {
      type: "button",
      class: "btn small danger",
      text: "Remove the gate",
      onclick: () => {
        delete s.gate;
        markStructure();
      },
    }),
  );
  return card;
}

function preludeCard(s, base, limits) {
  const card = h("section", { class: "card prelude-card" }, h("h2", { text: "Prelude" }));
  if (!s.prelude) {
    card.append(
      h("p", { class: "field-hint", text: "An optional beat after the intro and before scene 1, with its own text and clip." }),
      h("button", {
        type: "button",
        class: "btn small",
        text: "+ Add a prelude",
        onclick: () => {
          s.prelude = { text: "", video: "" };
          markStructure();
        },
      }),
    );
    return card;
  }
  card.append(
    textField({ label: "Prelude (after the intro, before scene 1)", path: `${base}.prelude.text`, obj: s.prelude, key: "text", multiline: true }),
    briefDetails(
      "Shot brief for the prelude clip",
      textField({ label: "Prelude clip action", path: `${base}.prelude.video`, obj: s.prelude, key: "video", max: limits["prelude.video"], multiline: true, brief: true }),
    ),
    h("button", {
      type: "button",
      class: "btn small danger",
      text: "Remove the prelude",
      onclick: () => {
        delete s.prelude;
        if (Array.isArray(s.swingDuring)) {
          s.swingDuring = s.swingDuring.filter((m) => m !== state.facts.prelude);
          if (!s.swingDuring.length) delete s.swingDuring;
        }
        markStructure();
      },
    }),
  );
  return card;
}

/**
 * The story's breach (Hold the Gate, 2026-11-27): an optional mini-game between two scenes, after the scene it names
 * (`after`), laid out as the gate. The console shows its offer over its own clip (`breach-offer`); a win goes on to the
 * next scene, and a loss plays its outcome and its clip (`breach`) like a losing choice's danger, and the story ends
 * there, whoever the companion is (nobody rescues after a danger since 2026-11-28). The shot list puts its two clips
 * after that scene's choices.
 */
function breachCard(s, base, limits) {
  const card = h("section", { class: "card breach-card" }, h("h2", { text: "Hold the Gate" }));
  const scenes = Array.isArray(s.scenes) ? s.scenes : [];
  if (!s.breach) {
    card.append(
      h("p", {
        class: "field-hint",
        text: "An optional mini-game between two scenes: after the scene you pick, the player holds the barred castle gate against a battering ram in the room. Losing it ends the story, whoever the companion is.",
      }),
      h("button", {
        type: "button",
        class: "btn small",
        text: "+ Add Hold the Gate",
        onclick: () => {
          s.breach = { kind: "BREACH", after: scenes[0]?.id ?? state.facts.sceneIds[0], offer: "", offerVideo: "", outcome: "", video: "" };
          markStructure();
        },
      }),
    );
    return card;
  }
  const after = typeof s.breach.after === "string" ? s.breach.after : "";
  const options = scenes.map((scene, k) => [scene.id, `Scene ${k + 1} (${scene.id})`]);
  if (!scenes.some((scene) => scene.id === after)) options.unshift([after, after ? `${after} (not a scene of this story)` : "— pick a scene —"]);
  const { breachOffer, breach } = state.facts;
  card.append(
    h(
      "div",
      { class: "grid3" },
      selectField({
        label: "After scene",
        path: `${base}.breach.after`,
        value: after,
        options,
        onChange: (value) => {
          s.breach.after = value;
          markEdited();
        },
      }),
    ),
    h("p", {
      class: "field-hint",
      text: `Played once that scene's choice has played out, before the next scene: its offer clip (${breachOffer}) plays while it waits, and a win goes on to the next scene. The gate breached plays its loss clip (${breach}) like a losing choice's danger, and the story ends there, whoever the companion is.`,
    }),
    textField({ label: "Offer (the console's text while the game waits)", path: `${base}.breach.offer`, obj: s.breach, key: "offer", max: limits["breach.offer"], multiline: true }),
    briefDetails(
      "Shot brief for the Hold the Gate offer clip",
      textField({ label: "Offer clip action", path: `${base}.breach.offerVideo`, obj: s.breach, key: "offerVideo", max: limits["breach.offerVideo"], multiline: true, brief: true }),
    ),
    textField({ label: "Outcome when the gate is breached (like a losing choice's)", path: `${base}.breach.outcome`, obj: s.breach, key: "outcome", max: limits["breach.outcome"], multiline: true }),
    briefDetails(
      "Shot brief for the Hold the Gate loss clip",
      textField({ label: "Loss clip action", path: `${base}.breach.video`, obj: s.breach, key: "video", max: limits["breach.video"], multiline: true, brief: true }),
    ),
    h("button", {
      type: "button",
      class: "btn small danger",
      text: "Remove Hold the Gate",
      onclick: () => {
        delete s.breach;
        markStructure();
      },
    }),
  );
  return card;
}

/**
 * The story's console game (The Last Word, 2026-11-29): an optional mini-game after the scene it names (`after`), in two parts.
 * That scene's safe choice leads to its offer, over its own clip (`console-offer`). The word found, the window comes back on
 * the cut (`console-cut`), which says why the glass can be broken now; the lever slammed, the win plays (`console-win`). A
 * lost word game plays the losing choice it names (`lose`), and the story ends there. The shot list puts its clips after that
 * scene's choices.
 */
function consoleCard(s, base, limits) {
  const card = h("section", { class: "card console-card" }, h("h2", { text: "The Last Word" }));
  const scenes = Array.isArray(s.scenes) ? s.scenes : [];
  if (!s.console) {
    card.append(
      h("p", {
        class: "field-hint",
        text: "An optional mini-game after a scene: in the room, the player finds the one word that shuts Nine down, then breaks the glass and pulls the lever. Losing it ends the story, whoever the companion is.",
      }),
      h("button", {
        type: "button",
        class: "btn small",
        text: "+ Add The Last Word",
        onclick: () => {
          const scene = scenes[scenes.length - 1];
          const lose = (scene?.options ?? []).find((o) => o.losing)?.id ?? "";
          s.console = { kind: "STOPWORD", after: scene?.id ?? state.facts.sceneIds[0], offer: "", offerVideo: "", cut: "", cutVideo: "", win: "", winVideo: "", lose };
          markStructure();
        },
      }),
    );
    return card;
  }
  const c = s.console;
  const after = typeof c.after === "string" ? c.after : "";
  const options = scenes.map((scene, k) => [scene.id, `Scene ${k + 1} (${scene.id})`]);
  if (!scenes.some((scene) => scene.id === after)) options.unshift([after, after ? `${after} (not a scene of this story)` : "— pick a scene —"]);
  const losing = (scenes.find((scene) => scene.id === after)?.options ?? []).filter((o) => o.losing).map((o) => [o.id, `${o.id}: ${o.text}`]);
  if (!losing.some(([id]) => id === c.lose)) losing.unshift([c.lose, c.lose ? `${c.lose} (not a losing choice of that scene)` : "— pick a losing choice —"]);
  const { consoleOffer, consoleCut, consoleWin } = state.facts;
  card.append(
    h(
      "div",
      { class: "grid3" },
      selectField({
        label: "After scene",
        path: `${base}.console.after`,
        value: after,
        options,
        onChange: (value) => {
          c.after = value;
          markStructure();
        },
      }),
      selectField({
        label: "Its loss plays",
        path: `${base}.console.lose`,
        value: c.lose,
        options: losing,
        onChange: (value) => {
          c.lose = value;
          markEdited();
        },
      }),
    ),
    h("p", {
      class: "field-hint",
      text: `Played once that scene's safe choice has played out: its offer clip (${consoleOffer}) plays while the words wait. The word found, the cut (${consoleCut}) says why the glass can be broken and offers the lever; the lever slammed, the win (${consoleWin}) plays, then the story goes on. A lost word game plays the losing choice above, and the story ends there. When the game can't run, the cut and the win play with Continue.`,
    }),
    textField({ label: "Offer (the console's text while the words wait)", path: `${base}.console.offer`, obj: c, key: "offer", max: limits["console.offer"], multiline: true }),
    briefDetails(
      "Shot brief for The Last Word offer clip",
      textField({ label: "Offer clip action", path: `${base}.console.offerVideo`, obj: c, key: "offerVideo", max: limits["console.offerVideo"], multiline: true, brief: true }),
    ),
    textField({ label: "Cut (between the words and the lever: why the glass can be broken)", path: `${base}.console.cut`, obj: c, key: "cut", max: limits["console.cut"], multiline: true }),
    briefDetails(
      "Shot brief for The Last Word cut clip",
      textField({ label: "Cut clip action", path: `${base}.console.cutVideo`, obj: c, key: "cutVideo", max: limits["console.cutVideo"], multiline: true, brief: true }),
    ),
    textField({ label: "Win (once the lever is slammed)", path: `${base}.console.win`, obj: c, key: "win", max: limits["console.win"], multiline: true }),
    briefDetails(
      "Shot brief for The Last Word win clip",
      textField({ label: "Win clip action", path: `${base}.console.winVideo`, obj: c, key: "winVideo", max: limits["console.winVideo"], multiline: true, brief: true }),
    ),
    h("button", {
      type: "button",
      class: "btn small danger",
      text: "Remove The Last Word",
      onclick: () => {
        delete s.console;
        markStructure();
      },
    }),
  );
  return card;
}

const MUSIC_TYPES = ".mp3,audio/mpeg";

/**
 * The story's score (2026-10-28): a pick from the scores in app/src/main/assets/music, written as `music` and left out
 * for none, with a player. In the app it loops under the whole story and dips while the narration reads; stories may
 * share one. Its opening music (2026-11-26), written as `openingMusic`, plays instead from the intro through the gate,
 * crossfading into the score at the prelude. Adding a score puts it in that folder at once: a pick's button picks it
 * there, and an .mp3 dropped on the card becomes the score of a story without one. Save writes the picks. The list
 * below holds every score, and deletes one no saved story uses.
 */
function musicCard(s, base) {
  const body = h("div");
  const card = h("section", { class: "card music-card" }, h("h2", { text: "Music" }), body);
  const draw = () => {
    clear(body).append(...musicBody(s, base, draw));
    applyReport(state.report);
  };
  if (state.music) draw();
  else {
    body.append(h("p", { class: "field-hint", text: "Loading the scores…" }));
    loadMusic().then(draw);
  }
  card.addEventListener("dragover", (e) => {
    if (![...(e.dataTransfer?.items || [])].some((item) => item.kind === "file")) return;
    e.preventDefault();
    card.classList.add("dragover");
  });
  card.addEventListener("dragleave", () => card.classList.remove("dragover"));
  card.addEventListener("drop", (e) => {
    e.preventDefault();
    card.classList.remove("dragover");
    const file = e.dataTransfer?.files?.[0];
    if (file) addScore(s, file, draw, s.music ? null : "music");
  });
  return card;
}

async function loadMusic() {
  const res = await api.music();
  if (res.ok) state.music = res.body;
  else {
    toast(`The scores didn't load: ${res.body.error}`, "error", 10000);
    state.music = { folder: "app/src/main/assets/music", pattern: "^[a-z][a-z0-9_]*$", tracks: [], strays: [] };
  }
}

/** The picks (the score, and the opening music, 2026-11-26), each with its errors and player, and the folder's scores. */
function musicBody(s, base, redraw) {
  return [
    h("p", {
      class: "field-hint",
      text: "The score loops quietly under the whole story, from the introduction through the results, and dips while the narration reads. Opening music, if you pick one, plays instead from the introduction through the gate, until the prelude (or scene 1), where the score takes over with a crossfade. Stories can share a score. Drop an .mp3 on this card to add one; Save keeps the picks.",
    }),
    ...scorePicker(s, base, "music", "Score", redraw),
    ...scorePicker(s, base, "openingMusic", "Opening music (the introduction and the gate)", redraw),
    scoreList(s, redraw),
  ];
}

/** One pick of a score for [key] (`music` or `openingMusic`), left out for none: its list, add button, errors and player. */
function scorePicker(s, base, key, label, redraw) {
  const { tracks } = state.music;
  const current = s[key] ?? "";
  const options = [["", "— none —"], ...tracks.map((t) => [t.id, t.info?.length ? `${t.id} (${t.info[0].split(",")[0]})` : t.id])];
  if (current && !tracks.some((t) => t.id === current)) options.push([current, `${current} (missing)`]);
  const select = h("select", null, options.map(([value, text]) => h("option", { value, text })));
  select.value = current;
  const player = h("div", { class: "music-player" });
  const track = tracks.find((t) => t.id === select.value);
  if (track) {
    player.append(
      h("audio", { controls: true, preload: "none", src: musicUrl(track.path, track.version) }),
      h("div", { class: "clip-meta", text: [track.name, ...track.info, formatBytes(track.size)].join(" · ") }),
      track.warnings.map((w) => h("div", { class: "field-warn", text: w })),
    );
  }
  select.addEventListener("change", () => {
    if (select.value) s[key] = select.value;
    else delete s[key];
    redraw(); // the list below shows who uses each score
    markEdited();
  });
  const error = h("div", { class: "field-error" });
  const warn = h("div", { class: "field-warn" });
  const field = h(
    "div",
    { class: "field" },
    h("span", { class: "field-label", text: label }),
    h(
      "div",
      { class: "row" },
      select,
      h("button", { type: "button", class: "btn small", text: "Add a score…", onclick: () => pick(MUSIC_TYPES, (file) => addScore(s, file, redraw, key)) }),
    ),
    error,
    warn,
  );
  fields.set(`${base}.${key}`, { wrap: field, error, warn, input: select });
  return [field, player];
}

/**
 * Every score in the folder with its length and the stories that pick it (edits included), and the files no story can
 * name. A score no story picks, saved or not, can be deleted.
 */
function scoreList(s, redraw) {
  const { folder, tracks, strays } = state.music;
  const rows = tracks.map((t) => {
    const users = state.model.stories.filter((e) => e.data.music === t.id || e.data.openingMusic === t.id).map(storyLabel);
    const kept = users.length > 0 || t.usedBy.length > 0;
    return h(
      "li",
      { class: "music-row" },
      h("span", { class: "mono", text: t.name }),
      h("span", { class: "clip-meta grow", text: [...t.info, formatBytes(t.size), users.length ? `used by ${users.join(", ")}` : "no story uses it"].join(" · ") }),
      kept ? null : h("button", { type: "button", class: "btn small danger", text: "Delete", onclick: () => deleteScore(t, redraw) }),
    );
  });
  const strayRows = strays.map((path) =>
    h(
      "li",
      { class: "music-row" },
      h("span", { class: "mono", text: path.split("/").pop() }),
      h("span", { class: "field-warn grow", text: "No story can name it: a score is a lower-case name of letters, digits and underscores, ending in .mp3" }),
      h("button", { type: "button", class: "btn small danger", text: "Move to trash", onclick: () => trashStray(path, redraw) }),
    ),
  );
  return h(
    "details",
    { class: "brief music-list", open: strays.length > 0 },
    h("summary", { text: `Scores in ${folder} (${tracks.length})` }),
    rows.length || strayRows.length ? h("ul", null, rows, strayRows) : h("p", { class: "field-hint", text: "None yet: add one above." }),
  );
}

/** A score's name from its file's: "Stone_Against_Sky.mp3" -> "stone_against_sky". */
function scoreId(fileName) {
  const id = fileName
    .replace(/\.mp3$/i, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "_")
    .replace(/^_+|_+$/g, "");
  return /^[a-z]/.test(id) ? id : `score_${id}`.replace(/_+$/, "");
}

/** Adds [file] as a score, and picks it for [key] (`music` or `openingMusic`) unless [key] is null. */
async function addScore(s, file, redraw, key = "music") {
  if (!/\.mp3$/i.test(file.name)) return toast("Choose an .mp3 file.", "error");
  const id = scoreId(file.name);
  if (!new RegExp(state.music.pattern).test(id)) return toast(`${file.name} doesn't make a score name; rename the file with letters and digits.`, "error");
  const existing = state.music.tracks.find((t) => t.id === id);
  if (existing) {
    const users = existing.usedBy.length ? ` ${existing.usedBy.join(", ")} use${existing.usedBy.length === 1 ? "s" : ""} it.` : "";
    const text = `${existing.name} is already a score.${users} Replace it with ${file.name}? The old file goes to the trash.`;
    if ((await dialog(`Replace score: ${id}`, h("p", { text }), [["cancel", "Cancel"], ["replace", "Replace", "danger"]])) !== "replace") return;
  }
  toast(`Uploading ${file.name}…`, "", 3000);
  const upload = await api.upload(file, file.name);
  if (!upload.ok) return toast(`The upload failed: ${upload.body.error}`, "error", 10000);
  if (upload.body.kind !== "audio") {
    api.discard(upload.body.uploadId);
    return toast(`${file.name} isn't an MP3.`, "error");
  }
  const res = await api.musicAdd(id, upload.body.uploadId);
  if (!res.ok) return toast(res.body.error, "error", 10000);
  state.music = res.body;
  if (key) s[key] = id;
  const track = res.body.tracks.find((t) => t.id === id);
  const picked = key === "openingMusic" ? " and picked it as this story's opening music" : key ? " and picked it as this story's score" : "";
  const lines = [`Added ${id}.mp3 (${(track?.info || []).join(" · ")})${picked}. ${key ? "Save to keep the pick." : "Pick it in a list above, then Save."}`];
  if (res.body.trashed.length) lines.push("The old file went to the trash.");
  for (const warning of track?.warnings || []) lines.push(`⚠ ${warning}`);
  toast(lines.join("\n"), track?.warnings?.length ? "error" : "ok", 9000);
  redraw();
  if (key) markEdited();
}

async function deleteScore(track, redraw) {
  const text = `Move ${track.name} to the trash? No story uses it.`;
  if ((await dialog(`Delete score: ${track.id}`, h("p", { text }), [["cancel", "Cancel"], ["delete", "Delete", "danger"]])) !== "delete") return;
  const res = await api.musicDelete(track.id);
  if (!res.ok) return toast(res.body.error, "error", 10000);
  state.music = res.body;
  toast(`Deleted. Moved to trash: ${res.body.trashed.map((p) => p.split("/").pop()).join(", ")}`, "ok");
  redraw();
}

async function trashStray(path, redraw) {
  const res = await api.trashOrphan(path);
  if (!res.ok) return toast(res.body.error, "error", 10000);
  await loadMusic();
  toast(`Moved to trash: ${path.split("/").pop()}`, "ok");
  redraw();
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
  const facts = state.facts;
  // The prelude's moment shows only in a story with a prelude (2026-11-25).
  const moments = facts.moments.filter((m) => m !== facts.prelude || s.prelude);
  const label = (moment) =>
    moment === facts.intro ? "Intro" : moment === facts.prelude ? "Prelude" : moment === facts.epilogue ? "Epilogue" : `Scene ${moment.replace(/^s/, "")}`;
  const boxes = moments.map((moment) => {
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
    return h("label", { class: "swing-moment" }, box, label(moment));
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
    minigameNote(scene, spath),
    briefDetails(`Shot brief for the ${scene.id} clip`, textField({ label: "Scene clip action", path: `${spath}.video`, obj: scene, key: "video", max: limits["scene.video"], multiline: true, brief: true })),
    h("h3", { text: `Choices (${facts.minOptions} or ${facts.maxOptions}, shuffled in the app; at least one safe and one losing)` }),
    h("div", { class: "grid3" }, options, add),
    issueSlot(`${spath}.options`),
  );
}

/**
 * A scene played as a mini-game in place of its cards (2026-11-23): a read-only note, since the editor has no form for
 * the block, with its validation messages (ContentValidator.minigames; validate.py validate_minigames).
 */
function minigameNote(scene, spath) {
  const game = scene.minigame;
  if (game == null) return null;
  const error = h("div", { class: "field-error" });
  const warn = h("div", { class: "field-warn" });
  const what =
    typeof game === "object"
      ? `Plays the ${game.kind} mini-game in place of these cards: winning picks ${game.win}, losing picks ${game.lose}, and the run goes on from that choice.`
      : "Has a mini-game block the app can't read.";
  const wrap = h(
    "div",
    { class: "minigame-note" },
    h("p", { class: "field-hint", text: `${what} The cards come back when the game can't run: around the window, or under Reduce Motion. The editor has no form for it; edit the scene's minigame block in the file.` }),
    error,
    warn,
  );
  for (const key of ["", ".kind", ".win", ".lose"]) fields.set(`${spath}.minigame${key}`, { wrap, error, warn, input: null });
  return wrap;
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
    textField({ label: option.losing ? "Outcome (the danger, then the story ends; not shown when a GUARD companion takes the fall)" : "Outcome", path: `${opath}.outcome`, obj: option, key: "outcome", max: limits["option.outcome"], multiline: true }),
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
