/*
 *
 *  *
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
 *
 */

package net.toload.main.hd.limedb;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.Paint;
import android.util.LruCache;

import androidx.core.graphics.PaintCompat;

import java.util.LinkedList;
import java.util.List;

import net.toload.main.hd.Lime;
import net.toload.main.hd.data.Mapping;

/**
 * @author Art Hung
 */
public class EmojiConverter extends SQLiteOpenHelper {

    private final static boolean DEBUG = false;
    private final static String TAG = "EmojiConverter";

    private final static String DATABASE_NAME = "emoji.db";
    private final static int DATABASE_VERSION = 1;


    static final int MAX_GLYPH_CACHE_ENTRIES = 2048;

    // 裝置字型是否能顯示該 emoji 的有界快取;顯示不了的(豆腐格)不進候選列
    private final static LruCache<String, Boolean> glyphCache = new LruCache<>(MAX_GLYPH_CACHE_ENTRIES);
    private final static Paint glyphPaint = new Paint();

    public static void clearGlyphCache() {
        glyphCache.evictAll();
    }

    static int glyphCacheSize() {
        return glyphCache.size();
    }

    public EmojiConverter(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    static boolean canRender(String emoji) {
        if (emoji == null) return false;
        Boolean cached = glyphCache.get(emoji);
        if (cached != null)
            return cached;
        boolean sysGlyph;
        try {
            synchronized (glyphPaint) {
                sysGlyph = PaintCompat.hasGlyph(glyphPaint, emoji);
            }
        } catch (Exception e) {
            sysGlyph = true; // 檢查失敗時寧可顯示
        }
        if (sysGlyph) {
            glyphCache.put(emoji, true);
            return true;
        }
        // 系統字型沒有:問 EmojiCompat(Gboard 式 GMS 可下載字型 fallback)
        try {
            androidx.emoji2.text.EmojiCompat ec = androidx.emoji2.text.EmojiCompat.get();
            int state = ec.getLoadState();
            if (state == androidx.emoji2.text.EmojiCompat.LOAD_STATE_SUCCEEDED) {
                boolean supported = ec.getEmojiMatch(emoji, Integer.MAX_VALUE)
                        == androidx.emoji2.text.EmojiCompat.EMOJI_SUPPORTED;
                glyphCache.put(emoji, supported);
                return supported;
            }
            if (state == androidx.emoji2.text.EmojiCompat.LOAD_STATE_LOADING
                    || state == androidx.emoji2.text.EmojiCompat.LOAD_STATE_DEFAULT)
                return false; // 字型下載中:先隱藏且不快取,載入完成後自然恢復
        } catch (IllegalStateException ignored) {
            // EmojiCompat 未初始化(無 GMS 等):維持系統字型的判斷
        }
        glyphCache.put(emoji, false);
        return false;
    }

    /**
     * Create SQLite Database and create related tables
     */
    @Override
    public void onCreate(SQLiteDatabase db) {
    }

    /**
     * Upgrade current database
     */
    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    }

    public List<Mapping> convert(String tag, Integer emoji) {

        List<Mapping> output = new LinkedList<Mapping>();

        if (tag != null && !tag.equals("")) {
            String tablename = "";
            Cursor cursor = null;
            if (emoji == Lime.EMOJI_EN) {//
                tablename = "en";
            } else if (emoji == Lime.EMOJI_TW) {//
                tablename = "tw";
            } else if (emoji == Lime.EMOJI_CN) {//
                tablename = "cn";
            }

            try {
                SQLiteDatabase db = this.getReadableDatabase();

                // 英文 tag(≥2 碼)用前綴比對:打 "ca" 就能出 cat 的 emoji;
                // 依 tag 長度排序讓最接近的先出。中文 tag 維持完全比對。
                if (emoji == Lime.EMOJI_EN && tag.length() >= 2) {
                    String prefix = tag.toLowerCase(java.util.Locale.ROOT)
                            .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                    cursor = db.query(tablename, null,
                            Lime.EMOJI_FIELD_TAG + " LIKE ? ESCAPE '\\'",
                            new String[] { prefix }, null, null,
                            "length(" + Lime.EMOJI_FIELD_TAG + ")", "8");
                } else {
                    cursor = db.query(tablename, null, Lime.EMOJI_FIELD_TAG + " = ?",
                            new String[] { tag }, null, null, null, null);
                }

                if (cursor.moveToFirst()) {
                    int wordColumn = cursor.getColumnIndex(Lime.EMOJI_FIELD_VALUE);
                    while (!cursor.isAfterLast()) {
                        String word = cursor.getString(wordColumn);
                        if (word != null && !word.isEmpty() && !word.equals(" ") && canRender(word)) {
                            Mapping mapping = new Mapping();
                            mapping.setCode("");
                            mapping.setWord(word);
                            mapping.setEmojiRecord();

                            output.add(mapping);

                        }
                        cursor.moveToNext();
                    }
                }

                if (cursor != null) {
                    cursor.close();
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        return output;
    }
}
