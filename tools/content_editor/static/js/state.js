// The page's single state object and a tiny event bus.
//
// model: what Save sends. stories[i] = {origin, data}; origin is null until a new story is first saved.
// companionOrigins[i] pairs with companionsFile.companions[i] the same way. deleted lists saved ids removed since.
export const state = {
  content: null, // the last /api/content response
  facts: null,
  genres: [],
  catalogIds: [],
  model: null,
  dirty: false,
  report: { errors: [], warnings: [], briefs: {} },
  serverErrors: [],
  tab: "stories",
  selectedStory: null, // a story entry object from model.stories
  selectedCompanion: null, // a companion object from companionsFile.companions
  clips: null, // the last /api/clips response
  clipFocus: null, // clip id to scroll to in the Clips tab
  art: null, // the last /api/art response
  artFocus: null, // "companion/<id>" or "genre/<id>" to scroll to in the Art tab
  artVersion: 0, // bumped when an image changes, so <img> tags reload it
  props: null, // the last /api/props response
  propFocus: null, // the prop id shown in the Props tab
  music: null, // the last /api/music response: the scores a story can pick (2026-10-28)
};

export const bus = new EventTarget();

export function emit(name, detail) {
  bus.dispatchEvent(new CustomEvent(name, { detail }));
}

export function on(name, handler) {
  bus.addEventListener(name, (e) => handler(e.detail));
}

/** In-place edits: refresh the header and validate; the view keeps its inputs (and focus). */
export function markEdited() {
  state.dirty = true;
  emit("edited");
}

/** Edits that add, remove or reorder things: the view re-renders. */
export function markStructure() {
  state.dirty = true;
  emit("structure");
}

export function genreOf(id) {
  return state.genres.find((g) => g.id === id);
}

export function storyIndex(entry) {
  return state.model.stories.indexOf(entry);
}

export function companionIndex(companion) {
  return state.model.companionsFile.companions.indexOf(companion);
}
