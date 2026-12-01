package net.toload.main.hd.ui

import android.content.Context
import android.content.res.Configuration

/**
 * Runtime window/configuration classification for adaptive large-screen and multi-window layouts.
 * Android 17 (API 37) removes opt-outs for large-screen resizability and orientation restrictions,
 * so layout decisions must follow current window dimensions rather than static build flavors.
 */
object AdaptiveLayout {
    const val EXPANDED_WIDTH_DP = 600
    const val TABLET_KEYBOARD_MIN_HEIGHT_DP = 480

    /**
     * True when the current window width is at least 600dp (tablet, unfolded foldable,
     * wide desktop window, or landscape phone). Suitable for responsive app screens.
     */
    @JvmStatic
    fun isExpandedWidth(context: Context): Boolean =
        isExpandedWidth(context.resources.configuration)

    @JvmStatic
    fun isExpandedWidth(configuration: Configuration): Boolean =
        configuration.screenWidthDp >= EXPANDED_WIDTH_DP

    /**
     * True when the IME window has tablet-class proportions: at least 600dp wide and either
     * at least 480dp tall or on a sw>=600dp device. Excludes phone landscape (short height)
     * and narrow split-screen windows on tablets.
     */
    @JvmStatic
    fun isTabletKeyboardWindow(context: Context): Boolean =
        isTabletKeyboardWindow(context.resources.configuration)

    @JvmStatic
    fun isTabletKeyboardWindow(configuration: Configuration): Boolean =
        configuration.screenWidthDp >= EXPANDED_WIDTH_DP &&
            (configuration.screenHeightDp >= TABLET_KEYBOARD_MIN_HEIGHT_DP ||
                configuration.smallestScreenWidthDp >= EXPANDED_WIDTH_DP)
}
