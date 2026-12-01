package net.toload.main.hd.ui;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.res.Configuration;

import org.junit.Test;

public class AdaptiveLayoutTest {

    private static Configuration config(int widthDp, int heightDp, int smallestWidthDp) {
        Configuration c = new Configuration();
        c.screenWidthDp = widthDp;
        c.screenHeightDp = heightDp;
        c.smallestScreenWidthDp = smallestWidthDp;
        return c;
    }

    @Test
    public void expandedWidthFollowsCurrentWindowWidth() {
        assertFalse(AdaptiveLayout.isExpandedWidth(config(360, 800, 360)));
        assertFalse(AdaptiveLayout.isExpandedWidth(config(400, 800, 800))); // narrow split-screen on tablet
        assertTrue(AdaptiveLayout.isExpandedWidth(config(600, 800, 600)));
        assertTrue(AdaptiveLayout.isExpandedWidth(config(800, 360, 360))); // phone landscape
        assertTrue(AdaptiveLayout.isExpandedWidth(config(1200, 800, 800)));
    }

    @Test
    public void tabletKeyboardWindowExcludesPhoneLandscapeAndNarrowSplitScreen() {
        // Phone portrait & landscape stay phone-width
        assertFalse(AdaptiveLayout.isTabletKeyboardWindow(config(360, 800, 360)));
        assertFalse(AdaptiveLayout.isTabletKeyboardWindow(config(800, 360, 360)));

        // Narrow split-screen window on a tablet adapts to phone-width
        assertFalse(AdaptiveLayout.isTabletKeyboardWindow(config(400, 800, 800)));

        // Tablet portrait, tablet landscape, unfolded foldable, and wide desktop windows
        assertTrue(AdaptiveLayout.isTabletKeyboardWindow(config(800, 1200, 800)));
        assertTrue(AdaptiveLayout.isTabletKeyboardWindow(config(1200, 800, 800)));
        assertTrue(AdaptiveLayout.isTabletKeyboardWindow(config(673, 841, 673)));
        assertTrue(AdaptiveLayout.isTabletKeyboardWindow(config(900, 520, 520)));
    }
}
