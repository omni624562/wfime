package net.toload.main.hd.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.toload.main.hd.DBServer
import net.toload.main.hd.R
import net.toload.main.hd.limedb.MemoObj

@OptIn(ExperimentalMaterial3Api::class)
// 「已刪除／復原」列顯示多久
private const val MEMO_UNDO_TIMEOUT_MS = 5000L

@Composable
fun MemoPanel(
    dbServer: DBServer,
    onMemoClick: (String) -> Unit,
    onBackClick: () -> Unit,
    bottomPaddingDp: Int = 0
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val memos = remember { mutableStateListOf<MemoObj>() }
    var lastDeletedMemo by remember { mutableStateOf<MemoObj?>(null) }

    // SQLite 讀寫移到 IO 執行緒，避免卡住輸入法畫面
    suspend fun reloadMemos() {
        val loaded = withContext(Dispatchers.IO) { dbServer.getMemos() }
        memos.clear()
        memos.addAll(loaded)
    }

    // Load initial list; reload after MemoEditActivity adds/edits a memo (this panel is created only once)
    LaunchedEffect(MemoChangeSignal.version) {
        reloadMemos()
    }

    // Styles & Theme（配色依系統深淺色切換，見 KeyboardPanelColors）
    val panelColors = keyboardPanelColors()
    val backgroundColor = panelColors.background
    val cardBackgroundColor = panelColors.card
    val pinnedCardBackgroundColor = panelColors.pinnedCard
    val accentColor = panelColors.accent // Neon green accent
    val iconColor = panelColors.icon
    val secondaryTextColor = panelColors.secondary
    val bottomBarColor = panelColors.bottomBar

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(backgroundColor)
            .padding(bottom = bottomPaddingDp.dp)
    ) {
        // 1. Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.memo_back),
                    tint = iconColor
                )
            }

            Text(
                text = stringResource(R.string.memo_title),
                color = panelColors.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )

            // Capsule Button: Paste from clipboard
            TextButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val clipData = clipboard?.primaryClip
                    if (clipData != null && clipData.itemCount > 0) {
                        val text = clipData.getItemAt(0).text?.toString() ?: ""
                        if (text.isNotBlank()) {
                            scope.launch {
                                withContext(Dispatchers.IO) { dbServer.insertMemo(text, 0) }
                                reloadMemos()
                                Toast.makeText(context, context.getString(R.string.memo_added_from_clipboard), Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(context, context.getString(R.string.memo_clipboard_no_text), Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(context, context.getString(R.string.memo_clipboard_empty), Toast.LENGTH_SHORT).show()
                    }
                },
                colors = ButtonDefaults.textButtonColors(contentColor = accentColor),
                modifier = Modifier
                    .padding(end = 4.dp)
                    .heightIn(min = 36.dp)
                    .border(1.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ContentPaste,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.memo_paste_add),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Manual Add Icon Button：開 MemoEditActivity 輸入（輸入法視窗裡無法開 Dialog，也收不到鍵盤輸入）。
            // 先關掉備忘錄面板（onBackClick），小視窗的輸入框才會叫出一般鍵盤
            IconButton(
                onClick = {
                    onBackClick()
                    context.startActivity(
                        Intent(context, MemoEditActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.memo_add_manually),
                    tint = accentColor
                )
            }
        }

        // Horizontal Divider
        HorizontalDivider(color = panelColors.divider, thickness = 0.5.dp)

        // 2. Memo Cards List
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (memos.isEmpty()) {
                // Empty state placeholder
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Assignment,
                        contentDescription = null,
                        tint = secondaryTextColor.copy(alpha = 0.5f),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.memo_empty),
                        color = secondaryTextColor,
                        fontSize = 14.sp
                    )
                    Text(
                        text = stringResource(R.string.memo_empty_hint),
                        color = secondaryTextColor.copy(alpha = 0.7f),
                        fontSize = 12.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = memos,
                        key = { it.id }
                    ) { memo ->
                        val isPinned = memo.pinned == 1
                        val cardBg = if (isPinned) pinnedCardBackgroundColor else cardBackgroundColor
                        val borderStroke = if (isPinned) BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)) else null

                        Card(
                            colors = CardDefaults.cardColors(containerColor = cardBg),
                            border = borderStroke,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onMemoClick(memo.content) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Content text
                                Text(
                                    text = memo.content,
                                    color = panelColors.text,
                                    fontSize = 14.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                Spacer(modifier = Modifier.width(8.dp))

                                // Pin Button
                                IconButton(
                                    onClick = {
                                        val newPinnedStatus = if (isPinned) 0 else 1
                                        scope.launch {
                                            withContext(Dispatchers.IO) { dbServer.updateMemoPin(memo.id, newPinnedStatus) }
                                            reloadMemos()
                                        }
                                    },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PushPin,
                                        contentDescription = if (isPinned) stringResource(R.string.memo_unpin) else stringResource(R.string.memo_pin),
                                        tint = if (isPinned) accentColor else secondaryTextColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                // Edit Button
                                IconButton(
                                    onClick = {
                                        onBackClick()
                                        context.startActivity(
                                            Intent(context, MemoEditActivity::class.java)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                .putExtra(MemoEditActivity.EXTRA_MEMO_ID, memo.id)
                                                .putExtra(MemoEditActivity.EXTRA_MEMO_CONTENT, memo.content)
                                        )
                                    },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = stringResource(R.string.memo_edit),
                                        tint = secondaryTextColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                // Delete Button（附帶「復原」列，避免誤刪無法救回）
                                IconButton(
                                    onClick = {
                                        lastDeletedMemo = memo
                                        scope.launch {
                                            withContext(Dispatchers.IO) { dbServer.deleteMemo(memo.id) }
                                            reloadMemos()
                                        }
                                    },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.memo_delete),
                                        tint = panelColors.delete,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 刪除復原列
        val deleted = lastDeletedMemo
        // 過幾秒自動收起；再刪另一筆時重新計時
        LaunchedEffect(deleted) {
            if (deleted != null) {
                delay(MEMO_UNDO_TIMEOUT_MS)
                lastDeletedMemo = null
            }
        }
        if (deleted != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardBackgroundColor)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.memo_deleted),
                    color = panelColors.text,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    lastDeletedMemo = null
                    scope.launch {
                        withContext(Dispatchers.IO) { dbServer.insertMemo(deleted.content, deleted.pinned) }
                        reloadMemos()
                    }
                }) {
                    Text(
                        text = stringResource(R.string.memo_undo),
                        color = accentColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 3. Custom Bottom Navigation Bar (matches EmojiPicker layout)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            color = bottomBarColor
        ) {
            Column {
                HorizontalDivider(color = panelColors.divider, thickness = 0.5.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onBackClick,
                        modifier = Modifier.heightIn(min = 36.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.panel_back_to_keyboard),
                            color = secondaryTextColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
