package net.toload.main.hd;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.ComponentCallbacks2;
import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.core.app.ApplicationProvider;

import net.toload.main.hd.limedb.LimeDB;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SearchServerTrimMemoryTest {

    private SearchServer searchServer;

    private static int staticMapSize(String fieldName) throws Exception {
        Field f = SearchServer.class.getDeclaredField(fieldName);
        f.setAccessible(true);
        Map<?, ?> map = (Map<?, ?>) f.get(null);
        return map == null ? 0 : map.size();
    }

    private static void waitPrefetch() throws Exception {
        Field f = SearchServer.class.getDeclaredField("prefetchRunning");
        f.setAccessible(true);
        AtomicBoolean running = (AtomicBoolean) f.get(null);
        for (int i = 0; i < 200 && running.get(); i++) Thread.sleep(50);
    }

    @Before
    public void setup() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        Field adapter = SearchServer.class.getDeclaredField("dbadapter");
        adapter.setAccessible(true);
        adapter.set(null, null);

        LimeDB limeDb = new LimeDB(context);
        limeDb.openDBConnection(true);
        SQLiteDatabase db = limeDb.getWritableDatabase();
        db.execSQL("DROP TABLE IF EXISTS dayi");
        db.execSQL("CREATE TABLE dayi (_id INTEGER PRIMARY KEY AUTOINCREMENT, code text, code3r text, "
                + "word text, related text, score INTEGER NOT NULL DEFAULT 0, basescore INTEGER DEFAULT 0)");
        ContentValues cv = new ContentValues();
        cv.put("code", "n");
        cv.put("word", "刀");
        cv.put("score", 0);
        cv.put("basescore", 50);
        db.insert("dayi", null, cv);

        db.execSQL("DROP TABLE IF EXISTS dictionary");
        db.execSQL("CREATE VIRTUAL TABLE dictionary USING fts3(word)");
        db.execSQL("INSERT INTO dictionary (word) VALUES (?)", new Object[] { "hello" });

        searchServer = new SearchServer(context);
        searchServer.setTablename("dayi", false, false);
        waitPrefetch();
    }

    @Test
    public void trimMemoryClearsCachesByLevel() throws Exception {
        searchServer.getMappingByCode("n", true);
        searchServer.getEnglishSuggestions("hel");
        assertTrue(staticMapSize("cache") > 0);
        assertTrue(staticMapSize("engcache") > 0);

        // UI hidden evicts secondary caches (e.g. engcache) while preserving hot IM cache
        searchServer.trimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN);
        assertEquals(0, staticMapSize("engcache"));
        assertTrue(staticMapSize("cache") > 0);

        // Background trim clears all transient query caches
        searchServer.trimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND);
        assertEquals(0, staticMapSize("cache"));
        assertEquals(0, staticMapSize("topWordsCache"));
        assertEquals(0, staticMapSize("prefixCache"));
        assertEquals(0, staticMapSize("segmentCache"));
        assertEquals(0, staticMapSize("charFrequencyTotalCache"));
    }
}
