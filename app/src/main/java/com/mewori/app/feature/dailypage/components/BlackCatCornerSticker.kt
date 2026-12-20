package com.mewori.app.feature.dailypage.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.mewori.app.R
import com.mewori.app.data.local.datastore.UserPreferences
import com.mewori.app.domain.model.StickerCatalog
import com.mewori.app.ui.theme.MeworiThemeTokens

@Composable
fun BlackCatCornerSticker(
    modifier: Modifier = Modifier,
    stickerId: String = UserPreferences.DEFAULT_CORNER_CAT_STICKER_ID,
) {
    val isDarkTheme = MeworiThemeTokens.isDarkTheme
    val drawableRes = StickerCatalog.findById(stickerId)?.resolveDrawableRes(isDarkTheme)
        ?: R.drawable.sticker_cat_sakura
    Image(
        painter = painterResource(id = drawableRes),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier.size(104.dp),
    )
}
