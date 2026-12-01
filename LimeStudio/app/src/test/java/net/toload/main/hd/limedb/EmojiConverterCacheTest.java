package net.toload.main.hd.limedb;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class EmojiConverterCacheTest {

    @Before
    public void setUp() {
        EmojiConverter.clearGlyphCache();
    }

    @After
    public void tearDown() {
        EmojiConverter.clearGlyphCache();
    }

    @Test
    public void nullEmojiReturnsFalseWithoutCaching() {
        assertFalse(EmojiConverter.canRender(null));
        assertEquals(0, EmojiConverter.glyphCacheSize());
    }

    @Test
    public void glyphCacheIsBoundedAndClearedOnTrim() {
        for (int i = 0; i < EmojiConverter.MAX_GLYPH_CACHE_ENTRIES + 200; i++) {
            EmojiConverter.canRender("E" + i);
        }
        assertTrue(EmojiConverter.glyphCacheSize() <= EmojiConverter.MAX_GLYPH_CACHE_ENTRIES);
        assertEquals(EmojiConverter.MAX_GLYPH_CACHE_ENTRIES, EmojiConverter.glyphCacheSize());

        EmojiConverter.clearGlyphCache();
        assertEquals(0, EmojiConverter.glyphCacheSize());
    }
}
