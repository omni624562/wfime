/*
 *
 *  **    Copyright 2015, The LimeIME Open Source Project
 *  **
 *  **    Project Url: http://github.com/lime-ime/limeime/
 *  **                 http://android.toload.net/
 *  **
 *  **    This program is free software: you can redistribute it and/or modify
 *  **    it under the terms of the GNU General Public License as published by
 *  **    the Free Software Foundation, either version 3 of the License, or
 *  **    (at your option) any later version.
 *  *
 *  **    This program is distributed in the hope that it will be useful,
 *  **    but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  **    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  **    GNU General Public License for more details.
 *  *
 *  **    You should have received a copy of the GNU General Public License
 *  **    along with this program.  If not, see <http://www.gnu.org/licenses/>.
 *  *
 *  */

package net.toload.main.hd.ui.compose.settings

import android.content.ContextWrapper
import android.content.Intent
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.toload.main.hd.limedb.UserDataBackup
import net.toload.main.hd.ui.AdaptiveLayout
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.toload.main.hd.MainActivity
import net.toload.main.hd.R

@Composable
fun findMainActivity(): MainActivity? {
    var context = LocalContext.current
    while (context is ContextWrapper) {
        if (context is MainActivity) {
            return context
        }
        context = context.baseContext
    }
    return null
}

/**
 * Main settings screen with responsive layout support.
 * Overhauled with a gorgeous, high-end dashboard user interface.
 *
 * @param viewModel SettingsViewModel managing preference state
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel
) {
    val uiState by viewModel.uiState.collectAsState()
    val activity = findMainActivity()

    val configuration = LocalConfiguration.current
    // 與 MainScreen 保持一致：橫向矮螢幕（如手機橫放）仍用單欄，避免側邊欄溢出
    val isTablet = AdaptiveLayout.isExpandedWidth(configuration) && configuration.screenHeightDp >= 480
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    if (isTablet) {
        // 平板雙欄旗艦模式 (Premium Master-Detail Dashboard)
        var selectedIndex by rememberSaveable { mutableStateOf(0) }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0)
        ) { paddingValues ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                // 左側導覽列 Master Panel（可垂直捲動避免小平板裁切）
                Column(
                    modifier = Modifier
                        .width(268.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.05f)
                                )
                            )
                        )
                        .border(
                            width = (0.5).dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
                            shape = RoundedCornerShape(topStart = 0.dp, bottomStart = 0.dp, topEnd = 16.dp, bottomEnd = 16.dp)
                        )
                        .padding(top = 24.dp, bottom = 16.dp + navBottomPadding, start = 16.dp, end = 16.dp)
                ) {
                    // Premium Brand Section
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.tertiary
                                        )
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_console_version, net.toload.main.hd.BuildConfig.VERSION_NAME),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    // 導覽選項 (Navigation Options)
                    val menuItems = listOf(
                        Triple(0, stringResource(R.string.settings_nav_load_im), Icons.Default.CloudDownload),
                        Triple(1, stringResource(R.string.settings_nav_keyboard), Icons.Default.Keyboard),
                        Triple(2, stringResource(R.string.settings_nav_im_engine), Icons.Default.Tune),
                        Triple(3, stringResource(R.string.settings_nav_mapping), Icons.Default.Storage)
                    )

                    menuItems.forEach { (index, title, icon) ->
                        val isSelected = selectedIndex == index
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected)
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    else
                                        Color.Transparent
                                )
                                .border(
                                    width = if (isSelected) 1.dp else 0.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { selectedIndex = index }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 3.dp, height = 18.dp)
                                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = title,
                                tint = if (isSelected)
                                    MaterialTheme.colorScheme.primary
                                else
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected)
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                else
                                    MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { activity?.showHelpDialog() }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.help_and_tutorial),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 右側詳細內容 Detail Panel
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 28.dp, vertical = 20.dp)
                ) {
                    Crossfade(targetState = selectedIndex, label = "settings_crossfade") { page ->
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 32.dp + navBottomPadding)
                        ) {
                            when (page) {
                                0 -> {
                                    item { ImeSetupStatusCard(modifier = Modifier.padding(horizontal = 0.dp)) }
                                    item { PreferenceCategory(title = stringResource(R.string.settings_category_load_mapping)) }
                                    item { ImLoadingCard(activity, uiState, modifier = Modifier.padding(horizontal = 0.dp)) }
                                }
                                1 -> {
                                    item { PreferenceCategory(title = stringResource(R.string.keyboard)) }
                                    item { KeyboardSettingsSection(uiState, viewModel) }
                                }
                                2 -> {
                                    item { PreferenceCategory(title = stringResource(R.string.im)) }
                                    item { ImSettingsSection(uiState, viewModel) }
                                }
                                3 -> {
                                    item { PreferenceCategory(title = stringResource(R.string.mapping)) }
                                    item { MappingSettingsSection(uiState, viewModel) }
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        // 手機極簡美觀單欄模式
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0)
        ) { paddingValues ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentPadding = PaddingValues(bottom = 24.dp + navBottomPadding)
            ) {
                // 首次啟用／切換輸入法引導
                item {
                    ImeSetupStatusCard()
                }

                // 載入輸入法
                item {
                    ImLoadingCard(activity, uiState)
                }

                // Keyboard Category
                item {
                    PreferenceCategory(title = stringResource(R.string.keyboard))
                    KeyboardSettingsSection(uiState, viewModel)
                }

                // IM Category
                item {
                    PreferenceCategory(title = stringResource(R.string.im))
                    ImSettingsSection(uiState, viewModel)
                }

                // Mapping Category
                item {
                    PreferenceCategory(title = stringResource(R.string.mapping))
                    MappingSettingsSection(uiState, viewModel)
                }
            }
        }
    }
}

/**
 * 匯出／匯入「我的資料」：透過系統檔案選擇器存成或讀入單一 zip 檔，在背景執行緒處理
 */
@Composable
private fun UserDataBackupPreferences() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { UserDataBackup.exportData(context, it) }
            }
            val msg = if (r != null) context.getString(R.string.user_data_export_done, r.mapping, r.related, r.memo)
            else context.getString(R.string.user_data_export_failed)
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { UserDataBackup.importData(context, it) }
            }
            val msg = if (r != null) context.getString(R.string.user_data_import_done, r.mapping, r.related, r.memo)
            else context.getString(R.string.user_data_import_failed)
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }
    ClickablePreference(
        title = stringResource(R.string.user_data_export_entry),
        summary = stringResource(R.string.user_data_export_entry_summary),
        onClick = {
            val date = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
            exportLauncher.launch("wfime-userdata-$date.zip")
        }
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
    ClickablePreference(
        title = stringResource(R.string.user_data_import_entry),
        summary = stringResource(R.string.user_data_import_entry_summary),
        onClick = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }
    )
}

/**
 * 首次啟用與切換輸入法狀態引導卡片：偵測系統是否已啟用並選取麥田輸入法，
 * 從系統設定返回，或在輸入法選單切換後（不會觸發 ON_RESUME）自動重新檢查。
 */
@Composable
private fun ImeSetupStatusCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun checkImeStatus(): Pair<Boolean, Boolean> {
        val imm = context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            ?: return false to false
        val pkg = context.packageName
        val enabled = imm.enabledInputMethodList.any { it.packageName == pkg }
        val defaultIme = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: ""
        val selected = defaultIme.startsWith("$pkg/")
        return enabled to selected
    }

    var status by remember { mutableStateOf(checkImeStatus()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                status = checkImeStatus()
            }
        }
        val imeObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                status = checkImeStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        context.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD), false, imeObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            context.contentResolver.unregisterContentObserver(imeObserver)
        }
    }

    val (isEnabled, isSelected) = status
    if (isEnabled && isSelected) return

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                shape = RoundedCornerShape(16.dp)
            ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Keyboard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.setup_status_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            if (!isEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.setup_status_enable_step),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Button(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(stringResource(R.string.setup_status_enable_button))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.setup_status_select_step),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Button(
                        onClick = {
                            val imm = context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                            imm?.showInputMethodPicker()
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(stringResource(R.string.setup_status_select_button))
                    }
                }
            }
        }
    }
}

/**
 * Download & Import Card Overhauled with high-tech status indicators
 */
@Composable
fun ImLoadingCard(
    activity: MainActivity?,
    uiState: SettingsUiState,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                shape = RoundedCornerShape(16.dp)
            ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(8.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDownload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(R.string.setup_im_download),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.setup_im_download_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 注音載入按鈕
                Button(
                    onClick = { activity?.downloadPhonetic() },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.isPhoneticImported)
                            MaterialTheme.colorScheme.secondaryContainer
                        else
                            MaterialTheme.colorScheme.primary,
                        contentColor = if (uiState.isPhoneticImported)
                            MaterialTheme.colorScheme.onSecondaryContainer
                        else
                            MaterialTheme.colorScheme.onPrimary
                    ),
                    border = if (uiState.isPhoneticImported) BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    ) else null
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (uiState.isPhoneticImported) Icons.Default.CheckCircle else Icons.Default.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.isPhoneticImported) stringResource(R.string.settings_phonetic_loaded) else stringResource(R.string.settings_phonetic_load),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 大易載入按鈕
                Button(
                    onClick = { activity?.downloadDayi() },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.isDayiImported)
                            MaterialTheme.colorScheme.secondaryContainer
                        else
                            MaterialTheme.colorScheme.primary,
                        contentColor = if (uiState.isDayiImported)
                            MaterialTheme.colorScheme.onSecondaryContainer
                        else
                            MaterialTheme.colorScheme.onPrimary
                    ),
                    border = if (uiState.isDayiImported) BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    ) else null
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (uiState.isDayiImported) Icons.Default.CheckCircle else Icons.Default.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.isDayiImported) stringResource(R.string.settings_dayi_loaded) else stringResource(R.string.settings_dayi_load),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Keyboard preferences section grouped in gorgeous sub-cards
 */
@Composable
fun KeyboardSettingsSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        // Group 1: 智慧功能與表情
        PreferenceCardGroup(title = stringResource(R.string.settings_group_smart_emoji), icon = Icons.Default.AutoAwesome) {
            SwitchPreference(
                title = stringResource(R.string.enable_emoji),
                summary = stringResource(R.string.enable_emoji_summary),
                checked = uiState.enableEmoji,
                onCheckedChange = { viewModel.setEnableEmoji(it) }
            )

            if (uiState.enableEmoji) {
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                val emojiPosEntries = stringArrayResource(R.array.emoji_display_position)
                val emojiPosLabels = stringArrayResource(R.array.emoji_display_position_title)
                ListPreference(
                    title = stringResource(R.string.enable_emoji_position),
                    summary = emojiPosLabels.getOrNull(emojiPosEntries.indexOf(uiState.emojiPosition))
                        ?: emojiPosLabels.firstOrNull() ?: "",
                    selectedValue = uiState.emojiPosition,
                    entries = emojiPosEntries.toList(),
                    labels = emojiPosLabels.toList(),
                    onValueSelected = { viewModel.setEmojiPosition(it) },
                    dialogTitle = stringResource(R.string.enable_emoji_position_dialog_title),
                    enabled = uiState.enableEmoji
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            SwitchPreference(
                title = stringResource(R.string.persistent_language_mode),
                summary = stringResource(R.string.persistent_language_mode_summary),
                checked = uiState.persistentLanguageMode,
                onCheckedChange = { viewModel.setPersistentLanguageMode(it) }
            )
        }

        // Group 2: 鍵盤配置與尺寸
        PreferenceCardGroup(title = stringResource(R.string.settings_group_keyboard_layout), icon = Icons.Default.Keyboard) {
            val splitKbEntries = stringArrayResource(R.array.split_keyboard_values)
            val splitKbLabels = stringArrayResource(R.array.split_keyboard_options)
            ListPreference(
                title = stringResource(R.string.split_keyboard),
                summary = splitKbLabels.getOrNull(splitKbEntries.indexOf(uiState.splitKeyboardMode))
                    ?: splitKbLabels.firstOrNull() ?: "",
                selectedValue = uiState.splitKeyboardMode,
                entries = splitKbEntries.toList(),
                labels = splitKbLabels.toList(),
                onValueSelected = { viewModel.setSplitKeyboardMode(it) },
                dialogTitle = stringResource(R.string.split_keyboard)
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            val sizeEntries = stringArrayResource(R.array.five_size_scale_values)
            val sizeLabels = stringArrayResource(R.array.five_size_scale_options)
            ListPreference(
                title = stringResource(R.string.keyboard_size),
                summary = sizeLabels.getOrNull(sizeEntries.indexOf(uiState.keyboardSize))
                    ?: sizeLabels.firstOrNull() ?: "",
                selectedValue = uiState.keyboardSize,
                entries = sizeEntries.toList(),
                labels = sizeLabels.toList(),
                onValueSelected = { viewModel.setKeyboardSize(it) },
                dialogTitle = stringResource(R.string.keyboard_size)
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            val fontSizeEntries = stringArrayResource(R.array.five_size_scale_values)
            val fontSizeLabels = stringArrayResource(R.array.five_size_scale_options)
            ListPreference(
                title = stringResource(R.string.font_size),
                summary = fontSizeLabels.getOrNull(fontSizeEntries.indexOf(uiState.fontSize))
                    ?: fontSizeLabels.firstOrNull() ?: "",
                selectedValue = uiState.fontSize,
                entries = fontSizeEntries.toList(),
                labels = fontSizeLabels.toList(),
                onValueSelected = { viewModel.setFontSize(it) },
                dialogTitle = stringResource(R.string.font_size)
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            SwitchPreference(
                title = stringResource(R.string.number_row_in_english),
                summary = stringResource(R.string.number_row_in_english_summary),
                checked = uiState.numberRowInEnglish,
                onCheckedChange = { viewModel.setNumberRowInEnglish(it) }
            )
        }

        // Group 3: 鍵盤互動與回饋
        PreferenceCardGroup(title = stringResource(R.string.settings_group_key_feedback), icon = Icons.AutoMirrored.Filled.VolumeUp) {
            SwitchPreference(
                title = stringResource(R.string.vibrate_on_keypress),
                checked = uiState.vibrateOnKeypress,
                onCheckedChange = { viewModel.setVibrateOnKeypress(it) }
            )

            if (uiState.vibrateOnKeypress) {
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                val vibrateLevelEntries = stringArrayResource(R.array.vibrate_level_values)
                val vibrateLevelLabels = stringArrayResource(R.array.vibrate_level_options)
                ListPreference(
                    title = stringResource(R.string.vibrate_level),
                    summary = vibrateLevelLabels.getOrNull(vibrateLevelEntries.indexOf(uiState.vibrateLevel))
                        ?: vibrateLevelLabels.firstOrNull() ?: "",
                    selectedValue = uiState.vibrateLevel,
                    entries = vibrateLevelEntries.toList(),
                    labels = vibrateLevelLabels.toList(),
                    onValueSelected = { viewModel.setVibrateLevel(it) },
                    dialogTitle = stringResource(R.string.vibrate_level),
                    enabled = uiState.vibrateOnKeypress
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            SwitchPreference(
                title = stringResource(R.string.sound_on_keypress),
                checked = uiState.soundOnKeypress,
                onCheckedChange = { viewModel.setSoundOnKeypress(it) }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            SwitchPreference(
                title = stringResource(R.string.hide_software_keyboard_typing_with_physical),
                summary = stringResource(R.string.hide_software_keyboard_typing_with_physical_summary),
                checked = uiState.hideSoftwareKeyboardWithPhysical,
                onCheckedChange = { viewModel.setHideSoftwareKeyboardWithPhysical(it) }
            )
        }

        // Group 4: 英數快速切換與功能鍵
        PreferenceCardGroup(title = stringResource(R.string.settings_group_shortcut_behavior), icon = Icons.Default.Extension) {
            SwitchPreference(
                title = stringResource(R.string.switch_english_mode_1),
                summary = stringResource(R.string.switch_english_mode_summary_1),
                checked = uiState.switchEnglishMode,
                onCheckedChange = { viewModel.setSwitchEnglishMode(it) }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            SwitchPreference(
                title = stringResource(R.string.switch_english_mode_2),
                summary = stringResource(R.string.switch_english_mode_summary_2),
                checked = uiState.switchEnglishModeShift,
                onCheckedChange = { viewModel.setSwitchEnglishModeShift(it) }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            val arrowKeyEntries = stringArrayResource(R.array.show_arrow_keys_values)
            val arrowKeyLabels = stringArrayResource(R.array.show_arrow_keys_options)
            ListPreference(
                title = stringResource(R.string.show_arrow_keys),
                summary = arrowKeyLabels.getOrNull(arrowKeyEntries.indexOf(uiState.showArrowKey))
                    ?: arrowKeyLabels.firstOrNull() ?: "",
                selectedValue = uiState.showArrowKey,
                entries = arrowKeyEntries.toList(),
                labels = arrowKeyLabels.toList(),
                onValueSelected = { viewModel.setShowArrowKey(it) },
                dialogTitle = stringResource(R.string.show_arrow_keys)
            )
        }

        // 快捷鍵速查:把散落在程式裡的隱藏快捷鍵公開給使用者
        PreferenceCardGroup(title = stringResource(R.string.settings_group_shortcuts), icon = Icons.Default.Bolt) {
            val shortcuts = listOf(
                stringResource(R.string.shortcut_globe_key) to stringResource(R.string.shortcut_globe_key_desc),
                stringResource(R.string.shortcut_double_shift) to stringResource(R.string.shortcut_double_shift_desc),
                stringResource(R.string.shortcut_dayi_quick_select) to stringResource(R.string.shortcut_dayi_quick_select_desc),
                stringResource(R.string.shortcut_dayi_punctuation) to stringResource(R.string.shortcut_dayi_punctuation_desc),
                stringResource(R.string.shortcut_symbol_list) to stringResource(R.string.shortcut_symbol_list_desc),
                stringResource(R.string.shortcut_long_press_period) to stringResource(R.string.shortcut_long_press_period_desc),
                stringResource(R.string.shortcut_switch_language) to stringResource(R.string.shortcut_switch_language_desc),
                stringResource(R.string.shortcut_cycle_im) to stringResource(R.string.shortcut_cycle_im_desc),
                stringResource(R.string.shortcut_emoji) to stringResource(R.string.shortcut_emoji_desc),
                stringResource(R.string.shortcut_candidate_bar) to stringResource(R.string.shortcut_candidate_bar_desc)
            )
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                shortcuts.forEachIndexed { i, (key, desc) ->
                    if (i > 0)
                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        Text(
                            text = key,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * IM preferences section grouped beautifully with glowing AI features
 */
@Composable
fun ImSettingsSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        // Group 1: 輸入法引擎開關
        PreferenceCardGroup(title = stringResource(R.string.settings_group_im_enable), icon = Icons.Default.Tune) {
            SwitchPreference(
                title = stringResource(R.string.enable_dayi),
                summary = if (uiState.isDayiImported) {
                    if (uiState.enableDayi) stringResource(R.string.enable_dayi_summary_on) else stringResource(R.string.enable_dayi_summary_off)
                } else {
                    stringResource(R.string.enable_dayi_summary_disabled)
                },
                checked = uiState.enableDayi && uiState.isDayiImported,
                onCheckedChange = { viewModel.setEnableDayi(it) },
                enabled = uiState.isDayiImported
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            SwitchPreference(
                title = stringResource(R.string.enable_phonetic),
                summary = if (uiState.isPhoneticImported) {
                    if (uiState.enablePhonetic) stringResource(R.string.enable_phonetic_summary_on) else stringResource(R.string.enable_phonetic_summary_off)
                } else {
                    stringResource(R.string.enable_phonetic_summary_disabled)
                },
                checked = uiState.enablePhonetic && uiState.isPhoneticImported,
                onCheckedChange = { viewModel.setEnablePhonetic(it) },
                enabled = uiState.isPhoneticImported
            )
        }

        // Group 2: 大易智慧選字設定 (Premium AI Engine Panel)
        if (uiState.isDayiImported) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .border(
                        width = 1.dp,
                        color = if (uiState.dayiSmartSelection)
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                        else
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(16.dp)
                    ),
                colors = CardDefaults.cardColors(
                    containerColor = if (uiState.dayiSmartSelection)
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.06f)
                    else
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(vertical = 12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(
                                    color = if (uiState.dayiSmartSelection)
                                        MaterialTheme.colorScheme.primary
                                    else
                                        MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.settings_dayi_smart_core),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (uiState.dayiSmartSelection) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = if (uiState.dayiSmartSelection)
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                        else
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                    )

                    SwitchPreference(
                        title = stringResource(R.string.settings_smart_selection),
                        summary = stringResource(R.string.settings_smart_selection_summary),
                        checked = uiState.dayiSmartSelection,
                        onCheckedChange = { viewModel.setDayiSmartSelection(it) },
                        color = Color.Transparent
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

                    SwitchPreference(
                        title = stringResource(R.string.settings_auto_compose),
                        summary = stringResource(R.string.settings_auto_compose_summary),
                        checked = uiState.dayiAutoCompose,
                        onCheckedChange = { viewModel.setDayiAutoCompose(it) },
                        color = Color.Transparent
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

                    Spacer(modifier = Modifier.height(4.dp))
                    var showClearDialog by remember { mutableStateOf(false) }

                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.settings_clear_smart_data),
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        supportingContent = { Text(stringResource(R.string.settings_clear_smart_data_summary)) },
                        modifier = Modifier.clickable { showClearDialog = true }
                    )

                    if (showClearDialog) {
                        AlertDialog(
                            onDismissRequest = { showClearDialog = false },
                            title = { Text(stringResource(R.string.settings_clear_smart_data_confirm_title), fontWeight = FontWeight.Bold) },
                            shape = RoundedCornerShape(24.dp),
                            text = { Text(stringResource(R.string.settings_clear_smart_data_confirm_message)) },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        viewModel.clearDayiSmartSelectionData()
                                        showClearDialog = false
                                    }
                                ) {
                                    Text(stringResource(R.string.settings_clear_smart_data_confirm), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showClearDialog = false }) {
                                    Text(stringResource(R.string.dialog_cancel))
                                }
                            }
                        )
                    }
                }
            }
        }

        // Group 3: 輸入行為與輔助
        PreferenceCardGroup(title = stringResource(R.string.settings_group_input_behavior), icon = Icons.Default.Build) {
            SwitchPreference(
                title = stringResource(R.string.auto_chinese_symbol),
                summary = stringResource(R.string.auto_chinese_symbol_summary),
                checked = uiState.autoChineseSymbol,
                onCheckedChange = { viewModel.setAutoChineseSymbol(it) }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            SwitchPreference(
                title = stringResource(R.string.disable_physical_selkey_option),
                checked = uiState.disablePhysicalSelkey,
                onCheckedChange = { viewModel.setDisablePhysicalSelkey(it) }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            val autoCommitEntries = stringArrayResource(R.array.auto_commit_values)
            val autoCommitLabels = stringArrayResource(R.array.auto_commit_labels)
            ListPreference(
                title = stringResource(R.string.auto_commit),
                summary = autoCommitLabels.getOrNull(autoCommitEntries.indexOf(uiState.autoCommit))
                    ?: autoCommitLabels.firstOrNull() ?: "",
                selectedValue = uiState.autoCommit,
                entries = autoCommitEntries.toList(),
                labels = autoCommitLabels.toList(),
                onValueSelected = { viewModel.setAutoCommit(it) },
                dialogTitle = stringResource(R.string.auto_commit_summary)
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            val selkeyEntries = stringArrayResource(R.array.selkey_options_values)
            val selkeyLabels = stringArrayResource(R.array.selkey_options)
            ListPreference(
                title = stringResource(R.string.selkey_option_list),
                summary = selkeyLabels.getOrNull(selkeyEntries.indexOf(uiState.selkeyOption))
                    ?: selkeyLabels.firstOrNull() ?: "",
                selectedValue = uiState.selkeyOption,
                entries = selkeyEntries.toList(),
                labels = selkeyLabels.toList(),
                onValueSelected = { viewModel.setSelkeyOption(it) },
                dialogTitle = stringResource(R.string.selkey_option_list)
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            SwitchPreference(
                title = stringResource(R.string.reverse_lookup),
                summary = stringResource(R.string.reverse_lookup_summary),
                checked = uiState.reverseLookup,
                onCheckedChange = { viewModel.setReverseLookup(it) }
            )
        }
    }
}

/**
 * Mapping preferences section grouped elegantly
 */
@Composable
fun MappingSettingsSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        // Group 1: 關聯字與聯想詞設定
        PreferenceCardGroup(title = stringResource(R.string.settings_group_related_homophone), icon = Icons.Default.Translate) {
            val similiarEntries = stringArrayResource(R.array.similiar_codes)
            val similiarLabels = stringArrayResource(R.array.similiar_codes_labels)
            ListPreference(
                title = stringResource(R.string.similiar_list),
                summary = similiarLabels.getOrNull(similiarEntries.indexOf(uiState.similiarList))
                    ?: uiState.similiarList,
                selectedValue = uiState.similiarList,
                entries = similiarEntries.toList(),
                labels = similiarLabels.toList(),
                onValueSelected = { viewModel.setSimiliarList(it) },
                dialogTitle = stringResource(R.string.similiar_list)
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            SwitchPreference(
                title = stringResource(R.string.similiar_enable_switch),
                summary = stringResource(R.string.similiar_enable_switch_summary),
                checked = uiState.similiarEnable,
                onCheckedChange = { viewModel.setSimiliarEnable(it) }
            )
        }

        // Group 2: 英文關聯字典
        PreferenceCardGroup(title = stringResource(R.string.settings_group_english_suggestion), icon = Icons.Default.Spellcheck) {
            SwitchPreference(
                title = stringResource(R.string.enable_english_dictionary),
                summary = stringResource(R.string.enable_english_dictionary_summary),
                checked = uiState.englishDictionaryEnable,
                onCheckedChange = { viewModel.setEnglishDictionaryEnable(it) }
            )

            if (uiState.englishDictionaryEnable) {
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                SwitchPreference(
                    title = stringResource(R.string.enable_english_dictionary_physical_keyboard),
                    summary = stringResource(R.string.enable_english_dictionary_physical_keyboard_summary),
                    checked = uiState.englishDictionaryPhysicalKeyboard,
                    onCheckedChange = { viewModel.setEnglishDictionaryPhysicalKeyboard(it) },
                    enabled = uiState.englishDictionaryEnable
                )
            }
        }

        // Group 3: 智慧學習與候選字過濾
        PreferenceCardGroup(title = stringResource(R.string.settings_group_candidate_learning), icon = Icons.Default.Storage) {
            SwitchPreference(
                title = stringResource(R.string.candidate_suggestion),
                summary = stringResource(R.string.candidate_suggestion_summary),
                checked = uiState.candidateSuggestion,
                onCheckedChange = { viewModel.setCandidateSuggestion(it) }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            var showRelatedManager by remember { mutableStateOf(false) }
            ClickablePreference(
                title = stringResource(R.string.related_manager_entry),
                summary = stringResource(R.string.related_manager_entry_summary),
                onClick = { showRelatedManager = true }
            )
            if (showRelatedManager) {
                RelatedWordManagerDialog(
                    viewModel = viewModel,
                    onDismiss = { showRelatedManager = false }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            val mainActivity = findMainActivity()
            ClickablePreference(
                title = stringResource(R.string.related_import_entry),
                summary = stringResource(R.string.related_import_entry_summary),
                onClick = { mainActivity?.importRelated() }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            UserDataBackupPreferences()

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            SwitchPreference(
                title = stringResource(R.string.auto_backup_user_data),
                summary = stringResource(R.string.auto_backup_user_data_summary),
                checked = uiState.autoBackupUserData,
                onCheckedChange = { viewModel.setAutoBackupUserData(it) }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            SwitchPreference(
                title = stringResource(R.string.learn_phrase),
                summary = stringResource(R.string.learn_phrase_summary),
                checked = uiState.learnPhrase,
                onCheckedChange = { viewModel.setLearnPhrase(it) }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            SwitchPreference(
                title = stringResource(R.string.learning_switch),
                summary = stringResource(R.string.learning_switch_summary),
                checked = uiState.learningSwitch,
                onCheckedChange = { viewModel.setLearningSwitch(it) }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            SwitchPreference(
                title = stringResource(R.string.physical_keyboard_sort),
                summary = stringResource(R.string.physical_keyboard_sort_summary),
                checked = uiState.physicalKeyboardSort,
                onCheckedChange = { viewModel.setPhysicalKeyboardSort(it) }
            )
        }

        // Group 4: 字根對應規則
        PreferenceCardGroup(title = stringResource(R.string.settings_group_code_rules), icon = Icons.Default.Code) {
            SwitchPreference(
                title = stringResource(R.string.accept_number_index),
                summary = stringResource(R.string.accept_number_index_summary),
                checked = uiState.acceptNumberIndex,
                onCheckedChange = { viewModel.setAcceptNumberIndex(it) }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))

            SwitchPreference(
                title = stringResource(R.string.accept_symbol_index),
                summary = stringResource(R.string.accept_symbol_index_summary),
                checked = uiState.acceptSymbolIndex,
                onCheckedChange = { viewModel.setAcceptSymbolIndex(it) }
            )
        }
    }
}
