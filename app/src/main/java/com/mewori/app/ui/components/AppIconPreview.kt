package com.mewori.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mewori.app.data.local.datastore.AppIconVariant

private const val ADAPTIVE_FOREGROUND_CROP_SCALE = 1.38f

/**
 * Renders the launcher-cropped (72dp safe-zone) preview of [variant] inside a rounded square.
 */
@Composable
fun AppIconPreview(
    variant: AppIconVariant,
    size: Dp,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    borderColor: Color? = null,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val baseModifier = modifier
        .size(size)
        .clip(shape)
        .let { m ->
            if (borderColor != null) {
                m.border(width = 1.dp, color = borderColor, shape = shape)
            } else {
                m
            }
        }
    Box(modifier = baseModifier) {
        Image(
            painter = painterResource(id = variant.foregroundRes),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = ADAPTIVE_FOREGROUND_CROP_SCALE
                    scaleY = ADAPTIVE_FOREGROUND_CROP_SCALE
                },
        )
    }
}
