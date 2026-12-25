package net.toload.main.hd.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// 表情符號面板（EmojiPicker）與備忘錄面板（MemoPanel）的配色：
// 底色、按鍵與新鍵盤一致（colors_keyboard_material3.xml：淺色淺灰綠底＋白色鍵、深色深底＋灰綠鍵），
// 其餘用 Material3 色票（colors_material3.xml）
internal data class KeyboardPanelColors(
    val background: Color,       // 面板底色
    val bottomBar: Color,        // 底部 ABC／退格列、搜尋用小鍵盤底、外框（導覽列區）底色
    val accent: Color,           // 選中分類底線、備忘錄的貼上／新增／置頂、輸入框框線與游標、儲存鈕底
    val onAccent: Color,         // 儲存鈕文字
    val icon: Color,             // 選中的分類圖示、備忘錄返回鈕
    val secondary: Color,        // 未選中分類、ABC、退格、提示文字
    val text: Color,             // 一般文字（搜尋字、小鍵盤按鍵、備忘錄內容與標題）
    val divider: Color,          // 分隔線
    val skinToneMark: Color,     // 可選膚色的表情符號右下角三角
    val keyBackground: Color,    // 搜尋用小鍵盤的按鍵
    val popupBackground: Color,  // 膚色選擇浮窗
    val card: Color,             // 備忘錄卡片
    val pinnedCard: Color,       // 置頂的備忘錄卡片
    val dialogCard: Color,       // 新增備忘錄對話框
    val delete: Color            // 刪除鈕
)

internal val DarkKeyboardPanelColors = KeyboardPanelColors(
    background = Color(0xFF111412),              // 與候選列、鍵盤底相同
    bottomBar = Color(0xFF111412),               // 與鍵盤底相同
    accent = Color(0xFF6CDBAC),                  // md_theme_primary (dark)
    onAccent = Color(0xFF003826),                // md_theme_onPrimary (dark)
    icon = Color(0xFFE2E2E2),
    secondary = Color(0xFF9E9E9E),
    text = Color.White,
    divider = Color.White.copy(alpha = 0.1f),
    skinToneMark = Color.LightGray.copy(alpha = 0.8f),
    keyBackground = Color(0xFF373D39),           // 與鍵盤字母鍵相同
    popupBackground = Color(0xFF373D39),
    card = Color(0xFF373D39),
    pinnedCard = Color(0xFF203A2B),
    dialogCard = Color(0xFF2E2E2E),
    delete = Color(0xFFE57373)
)

internal val LightKeyboardPanelColors = KeyboardPanelColors(
    background = Color(0xFFE8EDE8),              // 與候選列、鍵盤底相同
    bottomBar = Color(0xFFE8EDE8),               // 與鍵盤底相同
    accent = Color(0xFF006C4C),                  // md_theme_primary
    onAccent = Color(0xFFFFFFFF),                // md_theme_onPrimary
    icon = Color(0xFF191C1A),                    // md_theme_onSurface
    secondary = Color(0xFF404943),               // md_theme_onSurfaceVariant（提升淺底對比至 AA 以上）
    text = Color(0xFF191C1A),                    // md_theme_onSurface
    divider = Color.Black.copy(alpha = 0.1f),
    skinToneMark = Color(0xFF707972).copy(alpha = 0.8f), // md_theme_outline @ 80%
    keyBackground = Color(0xFFFFFFFF),           // 與鍵盤字母鍵相同
    popupBackground = Color(0xFFFFFFFF),
    card = Color(0xFFFFFFFF),
    pinnedCard = Color(0xFFCFE9D9),              // md_theme_secondaryContainer
    dialogCard = Color(0xFFFBFDF8),              // md_theme_surface
    delete = Color(0xFFBA1A1A)                   // md_theme_error
)

@Composable
internal fun keyboardPanelColors(): KeyboardPanelColors =
    if (isSystemInDarkTheme()) DarkKeyboardPanelColors else LightKeyboardPanelColors
