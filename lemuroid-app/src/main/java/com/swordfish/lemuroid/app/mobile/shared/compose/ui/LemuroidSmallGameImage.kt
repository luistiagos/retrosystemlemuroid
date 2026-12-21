package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.swordfish.lemuroid.app.shared.covers.CoverUtils
import com.swordfish.lemuroid.lib.library.db.entity.Game

/** Square cover of the download dialog. A cover wider than tall is drawn whole instead of cropped ([CoverAspect]). */
@Composable
fun LemuroidSmallGameImage(
    modifier: Modifier = Modifier,
    game: Game,
) {
    val fallbackDrawable =
        remember(game) {
            CoverUtils.getFallbackDrawable(game)
        }

    val fallbackPainter = rememberDrawablePainter(fallbackDrawable)

    val context = LocalContext.current
    val imageRequest =
        remember(game.coverFrontUrl, context) {
            ImageRequest.Builder(context)
                .data(game.coverFrontUrl)
                // Explicit: otherwise Coil derives it from contentScale, which flips to Fit for wide covers.
                .scale(Scale.FILL)
                .build()
        }
    var wide by remember(game.coverFrontUrl) { mutableStateOf(false) }

    AsyncImage(
        model = imageRequest,
        contentDescription = game.title,
        modifier =
            modifier
                .fillMaxWidth()
                .aspectRatio(1.0f)
                .background(MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp)),
        fallback = fallbackPainter,
        error = fallbackPainter,
        onSuccess = { state ->
            val drawable = state.result.drawable
            wide = CoverAspect.isWide(drawable.intrinsicWidth.toFloat(), drawable.intrinsicHeight.toFloat())
        },
        contentScale = if (wide) ContentScale.Fit else ContentScale.Crop,
    )
}
