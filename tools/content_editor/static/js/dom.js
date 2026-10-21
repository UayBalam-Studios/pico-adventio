// DOM helpers. Text always goes in through textContent or .value, never as HTML.
import { markEdited } from "./state.js";

export function h(tag, props, ...children) {
  const el = document.createElement(tag);
  for (const [key, value] of Object.entries(props || {})) {
    if (value === undefined || value === null || value === false) continue;
    if (key === "class") el.className = value;
    else if (key === "text") el.textContent = value;
    else if (key.startsWith("on") && typeof value === "function") el.addEventListener(key.slice(2), value);
    else if (key === "dataset") Object.assign(el.dataset, value);
    else if (key === "value" || key === "checked" || key === "disabled" || key === "readOnly" || key === "hidden") el[key] = value;
    else el.setAttribute(key, value === true ? "" : String(value));
  }
  for (const child of children.flat(Infinity)) {
    if (child === null || child === undefined || child === false) continue;
    el.append(child instanceof Node ? child : document.createTextNode(String(child)));
  }
  return el;
}

export function clear(el) {
  while (el.firstChild) el.firstChild.remove();
  return el;
}

/** Characters as the app counts them: code points, so an emoji counts once. */
export function codePoints(text) {
  return [...(text ?? "")].length;
}

export function slug(text) {
  return (text || "")
    .toLowerCase()
    .normalize("NFKD")
    .replace(/[̀-ͯ]/g, "")
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 40)
    .replace(/-+$/g, "");
}

// Rendered fields by validation path (e.g. "stories[2].scenes[0].hint"), so errors land on the right input.
export const fields = new Map();

export function resetFields() {
  fields.clear();
}

/**
 * A labelled text input or textarea bound to obj[key], with a live n/max counter, an error slot and, for shot-brief
 * fields, a preview of the full brief. Line breaks are turned into spaces: the app's text is single-line.
 */
export function textField({ label, path, obj, key, max, multiline = false, hint, readOnly = false, brief = false, onInput }) {
  const input = multiline ? h("textarea", { rows: 3 }) : h("input", { type: "text" });
  input.value = obj[key] ?? "";
  input.readOnly = readOnly;
  input.spellcheck = true;
  const counter = h("span", { class: "counter" });
  const error = h("div", { class: "field-error" });
  const warn = h("div", { class: "field-warn" });
  const preview = brief ? h("div", { class: "brief-preview" }) : null;
  const wrap = h("label", { class: "field" }, h("span", { class: "field-label" }, h("span", { text: label }), counter), input, hint && h("span", { class: "field-hint", text: hint }), error, warn, preview);
  const update = () => {
    const n = codePoints(input.value);
    counter.textContent = max ? `${n}/${max}` : "";
    counter.classList.toggle("over", Boolean(max) && n > max);
  };
  if (multiline) {
    input.addEventListener("keydown", (e) => {
      if (e.key === "Enter") e.preventDefault();
    });
  }
  input.addEventListener("input", () => {
    const value = input.value.replace(/\r?\n/g, " ");
    if (value !== input.value) input.value = value;
    obj[key] = value;
    update();
    onInput?.(value);
    markEdited();
  });
  update();
  if (path) fields.set(path, { wrap, error, warn, preview, input });
  return wrap;
}

export function selectField({ label, path, value, options, onChange, disabled = false, hint }) {
  const select = h("select", { disabled }, options.map(([v, text]) => h("option", { value: v, text })));
  select.value = value ?? "";
  select.addEventListener("change", () => onChange(select.value));
  const error = h("div", { class: "field-error" });
  const warn = h("div", { class: "field-warn" });
  const wrap = h("label", { class: "field" }, h("span", { class: "field-label" }, h("span", { text: label })), select, hint && h("span", { class: "field-hint", text: hint }), error, warn);
  if (path) fields.set(path, { wrap, error, warn, input: select });
  return wrap;
}

/** Puts each error and warning on its field (when rendered) and fills brief previews. */
export function applyReport(report) {
  for (const entry of fields.values()) {
    entry.error.textContent = "";
    entry.warn.textContent = "";
    entry.wrap.classList.remove("has-error");
  }
  for (const item of report.errors) {
    const entry = fields.get(item.path);
    if (!entry) continue;
    entry.error.textContent = entry.error.textContent ? `${entry.error.textContent} · ${item.message}` : item.message;
    entry.wrap.classList.add("has-error");
  }
  for (const item of report.warnings) {
    const entry = fields.get(item.path);
    if (entry) entry.warn.textContent = item.message;
  }
  for (const [path, entry] of fields) {
    if (entry.preview) entry.preview.textContent = report.briefs?.[path] ? `Shot brief (${codePoints(report.briefs[path])}): ${report.briefs[path]}` : "";
  }
}

export function toast(message, kind = "", ms = 5000) {
  const el = h("div", { class: `toast ${kind}`, text: message });
  document.getElementById("toasts").append(el);
  setTimeout(() => el.remove(), ms);
}

/**
 * A modal dialog; resolves to the clicked button's value (or null when dismissed). A click settles it at once: the
 * browser's `close` event, which still covers Escape, can lag while the window isn't drawing.
 */
export function dialog(title, body, buttons) {
  return new Promise((resolve) => {
    let settled = false;
    const finish = (value) => {
      if (settled) return;
      settled = true;
      if (dlg.open) dlg.close(value ?? "");
      dlg.remove();
      resolve(value || null);
    };
    const dlg = h(
      "dialog",
      null,
      h("h2", { text: title }),
      body,
      h(
        "div",
        { class: "actions" },
        buttons.map(([value, text, kind]) => h("button", { type: "button", class: `btn ${kind || ""}`, text, onclick: () => finish(value) })),
      ),
    );
    dlg.addEventListener("close", () => finish(dlg.returnValue || null));
    document.body.append(dlg);
    dlg.showModal();
  });
}

/** Opens the file picker; calls then(file) with the chosen file. */
export function pick(accept, then) {
  const input = h("input", { type: "file", accept });
  input.addEventListener("change", () => input.files[0] && then(input.files[0]));
  input.click();
}

/** Stops and unloads every <video> under root (a playing element holds its file open). */
export function releaseMedia(root) {
  for (const video of root.querySelectorAll("video")) {
    video.pause();
    video.removeAttribute("src");
    video.load();
  }
}

/** A modal whose Apply button starts disabled; resolves to "apply" or "cancel". onClose runs when it closes. */
export function modal(title, body, applyLabel = "Apply", onClose) {
  const apply = h("button", { type: "button", class: "btn primary", text: applyLabel, disabled: true });
  const cancel = h("button", { type: "button", class: "btn", text: "Cancel" });
  const dlg = h("dialog", null, h("h2", { text: title }), body, h("div", { class: "actions" }, cancel, apply));
  document.body.append(dlg);
  dlg.showModal();
  const result = new Promise((resolve) => {
    apply.addEventListener("click", () => resolve("apply"));
    cancel.addEventListener("click", () => resolve("cancel"));
    dlg.addEventListener("cancel", (e) => {
      e.preventDefault();
      resolve("cancel");
    });
  });
  const close = () => {
    releaseMedia(dlg);
    onClose?.();
    dlg.close();
    dlg.remove();
  };
  return { apply, result, close };
}

export function formatBytes(n) {
  if (n < 1024) return `${n} B`;
  if (n < 1024 ** 2) return `${(n / 1024).toFixed(0)} KB`;
  if (n < 1024 ** 3) return `${(n / 1024 ** 2).toFixed(1)} MB`;
  return `${(n / 1024 ** 3).toFixed(2)} GB`;
}
