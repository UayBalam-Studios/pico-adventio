// Talks to serve.py. Every API call carries the per-run token from the page's meta tag.
const token = document.querySelector('meta[name="editor-token"]').content;

async function call(method, path, body) {
  const init = { method, headers: { "X-Editor-Token": token } };
  if (body !== undefined) {
    init.headers["Content-Type"] = "application/json";
    init.body = JSON.stringify(body);
  }
  let res;
  try {
    res = await fetch(path, init);
  } catch (e) {
    return { status: 0, ok: false, body: { error: `The editor isn't reachable (${e.message}). Is serve.py still running?` } };
  }
  let data;
  try {
    data = await res.json();
  } catch {
    data = { error: `HTTP ${res.status}` };
  }
  return { status: res.status, ok: res.ok, body: data };
}

export const api = {
  content: () => call("GET", "/api/content"),
  clips: () => call("GET", "/api/clips"),
  validate: (payload) => call("POST", "/api/validate", payload),
  save: (payload, dryRun) => call("POST", `/api/save${dryRun ? "?dryRun=1" : ""}`, payload),
  sync: (mirror) => call("POST", "/api/sync", { mirror }),
  apply: (clipId, video, thumbnail) => call("POST", "/api/clips/apply", { clipId, video, thumbnail }),
  remove: (clipId, video, thumbnail) => call("POST", "/api/clips/remove", { clipId, video, thumbnail }),
  voiceApply: (clipId, upload) => call("POST", "/api/voice/apply", { clipId, upload }),
  voiceRemove: (clipId) => call("POST", "/api/voice/remove", { clipId }),
  music: () => call("GET", "/api/music"),
  musicAdd: (track, upload) => call("POST", "/api/music/add", { track, upload }),
  musicDelete: (track) => call("POST", "/api/music/delete", { track }),
  discard: (uploadId) => call("POST", "/api/uploads/discard", { uploadId }),
  stills: () => call("POST", "/api/stills", {}),
  trashOrphan: (path) => call("POST", "/api/orphans/trash", { path }),
  emptyTrash: () => call("POST", "/api/trash/empty", { confirm: true }),
  props: () => call("GET", "/api/props"),
  propApply: (propId, upload, heightDp, facing) => call("POST", "/api/props/apply", { propId, upload, heightDp, facing }),
  propCreate: (propId, heightDp, upload, facing) => call("POST", "/api/props/create", { propId, heightDp, upload, facing }),
  propHeight: (propId, heightDp) => call("POST", "/api/props/height", { propId, heightDp }),
  propSwing: (propId, swing) => call("POST", "/api/props/swing", { propId, swing }),
  propEffect: (propId, effect) => call("POST", "/api/props/effect", { propId, effect }),
  propDisplay: (propId, display) => call("POST", "/api/props/display", { propId, display }),
  propRemove: (propId) => call("POST", "/api/props/remove", { propId }),
  propDelete: (propId) => call("POST", "/api/props/delete", { propId }),
  art: () => call("GET", "/api/art"),
  artApply: (kind, id, upload) => call("POST", "/api/art/apply", { kind, id, upload }),
  artRemove: (kind, id) => call("POST", "/api/art/remove", { kind, id }),

  /** Streams a File or Blob to staging; onProgress(fraction). Resolves to {status, ok, body}. */
  upload(blob, name, clipId, onProgress) {
    return new Promise((resolve) => {
      const xhr = new XMLHttpRequest();
      xhr.open("POST", "/api/uploads");
      xhr.setRequestHeader("X-Editor-Token", token);
      xhr.setRequestHeader("X-Upload-Name", encodeURIComponent(name));
      if (clipId) xhr.setRequestHeader("X-Clip-Id", encodeURIComponent(clipId));
      xhr.upload.onprogress = (e) => e.lengthComputable && onProgress?.(e.loaded / e.total);
      xhr.onload = () => {
        let body;
        try {
          body = JSON.parse(xhr.responseText);
        } catch {
          body = { error: `HTTP ${xhr.status}` };
        }
        resolve({ status: xhr.status, ok: xhr.status >= 200 && xhr.status < 300, body });
      };
      xhr.onerror = () => resolve({ status: 0, ok: false, body: { error: "the upload failed (connection lost)" } });
      xhr.send(blob);
    });
  },
};

/** A URL for a file under app/src/main/assets/video (media elements can't send headers, so the token rides along). */
export function mediaUrl(path, version) {
  const encoded = path.split("/").map(encodeURIComponent).join("/");
  return `/media/${encoded}?t=${encodeURIComponent(token)}&v=${encodeURIComponent(version ?? "")}`;
}

/** A voice track under app/src/main/assets/voice (2026-10-27), for an <audio> element. */
export function voiceUrl(path, version) {
  const encoded = path.split("/").map(encodeURIComponent).join("/");
  return `/voice/${encoded}?t=${encodeURIComponent(token)}&v=${encodeURIComponent(version ?? "")}`;
}

/** A story score under app/src/main/assets/music (2026-10-28), for an <audio> element. */
export function musicUrl(path, version) {
  const encoded = path.split("/").map(encodeURIComponent).join("/");
  return `/music/${encoded}?t=${encodeURIComponent(token)}&v=${encodeURIComponent(version ?? "")}`;
}

/** A whole prop model or art image: `props/<name>.glb` or `art/<folder>/<name>.png`. */
export function assetUrl(path, version) {
  const encoded = path.split("/").map(encodeURIComponent).join("/");
  return `/asset/${encoded}?t=${encodeURIComponent(token)}&v=${encodeURIComponent(version ?? "")}`;
}

/** A staged upload (a normalized model or a PNG) before it's applied. */
export function stagedUrl(uploadId) {
  return `/staged/${encodeURIComponent(uploadId)}?t=${encodeURIComponent(token)}`;
}
