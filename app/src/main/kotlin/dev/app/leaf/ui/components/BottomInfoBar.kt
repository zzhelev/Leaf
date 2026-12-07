package dev.app.leaf.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.app.leaf.AppConstants
import dev.app.leaf.app.generated.resources.Res
import dev.app.leaf.app.generated.resources.bottom_info_bar_app_version
import dev.app.leaf.app.generated.resources.bottom_info_bar_update_available
import dev.app.leaf.app.generated.resources.bottom_info_bar_update_downloading
import dev.app.leaf.app.generated.resources.bottom_info_bar_update_installing
import dev.app.leaf.app.generated.resources.bottom_info_bar_update_preparing
import dev.app.leaf.app.generated.resources.bottom_info_bar_update_ready
import dev.app.leaf.extensions.handMouseClickable
import dev.app.leaf.domain.refresh.WatchUsage
import dev.app.leaf.theme.roleBorder
import dev.app.leaf.theme.styleColors
import dev.app.leaf.updates.UpdateButton
import org.jetbrains.compose.resources.stringResource

@Composable
fun BottomInfoBar(
    // Fork-only: where an update is, which opens the update dialog (docs/fork/auto-update.md, step 4)
    updateButton: UpdateButton?,
    onUpdateClick: () -> Unit,
    onOpenUrlInBrowser: (String) -> Unit,
    watchWarning: WatchUsage? = null,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .background(MaterialTheme.colors.surface)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leadingContent?.invoke()

        Spacer(Modifier.weight(1f, true))

        if (watchWarning != null) {
            WatchLimitNotice(watchWarning, modifier = Modifier.padding(end = 16.dp))
        }

        if (updateButton != null) {
            UpdateBarButton(updateButton, onClick = onUpdateClick, modifier = Modifier.padding(end = 16.dp))
        }

        Text(
            stringResource(Res.string.bottom_info_bar_app_version, AppConstants.APP_VERSION),
            style = MaterialTheme.typography.body2,
            maxLines = 1,
            modifier = Modifier.handMouseClickable {
                onOpenUrlInBrowser("https://github.com/zzhelev/Leaf/releases")
            }
        )

        trailingContent?.invoke()
    }
}

/**
 * The update button (fork-only): in the action role's fill and text, as a fill of primary under that text was blue on
 * blue, and in the main action's once the update is ready. A download shows its progress in it.
 */
@Composable
internal fun UpdateBarButton(button: UpdateButton, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = if (button is UpdateButton.Ready) MaterialTheme.styleColors.mainAction else MaterialTheme.styleColors.action
    val shape = RoundedCornerShape(4.dp)
    val text = when (button) {
        is UpdateButton.Available -> stringResource(Res.string.bottom_info_bar_update_available, button.version)
        is UpdateButton.Downloading -> stringResource(Res.string.bottom_info_bar_update_downloading, button.version)
        is UpdateButton.Preparing -> stringResource(Res.string.bottom_info_bar_update_preparing, button.version)
        is UpdateButton.Installing -> stringResource(Res.string.bottom_info_bar_update_installing, button.version)
        is UpdateButton.Ready -> stringResource(Res.string.bottom_info_bar_update_ready, button.version)
    }

    Row(
        modifier = modifier
            .clip(shape)
            .background(colors.background)
            .roleBorder(colors.border, shape)
            .handMouseClickable { onClick() }
            .padding(vertical = 4.dp, horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.body2, color = colors.content, maxLines = 1)

        if (button is UpdateButton.Downloading) {
            LinearProgressIndicator(
                progress = button.percent / 100f,
                color = colors.content,
                backgroundColor = colors.content.copy(alpha = 0.22f),
                modifier = Modifier.width(48.dp).height(4.dp).clip(RoundedCornerShape(2.dp)),
            )

            DownloadPercent(button.percent, color = colors.content)
        }
    }
}

/**
 * The download's percent, as wide as "100%" in digits of one width, so that the button keeps its width while the
 * number changes. The bar puts the button at its right, so a narrower number moved the button's left edge.
 */
@Composable
private fun DownloadPercent(percent: Int, color: Color) {
    val style = MaterialTheme.typography.body2.copy(fontFeatureSettings = "tnum")
    val measurer = rememberTextMeasurer()
    val width = with(LocalDensity.current) {
        remember(style, measurer, this) { measurer.measure("100%", style, maxLines = 1).size.width.toDp() }
    }

    Text(
        text = "$percent%",
        style = style,
        color = color,
        maxLines = 1,
        textAlign = TextAlign.End,
        modifier = Modifier.width(width),
    )
}
