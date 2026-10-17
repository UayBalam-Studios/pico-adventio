// The Art tab (PRD §6.10): companion portraits and genre images. The app shows art/companions/<id>.png and
// art/genres/<GENRE>.png when the names match exactly, and its placeholder art otherwise. Any image can be dropped
// here: the page crops it to the middle square, shrinks it to the size the app uses and saves it as PNG. Changes
// apply at once; a replaced or removed image goes to .content-editor/trash.
import { api, assetUrl } from "./api.js";
import { squarePng } from "./capture.js";
import { clear, dialog, formatBytes, h, modal, pick, toast } from "./dom.js";
import { state } from "./state.js";

const TITLES = {
  companion: ["Companion portraits", "Shown on the companion tiles and details, and round on the story console."],
  genre: ["Genre images", "Shown on the genre cards."],
};
let content = null;

export function renderArt(view) {
  content = h("div", { class: "content" }, h("p", { class: "empty", text: "Loading art…" }));
  view.append(content);
  refresh();
}

async function refresh() {
  const res = await api.art();
  if (!res.ok) {
    clear(content).append(h("p", { class: "empty", text: `Couldn't list the art: ${res.body.error}` }));
    return;
  }
  state.art = res.body;
  if (!document.body.contains(content)) return;
  draw();
}

function draw() {
  const data = state.art;
  clear(content).append(
    h("div", { class: "editor-head" }, h("h1", { text: "Art" }), h("span", { class: "mono", text: "app/src/main/assets/art/" })),
    h("p", {
      class: "field-hint",
      text: "Drop any image on a card, or use Upload. The editor crops it to the middle square, shrinks it to the size the app draws and saves a PNG. Until a card has an image, the app shows its placeholder art.",
    }),
  );
  if (data.orphans.length) {
    content.append(
      h(
        "section",
        { class: "card" },
        h("h2", { text: `Unused or misnamed files (${data.orphans.length})` }),
        h("p", { class: "field-hint", text: "The app only finds an exact <id>.png; these are never shown." }),
        data.orphans.map((path) =>
          h("div", { class: "row" }, h("span", { class: "mono grow", text: path }), h("button", { type: "button", class: "btn small", text: "Move to trash", onclick: () => trashOrphan(path) })),
        ),
      ),
    );
  }
  for (const kind of ["companion", "genre"]) {
    const slots = data.slots.filter((s) => s.kind === kind);
    const [title, hint] = TITLES[kind];
    content.append(
      h(
        "section",
        { class: "card" },
        h("h2", { text: `${title} (square, up to ${data.max[kind]} px)` }),
        h("p", { class: "field-hint", text: hint }),
        h("div", { class: "art-grid" }, slots.map(tile)),
      ),
    );
  }
  document.getElementById(`art-${state.artFocus}`)?.scrollIntoView({ block: "center" });
}

function tile(slot) {
  const file = slot.file;
  const src = file ? assetUrl(file.path, file.version) : null;
  const picture = src ? h("img", { src, alt: `${slot.label}`, loading: "lazy" }) : h("div", { class: "art-empty", text: "Placeholder art" });
  const round = slot.kind === "companion" && src ? h("img", { class: "art-round", src, alt: "" }) : null;
  const el = h(
    "article",
    { class: `art-tile ${state.artFocus === `${slot.kind}/${slot.id}` ? "focus" : ""}`, id: `art-${slot.kind}/${slot.id}` },
    h("div", { class: "art-square" }, picture, round),
    h(
      "div",
      { class: "clip-body" },
      h("div", { class: "clip-name", text: slot.label }),
      h("div", { class: "clip-meta mono", text: `${slot.kind === "companion" ? "companions" : "genres"}/${slot.id}.png` }),
      h("div", { class: "clip-meta", text: file ? `${file.width}x${file.height} · ${formatBytes(file.size)}` : "no image yet" }),
      slot.problems.length ? h("ul", { class: "notes" }, slot.problems.map((p) => h("li", { class: "warn", text: p }))) : null,
    ),
    h(
      "div",
      { class: "clip-actions" },
      h("button", { type: "button", class: "btn small", text: file ? "Replace…" : "Upload…", onclick: () => pick("image/*", (f) => upload(slot, f)) }),
      file ? h("button", { type: "button", class: "btn small danger", text: "Remove", onclick: () => remove(slot) }) : null,
    ),
  );
  el.addEventListener("dragover", (e) => {
    e.preventDefault();
    el.classList.add("dragover");
  });
  el.addEventListener("dragleave", () => el.classList.remove("dragover"));
  el.addEventListener("drop", (e) => {
    e.preventDefault();
    el.classList.remove("dragover");
    const dropped = e.dataTransfer.files[0];
    if (dropped) upload(slot, dropped);
  });
  return el;
}

async function upload(slot, file) {
  if (!file.type.startsWith("image/")) return toast("Choose an image file (PNG, JPEG, WebP…).", "error");
  let made;
  try {
    made = await squarePng(file, slot.max);
  } catch (e) {
    return toast(`This browser can't read that image: ${e.message}`, "error");
  }
  const url = URL.createObjectURL(made.blob);
  const [w, hgt] = made.source;
  const notes = [];
  if (w !== hgt) notes.push(`Cropped from ${w}x${hgt} to the middle square.`);
  if (Math.min(w, hgt) > slot.max) notes.push(`Shrunk to ${slot.max} px, the most the app uses.`);
  if (Math.min(w, hgt) < slot.max / 2) notes.push(`Only ${made.size} px: it may look soft on the headset (up to ${slot.max} px is used).`);
  const status = h("p", { class: "field-hint", text: "Uploading…" });
  const bar = h("div");
  const body = h(
    "div",
    null,
    h("p", { class: "mono", text: `${slot.kind === "companion" ? "companions" : "genres"}/${slot.id}.png  ←  ${file.name}` }),
    h("div", { class: "progress" }, bar),
    status,
    h(
      "div",
      { class: "art-preview" },
      h("figure", null, h("img", { src: url, alt: "new image" }), h("figcaption", { text: `${made.size}x${made.size} PNG · ${formatBytes(made.blob.size)}` })),
      slot.kind === "companion" ? h("figure", null, h("img", { class: "round", src: url, alt: "" }), h("figcaption", { text: "As the console's avatar" })) : null,
    ),
    notes.length ? h("ul", { class: "notes" }, notes.map((n) => h("li", { class: "info", text: n }))) : null,
    slot.file ? h("p", { class: "field-hint", text: "The current image goes to the trash." }) : null,
  );
  const m = modal(`${slot.kind === "companion" ? "Portrait" : "Genre image"}: ${slot.label}`, body, "Apply", () => URL.revokeObjectURL(url));
  let uploadId = null;
  let cancelled = false;
  api.upload(made.blob, `${slot.id}.png`, null, (f) => (bar.style.width = `${Math.round(f * 100)}%`)).then((res) => {
    if (!res.ok) {
      status.textContent = `Upload failed: ${res.body.error}`;
      return;
    }
    if (cancelled) {
      api.discard(res.body.uploadId);
      return;
    }
    uploadId = res.body.uploadId;
    bar.style.width = "100%";
    status.textContent = "Uploaded.";
    m.apply.disabled = false;
  });
  const choice = await m.result;
  m.close();
  if (choice !== "apply") {
    cancelled = true;
    if (uploadId) api.discard(uploadId);
    return;
  }
  const res = await api.artApply(slot.kind, slot.id, uploadId);
  if (!res.ok) return toast(res.body.error, "error", 9000);
  state.art = res.body.art;
  state.artVersion = Date.now();
  state.artFocus = `${slot.kind}/${slot.id}`;
  toast(`Saved ${slot.kind === "companion" ? "companions" : "genres"}/${slot.id}.png.${res.body.trashed.length ? " The old image went to the trash." : ""}`, "ok");
  draw();
}

async function remove(slot) {
  const text = `Remove ${slot.label}'s image? It goes to the editor's trash, and the app shows placeholder art again.`;
  if ((await dialog("Remove image", h("p", { text }), [["cancel", "Cancel"], ["remove", "Remove", "danger"]])) !== "remove") return;
  const res = await api.artRemove(slot.kind, slot.id);
  if (!res.ok) return toast(res.body.error, "error");
  state.art = res.body.art;
  state.artVersion = Date.now();
  toast("Moved to the trash.", "ok");
  draw();
}

async function trashOrphan(path) {
  const res = await api.trashOrphan(path);
  if (!res.ok) return toast(res.body.error, "error");
  toast(`Moved ${path.split("/").pop()} to the trash.`, "ok");
  refresh();
}
