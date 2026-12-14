package io.github.bruno0416.app.core.image

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import io.github.bruno0416.app.app.theme.AppIcons

/** The app's image loader for composables; provided once by the activity. */
val LocalEngineImageLoader = compositionLocalOf<ImageLoader?> { null }

/**
 * Image of an [EngineImage] decoded at the size of its layout. While it loads the parent's
 * background shows (tiles draw the skeleton colour); [onLoading] reports the loading state so the
 * caller can shimmer. A failed load shows a quiet broken-image glyph.
 */
@Composable
fun EngineAsyncImage(
    image: EngineImage,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    onLoading: (Boolean) -> Unit = {},
) {
    val context = LocalPlatformContext.current
    val loader = LocalEngineImageLoader.current ?: coil3.SingletonImageLoader.get(context)
    var failed by remember(image) { mutableStateOf(false) }
    val request = remember(image, context) {
        ImageRequest.Builder(context).data(image).memoryCacheKey(image.cacheKey).build()
    }
    Box(modifier = modifier) {
        AsyncImage(
            model = request,
            imageLoader = loader,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = Modifier.fillMaxSize(),
            onState = { state ->
                failed = state is AsyncImagePainter.State.Error
                onLoading(state is AsyncImagePainter.State.Loading || state is AsyncImagePainter.State.Empty)
            },
        )
        if (failed) {
            Icon(
                imageVector = AppIcons.Image.regular,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center).size(32.dp),
            )
        }
    }
}
