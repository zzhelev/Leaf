// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.app.leaf.app.generated.resources.*
import dev.app.leaf.extensions.handMouseClickable
import dev.app.leaf.extensions.setClipboardText
import dev.app.leaf.theme.inCodeFont
import dev.app.leaf.theme.onBackgroundSecondary
import dev.app.leaf.theme.secondarySurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** How long "Copied" shows after Copy. */
private const val COPIED_SHOWN_MS = 2_000L

/** How tall the details get before they scroll. */
private val MAX_DETAILS_HEIGHT = 160.dp

/**
 * "Show details" under an error, closed at first (fork-only, 2026-12-04, the user's idea after Leaf 1.11.1's update
 * failed): opened, [details] in the code font, selectable, with Copy, so that a bug report can carry what the log has
 * without the user finding the log.
 */
@Composable
fun ErrorDetails(details: String, modifier: Modifier = Modifier) {
    var isOpen by remember(details) { mutableStateOf(false) }
    var copied by remember(details) { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val secondary = MaterialTheme.colors.onBackgroundSecondary
    val openState = stringResource(if (isOpen) Res.string.error_details_open else Res.string.error_details_closed)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .handMouseClickable { isOpen = !isOpen }
                    .semantics {
                        role = Role.Button
                        stateDescription = openState
                    }
                    .padding(end = 4.dp),
            ) {
                Icon(
                    painter = painterResource(if (isOpen) Res.drawable.expand_more else Res.drawable.chevron_right),
                    contentDescription = null,
                    tint = secondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(if (isOpen) Res.string.error_details_hide else Res.string.error_details_show),
                    color = secondary,
                    style = MaterialTheme.typography.body2,
                )
            }

            Spacer(Modifier.weight(1f))

            if (isOpen) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .handMouseClickable {
                            scope.launch {
                                clipboard.setClipboardText(details)
                                copied = true
                                delay(COPIED_SHOWN_MS)
                                copied = false
                            }
                        }
                        .semantics { role = Role.Button }
                        .padding(horizontal = 4.dp),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.copy),
                        contentDescription = null,
                        tint = secondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(if (copied) Res.string.error_details_copied else Res.string.error_details_copy),
                        color = if (copied) MaterialTheme.colors.primaryVariant else secondary,
                        style = MaterialTheme.typography.body2,
                    )
                }
            }
        }

        if (isOpen) {
            SelectionContainer {
                Text(
                    text = details,
                    color = MaterialTheme.colors.onBackground,
                    style = MaterialTheme.typography.body2.inCodeFont().copy(fontSize = 11.sp, lineHeight = 16.sp),
                    textAlign = TextAlign.Start,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = MAX_DETAILS_HEIGHT)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colors.secondarySurface)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }
    }
}
