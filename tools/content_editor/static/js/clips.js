// The Clips tab: every clip of the saved content with its thumbnail, status and checks, and the media actions.
// Each clip's beat may also have a voice track (2026-10-27): voice/<story>/<clip name>.mp3, played once in the app.
// Clip changes apply immediately (old files go to .content-editor/trash); text edits wait for Save.
import { api, mediaUrl, voiceUrl } from "./api.js";
import { firstFrame, fromImage } from "./capture.js";
import { clear, dialog, formatBytes, h, modal, pick, toast } from "./dom.js";
import { genreOf, state } from "./state.js";

const STATUS = {
  final: ["Final video", "ok"],
  "placeholder-video": ["Placeholder video", "warn"],
  "no-thumbnail": ["No thumbnail", "error"],
  missing: ["Nothing yet", "error"],
};
const VIDEO_TYPES = ".mp4,.mov,video/mp4,video/quicktime";
const IMAGE_TYPES = "image/*";
const VOICE_TYPES = ".mp3,audio/mpeg";
let side = null;
let content = null;

export function renderClips(view) {
  side = h("aside", { class: "sidebar" });
  content = h("div", { class: "content" }, h("p", { class: "empty", text: "Loading clips…" }));
  view.append(side, content);
  refresh();
}

async function refresh() {
  const res = await api.clips();
  if (!res.ok) {
    clear(content).append(h("p", { class: "empty", text: `Couldn't list the clips: ${res.body.error}` }));
    return;
  }
  state.clips = res.body;
  if (!document.body.contains(content)) return; // the user moved to another tab meanwhile
  draw();
}

function selectedGroup() {
  const groups = state.clips.groups;
  const focus = state.clipFocus || "";
  return groups.find((g) => focus === g.folder || focus.startsWith(`${g.folder}/`)) || groups[0];
}

function groupCounts(group) {
  const finals = group.clips.filter((c) => c.status === "final").length;
  const voices = group.clips.filter((c) => c.voice).length;
  const problems = group.clips.filter((c) => c.warnings.length || c.status === "no-thumbnail" || c.status === "missing").length;
  return { finals, voices, problems };
}

function draw() {
  const data = state.clips;
  const group = selectedGroup();
  clear(side);
  const total = data.groups.reduce((n, g) => n + g.clips.length, 0);
  side.append(
    h(
      "div",
      { class: "card" },
      h("div", { text: `${total} clips · ${total - data.pendingCount} with video · ${data.pendingCount} waiting · ${data.voiceCount} voiced` }),
      h("div", { class: "field-hint", text: `Video folder ${formatBytes(data.videoBytes)} · trash ${formatBytes(data.trash.bytes)}` }),
      h(
        "div",
        { class: "row wrap" },
        h("button", { type: "button", class: "btn small", text: "Retry stills", title: "Redraw missing placeholder stills", onclick: retryStills }),
        h("button", { type: "button", class: "btn small", text: "Empty trash", disabled: !data.trash.bytes, onclick: emptyTrash }),
      ),
    ),
  );
  if (state.dirty) side.append(h("p", { class: "field-hint", text: "You have unsaved text edits. Clips belong to the saved content: save new stories before adding their media." }));
  const addGroup = (g) => {
    const { finals, voices, problems } = groupCounts(g);
    side.append(
      h(
        "button",
        {
          type: "button",
          class: `list-item ${g === group ? "active" : ""}`,
          onclick: () => {
            state.clipFocus = g.folder;
            import("./app.js").then((app) => app.renderView());
          },
        },
        h("div", null, g.title || g.id, problems ? h("span", { class: "badge warn", text: `${problems} to check` }) : null),
        h("div", { class: "sub", text: `${g.folder} · ${finals}/${g.clips.length} final · ${voices} voiced` }),
      ),
    );
  };
  for (const genre of state.genres) {
    const groups = data.groups.filter((g) => g.kind === "story" && g.genre === genre.id);
    if (!groups.length) continue;
    const dot = h("span", { class: "dot" });
    dot.style.background = genre.accent;
    side.append(h("div", { class: "group-title" }, dot, genre.name));
    groups.forEach(addGroup);
  }

  clear(content);
  if (data.orphans.length) {
    content.append(
      h(
        "section",
        { class: "card" },
        h("h2", { text: `Unused media (${data.orphans.length})` }),
        h("p", { class: "field-hint", text: "No clip uses these (a deleted option, a renamed take, an old companion clip…). The app never loads them, but they make the APK bigger." }),
        data.orphans.map((path) =>
          h("div", { class: "row" }, h("span", { class: "mono grow", text: path }), h("button", { type: "button", class: "btn small", text: "Move to trash", onclick: () => trashOrphan(path) })),
        ),
      ),
    );
  }
  if (!group) {
    content.append(h("p", { class: "empty", text: "No clips." }));
    return;
  }
  const genre = group.genre ? genreOf(group.genre) : null;
  content.append(
    h(
      "div",
      { class: "editor-head" },
      h("h1", { text: group.title || group.id }),
      h("span", { class: "mono", text: `app/src/main/assets/video/${group.folder}/` }),
    ),
    h("p", {
      class: "field-hint",
      text: `Drop an .mp4/.mov on a tile to replace its video (its first frame becomes the thumbnail), an image to replace the thumbnail, or an .mp3 to set the voice that reads its text (played once; Continue or a card pick stops it).${genre ? ` Genre: ${genre.name}.` : ""}`,
    }),
    h("div", { class: "clip-grid" }, group.clips.map((clip) => tile(clip))),
  );
  const focused = document.getElementById(`clip-${state.clipFocus}`);
  focused?.scrollIntoView({ block: "center" });
}

function tile(clip) {
  const [label, kind] = STATUS[clip.status] || (clip.thumbnail?.final ? ["Final still, no video yet", "warn"] : ["Placeholder still", "warn"]);
  const thumb = clip.thumbnail
    ? h("img", { src: mediaUrl(clip.thumbnail.path, clip.thumbnail.version), alt: `${clip.clipId} thumbnail`, loading: "lazy" })
    : h("div", { class: "empty", text: "No thumbnail" });
  const timing = `${clip.beat} · ${clip.loop ? "loop" : "once"} · ${clip.minS}–${clip.targetS} s`;
  const el = h(
    "article",
    { class: `clip ${state.clipFocus === clip.clipId ? "focus" : ""}`, id: `clip-${clip.clipId}` },
    h("div", { class: "thumb" }, thumb, h("span", { class: `badge status ${kind}`, text: label })),
    h(
      "div",
      { class: "clip-body" },
      h("div", { class: "clip-name", text: clip.name }),
      h("div", { class: "clip-meta", text: [timing, clip.video ? `${clip.video.name} · ${formatBytes(clip.video.size)}` : "no video"].join(" · ") }),
      clip.warnings.length || clip.info.length
        ? h("ul", { class: "notes" }, clip.warnings.map((w) => h("li", { class: "warn", text: w })), clip.info.map((i) => h("li", { class: "info", text: i })))
        : null,
      voiceRow(clip),
      h("details", null, h("summary", { class: "clip-meta", text: "Shot brief" }), h("div", { class: "clip-brief", text: clip.brief })),
    ),
    h(
      "div",
      { class: "clip-actions" },
      h("button", { type: "button", class: "btn small", text: clip.video?.final ? "Replace video…" : "Add video…", onclick: () => pick(VIDEO_TYPES, (f) => replaceVideo(clip, f)) }),
      h("button", { type: "button", class: "btn small", text: "Thumbnail…", onclick: () => pick(IMAGE_TYPES, (f) => replaceThumbnail(clip, f)) }),
      clip.video ? h("button", { type: "button", class: "btn small", text: "Preview", onclick: () => preview(clip) }) : null,
      clip.video?.final ? h("button", { type: "button", class: "btn small", text: "Re-capture", title: "Make the thumbnail from the video's first frame again", onclick: () => recapture(clip) }) : null,
      clip.video?.final || clip.thumbnail?.final ? h("button", { type: "button", class: "btn small danger", text: "Remove", onclick: () => removeMedia(clip) }) : null,
      h("button", { type: "button", class: "btn small", text: clip.voice ? "Replace voice…" : "Add voice…", onclick: () => pick(VOICE_TYPES, (f) => replaceVoice(clip, f)) }),
      clip.voice ? h("button", { type: "button", class: "btn small danger", text: "Remove voice", onclick: () => removeVoice(clip) }) : null,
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
    const file = e.dataTransfer.files[0];
    if (!file) return;
    if (/\.(mp4|mov)$/i.test(file.name) || file.type.startsWith("video/")) replaceVideo(clip, file);
    else if (file.type.startsWith("image/")) replaceThumbnail(clip, file);
    else if (/\.mp3$/i.test(file.name) || file.type === "audio/mpeg") replaceVoice(clip, file);
    else toast("Drop an .mp4/.mov video, an image, or an .mp3 voice track.", "error");
  });
  return el;
}

/** The beat's voice track: a player and its length, or a note that the text isn't voiced. */
function voiceRow(clip) {
  if (!clip.voice) return h("div", { class: "clip-meta", text: "No voice track: the text isn't read aloud" });
  const audio = h("audio", { controls: true, preload: "none", src: voiceUrl(clip.voice.path, clip.voice.version) });
  return h(
    "div",
    { class: "clip-voice" },
    h("div", { class: "clip-meta", text: [`Voice ${clip.voice.name}`, ...(clip.voice.info || []), formatBytes(clip.voice.size)].join(" · ") }),
    audio,
  );
}

async function replaceVoice(clip, file) {
  if (!/\.mp3$/i.test(file.name)) return toast("Choose an .mp3 file.", "error");
  toast(`Uploading ${file.name}…`, "", 3000);
  const upload = await api.upload(file, file.name, clip.clipId);
  if (!upload.ok) return toast(`The upload failed: ${upload.body.error}`, "error", 10000);
  if (upload.body.kind !== "audio") {
    api.discard(upload.body.uploadId);
    return toast(`${file.name} isn't an MP3.`, "error");
  }
  const res = await api.voiceApply(clip.clipId, upload.body.uploadId);
  if (!res.ok) return toast(res.body.error, "error", 10000);
  const lines = [`Voice set for ${clip.clipId}: ${(upload.body.notes?.info || []).join(" · ")}`];
  if (res.body.trashed.length) lines.push(`The old track went to the trash.`);
  for (const warning of upload.body.notes?.warnings || []) lines.push(`⚠ ${warning}`);
  toast(lines.join("\n"), upload.body.notes?.warnings?.length ? "error" : "ok", 9000);
  state.clipFocus = clip.clipId;
  refresh();
}

async function removeVoice(clip) {
  const text = `Move ${clip.voice.name} to the trash? The text of ${clip.clipId} won't be read aloud.`;
  if ((await dialog(`Remove voice: ${clip.clipId}`, h("p", { text }), [["cancel", "Cancel"], ["remove", "Remove", "danger"]])) !== "remove") return;
  const res = await api.voiceRemove(clip.clipId);
  if (!res.ok) return toast(res.body.error, "error", 10000);
  toast(`Removed. Moved to trash: ${res.body.trashed.map((p) => p.split("/").pop()).join(", ")}`, "ok");
  state.clipFocus = clip.clipId;
  refresh();
}

function figure(media, caption) {
  return h("figure", null, media, h("figcaption", { text: caption }));
}

async function finishApply(clip, videoId, thumbBlob) {
  const thumbUpload = await api.upload(thumbBlob, "thumbnail.jpg", clip.clipId);
  if (!thumbUpload.ok) {
    if (videoId) api.discard(videoId);
    return toast(`The thumbnail upload failed: ${thumbUpload.body.error}`, "error");
  }
  const res = await api.apply(clip.clipId, videoId, thumbUpload.body.uploadId);
  if (!res.ok) return toast(res.body.error, "error", 10000);
  const lines = [`Updated ${clip.clipId}.`];
  if (res.body.trashed.length) lines.push(`Old files moved to trash: ${res.body.trashed.map((p) => p.split("/").pop()).join(", ")}`);
  for (const warning of [...res.body.warnings, ...res.body.clip.warnings]) lines.push(`⚠ ${warning}`);
  toast(lines.join("\n"), res.body.clip.warnings.length ? "error" : "ok", 9000);
  state.clipFocus = clip.clipId;
  refresh();
}

async function replaceVideo(clip, file) {
  if (!/\.(mp4|mov)$/i.test(file.name)) return toast("Choose an .mp4 or .mov file.", "error");
  const thumb = state.clips.thumb;
  const bar = h("div");
  const status = h("p", { class: "field-hint", text: "Uploading…" });
  const notes = h("ul", { class: "notes" });
  const frameNote = h("p", { class: "field-hint", text: "Reading the first frame…" });
  const localUrl = URL.createObjectURL(file);
  const videoEl = h("video", { controls: true, src: localUrl });
  videoEl.muted = true;
  const thumbImg = h("img", { alt: "thumbnail" });
  const chooseImage = h("button", { type: "button", class: "btn small", text: "Use an image instead…", hidden: true });
  const body = h(
    "div",
    null,
    h("p", { class: "mono", text: `${clip.clipId}  ←  ${file.name} (${formatBytes(file.size)})` }),
    h("div", { class: "progress" }, bar),
    status,
    h("div", { class: "preview-pair" }, figure(videoEl, "New video"), figure(thumbImg, `Thumbnail ${thumb.width}x${thumb.height} (first frame)`)),
    frameNote,
    chooseImage,
    notes,
    h("p", { class: "field-hint", text: `Target: ${clip.beat}, ${clip.loop ? "loops" : "plays once"}, ${clip.targetS} s (${clip.minS}–${clip.targetS} s pass). The current files go to the trash.` }),
  );
  const m = modal(`Replace video: ${clip.clipId}`, body);
  let upload = null;
  let thumbBlob = null;
  let cancelled = false;
  const ready = () => (m.apply.disabled = !(upload && thumbBlob));
  api
    .upload(file, file.name, clip.clipId, (f) => (bar.style.width = `${Math.round(f * 100)}%`))
    .then((res) => {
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
      status.textContent = `Uploaded ${formatBytes(upload.size)}.`;
      for (const w of upload.notes?.warnings || []) notes.append(h("li", { class: "warn", text: w }));
      for (const i of upload.notes?.info || []) notes.append(h("li", { class: "info", text: i }));
      ready();
    });
  const setThumb = (blob) => {
    thumbBlob = blob;
    thumbImg.src = URL.createObjectURL(blob);
    ready();
  };
  firstFrame(file, thumb)
    .then((blob) => {
      frameNote.textContent = "";
      setThumb(blob);
    })
    .catch((e) => {
      frameNote.textContent = e.message;
      chooseImage.hidden = false;
    });
  chooseImage.addEventListener("click", () =>
    pick(IMAGE_TYPES, async (f) => {
      try {
        setThumb(await fromImage(f, thumb));
        frameNote.textContent = "Using the chosen image. The app fades from it to the video, so the first frame matches best.";
      } catch (e) {
        toast(e.message, "error");
      }
    }),
  );
  const choice = await m.result;
  m.close();
  URL.revokeObjectURL(localUrl);
  if (choice !== "apply") {
    cancelled = true;
    if (upload) api.discard(upload.uploadId);
    return;
  }
  await finishApply(clip, upload.uploadId, thumbBlob);
}

async function thumbnailFlow(clip, title, makeBlob) {
  const img = h("img", { alt: "thumbnail" });
  const note = h("p", { class: "field-hint", text: "Preparing…" });
  const body = h("div", null, h("div", { class: "preview-pair" }, figure(img, "New thumbnail"), clip.thumbnail ? figure(h("img", { src: mediaUrl(clip.thumbnail.path, clip.thumbnail.version), alt: "current" }), "Current") : h("div")), note);
  const m = modal(title, body);
  let blob = null;
  makeBlob()
    .then((b) => {
      blob = b;
      img.src = URL.createObjectURL(b);
      note.textContent = clip.video?.final ? "The app shows the thumbnail until the video starts, then fades; the video's first frame matches best." : "";
      m.apply.disabled = false;
    })
    .catch((e) => (note.textContent = e.message));
  const choice = await m.result;
  m.close();
  if (choice === "apply" && blob) await finishApply(clip, null, blob);
}

function replaceThumbnail(clip, file) {
  return thumbnailFlow(clip, `Thumbnail: ${clip.clipId}`, () => fromImage(file, state.clips.thumb));
}

function recapture(clip) {
  return thumbnailFlow(clip, `Re-capture: ${clip.clipId}`, () => firstFrame(mediaUrl(clip.video.path, clip.video.version), state.clips.thumb));
}

async function preview(clip) {
  const video = h("video", { controls: true, autoplay: true, loop: clip.loop, src: mediaUrl(clip.video.path, clip.video.version) });
  video.muted = true;
  const body = h("div", null, video, h("p", { class: "field-hint", text: `${clip.video.name} · muted (the app never plays clip audio)` }));
  video.style.width = "100%";
  const m = modal(`Preview: ${clip.clipId}`, body, "Close");
  m.apply.disabled = false;
  await m.result;
  m.close();
}

async function removeMedia(clip) {
  const both = Boolean(clip.video?.final);
  const text = both
    ? `Move ${clip.video.name}${clip.thumbnail?.final ? ` and ${clip.thumbnail.name}` : ""} to the trash? The clip goes back to its placeholder still and the pending list.`
    : `Move ${clip.thumbnail.name} to the trash? The placeholder still is drawn again.`;
  if ((await dialog(`Remove media: ${clip.clipId}`, h("p", { text }), [["cancel", "Cancel"], ["remove", "Remove", "danger"]])) !== "remove") return;
  const res = await api.remove(clip.clipId, both, Boolean(clip.thumbnail?.final));
  if (!res.ok) return toast(res.body.error, "error", 10000);
  toast(`Removed. Moved to trash: ${res.body.trashed.map((p) => p.split("/").pop()).join(", ")}${res.body.stills && !res.body.stills.ok ? "\n⚠ the placeholder still couldn't be drawn; use Retry stills" : ""}`, "ok");
  state.clipFocus = clip.clipId;
  refresh();
}

async function trashOrphan(path) {
  const res = await api.trashOrphan(path);
  if (!res.ok) return toast(res.body.error, "error");
  toast(`Moved to trash: ${path}`, "ok");
  refresh();
}

async function retryStills() {
  const res = await api.stills();
  if (!res.ok || !res.body.ok) return toast(`Stills failed: ${res.body.error || res.body.log}`, "error", 12000);
  toast(`Placeholder stills drawn: ${res.body.written}`, "ok");
  refresh();
}

async function emptyTrash() {
  if ((await dialog("Empty the trash", h("p", { text: `Permanently delete ${formatBytes(state.clips.trash.bytes)} of replaced and deleted media in ${state.clips.trash.path}? Files that were committed to git can still be recovered from git; uncommitted ones can't.` }), [["cancel", "Cancel"], ["empty", "Empty trash", "danger"]])) !== "empty") return;
  const res = await api.emptyTrash();
  if (!res.ok) return toast(res.body.error, "error");
  toast(`Freed ${formatBytes(res.body.freedBytes)}.`, "ok");
  refresh();
}
