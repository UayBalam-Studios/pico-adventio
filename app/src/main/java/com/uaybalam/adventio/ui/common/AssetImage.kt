package com.uaybalam.adventio.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Constraints
import com.uaybalam.adventio.data.art.BitmapCache

/** The app's decoded-image cache (§6.10); AdventioWindow provides it. */
val LocalBitmapCache = staticCompositionLocalOf<BitmapCache?> { null }

/**
 * An asset image (art or a clip thumbnail) cropped into its bounds. It is decoded off Main at the size it is drawn
 * at, through [LocalBitmapCache]; [fallback] shows until then, and for good when there is no path, no cache or the
 * file can't be read.
 */
@Composable
fun AssetImage(
    assetPath: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    fallback: @Composable () -> Unit = {},
) {
    BoxWithConstraints(modifier = modifier) {
        val cache = LocalBitmapCache.current
        val widthPx = constraints.maxWidth.takeIf { it != Constraints.Infinity } ?: 0
        val heightPx = constraints.maxHeight.takeIf { it != Constraints.Infinity } ?: 0
        val bitmap by produceState<ImageBitmap?>(initialValue = null, assetPath, cache, widthPx, heightPx) {
            value = if (assetPath == null || cache == null) null else cache.load(assetPath, widthPx, heightPx)
        }
        val image = bitmap
        if (image == null) {
            fallback()
        } else {
            Image(bitmap = image, contentDescription = contentDescription, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}
