// The Lobby tab: lobby.json's props, which stand around the screen on the Title, the setup steps and Settings.
// A story's props replace them while it runs. Same six slots and rules as a story's props.
import { h } from "./dom.js";
import { markStructure, state } from "./state.js";
import { propsCard } from "./stories.js";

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
  out.push(propsCard(file, "lobby", { kind: "lobby" }));
  view.append(h("div", { class: "content" }, out));
}
