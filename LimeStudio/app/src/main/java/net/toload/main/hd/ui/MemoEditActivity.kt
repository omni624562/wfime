package net.toload.main.hd.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.toload.main.hd.DBServer
import net.toload.main.hd.R
import net.toload.main.hd.ui.compose.theme.LimeTheme

// 備忘錄新增後通知備忘錄面板重新讀取清單（面板只建立一次，與這個 Activity 在同一個程序）
internal object MemoChangeSignal {
    var version by mutableIntStateOf(0)
        private set

    fun notifyChanged() {
        version++
    }
}

/**
 * 新增備忘錄的小視窗。備忘錄面板在輸入法視窗裡：開 Compose Dialog 會因沒有視窗 token 而
 * BadTokenException，面板裡的輸入框也收不到鍵盤輸入，所以「+」改開這個獨立的 Activity，
 * 輸入框是一般 app 視窗，可以直接用 WFIME 打字。
 */
class MemoEditActivity : ComponentActivity() {
    companion object {
        const val EXTRA_MEMO_ID = "memo_id"
        const val EXTRA_MEMO_CONTENT = "memo_content"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val memoId = intent.getIntExtra(EXTRA_MEMO_ID, -1)
        val initialContent = intent.getStringExtra(EXTRA_MEMO_CONTENT) ?: ""
        setContent {
            LimeTheme {
                MemoEditScreen(
                    memoId = memoId,
                    initialContent = initialContent,
                    onDone = { finish() }
                )
            }
        }
    }
}

@Composable
private fun MemoEditScreen(
    memoId: Int,
    initialContent: String,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val panelColors = keyboardPanelColors()
    val accentColor = panelColors.accent
    val secondaryTextColor = panelColors.secondary
    val isEditing = memoId >= 0
    var memoInputText by rememberSaveable { mutableStateOf(initialContent) }
    var showEmptyError by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val hasUnsavedChanges = memoInputText != initialContent

    fun requestClose() {
        if (hasUnsavedChanges && memoInputText.isNotBlank()) {
            showDiscardConfirm = true
        } else {
            onDone()
        }
    }

    BackHandler(enabled = hasUnsavedChanges && memoInputText.isNotBlank()) {
        showDiscardConfirm = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        // 半透明遮罩：有未儲存內容時先確認，避免誤點丟失
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.4f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { requestClose() }
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = panelColors.dialogCard),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = stringResource(if (isEditing) R.string.memo_edit_title else R.string.memo_add_title),
                    color = panelColors.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = memoInputText,
                    onValueChange = {
                        memoInputText = it
                        if (showEmptyError && it.isNotBlank()) showEmptyError = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp)
                        .focusRequester(focusRequester),
                    placeholder = { Text(text = stringResource(R.string.memo_input_hint), color = secondaryTextColor) },
                    isError = showEmptyError,
                    supportingText = if (showEmptyError) {
                        { Text(text = stringResource(R.string.memo_input_required)) }
                    } else null,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = panelColors.text,
                        unfocusedTextColor = panelColors.text,
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = secondaryTextColor.copy(alpha = 0.5f),
                        cursorColor = accentColor
                    ),
                    maxLines = 10
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { requestClose() }) {
                        Text(text = stringResource(R.string.dialog_cancel), color = secondaryTextColor)
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Button(
                        onClick = {
                            if (memoInputText.isNotBlank()) {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        val db = DBServer(context)
                                        if (isEditing) {
                                            db.updateMemoContent(memoId, memoInputText)
                                        } else {
                                            db.insertMemo(memoInputText, 0)
                                        }
                                    }
                                    MemoChangeSignal.notifyChanged()
                                    Toast.makeText(
                                        context,
                                        context.getString(if (isEditing) R.string.memo_updated else R.string.memo_saved),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onDone()
                                }
                            } else {
                                showEmptyError = true
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                    ) {
                        Text(text = stringResource(R.string.memo_save), color = panelColors.onAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            title = { Text(stringResource(R.string.memo_discard_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.memo_discard_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardConfirm = false
                    onDone()
                }) {
                    Text(stringResource(R.string.memo_discard_confirm), color = panelColors.delete, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) {
                    Text(stringResource(R.string.memo_keep_editing))
                }
            }
        )
    }

    // 開啟時輸入框取得焦點並叫出鍵盤，可直接打字
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }
}
