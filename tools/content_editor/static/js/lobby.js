// The Lobby tab: which genres the storybook offers (genres.json's `hidden`, 2026-11-27), and lobby.json's props, which
// stand around the screen on the Title, the setup steps and Settings. A story's props replace them while it runs. Same
// six slots and rules as a story's props.
import { h } from "./dom.js";
import { markStructure, state } from "./state.js";
import { propsCard } from "./stories.js";

/** One row per genre: hide it, and see what the Genre page shows of it. */
function genresCard() {
  const rows = state.genres.map((genre) => {
    const stories = state.model.stories.filter((e) => e.data.genre === genre.id);
    const shown = stories.filter((e) => e.data.hidden !== true).length;
    const box = h("input", { type: "checkbox", checked: genre.hidden === true });
    box.addEventListener("change", () => {
      if (box.checked) genre.hidden = true;
      else delete genre.hidden;
      markStructure();
    });
    const dot = h("span", { class: "dot" });
    dot.style.background = genre.accent;
    let note;
    if (genre.hidden === true) note = `Left out of the lobby, with its ${stories.length === 1 ? "story" : `${stories.length} stories`}`;
    else if (!stories.length) note = "Shown as Coming soon: it has no stories";
    else if (!shown) note = "Shown as Coming soon: its stories are all hidden";
    else note = `Shown with ${shown === stories.length ? (shown === 1 ? "its story" : `its ${shown} stories`) : `${shown} of its ${stories.length} stories`}`;
    return h(
      "label",
      { class: "genre-row" },
      box,
      dot,
      h("strong", { text: genre.name }),
      h("span", { class: "field-hint", text: note }),
    );
  });
  return h(
    "section",
    { class: "card" },
    h("h2", { text: "Genres" }),
    h("p", {
      class: "field-hint",
      text:
        "Tick a genre to hide it: the app leaves it and all its stories out of the lobby, while it stays in content/genres.json, " +
        "here and in the checks. To hide one story, use its Story card on the Stories tab.",
    }),
    h("div", { class: "genre-rows" }, rows),
  );
}

export function renderLobby(view) {
  const file = state.model.lobbyFile;
  if (!Array.isArray(file.props)) file.props = [];
  const out = [
    h("div", { class: "editor-head" }, h("h1", { text: "Lobby" }), h("span", { class: "mono", text: "content/lobby.json" })),
    h("p", {
      class: "field-hint",
      text:
        "These props stand around the screen on the Title, the setup steps and Settings. When a story starts, its own props " +
        "replace them, and they come back when you return to the lobby. The 3D view shows them as the app places them; " +
        "triangles are on the Props tab.",
    }),
  ];
  if (typeof file.draft === "string") {
    out.push(
      h(
        "div",
        { class: "banner warn" },
        h("div", { class: "grow" }, h("strong", { text: "lobby.json is a draft. " }), file.draft),
        h("button", {
          type: "button",
          class: "btn small",
          text: "Mark reviewed",
          title: "Removes the draft note from lobby.json",
          onclick: () => {
            delete file.draft;
            markStructure();
          },
        }),
      ),
    );
  }
  out.push(genresCard());
  out.push(propsCard(file, "lobby", { kind: "lobby" }));
  view.append(h("div", { class: "content" }, out));
}
