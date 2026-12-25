/*
 * Copyright 2024 The LimeIME Open Source Project
 */

package net.toload.main.hd.candidate

import android.content.Context
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
import android.graphics.Color as AndroidColor
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.AttributeSet
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.compositionContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import net.toload.main.hd.LIMEService
import net.toload.main.hd.R
import net.toload.main.hd.data.Mapping
import net.toload.main.hd.global.LIMEPreferenceManager

// 候選列／工具列配色：深色沿用原本的 Gboard 風格深灰；淺色用 Material3 淺色色票（colors_material3.xml）
private data class CandidateBarColors(
    val background: Color,           // 候選列、工具列底色
    val icon: Color,                 // 工具列圖示
    val text: Color,                 // 一般候選字
    val selectedText: Color,         // 選中的候選字、組字格裡的字根
    val accent: Color,               // 英文組字記錄、選字鍵、清除鈕、翻頁鍵、頁碼
    val chipBackground: Color,       // 選中底、組字格底、可翻頁時的按鈕底
    val chipBorder: Color,           // 選中框、組字格框
    val disabled: Color,             // 不能翻頁時的箭頭
    val divider: Color,              // 清除鈕左側的分隔線
    val rawKeycodeBackground: Color  // 螢幕鍵盤的英文原始碼候選底
)

private val DarkCandidateBarColors = CandidateBarColors(
    background = Color(0xFF111412),              // 與鍵盤底一致（colors_keyboard_material3.xml）
    icon = Color.White,
    text = Color.White,
    selectedText = Color(0xFF4FC3F7),
    accent = Color(0xFF80DEEA),
    chipBackground = Color(0xFF1E272C),
    chipBorder = Color(0xFF00796B),
    disabled = Color(0xFF89938B).copy(alpha = 0.65f),
    divider = Color.White.copy(alpha = 0.12f),
    rawKeycodeBackground = Color(0xFF3A3A3A)
)

private val LightCandidateBarColors = CandidateBarColors(
    background = Color(0xFFE8EDE8),              // 與鍵盤底一致（colors_keyboard_material3.xml）
    icon = Color(0xFF404943),                    // md_theme_onSurfaceVariant
    text = Color(0xFF191C1A),                    // md_theme_onSurface
    selectedText = Color(0xFF006C4C),            // md_theme_primary
    accent = Color(0xFF3E6374),                  // md_theme_tertiary
    chipBackground = Color(0xFFCFE9D9),          // md_theme_secondaryContainer
    chipBorder = Color(0xFF006C4C),              // md_theme_primary
    disabled = Color(0xFF707972).copy(alpha = 0.7f), // md_theme_outline @ 70%
    divider = Color.Black.copy(alpha = 0.12f),
    rawKeycodeBackground = Color(0xFFDBE5DD)     // md_theme_surfaceVariant
)

@Composable
private fun candidateBarColors(): CandidateBarColors =
    if (isSystemInDarkTheme()) DarkCandidateBarColors else LightCandidateBarColors

open class CandidateView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = R.attr.LIMECandidateView
) : FrameLayout(context, attrs, defStyle) {

    private var mService: LIMEService? = null
    private var suggestions by mutableStateOf<List<Mapping>>(emptyList())
    private var selectedIndex by mutableIntStateOf(-1)
    private var currentPage by mutableIntStateOf(0)
    private var _composingText by mutableStateOf("")
    private var _rawKeycode by mutableStateOf("") // Raw keycode like "nh1"
    // 字根反查結果(例如「日=ㄖˋ」):選字後顯示在候選列左側,開始打下一個字時清掉
    private var _reverseLookupHint by mutableStateOf("")
    // 平板：候選列左側顯示的目前輸入法簡稱（易／注／英）
    private var _imeName by mutableStateOf("")
    // Cached font size scale — read from SharedPreferences once, updated via updateFontSize()
    // Stored as Compose state so CandidateRow recomposes automatically when it changes
    private var _fontSizeScale by mutableFloatStateOf(1f)
    
    // Custom lifecycle and recomposer for Compose support in InputMethodService
    private val lifecycleOwner = IMELifecycleOwner()
    private val coroutineScope = CoroutineScope(SupervisorJob() + AndroidUiDispatcher.Main)
    private var recomposer: Recomposer? = null
    
    // Compatibility Fields exposed to CandidateInInputViewContainer (Java)
    @JvmField var mColorBackground: Int = 0
    @JvmField var mColorNormalText: Int = 0
    @JvmField var mDrawableSuggestHighlight: Drawable? = null
    @JvmField var mDrawableSymbolInput: Drawable? = null
    @JvmField var mDrawableCloseButton: Drawable? = null
    
    // Internal fields for theme
    @JvmField var mColorComposingText: Int = 0
    private var mColorComposingBackground: Int = 0
    private var mColorNormalTextHighlight: Int = 0
    private var mColorComposingCode: Int = 0
    private var mColorComposingCodeHighlight: Int = 0 
    private var mColorSpacer: Int = 0
    private var mColorSelKey: Int = 0
    private var mColorSelKeyShifted: Int = 0
    
    private var composeView: ComposeView? = null
    
    // Preference manager for font size setting
    private val mLIMEPref: LIMEPreferenceManager by lazy {
        LIMEPreferenceManager(context)
    }
    
    // Base font size from resources (candidate_font_size)
    private val baseCandidateFontSizePx: Float by lazy {
        context.resources.getDimension(R.dimen.candidate_font_size)
    }

    init {
        // Read font size preference once at construction; refreshed by updateFontSize()
        _fontSizeScale = mLIMEPref.fontSize

        // Load styles from R.styleable.LIMECandidateView
         val a = context.theme.obtainStyledAttributes(
            attrs, R.styleable.LIMECandidateView, defStyle, R.style.LIMECandidateView
        )

        try {
            mDrawableSuggestHighlight = a.getDrawable(R.styleable.LIMECandidateView_suggestHighlight)
            mDrawableSymbolInput = a.getDrawable(R.styleable.LIMECandidateView_voiceInputIcon)
            mDrawableCloseButton = a.getDrawable(R.styleable.LIMECandidateView_closeButtonIcon)
            
            mColorBackground = a.getColor(
                R.styleable.LIMECandidateView_candidateBackground,
                ContextCompat.getColor(context, R.color.third_background_light)
            )
            mColorComposingText = a.getColor(
                R.styleable.LIMECandidateView_composingTextColor,
                ContextCompat.getColor(context, R.color.second_foreground_light)
            )
             mColorComposingBackground = a.getColor(
                 R.styleable.LIMECandidateView_composingBackgroundColor,
                 ContextCompat.getColor(context, R.color.composing_background_light)
             )
            mColorNormalText = a.getColor(
                R.styleable.LIMECandidateView_candidateNormalTextColor,
                ContextCompat.getColor(context, R.color.foreground_light)
            )
            mColorNormalTextHighlight = a.getColor(
                R.styleable.LIMECandidateView_candidateNormalTextHighlightColor,
                ContextCompat.getColor(context, R.color.foreground_light)
            )
            // ... other colors
            
        } finally {
            a.recycle()
        }

        // Create custom Recomposer that doesn't rely on ViewTreeLifecycleOwner
        recomposer = Recomposer(AndroidUiDispatcher.Main)
        coroutineScope.launch {
            recomposer?.runRecomposeAndApplyChanges()
        }
        
        try {
            composeView = ComposeView(context).apply {
                // Use WRAP_CONTENT for height to respect minHeight from XML
                layoutParams = LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT
                )
                // Set our custom recomposer directly - bypasses ViewTree lookup
                setParentCompositionContext(recomposer)
                // Also set lifecycle owners on this view for any other components that need it
                setViewTreeLifecycleOwner(lifecycleOwner)
                setViewTreeSavedStateRegistryOwner(lifecycleOwner)
                setViewTreeViewModelStoreOwner(lifecycleOwner)
                setContent {
                    CandidateBarWithImeName()
                }
            }
            composeView?.let { 
                addView(it)
                Log.d("CANDIDATE_VIEW", "Successfully added composeView to CandidateView")
            }
        } catch (e: Exception) {
            Log.e("CANDIDATE_VIEW", "FAILED to initialize ComposeView in CandidateView: ${e.message}", e)
        }
    }
    
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }
    
    override fun onDetachedFromWindow() {
        lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        super.onDetachedFromWindow()
    }
    
    fun destroy() {
        lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        recomposer?.cancel()
        coroutineScope.cancel()
    }

    fun setService(service: LIMEService) {
        mService = service
    }

    open fun setSuggestions(
        suggestions: List<Mapping>?,
        completions: Boolean,
        typedWordValid: Boolean,
        haveMinimalSuggestion: Boolean
    ) {
        this.suggestions = suggestions?.toList() ?: emptyList()
        this.selectedIndex = -1
        this.currentPage = 0
    }

    open fun setSuggestions(
        suggestions: List<Mapping>?,
        showNumber: Boolean,
        displaySelKey: Any
    ) {
         setSuggestions(suggestions, showNumber, true, true)
     }

    open fun setSuggestions(suggestions: List<Mapping>?, selectedIndex: Int) {
        this.suggestions = suggestions?.toList() ?: emptyList()
        this.selectedIndex = selectedIndex
        this.currentPage = 0
    }

    open fun setSuggestions(
        suggestions: List<Mapping>?,
        reset: Boolean
    ) {
        setSuggestions(suggestions, false, false, false)
    }
    
    open fun clear() {
        suggestions = emptyList()
        selectedIndex = -1
        currentPage = 0
        _composingText = ""
        _rawKeycode = ""
        _reverseLookupHint = ""
    }
    
    open fun setRawKeycode(keycode: String) {
        _rawKeycode = keycode
        if (keycode.isNotEmpty()) _reverseLookupHint = ""
    }

    fun setReverseLookupHint(text: String) {
        _reverseLookupHint = text
    }
    
    /** 平板候選列左側顯示的輸入法簡稱（手機不顯示）。 */
    fun setImeName(name: String) {
        _imeName = name
    }

    /**
     * 候選列；平板在左側留 candidate_view_right_margin 寬的一格顯示輸入法簡稱，高度跟候選列一樣
     * （原本是候選列外框裡另一個 TextView，靠 onMeasure 同步高度）。手機這格寬度是 0，不顯示。
     */
    @Composable
    private fun CandidateBarWithImeName() {
        val labelWidth = androidx.compose.ui.res.dimensionResource(R.dimen.candidate_view_right_margin)
        val isTabletWindow = net.toload.main.hd.ui.AdaptiveLayout.isTabletKeyboardWindow(
            androidx.compose.ui.platform.LocalConfiguration.current
        )
        if (!isTabletWindow || labelWidth <= 0.dp) {
            CandidateRow()
            return
        }
        val labelColor = if (mColorComposingText == 0 || mColorComposingText == AndroidColor.TRANSPARENT)
            Color(ContextCompat.getColor(context, R.color.second_foreground_light))
        else Color(mColorComposingText)
        val labelSize = with(LocalDensity.current) {
            androidx.compose.ui.res.dimensionResource(R.dimen.composing_text_size).toSp()
        }
        Box {
            Box(modifier = Modifier.padding(start = labelWidth)) {
                CandidateRow()
            }
            Box(
                modifier = Modifier.matchParentSize(),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier.width(labelWidth).fillMaxHeight(),
                    // 置中用整數除法（同原本 TextView 的 gravity="center"），不用 Alignment.Center 的四捨五入
                    contentAlignment = { size, space, _ ->
                        androidx.compose.ui.unit.IntOffset((space.width - size.width) / 2, (space.height - size.height) / 2)
                    }
                ) {
                    Text(
                        text = _imeName,
                        color = labelColor,
                        fontSize = labelSize,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }
    
    @Composable
    fun ToolbarRow(
        candidateFontSize: androidx.compose.ui.unit.TextUnit
    ) {
        val c = candidateBarColors()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. 備忘錄面板
            IconButton(
                onClick = {
                    mService?.toggleMemoVisibility()
                },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Assignment,
                    contentDescription = stringResource(R.string.toolbar_memo),
                    tint = c.icon,
                    modifier = Modifier.size(24.dp)
                )
            }

            // 2. 表情符號面板
            IconButton(
                onClick = {
                    mService?.toggleEmojiVisibility()
                },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Mood,
                    contentDescription = stringResource(R.string.toolbar_emoji),
                    tint = c.icon,
                    modifier = Modifier.size(24.dp)
                )
            }

            // 3. 貼上剪貼簿內容
            IconButton(
                onClick = {
                    try {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                        if (!text.isNullOrEmpty()) {
                            mService?.commitTyped(text)
                        } else {
                            Toast.makeText(context, R.string.clipboard_empty, Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        Log.e("TOOLBAR_DEBUG", "Paste failed: ${e.message}")
                    }
                },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ContentPaste,
                    contentDescription = stringResource(R.string.toolbar_paste),
                    tint = c.icon,
                    modifier = Modifier.size(24.dp)
                )
            }

            // 4. 語音輸入(有啟用語音輸入法時才顯示)
            if (mService?.hasVoiceInput() == true) {
                IconButton(
                    onClick = {
                        mService?.switchToVoiceInput()
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = stringResource(R.string.toolbar_voice_input),
                        tint = c.icon,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // 5. 設定主控台
            IconButton(
                onClick = {
                    try {
                        val intent = Intent(context, net.toload.main.hd.MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        Log.e("TOOLBAR_DEBUG", "Failed to start settings: ${e.message}")
                    }
                },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.toolbar_settings),
                    tint = c.icon,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }


    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
    @Composable
    fun CandidateRow() {
        val isPhysicalKeyboard = mService?.hasPhysicalKeyPressed == true
        val activeIM = mService?.activeIM
        val isDayi = activeIM?.startsWith("dayi") == true
        
        // Paging calculations
        val pageSize = if (isPhysicalKeyboard && isDayi) 6 else suggestions.size
        val startIndex = currentPage * pageSize
        var endIndex = startIndex + pageSize
        if (endIndex > suggestions.size) endIndex = suggestions.size
        val visibleSuggestions = if (startIndex < suggestions.size) suggestions.subList(startIndex, endIndex) else emptyList()
        val hasNextPage = endIndex < suggestions.size
        val hasPrevPage = startIndex > 0
        
        // 配色依系統深淺色切換（見 CandidateBarColors）
        val c = candidateBarColors()
        // LazyRow only composes the visible candidates; the old Row + horizontalScroll
        // composed all (up to 210) items on every keystroke
        val candidateListState = rememberLazyListState()

        // Font size only recalculates when _fontSizeScale or density changes
        val density = LocalDensity.current
        val candidateFontSize = remember(density, _fontSizeScale, isDayi, isPhysicalKeyboard) {
            with(density) { 
                val base = if (isDayi && isPhysicalKeyboard) baseCandidateFontSizePx * 0.85f else baseCandidateFontSizePx
                (base * _fontSizeScale).toSp() 
            }
        }
        
        // Reset scroll position when suggestions change
        LaunchedEffect(suggestions) {
            candidateListState.scrollToItem(0)
        }

        // Check if we're at the end of scroll
        val isAtEnd = remember {
            derivedStateOf {
                !candidateListState.canScrollForward
            }
        }
        // Determine base height: use a premium, stable height of 48dp globally to completely eliminate layout shifting.
        val baseHeight = 48
        
        // 下限 44dp，避免「特小」字級時裁切 40dp 工具列圖示
        val heightDp = (baseHeight * _fontSizeScale).coerceIn(44f, 60f).dp
        
        // Use BoxWithConstraints to handle infinite width constraints gracefully
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(heightDp)
                .background(c.background)
        ) {
            // Only render the scrollable content if we have a finite maximum width.
            // This prevents the "infinity maximum width constraints" crash when measured with MeasureSpec.UNSPECIFIED.
            if (constraints.maxWidth != androidx.compose.ui.unit.Constraints.Infinity) {
                    val isToolbarMode = suggestions.isEmpty() && _composingText.isEmpty() && _rawKeycode.isEmpty()
                            && _reverseLookupHint.isEmpty()
                    if (isToolbarMode) {
                        ToolbarRow(candidateFontSize)
                    } else {
                        val isTablet = net.toload.main.hd.ui.AdaptiveLayout.isTabletKeyboardWindow(
                            androidx.compose.ui.platform.LocalConfiguration.current
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 實體鍵盤模式:固定 4 字寬字根插槽(左置)。大易/注音
                            if (isPhysicalKeyboard && (_composingText.isNotEmpty() || _rawKeycode.isNotEmpty()) && _rawKeycode.length <= 4) {
                                // 字根是組字狀態提示,字級用候選的 75% 就好,
                                // 太大會跟候選搶視覺重量(平板上尤其明顯)
                                val slotFontSize = (candidateFontSize.value * 0.75f).sp
                                val slotWidth = with(LocalDensity.current) {
                                    (slotFontSize.toPx() * 4f).toDp()
                                } + 22.dp
                                Box(
                                    modifier = Modifier
                                        .padding(start = 8.dp, top = 8.dp, bottom = 8.dp)
                                        .width(slotWidth)
                                        .fillMaxHeight()
                                        .background(c.chipBackground, RoundedCornerShape(6.dp))
                                        .border(1.dp, c.chipBorder.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                                        .clickable {
                                            if (_rawKeycode.isNotEmpty()) {
                                                mService?.commitTyped(_rawKeycode)
                                            }
                                        }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    val overMaxCode = _rawKeycode.length > 4
                                    val useRaw = overMaxCode || isDayi
                                    val slotText = if (useRaw) {
                                        if (_rawKeycode.length > 8) "…" + _rawKeycode.takeLast(7)
                                        else _rawKeycode
                                    } else {
                                        _composingText
                                    }
                                    Text(
                                        text = slotText,
                                        color = if (useRaw) c.accent else c.selectedText,
                                        fontSize = slotFontSize,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }

                            if (_reverseLookupHint.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .padding(start = 8.dp, top = 8.dp, bottom = 8.dp)
                                        .widthIn(max = 180.dp)
                                        .fillMaxHeight()
                                        .background(c.chipBackground, RoundedCornerShape(6.dp))
                                        .border(1.dp, c.chipBorder.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = _reverseLookupHint,
                                        color = c.selectedText,
                                        fontSize = (candidateFontSize.value * 0.75f).sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Center-Right: candidates scrollable box (taking remaining weight)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                LazyRow(
                                    state = candidateListState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!isPhysicalKeyboard && _rawKeycode.isNotEmpty() && _rawKeycode.length <= 4) {
                                        item {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                RawKeycodeItem(
                                                    keycode = _rawKeycode,
                                                    fontSize = candidateFontSize,
                                                    onClick = {
                                                        mService?.commitTyped(_rawKeycode)
                                                    }
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                            }
                                        }
                                    }
                                    val indexedSuggestions = visibleSuggestions.mapIndexed { i, mapping ->
                                        Pair(startIndex + i, mapping)
                                    }.filter {
                                        isPhysicalKeyboard || _rawKeycode.length > 4 || it.second.word != _rawKeycode
                                    }.sortedByDescending {
                                        // 原始碼(字根)固定顯示在候選字前面;actualIndex 不變,
                                        // 選字鍵與點選仍對應原本的候選位置
                                        it.second.isComposingCodeRecord()
                                    }

                                    itemsIndexed(indexedSuggestions) { _, pair ->
                                        val (actualIndex, mapping) = pair
                                        CandidateItem(
                                            mapping = mapping,
                                            index = actualIndex,
                                            isSelected = actualIndex == selectedIndex,
                                            fontSize = candidateFontSize,
                                            onClick = {
                                                mService?.pickCandidateManually(actualIndex)
                                                selectedIndex = actualIndex
                                            },
                                            onLongClick = {
                                                if (mapping.isRelatedPhraseRecord()) {
                                                    mService?.removeCandidateManually(actualIndex)
                                                }
                                            }
                                        )
                                    }
                                }

                                // Fade edge indicator on right side when more content is available
                                if (suggestions.isNotEmpty() && !isAtEnd.value) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .width(24.dp)
                                            .fillMaxHeight()
                                            .background(
                                                brush = Brush.horizontalGradient(
                                                    colors = listOf(
                                                        Color.Transparent,
                                                        c.background
                                                    )
                                                )
                                            )
                                    )
                                }
                            }

                            // Close/Clear Button
                            if (suggestions.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .width(1.dp)
                                        .background(c.divider)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .widthIn(min = 44.dp)
                                        .clickable(role = Role.Button) {
                                            mService?.clearComposing(true)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.candidate_clear),
                                        tint = c.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            // Paging buttons + page indicator (placed at far right; larger touch targets)
                            if (isDayi && isPhysicalKeyboard && suggestions.isNotEmpty()) {
                                val totalPages = (suggestions.size + pageSize - 1) / pageSize
                                val prevDesc = stringResource(R.string.candidate_prev_page)
                                val nextDesc = stringResource(R.string.candidate_next_page)
                                Row(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 36.dp, height = 36.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (hasPrevPage) c.chipBackground else Color.Transparent)
                                            .clickable(enabled = hasPrevPage, role = Role.Button, onClickLabel = prevDesc) { pagePrev() },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "▲",
                                            color = if (hasPrevPage) c.accent else c.disabled,
                                            fontSize = (candidateFontSize.value * 0.7f).sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (totalPages > 1) {
                                        Text(
                                            text = "${currentPage + 1}/$totalPages",
                                            color = c.accent,
                                            fontSize = (candidateFontSize.value * 0.55f).sp,
                                            modifier = Modifier.padding(horizontal = 2.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(width = 36.dp, height = 36.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (hasNextPage) c.chipBackground else Color.Transparent)
                                            .clickable(enabled = hasNextPage, role = Role.Button, onClickLabel = nextDesc) { pageNext() },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "▼",
                                            color = if (hasNextPage) c.accent else c.disabled,
                                            fontSize = (candidateFontSize.value * 0.7f).sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            // Right side: Composing Text in candidate window — soft-keyboard
                            // tablet mode only; physical-keyboard mode uses the fixed left slot
                            if (!isPhysicalKeyboard && isTablet && !isDayi && (_composingText.isNotEmpty() || _rawKeycode.isNotEmpty()) && _rawKeycode.length <= 4) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .background(c.background)
                                        .padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .background(
                                                color = c.chipBackground,
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                            .border(
                                                width = 1.dp,
                                                color = c.chipBorder,
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                            .clickable {
                                                if (_rawKeycode.isNotEmpty()) {
                                                    mService?.commitTyped(_rawKeycode)
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        // 只顯示轉換後的字根(如 木牛舟),不顯示英文原始碼
                                        // (如 i2.)——使用者打大易看到英文碼只會混淆。
                                        // 點擊仍可送出原始碼,保留中英混打能力。
                                        val displayText = if (_composingText.isNotEmpty()) _composingText else _rawKeycode
                                        Text(
                                            text = displayText,
                                            color = c.selectedText,
                                            fontSize = candidateFontSize,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
            }
        }
    }

    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
    @Composable
    fun CandidateItem(
        mapping: Mapping,
        index: Int,
        isSelected: Boolean,
        fontSize: androidx.compose.ui.unit.TextUnit,
        onClick: () -> Unit,
        onLongClick: () -> Unit
    ) {
        // 配色依系統深淺色切換（見 CandidateBarColors）
        // Composing code records (raw English output for Dayi) use the accent color to distinguish from Chinese candidates
        val c = candidateBarColors()
        val textColor = when {
            isSelected -> c.selectedText
            mapping.isComposingCodeRecord() -> c.accent
            else -> c.text
        }
        val fontWeight = if (mapping.isHighLighted == true) FontWeight.Bold else FontWeight.Normal

        val isPhysicalKeyboard = mService?.hasPhysicalKeyPressed == true
        val activeIM = mService?.activeIM
        
        val backgroundModifier = if (isSelected) {
            Modifier
                .background(
                    color = c.chipBackground, // 選中底色
                    shape = RoundedCornerShape(6.dp)
                )
                .border(
                    width = 1.dp,
                    color = c.chipBorder, // 選中框
                    shape = RoundedCornerShape(6.dp)
                )
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = 4.dp, horizontal = 2.dp)
                .then(backgroundModifier)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = mapping.word ?: "",
                    color = textColor,
                    // emoji 候選放大顯示(jumbomoji 風格),文字候選維持原字級
                    fontSize = if (mapping.isEmojiRecord()) fontSize * 1.5f else fontSize,
                    fontWeight = fontWeight,
                    maxLines = 1
                )
                // 原始碼候選(英文)排第一時不畫選字鍵(空白即是);退到後面時照畫,
                // 讓實體鍵盤使用者知道還是能用選字鍵選英文
                if (isPhysicalKeyboard && !mapping.isEmojiRecord()
                    && (!mapping.isComposingCodeRecord() || index > 0)
                ) {
                    val selectionKey = if (activeIM?.startsWith("dayi") == true) {
                        when (index % 6) {
                            0 -> "\u2423"
                            1 -> "'"
                            2 -> "["
                            3 -> "]"
                            4 -> "-"
                            5 -> "\\"
                            else -> ""
                        }
                    } else {
                        if (index < 9) "${index + 1}" else if (index == 9) "0" else ""
                    }
                    if (selectionKey.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = selectionKey,
                            color = c.accent, // 選字鍵
                            fontSize = fontSize * 0.7f,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.align(Alignment.Top) // raised slightly like superscript
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun RawKeycodeItem(
        keycode: String,
        fontSize: androidx.compose.ui.unit.TextUnit,
        onClick: () -> Unit
    ) {
        val c = candidateBarColors()
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .clickable(onClick = onClick)
                .background(
                    color = c.rawKeycodeBackground,
                    shape = RoundedCornerShape(4.dp)
                )
                .padding(horizontal = 12.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = keycode,
                color = c.accent,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }

    // Required Stub methods
    override fun setScrollX(x: Int) {}
    fun updateFontSize() {
        _fontSizeScale = mLIMEPref.fontSize
    }
    
    fun setComposingText(text: String) {
        _composingText = text
        if (text.isNotEmpty()) _reverseLookupHint = ""
    }
    fun forceHide() {
        clear()
    }
    
    open fun selectNext() {
        if (suggestions.isNotEmpty()) {
            selectedIndex++
            if (selectedIndex >= suggestions.size) {
                selectedIndex = 0
                currentPage = 0
            } else {
                val isPhysicalKeyboard = mService?.hasPhysicalKeyPressed == true
                val activeIM = mService?.activeIM
                val isDayi = activeIM?.startsWith("dayi") == true
                val pageSize = if (isPhysicalKeyboard && isDayi) 6 else suggestions.size
                if (pageSize > 0 && selectedIndex >= (currentPage + 1) * pageSize) {
                    currentPage++
                }
            }
        }
    }
    
    open fun selectPrev() {
         if (suggestions.isNotEmpty()) {
            selectedIndex--
            if (selectedIndex < 0) {
                selectedIndex = suggestions.size - 1
                val isPhysicalKeyboard = mService?.hasPhysicalKeyPressed == true
                val activeIM = mService?.activeIM
                val isDayi = activeIM?.startsWith("dayi") == true
                val pageSize = if (isPhysicalKeyboard && isDayi) 6 else suggestions.size
                if (pageSize > 0) {
                    currentPage = selectedIndex / pageSize
                }
            } else {
                val isPhysicalKeyboard = mService?.hasPhysicalKeyPressed == true
                val activeIM = mService?.activeIM
                val isDayi = activeIM?.startsWith("dayi") == true
                val pageSize = if (isPhysicalKeyboard && isDayi) 6 else suggestions.size
                if (pageSize > 0 && selectedIndex < currentPage * pageSize) {
                    currentPage--
                }
            }
        }
    }
    
    open fun selectNextRow() {
         // Prototype: equivalent to next page or jump 10?
         selectNext()
    }
    
    open fun selectPrevRow() {
        selectPrev()
    }

    fun getCurrentPageOffset(): Int {
        val isPhysicalKeyboard = mService?.hasPhysicalKeyPressed == true
        val activeIM = mService?.activeIM
        val isDayi = activeIM?.startsWith("dayi") == true
        val pageSize = if (isPhysicalKeyboard && isDayi) 6 else suggestions.size
        if (pageSize == 0) return 0
        return currentPage * pageSize
    }

    fun pageNext() {
        val isPhysicalKeyboard = mService?.hasPhysicalKeyPressed == true
        val activeIM = mService?.activeIM
        val isDayi = activeIM?.startsWith("dayi") == true
        val pageSize = if (isPhysicalKeyboard && isDayi) 6 else suggestions.size
        if (pageSize > 0 && (currentPage + 1) * pageSize < suggestions.size) {
            currentPage++
            selectedIndex = -1
        }
    }

    fun pagePrev() {
        if (currentPage > 0) {
            currentPage--
            selectedIndex = -1
        }
    }
    
    fun retrieveSelectedIndex(): Int {
        return selectedIndex
    }

    open fun takeSelectedSuggestion(): Boolean {
        if (selectedIndex >= 0 && selectedIndex < suggestions.size) {
            mService?.pickCandidateManually(selectedIndex)
            return true
        }
        return false
    }
}

/**
 * Custom LifecycleOwner and SavedStateRegistryOwner for Compose support in InputMethodService.
 * InputMethodService doesn't implement LifecycleOwner, so we need to provide our own.
 */
private class IMELifecycleOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val mViewModelStore = ViewModelStore()
    
    init {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }
    
    override val lifecycle: Lifecycle
        get() = lifecycleRegistry
    
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override val viewModelStore: ViewModelStore
        get() = mViewModelStore
    
    fun handleLifecycleEvent(event: Lifecycle.Event) {
        lifecycleRegistry.handleLifecycleEvent(event)
    }
}
