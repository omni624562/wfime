package net.toload.main.hd.ui

import android.content.Context
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.toload.main.hd.Lime
import net.toload.main.hd.R
import net.toload.main.hd.ui.compose.theme.LimeTheme

/**
 * 分享文字匯入對話框（ImportDialog）的內容：顯示要匯入的文字預覽、大易/注音並排，
 * 以及關聯字庫與取消；停用的按鈕附簡短原因提示。
 */
object ImportDialogContent {
    @JvmStatic
    fun createView(
        context: Context,
        previewText: String,
        dayiEnabled: Boolean,
        phoneticEnabled: Boolean,
        relatedEnabled: Boolean,
        onDayi: Runnable,
        onPhonetic: Runnable,
        onRelated: Runnable,
        onCancel: Runnable
    ): View = ComposeView(context).apply {
        setContent {
            LimeTheme {
                Column(Modifier.width(IntrinsicSize.Max).padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.import_dialog_preview, previewText),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                        Row(Modifier.fillMaxWidth()) {
                            ImportButton(
                                text = stringResource(R.string.im_dayi),
                                enabled = dayiEnabled,
                                bold = dayiEnabled,
                                disabledHint = stringResource(R.string.import_dialog_disabled_im),
                                modifier = Modifier.weight(1f).padding(end = 4.dp)
                            ) { onDayi.run() }
                            ImportButton(
                                text = stringResource(R.string.im_phonetic),
                                enabled = phoneticEnabled,
                                bold = phoneticEnabled,
                                disabledHint = stringResource(R.string.import_dialog_disabled_im),
                                modifier = Modifier.weight(1f).padding(start = 4.dp)
                            ) { onPhonetic.run() }
                        }
                        ImportButton(
                            text = stringResource(R.string.related),
                            enabled = relatedEnabled,
                            bold = false,
                            disabledHint = stringResource(R.string.import_dialog_disabled_related),
                            modifier = Modifier.fillMaxWidth()
                        ) { onRelated.run() }
                        ImportButton(
                            text = stringResource(R.string.dialog_cancel),
                            enabled = true,
                            bold = false,
                            disabledHint = null,
                            modifier = Modifier.fillMaxWidth()
                        ) { onCancel.run() }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportButton(
    text: String,
    enabled: Boolean,
    bold: Boolean,
    disabledHint: String?,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Column(modifier = modifier) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                .alpha(if (enabled) Lime.NORMAL_ALPHA_VALUE else Lime.HALF_ALPHA_VALUE)
        ) {
            Text(
                text,
                style = materialButtonTextStyle(),
                fontWeight = if (bold) FontWeight.Bold else null,
                fontStyle = if (enabled) null else FontStyle.Italic,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        // 停用原因放在按鈕下面，並排的窄按鈕才不會截斷
        if (!enabled && disabledHint != null) {
            Text(
                disabledHint,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
