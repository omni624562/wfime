package net.toload.main.hd.ui.compose.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import net.toload.main.hd.R
import net.toload.main.hd.ui.AdaptiveLayout

/**
 * 設定首頁（MainActivity）：手機／橫向矮螢幕顯示標題列（「麥田輸入法」＋直接點擊的「使用說明」圖示鈕），
 * 平板／寬且足夠高的視窗不顯示標題列但補上頂部系統列安全邊距。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: SettingsViewModel, onHelp: () -> Unit) {
    val configuration = LocalConfiguration.current
    val isTwoPane = AdaptiveLayout.isExpandedWidth(configuration) && configuration.screenHeightDp >= 480
    val showTopBar = !isTwoPane
    Column(Modifier.fillMaxSize()) {
        if (showTopBar) {
            TopAppBar(
                title = { Text(stringResource(R.string.action_preference)) },
                actions = {
                    IconButton(onClick = onHelp) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = stringResource(R.string.action_help)
                        )
                    }
                }
            )
        }
        val contentInsets = if (showTopBar) {
            WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)
        } else {
            WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        }
        Box(Modifier.weight(1f).windowInsetsPadding(contentInsets)) {
            SettingsScreen(viewModel = viewModel)
        }
    }
}
