package com.uaybalam.adventio.ui.common

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Decodes an asset image off Main and crops it into its bounds; shows [fallback] until then or if missing. */
@Composable
fun AssetImage(
    assetPath: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    fallback: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, assetPath) {
        value = assetPath?.let { decode(context, it) }
    }
    val image = bitmap
    if (image == null) {
        fallback()
    } else {
        Image(bitmap = image, contentDescription = contentDescription, modifier = modifier, contentScale = ContentScale.Crop)
    }
}

private suspend fun decode(context: Context, assetPath: String): ImageBitmap? =
    withContext(Dispatchers.IO) {
        runCatching { context.assets.open(assetPath).use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
    }
