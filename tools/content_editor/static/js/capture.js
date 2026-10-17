// Thumbnails made in the browser (no ffmpeg): the first frame of a video, or an image, centre-cropped to 16:9 and
// encoded as a 640x360 JPEG at quality 0.85 (PRD §6.5). The app crops the same way (ContentScale.Crop).

function encode(source, width, height, thumb) {
  const canvas = document.createElement("canvas");
  canvas.width = thumb.width;
  canvas.height = thumb.height;
  const target = thumb.width / thumb.height;
  let sx = 0;
  let sy = 0;
  let sw = width;
  let sh = height;
  if (width / height > target) {
    sw = height * target;
    sx = (width - sw) / 2;
  } else {
    sh = width / target;
    sy = (height - sh) / 2;
  }
  const ctx = canvas.getContext("2d");
  ctx.imageSmoothingQuality = "high";
  ctx.drawImage(source, sx, sy, sw, sh, 0, 0, thumb.width, thumb.height);
  return new Promise((resolve, reject) =>
    canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new Error("the browser couldn't encode the JPEG"))), "image/jpeg", thumb.quality),
  );
}

/** Frame 0 of a video (a File/Blob, or a same-origin URL) as a JPEG Blob. */
export function firstFrame(source, thumb, timeoutMs = 15000) {
  return new Promise((resolve, reject) => {
    const video = document.createElement("video");
    video.muted = true;
    video.preload = "auto";
    video.playsInline = true;
    const url = typeof source === "string" ? source : URL.createObjectURL(source);
    let done = false;
    const finish = (error, blob) => {
      if (done) return;
      done = true;
      clearTimeout(timer);
      video.removeAttribute("src");
      video.load();
      if (typeof source !== "string") URL.revokeObjectURL(url);
      if (error) reject(error);
      else resolve(blob);
    };
    const timer = setTimeout(() => finish(new Error("timed out reading the video in this browser")), timeoutMs);
    video.addEventListener("error", () => finish(new Error("this browser can't decode the video (HEVC or ProRes?); choose a thumbnail image instead")));
    // `loadeddata` means the frame at the current position (0) can be drawn.
    video.addEventListener("loadeddata", async () => {
      try {
        if (!video.videoWidth || !video.videoHeight) throw new Error("the video has no picture size");
        finish(null, await encode(video, video.videoWidth, video.videoHeight, thumb));
      } catch (e) {
        finish(e);
      }
    });
    video.src = url;
  });
}

/**
 * Art (PRD §6.10): any image file centre-cropped to a square, shrunk to at most maxPx a side (never enlarged), as a
 * PNG Blob. Resolves to {blob, size, source: [width, height]}.
 */
export async function squarePng(file, maxPx) {
  const bitmap = await createImageBitmap(file, { imageOrientation: "from-image" });
  try {
    const side = Math.min(bitmap.width, bitmap.height);
    const size = Math.min(side, maxPx);
    const canvas = document.createElement("canvas");
    canvas.width = size;
    canvas.height = size;
    const ctx = canvas.getContext("2d");
    ctx.imageSmoothingQuality = "high";
    ctx.drawImage(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side, 0, 0, size, size);
    const blob = await new Promise((resolve, reject) =>
      canvas.toBlob((b) => (b ? resolve(b) : reject(new Error("the browser couldn't encode the PNG"))), "image/png"),
    );
    return { blob, size, source: [bitmap.width, bitmap.height] };
  } finally {
    bitmap.close();
  }
}

/** Any image file as a JPEG thumbnail Blob. */
export async function fromImage(file, thumb) {
  const bitmap = await createImageBitmap(file, { imageOrientation: "from-image" });
  try {
    return await encode(bitmap, bitmap.width, bitmap.height, thumb);
  } finally {
    bitmap.close();
  }
}
