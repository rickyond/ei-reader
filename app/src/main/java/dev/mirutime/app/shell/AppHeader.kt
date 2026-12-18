package dev.mirutime.app.shell

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.mirutime.app.R
import dev.mirutime.uikit.MiruPlateHeader
import dev.mirutime.uikit.MiruRadius

// Pinned standard header: app icon plus back on non-main screens, screen title
// with a description subtitle, and the screen's own action on the right only
// when it registers one. Theme selection lives in Settings > Appearance; the
// old extras shortcuts (downloads, regex, extensions, migration) sit in
// Settings/Finder instead, so no app-wide header buttons remain.
@Composable
fun AppHeader(
    title: String,
    description: String,
    isMainScreen: Boolean,
    onBack: () -> Unit,
    opaque: Boolean = false,
    // One screen-owned action (a catalogue refresh); nothing shows when absent.
    action: (@Composable () -> Unit)? = null,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val navigation: @Composable () -> Unit = {
        if (!isMainScreen) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.header_back),
                    tint = ink,
                )
            }
        } else {
            Image(
                painter = painterResource(R.drawable.ic_ei_logo),
                contentDescription = stringResource(R.string.header_app_icon),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .size(32.dp)
                    .clip(RoundedCornerShape(MiruRadius.Badge)),
            )
        }
    }
    val actions: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            action?.invoke()
        }
    }
    MiruPlateHeader(
        title = title,
        subtitle = description,
        navigation = navigation,
        actions = actions,
        opaque = opaque,
    )
}
