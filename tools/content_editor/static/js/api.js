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
  discard: (uploadId) => call("POST", "/api/uploads/discard", { uploadId }),
  stills: () => call("POST", "/api/stills", {}),
  trashOrphan: (path) => call("POST", "/api/orphans/trash", { path }),
  emptyTrash: () => call("POST", "/api/trash/empty", { confirm: true }),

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
