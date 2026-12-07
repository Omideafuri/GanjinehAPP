package ir.ganjineh.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import ir.ganjineh.app.core.designsystem.theme.GanjinehColors

@Composable
fun GanjineNetworkImage(
    imageUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val trimmedUrl = imageUrl?.trim().orEmpty()
    val isValidUrl = remember(trimmedUrl) {
        trimmedUrl.startsWith("http://", ignoreCase = true) ||
            trimmedUrl.startsWith("https://", ignoreCase = true) ||
            trimmedUrl.startsWith("content://", ignoreCase = true) ||
            trimmedUrl.startsWith("file://", ignoreCase = true)
    }

    if (!isValidUrl) {
        GanjineImagePlaceholder(modifier = modifier)
        return
    }

    val context = LocalContext.current
    val request = remember(context, trimmedUrl) {
        ImageRequest.Builder(context)
            .data(trimmedUrl)
            .crossfade(false)
            .precision(Precision.INEXACT)
            .build()
    }

    var isError by remember(trimmedUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier.background(GanjinehColors.SurfaceContainerLow),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = contentScale,
            onSuccess = { if (isError) isError = false },
            onError = { if (!isError) isError = true },
            modifier = Modifier.fillMaxSize(),
        )
        if (isError) {
            Icon(
                imageVector = Icons.Outlined.HomeWork,
                contentDescription = null,
                tint = GanjinehColors.OnSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GanjineImagePlaceholder(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.background(GanjinehColors.SurfaceContainerLow),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.HomeWork,
            contentDescription = null,
            tint = GanjinehColors.OnSurfaceVariant,
        )
    }
}
