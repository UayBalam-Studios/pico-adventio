package com.uaybalam.adventio.data.art

/** How far to shrink an image while decoding it (§6.10). Pure, so it runs in JVM tests. */
object ArtSampling {
    /**
     * The largest power-of-two `BitmapFactory.Options.inSampleSize` that keeps a [width] × [height] image at least
     * [reqWidth] × [reqHeight], so it still covers its bounds when cropped. An unknown size decodes in full (1).
     */
    fun inSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        if (width <= 0 || height <= 0 || reqWidth <= 0 || reqHeight <= 0) return 1
        var sample = 1
        while (width / (sample * 2) >= reqWidth && height / (sample * 2) >= reqHeight) sample *= 2
        return sample
    }
}
