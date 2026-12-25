package net.toload.main.hd.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import net.toload.main.hd.R
import net.toload.main.hd.data.Emoji
import net.toload.main.hd.data.EmojiData
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.ExperimentalFoundationApi
import kotlinx.coroutines.launch

/**
 * 搜尋模式與查詢字。由面板的 View 持有,不放在 remember:接上/拔掉實體鍵盤、轉向時輸入法會重建畫面,
 * remember 的值會消失,面板還開著但按鍵就打進文件裡了。
 */
class EmojiSearchState {
    val mode = mutableStateOf(false)
    val query = mutableStateOf("")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EmojiPicker(
    searchState: EmojiSearchState,
    onEmojiClick: (String) -> Unit,
    onBackClick: () -> Unit,
    onBackspaceClick: () -> Unit,
    bottomPaddingDp: Int = 0
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        EmojiData.initialize(context) // Load emojis from JSON once
    }

    // Recent Emojis State
    var recentEmojis by remember { mutableStateOf(loadRecentEmojis(context)) }
    var selectedCategoryIndex by remember { mutableIntStateOf(if (recentEmojis.isEmpty()) 1 else 0) }

    // 膚色偏好(base emoji -> 膚色修飾字元);點擊直接用偏好膚色,長按重選並記住
    var tonePrefs by remember { mutableStateOf(loadTonePrefs(context)) }

    // 搜尋模式(英文關鍵字;輸入用內建迷你鍵盤,因為選擇器本身就在輸入法視窗內)
    var searchMode by searchState.mode
    var searchQuery by searchState.query

    // Categories (using Material Icons + localized a11y descriptions)
    val categories: List<Pair<ImageVector, Int>> = listOf(
        Icons.Filled.Schedule to R.string.emoji_cat_recent,
        Icons.Filled.Mood to R.string.emoji_cat_smileys,
        Icons.Filled.EmojiPeople to R.string.emoji_cat_people,
        Icons.Filled.EmojiNature to R.string.emoji_cat_nature,
        Icons.Filled.EmojiFoodBeverage to R.string.emoji_cat_food,
        Icons.Filled.EmojiTransportation to R.string.emoji_cat_travel,
        Icons.Filled.EmojiEvents to R.string.emoji_cat_activities,
        Icons.Filled.EmojiObjects to R.string.emoji_cat_objects,
        Icons.Filled.EmojiSymbols to R.string.emoji_cat_symbols,
        Icons.Filled.EmojiFlags to R.string.emoji_cat_flags
    )

    // 配色依系統深淺色切換（見 KeyboardPanelColors）
    val panelColors = keyboardPanelColors()
    val backgroundColor = panelColors.background
    val accentColor = panelColors.accent // Green underline
    val iconColor = panelColors.icon // Selected category icon
    val secondaryTextColor = panelColors.secondary
    val bottomBarColor = panelColors.bottomBar

    // Helper to add to recent (同時記錄使用頻率供聯想排序)。
    // 以基底字元儲存:膚色變體去重,顯示時再套用膚色偏好
    fun addToRecent(emoji: String) {
        val base = EmojiData.baseOf(emoji)
        val newList = (listOf(base) + recentEmojis.filter { it != base }).take(30)
        recentEmojis = newList
        saveRecentEmojis(context, newList)
        net.toload.main.hd.data.EmojiUsageTracker.record(context, base)
    }

    val pagerState = rememberPagerState(initialPage = selectedCategoryIndex, pageCount = { categories.size })
    val coroutineScope = rememberCoroutineScope()

    // Sync selectedCategoryIndex with pager state for tab highlighting
    LaunchedEffect(pagerState.currentPage) {
        selectedCategoryIndex = pagerState.currentPage
    }

    // 搜尋且顯示迷你鍵盤時加高,讓結果區露出約兩列;螢幕矮(手機橫放)時最高到狀態列與導覽列之間
    val configuration = LocalConfiguration.current
    val panelHeight = if (searchMode && !hasHardKeyboard(configuration))
        (configuration.screenHeightDp - 72).coerceIn(300, 390) else 300

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(panelHeight.dp)
            .background(backgroundColor)
            // Apply bottom padding to the whole column so the bottom bar sits ABOVE the system nav bar
            .padding(bottom = bottomPaddingDp.dp) 
    ) {
        // Top Bar: Category Icons（水平捲動，避免 11 顆圖示在窄螢幕擠到小於觸控門檻）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(backgroundColor)
                .horizontalScroll(androidx.compose.foundation.rememberScrollState())
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 搜尋(英文關鍵字)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .widthIn(min = 42.dp)
                    .fillMaxHeight()
                    .clickable(role = Role.Tab) {
                        searchMode = true
                        searchQuery = ""
                    }
                    .padding(horizontal = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.emoji_search),
                    tint = if (searchMode) iconColor else secondaryTextColor,
                    modifier = Modifier
                        .size(24.dp)
                        .padding(bottom = 4.dp)
                )
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(2.dp)
                        .background(
                            if (searchMode) accentColor else Color.Transparent,
                            shape = RoundedCornerShape(1.dp)
                        )
                )
            }
            categories.forEachIndexed { index, (icon, descRes) ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .widthIn(min = 42.dp)
                        .fillMaxHeight()
                        .clickable(role = Role.Tab) {
                            searchMode = false
                            selectedCategoryIndex = index
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(index)
                            }
                        }
                        .padding(horizontal = 4.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = stringResource(descRes),
                        tint = if (!searchMode && selectedCategoryIndex == index) iconColor else secondaryTextColor,
                        modifier = Modifier
                            .size(24.dp)
                            .padding(bottom = 4.dp)
                    )
                    // Green underline for selected category
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(2.dp)
                            .background(
                                if (!searchMode && selectedCategoryIndex == index) accentColor
                                else Color.Transparent,
                                shape = RoundedCornerShape(1.dp)
                            )
                    )
                }
            }
        }

        if (searchMode) {
            // 搜尋模式:查詢列 + 結果格 + 迷你鍵盤
            EmojiSearchPane(
                query = searchQuery,
                onQueryEdit = { edit -> searchQuery = edit(searchQuery) },
                onClose = { searchMode = false },
                tonePrefs = tonePrefs,
                onToneSelected = { base, tone ->
                    tonePrefs = saveTonePref(context, tonePrefs, base, tone)
                },
                onEmojiClick = { char ->
                    onEmojiClick(char)
                    addToRecent(char)
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        } else {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f) // Fill available space
                .fillMaxWidth()
        ) { page ->
            // Read directly (no remember) so Compose reacts when EmojiData.initialize() completes
            val emojisForPage = if (page == 0) {
                // 回查完整資訊,讓最近使用的項目也能長按選膚色
                recentEmojis.map { stored ->
                    val base = EmojiData.baseOf(stored)
                    EmojiData.lookup(base) ?: Emoji(base, emptyList(), false)
                }
            } else {
                EmojiData.getListByCategory(page)
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 48.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                itemsIndexed(
                    items = emojisForPage,
                    key = { index, emoji -> "${emoji.char}_$index" }
                ) { _, emoji ->
                    EmojiGridItem(
                        emoji = emoji,
                        preferredTone = tonePrefs[emoji.char],
                        onToneSelected = { tone ->
                            tonePrefs = saveTonePref(context, tonePrefs, emoji.char, tone)
                        },
                        onEmojiClick = { char ->
                            onEmojiClick(char)
                            addToRecent(char)
                        }
                    )
                }
            }
        }
        }

        // Custom Bottom Bar: ABC (left) | ⌫ (right)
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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Back to keyboard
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

                    // Backspace ⌫(搜尋模式時改刪搜尋字,不動目標欄位)
                    val backspaceDesc = stringResource(R.string.emoji_backspace)
                    IconButton(
                        onClick = {
                            if (searchMode) {
                                if (searchQuery.isNotEmpty()) searchQuery = searchQuery.dropLast(1)
                            } else {
                                onBackspaceClick()
                            }
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .semantics { contentDescription = backspaceDesc }
                    ) {
                        Text(
                            text = "⌫",
                            fontSize = 20.sp,
                            color = secondaryTextColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmojiGridItem(
    emoji: Emoji,
    onEmojiClick: (String) -> Unit,
    preferredTone: String? = null,
    onToneSelected: (String?) -> Unit = {}
) {
    val panelColors = keyboardPanelColors()
    var showSkinTonePopup by remember { mutableStateOf(false) }

    // 有記住的膚色偏好時,格子直接顯示偏好膚色,點擊也送出偏好膚色
    val displayChar = if (emoji.hasSkinTone && !preferredTone.isNullOrEmpty())
        EmojiData.applySkinTone(emoji.char, preferredTone)
    else
        emoji.char

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .padding(2.dp)
            .clip(RoundedCornerShape(8.dp))
            .pointerInput(emoji, displayChar) {
                detectTapGestures(
                    onTap = { onEmojiClick(displayChar) },
                    onLongPress = {
                        if (emoji.hasSkinTone) {
                            showSkinTonePopup = true
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(text = displayChar, fontSize = 30.sp)

        if (emoji.hasSkinTone) {
            Canvas(modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .size(8.dp)
            ) {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(size.width, size.height) 
                    lineTo(size.width, 0f)          
                    lineTo(0f, size.height)         
                    close()
                }
                drawPath(path, color = panelColors.skinToneMark)
            }
        }

        if (showSkinTonePopup) {
            SkinTonePopup(
                baseEmoji = emoji.char,
                onDismiss = { showSkinTonePopup = false },
                onSkinToneSelected = { variant ->
                    // 記住這次選的膚色,之後點擊直接套用;選回原色則清除偏好
                    val tone = EmojiData.SKIN_TONES.firstOrNull { variant.contains(it) }
                    onToneSelected(tone)
                    onEmojiClick(variant)
                    showSkinTonePopup = false
                }
            )
        }
    }
}

/**
 * 搜尋面板:查詢列 + 結果格 + 迷你 QWERTY。
 * 選擇器位於輸入法視窗內,無法呼叫輸入法自己輸入,故內建英文迷你鍵盤;
 * 比對對象為 CLDR 英文關鍵字(emojis.json 的 keywords)。
 * onQueryEdit 傳「怎麼改」而不是改好的字串:連按很快時畫面還沒更新,query 仍是舊的,直接接上去會掉字。
 */
@Composable
fun EmojiSearchPane(
    query: String,
    onQueryEdit: ((String) -> String) -> Unit,
    onClose: () -> Unit,
    tonePrefs: Map<String, String>,
    onToneSelected: (String, String?) -> Unit,
    onEmojiClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val panelColors = keyboardPanelColors()
    val results = remember(query) { searchEmojis(query) }

    // 接著實體鍵盤時隱藏迷你鍵盤(輸入走硬體按鍵橋接),拔掉後自動恢復
    val hasHardKeyboard = hasHardKeyboard(LocalConfiguration.current)

    // 讓實體鍵盤也能輸入搜尋:註冊橋接,LIMEService.onKeyDown 會把
    // a-z/空白/倒退/Esc 餵進來
    val currentOnQueryEdit = rememberUpdatedState(onQueryEdit)
    val currentOnClose = rememberUpdatedState(onClose)
    DisposableEffect(Unit) {
        EmojiSearchBridge.activate(
            onChar = { c -> currentOnQueryEdit.value { it + c } },
            onBackspace = { currentOnQueryEdit.value { it.dropLast(1) } },
            onClose = { currentOnClose.value() }
        )
        onDispose { EmojiSearchBridge.deactivate() }
    }

    Column(modifier = modifier) {
        // 查詢列
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = panelColors.secondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = when {
                    query.isNotEmpty() -> query
                    hasHardKeyboard -> stringResource(R.string.emoji_search_hint_physical)
                    else -> stringResource(R.string.emoji_search_hint)
                },
                color = if (query.isEmpty()) panelColors.secondary else panelColors.text,
                fontSize = 16.sp,
                // 查詢列只有一行高：提示太長時以「…」結尾，不要折行被切掉
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.emoji_search_close),
                    tint = panelColors.secondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // 結果格
        Box(modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.emoji_search_idle_hint),
                    color = panelColors.secondary,
                    fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 16.dp)
                )
            } else if (results.isEmpty()) {
                Text(
                    text = stringResource(R.string.emoji_no_results),
                    color = panelColors.secondary,
                    fontSize = 14.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 48.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp)
                ) {
                    itemsIndexed(
                        items = results,
                        key = { index, emoji -> "${emoji.char}_$index" }
                    ) { _, emoji ->
                        EmojiGridItem(
                            emoji = emoji,
                            preferredTone = tonePrefs[emoji.char],
                            onToneSelected = { tone -> onToneSelected(emoji.char, tone) },
                            onEmojiClick = onEmojiClick
                        )
                    }
                }
            }
        }

        // 迷你 QWERTY(英文);接實體鍵盤時不顯示，補上空白鍵支援雙詞關鍵字搜尋
        if (!hasHardKeyboard) {
            MiniQwerty(
                onKey = { c -> onQueryEdit { it + c } }
            )
        }
    }
}

private fun hasHardKeyboard(configuration: android.content.res.Configuration): Boolean =
    configuration.hardKeyboardHidden == android.content.res.Configuration.HARDKEYBOARDHIDDEN_NO

private fun searchEmojis(query: String): List<Emoji> {
    if (query.isBlank()) return emptyList()
    val q = query.lowercase()
    val all = listOf(
        EmojiData.SMILEYS, EmojiData.PEOPLE, EmojiData.ANIMALS_NATURE,
        EmojiData.FOOD_DRINK, EmojiData.TRAVEL_PLACES, EmojiData.ACTIVITIES,
        EmojiData.OBJECTS, EmojiData.SYMBOLS, EmojiData.FLAGS
    )
    // 前綴命中排前,一般包含次之
    val prefix = mutableListOf<Emoji>()
    val contains = mutableListOf<Emoji>()
    for (category in all) {
        for (emoji in category) {
            when {
                emoji.keywords.any { it.startsWith(q) } -> prefix.add(emoji)
                emoji.keywords.any { it.contains(q) } -> contains.add(emoji)
            }
            if (prefix.size >= 60) return prefix
        }
    }
    return (prefix + contains).take(60)
}

@Composable
private fun MiniQwerty(
    onKey: (Char) -> Unit
) {
    val panelColors = keyboardPanelColors()
    val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(panelColors.bottomBar)
            .padding(vertical = 2.dp)
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                // 三排鍵寬一致:以 10 鍵為基準,較短的排兩側留空置中
                val sidePad = (10 - row.length) / 2f
                if (sidePad > 0f) Spacer(modifier = Modifier.weight(sidePad))
                row.forEach { c ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 2.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(panelColors.keyBackground)
                            .clickable { onKey(c) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = c.toString(), color = panelColors.text, fontSize = 22.sp)
                    }
                }
                if (sidePad > 0f) Spacer(modifier = Modifier.weight(sidePad))
            }
        }
        // 空白鍵：讓使用者能輸入雙詞英文關鍵字（例如 "red heart"）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .padding(horizontal = 48.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(4.dp))
                    .background(panelColors.keyBackground)
                    .clickable(role = Role.Button) { onKey(' ') },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.emoji_space),
                    color = panelColors.secondary,
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
fun SkinTonePopup(
    baseEmoji: String,
    onDismiss: () -> Unit,
    onSkinToneSelected: (String) -> Unit
) {
    val panelColors = keyboardPanelColors()
    val variants = remember(baseEmoji) {
        val list = mutableListOf(baseEmoji)
        list.addAll(EmojiData.SKIN_TONES.map { tone -> EmojiData.applySkinTone(baseEmoji, tone) })
        list
    }

    val density = androidx.compose.ui.platform.LocalDensity.current
    val offsetPx = with(density) { androidx.compose.ui.unit.IntOffset(0, (-60).dp.roundToPx()) }

    Popup(
        alignment = Alignment.TopCenter,
        offset = offsetPx,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        Row(
            modifier = Modifier
                .background(panelColors.popupBackground, RoundedCornerShape(8.dp))
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            variants.forEach { variant ->
                Text(
                    text = variant,
                    fontSize = 30.sp,
                    modifier = Modifier.clickable { onSkinToneSelected(variant) }
                )
            }
        }
    }
}

// Persistence Helpers
private const val PREF_NAME = "emoji_prefs"
private const val KEY_RECENT = "recent_emojis"
private const val KEY_TONE_PREFS = "skin_tone_prefs"

/** 膚色偏好:base emoji -> 膚色修飾字元(🏻🏼🏽🏾🏿) */
fun loadTonePrefs(context: Context): Map<String, String> {
    val saved = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        .getString(KEY_TONE_PREFS, "") ?: ""
    if (saved.isEmpty()) return emptyMap()
    return saved.split(",").mapNotNull { entry ->
        val parts = entry.split("|")
        if (parts.size == 2) parts[0] to parts[1] else null
    }.toMap()
}

/** 更新單一 base emoji 的膚色偏好(tone 為 null 表示清除,回到原色)並回傳新 map */
fun saveTonePref(context: Context, current: Map<String, String>, base: String, tone: String?): Map<String, String> {
    val newMap = current.toMutableMap()
    if (tone.isNullOrEmpty()) newMap.remove(base) else newMap[base] = tone
    val serialized = newMap.entries.joinToString(",") { "${it.key}|${it.value}" }
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        .edit().putString(KEY_TONE_PREFS, serialized).apply()
    return newMap
}

fun loadRecentEmojis(context: Context): List<String> {
    val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    val saved = prefs.getString(KEY_RECENT, "") ?: ""
    return if (saved.isEmpty()) emptyList() else saved.split(",")
}

fun saveRecentEmojis(context: Context, emojis: List<String>) {
    val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    prefs.edit().putString(KEY_RECENT, emojis.joinToString(",")).apply()
}
