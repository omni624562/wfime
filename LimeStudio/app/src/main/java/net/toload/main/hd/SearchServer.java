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

package net.toload.main.hd;

import android.content.Context;

import android.util.Log;
import android.util.Pair;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Stack;
import java.util.concurrent.ConcurrentHashMap;

import net.toload.main.hd.data.ImObj;
import net.toload.main.hd.data.KeyboardObj;
import net.toload.main.hd.data.Mapping;
import net.toload.main.hd.global.LIMEPreferenceManager;
import net.toload.main.hd.global.SmartSelectionManager;
import net.toload.main.hd.limedb.LimeDB;

public class SearchServer {

    private static final boolean DEBUG = false;
    private static final String TAG = "LIME.SearchServer";
    private static final int MAX_CACHE_ENTRIES = 512;
    // Jeremy '12,6,9 make run-time suggestion phrase

    // Jeremy '12,5,1 shared single LIMEDB object
    // Jeremy '12,4,6 Combine updatedb and quierydb into db,
    // Jeremy '12,4,7 move db open/close back to LimeDB
    private static final boolean dumpRunTimeSuggestion = false;
    private static LimeDB dbadapter = null;
    private static List<Mapping> scorelist = null;
    // Jeremy '15,6,2 preserve the exact match mapping with the code user typed.
    private static List<List<Pair<Mapping, String>>> suggestionLoL;
    private static Stack<Pair<Mapping, String>> bestSuggestionStack;
    // Jeremy '15,6,21
    private static int maxCodeLength = 4;
    private static volatile boolean mResetCache;
    private static List<List<Mapping>> LDPhraseListArray = null;
    private static List<Mapping> LDPhraseList = null;
    private static String tablename = "";
    private static boolean isPhysicalKeyboardPressed; // Sync to LIMEService and LIMEDB
    // Jeremy '11,6,10
    private static boolean hasNumberMapping;
    private static boolean hasSymbolMapping;
    private static Map<String, List<Mapping>> cache = null;
    private static Map<String, List<Mapping>> engcache = null;
    private static Map<String, List<Mapping>> emojicache = null;
    private static Map<String, String> keynamecache = null;
    /**
     * Store the mapping of typing code and mapped code from getMappingByCode on db
     * Jeremy '12,6,5
     */
    // Jeremy '15,6,8 TODO resolved: related phrases are now cached across keystrokes
    private static Map<String, List<Mapping>> relatedcache = null; // word -> related phrase list
    private static Map<String, Mapping> relatedPhraseCache = null; // pword\0cword -> Mapping (null = no record)
    private static Map<String, Map<String, Integer>> nextCharWeightCache = null; // 前一字＋開關 -> 後面接各字的權重
    // 大易連打的查詢/結果快取(key 皆含 tablename)
    private static Map<String, List<Mapping>> topWordsCache = null;   // code -> exact 前幾名字(空清單=查過無此碼)
    private static Map<String, Boolean> prefixCache = null;           // code -> hasCodeOrPrefix
    private static Map<String, Boolean> englishPrefixCache = null;    // 小寫字母串 -> 是英文單字的開頭
    private static Map<String, List<String>> phraseWordsCache = null; // 縮碼_詞長 -> 詞
    private static Map<String, Boolean> pairCache = null;             // code\0word -> 是否對映
    private static Map<String, List<Mapping>> segmentCache = null;    // 碼串 -> 切分候選結果
    private static Map<String, List<Mapping>> threeCodeCache = null;  // 3 碼 -> 三碼的 4 碼字(只含 Big5)
    private static volatile java.util.Set<String> simplifiedChars = null;  // 大易不列的簡體字
    private static final java.util.concurrent.atomic.AtomicBoolean prefetchRunning =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    // deprecated and using exact match stack to get real code length now. Jerey
    // '15,6,2
    // private static List<Pair<Integer, Integer>> codeLengthMap = new
    // LinkedList<>();
    private static String lastEnglishWord = null;
    private static boolean noSuggestionsForLastEnglishWord = false;
    private static String lastCommittedChar = null;
    private final LIMEPreferenceManager mLIMEPref;
    // Jeremy '11,6,6
    private final HashMap<String, String> selKeyMap = new HashMap<>();
    // '11,8,1 renamed from updateuserdict()
    List<Mapping> scorelistSnapshot = null;
    private Context mContext = null;

    public SearchServer(Context context) {
        this.mContext = context;

        mLIMEPref = new LIMEPreferenceManager(mContext.getApplicationContext());
        if (dbadapter == null)
            dbadapter = new LimeDB(mContext);
        initialCache();
    }

    public static void resetCache(boolean resetCache) {
        mResetCache = resetCache;
    }

    /**
     * 自建關聯字管理變更資料後呼叫:清除聯想詞相關快取,
     * 讓同 process 的輸入法服務立即反映刪除/清空結果
     */
    public static void clearRelatedCaches() {
        if (relatedcache != null)
            relatedcache.clear();
        if (nextCharWeightCache != null)
            nextCharWeightCache.clear();
        if (relatedPhraseCache != null)
            relatedPhraseCache.clear();
        if (dbadapter != null)
            dbadapter.clearRelatedScoreCache();
    }

    public String getTablename() {
        return tablename;
    }

    // The char committed before lastCommittedChar — used to de-pollute
    // context learning when the commit path updates lastCommittedChar to the
    // just-picked word before recordSelection() runs.
    private static String prevBeforeLastCommittedChar = null;

    public static void setLastCommittedChar(String c) {
        if (c != null && !c.equals(lastCommittedChar)) {
            prevBeforeLastCommittedChar = lastCommittedChar;
        }
        lastCommittedChar = c;
    }

    public void setTablename(String table, boolean numberMapping, boolean symbolMapping) {
        if (DEBUG)
            Log.i(TAG, "SearchService.setTablename()");

        dbadapter.setTablename(table);
        tablename = table;
        hasNumberMapping = numberMapping;
        hasSymbolMapping = symbolMapping;

        // run prefetch on first keys thread to feed the data into cache first for
        // better response on large table. Jeremy '15, 6,7
        if (cache.get(cacheKey("a")) == null) { // no cache records present. do prefetch now. '15,6,7
            prefetchCache(numberMapping, symbolMapping);
        }

        // Jeremy '15,6,21 set max code length
        if (tablename.startsWith("dayi")) {
            maxCodeLength = 4;
        } else {
            maxCodeLength = 4;
        }
    }

    private void prefetchCache(boolean numberMapping, boolean symbolMapping) {
        if (DEBUG)
            Log.i(TAG, "prefetchCache() on table :" + tablename);

        String keys = "abcdefghijklmnoprstuvwxyz";
        if (numberMapping)
            keys += "01234567890";
        if (symbolMapping)
            keys += ",./;";
        final String finalKeys = keys;

        // Run on the shared background executor instead of spawning raw
        // threads; the flag prevents overlapping prefetch runs.
        if (!prefetchRunning.compareAndSet(false, true))
            return;

        backgroundExecutor.execute(new Runnable() {
            public void run() {
                try {
                    long startime = System.currentTimeMillis();
                    for (int i = 0; i < finalKeys.length(); i++) {
                        String key = finalKeys.substring(i, i + 1);
                        try {
                            // bypass run-time suggestion for prefetch queries
                            getMappingByCode(key, true, true);
                        } catch (Exception e) {
                            Log.e(TAG, "Error in prefetch: " + e.getMessage());
                        }
                    }
                    Log.i(TAG, "prefetchCache() on table :" + tablename + " finished.  Elapsed time = "
                            + (System.currentTimeMillis() - startime) + " ms.");
                } finally {
                    prefetchRunning.set(false);
                }
            }
        });
    }

    /** 這個字後面接各個字的權重（關聯字表），依「啟動自建關聯字」開關分開快取 */
    private Map<String, Integer> nextCharWeights(String prev) {
        Map<String, Map<String, Integer>> localCache = nextCharWeightCache;
        String key = prev + "\0" + mLIMEPref.getLearnRelatedWord();
        if (localCache != null) {
            Map<String, Integer> cached = localCache.get(key);
            if (cached != null) return cached;
        }
        Map<String, Integer> result = dbadapter.getRelatedNextCharWeights(prev);
        if (localCache != null && !dbadapter.isDatabseOnHold()) localCache.put(key, result);
        return result;
    }

    /**
     * 大易同碼字：前一字後面最常接的候選，若權重是目前第一個的 2 倍以上（且大於 0）就回傳它的位置，
     * 否則回 -1。只看碼完全相符的候選（同智慧選字）；同權重時取前面的。
     * 試驗（約 80 句日常短句）：自動上錯的字從 5.0% 降到 2.9%。
     */
    static int pickByNextCharWeights(List<Mapping> result, Map<String, Integer> weights) {
        return pickByNextCharWeights(result, weights, true);
    }

    /** exactOnly＝false 時清單裡每一筆都算（連打自動上字查的清單沒有標記碼完全相符） */
    static int pickByNextCharWeights(List<Mapping> result, Map<String, Integer> weights, boolean exactOnly) {
        if (result == null || weights == null || weights.isEmpty()) return -1;
        int topIndex = -1, bestIndex = -1, bestWeight = 0;
        for (int i = 0; i < result.size(); i++) {
            Mapping m = result.get(i);
            if ((exactOnly && !m.isExactMatchToCodeRecord()) || m.getWord() == null) continue;
            if (topIndex < 0) topIndex = i;
            Integer w = weights.get(m.getWord());
            if (w != null && w > bestWeight) {
                bestWeight = w;
                bestIndex = i;
            }
        }
        if (bestIndex < 0 || bestIndex == topIndex) return -1;
        Integer topW = weights.get(result.get(topIndex).getWord());
        int topWeight = topW == null ? 0 : topW;
        return bestWeight >= 2 * Math.max(1, topWeight) ? bestIndex : -1;
    }

    public List<Mapping> getRelatedPhrase(String word) {
        Map<String, List<Mapping>> localCache = relatedcache;
        if (localCache == null)
            return dbadapter.getRelatedPhrase(word);

        // 開關狀態影響查詢結果,須納入快取 key 避免切換設定後吃到舊結果
        String key = word + "\0" + mLIMEPref.getSimiliarEnable() + mLIMEPref.getLearnRelatedWord();
        List<Mapping> cached = localCache.get(key);
        if (cached != null)
            return cached;

        List<Mapping> result = dbadapter.getRelatedPhrase(word);
        if (result != null)
            localCache.put(key, result);
        return result;
    }

    // Add by jeremy '10, 4,1
    // 字根反查結果(例如「日=ㄖˋ」);沒開反查或查無資料時回傳 null
    public String getCodeListStringFromWord(final String word) {
        String result = dbadapter.getCodeListStringByWord(word);
        return (result == null || result.isEmpty()) ? null : result;
    }

    private String cacheKey(String code) {
        String key;

        // Jeremy '11,6,17 Seperate physical keyboard cache with keybaordtype
        if (isPhysicalKeyboardPressed) {
            if (tablename.equals("phonetic")) {
                key = mLIMEPref.getPhysicalKeyboardType() + dbadapter.getTablename()
                        + mLIMEPref.getPhoneticKeyboardType() + code;
            } else {
                key = mLIMEPref.getPhysicalKeyboardType() + dbadapter.getTablename() + code;
            }
        } else {
            if (tablename.equals("phonetic"))
                key = dbadapter.getTablename() + mLIMEPref.getPhoneticKeyboardType() + code;
            else
                key = dbadapter.getTablename() + code;
        }
        return key;
    }

    /*
     * Jeremy '15,7,12 synchronized the method called from LIMEService only
     */
    public void deleteRelatedPhrase(String pword, String cword) {
        dbadapter.deleteRelatedPhrase(pword, cword);
    }

    public List<Mapping> getMappingByCode(String code, boolean softkeyboard)
            {
        return getMappingByCode(code, softkeyboard, false);
    }

        public List<Mapping> emojiConvert(String code, int type) {
        if (code != null) {
            if (emojicache == null) {
                // Late init must use the same bounded LRU as initialCache(),
                // not an unbounded map that bypasses eviction
                emojicache = newLruMap(MAX_CACHE_ENTRIES);
            }
            String cacheKey = code + "_" + type;
            List<Mapping> results = emojicache.get(cacheKey);
            if (results != null) {
                return results;
            } else {
                // Log.i("EMOJI :" , "Run search emoji ...");
                results = dbadapter.emojiConvert(code, type);
                if (results != null) {
                    emojicache.put(cacheKey, results);
                }
                return results;
            }
        }
        return null;
    }

    public List<Mapping> getMappingByCode(String code, boolean softkeyboard, boolean prefetchCache)
            {
        if (DEBUG || dumpRunTimeSuggestion)
            Log.i(TAG, "getMappingByCode(): code=" + code);
        // Check if system need to reset cache

        // check reset cache with local variable instead of reading from shared
        // preference for better performance
        if (mResetCache) {
            initialCache();
            mResetCache = false;
        }

        // codeLengthMap.clear();//Jeremy '12,6,2 reset the codeLengthMap

        List<Mapping> result = new LinkedList<>();
        if (code != null) {
            // clear mappingidx when user switching between softkeyboard and hard keyboard.
            // Jeremy '11,6,11
            // 背景預取不改這個共用旗標(預取一律用螢幕鍵盤參數呼叫):用目前的狀態查,
            // 避免使用者正在用實體鍵盤時被改回螢幕鍵盤
            if (!prefetchCache && isPhysicalKeyboardPressed == softkeyboard)
                isPhysicalKeyboardPressed = !softkeyboard;

            int size = code.length();

            // boolean hasMore = false;

            // 12,6,4 Jeremy. Ascending a ab abc... looking up db if the cache is not exist
            // '15,6,4 Jeremy. Do exact search only in between search mode (1 time only).
            // Descending loop to collect suggestions for current code and its prefixes
            // For Dayi 3-code, we only collect matches for the full code to enable auto-commit
            String currentLoopCode = code;
            java.util.HashSet<String> seenWords = new java.util.HashSet<>();
            boolean isDayiOverLimit = tablename.startsWith("dayi") && code.length() > 4;
            while (!isDayiOverLimit && currentLoopCode != null && currentLoopCode.length() > 0) {
                String loopCacheKey = cacheKey(currentLoopCode);
                List<Mapping> loopCacheTemp = cache.get(loopCacheKey);

                if (loopCacheTemp == null) {
                    try {
                        loopCacheTemp = dbadapter.getMappingByCode(currentLoopCode, !isPhysicalKeyboardPressed);
                        if (loopCacheTemp != null) {
                            cache.put(loopCacheKey, loopCacheTemp);
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "Error refreshing cache in loop: " + e.getMessage());
                    }
                }

                if (loopCacheTemp != null && !loopCacheTemp.isEmpty()) {
                    // Only add if it's not already in the result list (avoid duplicates)
                    for (Mapping m : loopCacheTemp) {
                        // 大易只列出碼完全相符的字(另加下方的三碼):查詢也會帶出碼比打的還短的字
                        // (例如打 nh1 時碼為 nh、n 的 鴛 鳭 角)和延伸碼(碼比打的還長,
                        // 例如打 ujn 時 ujny 的 煎),都不列出
                        if (tablename.startsWith("dayi") && !m.isExactMatchToCodeRecord())
                            continue;
                        // 大易不列簡體字(例如 1d 的「旧」、fw 的「击」),同碼的繁體字照常列出
                        if (tablename.startsWith("dayi") && hasSimplifiedChar(m.getWord()))
                            continue;
                        if (seenWords.add(m.getWord())) {
                            result.add(m);
                        }
                    }
                }
                // 大易只查打的碼這一層:沒有命中也不退到較短的碼
                // (候選列只剩原碼,由連打切分處理)
                if (tablename.startsWith("dayi")) {
                    break;
                }

                currentLoopCode = currentLoopCode.substring(0, currentLoopCode.length() - 1);
            }

            // 大易三碼:4 碼字也能用第 1、2 碼加最後一碼找到(例如 nh1 → nhm1 鮞、nhr1 鰤),
            // 接在碼完全相符的字後面;只列 Big5 字(與電腦版大易一致)
            if (tablename.startsWith("dayi") && code.length() == 3) {
                int insertAt = 0;
                while (insertAt < result.size() && result.get(insertAt).isExactMatchToCodeRecord())
                    insertAt++;
                for (Mapping m : threeCodeWords(code.toLowerCase(Locale.US))) {
                    if (seenWords.add(m.getWord()))
                        result.add(insertAt++, m);
                }
            }

            // 注音：完整版碼表也收了 Big5 以外的字，其中有簡體字（例如 ㄈㄟˋ 的「费」「废」緊接在「費」「廢」後面）。
            // 同一個碼的候選裡，含 Big5 以外字的移到該碼的最後（彼此順序不變）；不刪除，罕用字仍選得到
            if (tablename.equals("phonetic") && result.size() > 1) {
                result = big5First(result);
            }

            // Finally add the raw composing code at the beginning
            // Jeremy '24,1,7: Don't add raw code for Dayi to prevent things like "./" showing up
            // BUT allow it if it's alphanumeric or common Dayi radicals (like ",./") so users see a reaction
            if (!tablename.startsWith("dayi") || code.matches("[A-Za-z0-9,./]+")) {
                Mapping self = new Mapping();
                self.setWord(code);
                self.setCode(code);
                self.setComposingCodeRecord();
                result.add(0, self);
            }
        }
        if (DEBUG)
            Log.i(TAG, "getMappingByCode() result.size()=" + result.size());

        if (tablename.startsWith("dayi") && mLIMEPref.getDayiSmartSelectionEnabled() && result.size() > 1) {
            // 純上下文預測(肌肉記憶安全):只看「前一個字之後,這個碼選過
            // 哪個字」的記錄,把最有把握的一個候選提到第 1 位;其餘候選
            // 維持字庫原始順序,不做任何全域重排。
            try {
                final SmartSelectionManager manager = SmartSelectionManager.getInstance(mContext);
                final String prevChar = lastCommittedChar;
                if (prevChar != null && !prevChar.isEmpty()) {
                    int bestIndex = -1;
                    int bestCount = 0;
                    for (int i = 0; i < result.size(); i++) {
                        Mapping m = result.get(i);
                        // 只提升碼完全相符的候選:前綴碼的字(例如打 d 時清單裡的 dfmu 曀)
                        // 即使在前一字之後選過,也不能排到這個碼本身的字前面
                        if (!m.isExactMatchToCodeRecord()) continue;
                        int c = manager.getContextCount(m.getCode(), m.getWord(), prevChar);
                        if (c > bestCount) { // strictly greater: ties keep the earlier (DB-order) candidate
                            bestCount = c;
                            bestIndex = i;
                        }
                    }
                    if (bestIndex > 0) {
                        result.add(0, result.remove(bestIndex));
                        if (DEBUG)
                            Log.d(TAG, "getMappingByCode() context prediction promoted index "
                                    + bestIndex + " (count=" + bestCount + ")");
                    } else if (bestIndex < 0) {
                        // 智慧選字沒有這個前一字的記錄：看關聯字表裡「前一字後面接哪個字」，
                        // 明顯比目前第一個常接的才提到第一（見 pickByNextCharWeights）
                        int relatedIndex = pickByNextCharWeights(result, nextCharWeights(prevChar));
                        if (relatedIndex > 0) {
                            result.add(0, result.remove(relatedIndex));
                            if (DEBUG)
                                Log.d(TAG, "getMappingByCode() related-pair promoted index " + relatedIndex);
                        }
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Error applying Dayi context prediction", e);
            }
        } else if (!tablename.startsWith("dayi")
                && lastCommittedChar != null && lastCommittedChar.length() > 0 && result.size() > 1) {
            try {
                List<Mapping> related = getRelatedPhrase(lastCommittedChar);
                if (related != null && !related.isEmpty()) {
                    final java.util.HashSet<String> relatedChars = new java.util.HashSet<>();
                    for (Mapping m : related) {
                        if (m.getWord() != null && m.getWord().length() > 1) {
                            relatedChars.add(m.getWord().substring(1, 2));
                        }
                    }
                    if (!relatedChars.isEmpty()) {
                        java.util.Collections.sort(result, new java.util.Comparator<Mapping>() {
                            public int compare(Mapping m1, Mapping m2) {
                                boolean b1 = relatedChars.contains(m1.getWord());
                                boolean b2 = relatedChars.contains(m2.getWord());
                                if (b1 == b2) return 0;
                                return b1 ? -1 : 1;
                            }
                        });
                        if (DEBUG)
                            Log.i(TAG, "getMappingByCode() Context-aware sorting applied for char: " + lastCommittedChar);
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        return result;
    }

    /**
     * 同一個碼的候選（連續、碼相同的一段）裡，字（詞）全是 Big5 字的排前面，含 Big5 以外字的排到這段最後；
     * 各段之間的先後不變（打的碼本身的字仍排在碼較短的字前面），段內兩邊各自維持原本順序。
     */
    static List<Mapping> big5First(List<Mapping> list) {
        java.nio.charset.CharsetEncoder big5;
        try {
            big5 = java.nio.charset.Charset.forName("Big5").newEncoder();
        } catch (Exception e) {
            Log.w(TAG, "Big5 charset not available: " + e.getMessage());
            return list;
        }
        List<Mapping> out = new LinkedList<>();
        List<Mapping> tail = new ArrayList<>();
        String runCode = null;
        boolean moved = false;
        for (Mapping m : list) {
            String c = m.getCode();
            if (!java.util.Objects.equals(c, runCode)) {
                out.addAll(tail);
                tail.clear();
                runCode = c;
            }
            String w = m.getWord();
            if (w == null || big5.canEncode(w)) {
                out.add(m);
            } else {
                tail.add(m);
                moved = true;
            }
        }
        out.addAll(tail);
        return moved ? out : list;
    }

    /**
     * 大易連打切分:把長碼串切成合法碼序列還原中文詞候選(最多 3 個,最佳在前)。
     * 優先序:記住的切分(整串碼學過) → 詞庫優先＋智慧選字挑字 → 其他切法逐段取高分。
     * 切不出回空清單。跑在候選查詢執行緒;整體結果進 segmentCache。
     */
    public List<Mapping> getSegmentedPhraseMappings(String rawCode) {
        List<Mapping> results = new LinkedList<>();
        if (rawCode == null || !tablename.startsWith("dayi")) return results;
        String code = rawCode.toLowerCase(Locale.US);

        if (segmentCache == null) segmentCache = newLruMap(MAX_CACHE_ENTRIES);
        String key = tablename + "_" + code;
        List<Mapping> cached = segmentCache.get(key);
        if (cached != null) return cached;

        java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();

        // 1. 記住的切分:整串碼曾被學過(選過切分候選會寫回 code=全碼串)
        List<Mapping> learned = cachedTopWords(code);
        if (!learned.isEmpty() && learned.get(0).getWord() != null
                && learned.get(0).getWord().length() > 1) {
            addSegmentedResult(results, seen, code, learned.get(0).getWord());
        }

        List<List<String>> segLists = net.toload.main.hd.data.DayiCodeSegmenter
                .segmentCodes(code, this::cachedTopSegmentWord, 3);
        if (!segLists.isEmpty()) {
            // 2. 最佳切法:詞庫優先＋智慧選字上下文挑字
            addSegmentedResult(results, seen, code, refineSegmentWords(segLists.get(0)));
            // 3. 多解:各切法逐段取最高分字(與上面不同者才收),最多 3 個候選
            for (List<String> segs : segLists) {
                if (results.size() >= 3) break;
                addSegmentedResult(results, seen, code, plainSegmentWords(segs));
            }
        }

        if (!dbadapter.isDatabseOnHold()) segmentCache.put(key, results); // 鎖定中切不出不快取
        return results;
    }

    /** 使用者選了切分候選:學成 code=全碼串 的對映(再選會加分),並失效相關快取 */
    public void learnSegmentedPhrase(String rawCode, String word) {
        if (rawCode == null || rawCode.isEmpty() || word == null || word.isEmpty()
                || !tablename.startsWith("dayi")) return;
        final String code = rawCode.toLowerCase(Locale.US);
        final String key = tablename + "_" + code;
        backgroundExecutor.execute(() -> {
            try {
                dbadapter.addOrUpdateMappingRecord(code, word);
                if (topWordsCache != null) topWordsCache.remove(key);
                if (segmentCache != null) segmentCache.remove(key);
                removeCodeFromMappingCache(code); // 同碼串再打就直接查到學過的詞,不用等重開輸入法
            } catch (Exception e) {
                Log.e(TAG, "learnSegmentedPhrase failed: " + e.getMessage());
            }
        });
    }

    /**
     * 純字母／數字碼串(原碼排第一的那種)學過切分後,使用者又選了原碼:刪掉學過的切分,
     * 下次同碼串原碼又排第一。字庫內建的詞不刪。
     */
    public void forgetSegmentedPhrase(String rawCode) {
        if (rawCode == null || !tablename.startsWith("dayi") || !ComposingRules.rawCodeFirst(rawCode)) return;
        final String code = rawCode.toLowerCase(Locale.US);
        final String key = tablename + "_" + code;
        final String table = tablename;
        backgroundExecutor.execute(() -> {
            try {
                boolean forgot = false;
                for (Mapping m : cachedTopWords(code)) {
                    if (m.getWord() == null || m.getWord().length() < 2 || !isSegmentationOf(code, m.getWord())) continue;
                    dbadapter.forgetLearnedMapping(table, code, m.getWord());
                    forgot = true;
                }
                if (!forgot) return;
                if (topWordsCache != null) topWordsCache.remove(key);
                if (segmentCache != null) segmentCache.remove(key);
                removeCodeFromMappingCache(code);
            } catch (Exception e) {
                Log.e(TAG, "forgetSegmentedPhrase failed: " + e.getMessage());
            }
        });
    }

    /** 候選查詢快取裡這個碼的結果(螢幕鍵盤與實體鍵盤各一份)都清掉 */
    private void removeCodeFromMappingCache(String code) {
        if (cache == null || tablename.equals("phonetic")) return;
        cache.remove(dbadapter.getTablename() + code);
        cache.remove(mLIMEPref.getPhysicalKeyboardType() + dbadapter.getTablename() + code);
    }

    /**
     * 大易連打模式:code 是否可接續(為某字 exact code、任何碼的前綴,或 3 碼且有三碼的字)。
     * 主執行緒同步呼叫;單筆索引查詢＋快取。DB 未就緒時回 true(退回一般行為)。
     */
    public boolean canExtendCode(String rawCode) {
        if (rawCode == null || rawCode.isEmpty() || !tablename.startsWith("dayi")) return true;
        String code = rawCode.toLowerCase(Locale.US);
        if (prefixCache == null) prefixCache = newLruMap(MAX_CACHE_ENTRIES);
        String key = tablename + "_" + code;
        Boolean cached = prefixCache.get(key);
        if (cached != null) return cached;
        // 匯入／備份中資料庫鎖定:查不到不代表無此碼,退回一般行為且不快取
        if (dbadapter.isDatabseOnHold()) return true;
        boolean result = dbadapter.hasCodeOrPrefix(tablename, code) || !threeCodeWords(code).isEmpty();
        prefixCache.put(key, result);
        return result;
    }

    /**
     * 大易連打模式：已打的字母是不是英文字典裡某個單字的開頭（決定純字母要不要繼續組成英文單字）。
     * 主執行緒同步呼叫；FTS 前綴查詢＋快取。資料庫鎖定時回 true（照舊當英文）且不快取。
     */
    public boolean isEnglishWordPrefix(String letters) {
        if (letters == null || letters.isEmpty()) return false;
        String key = letters.toLowerCase(Locale.US);
        Map<String, Boolean> cache = englishPrefixCache;
        if (cache == null) cache = englishPrefixCache = newLruMap(MAX_CACHE_ENTRIES);
        Boolean cached = cache.get(key);
        if (cached != null) return cached;
        if (dbadapter.isDatabseOnHold()) return true;
        boolean result = dbadapter.hasEnglishWordPrefix(key);
        cache.put(key, result);
        return result;
    }

    /** 大易連打自動上字：字頻（basescore）低於這個值算罕用字（同一個字的各個碼字頻相同） */
    static final int RARE_BASESCORE = 20;

    /**
     * 大易連打模式：新鍵 nextKey 接不上、要自動上字時，整串碼沒有字或首選是罕用字
     * （例如今＋天打成 ab＋e、停＋水打成 akjx 的「儱」），改成：
     * 1. 前段上成常用字、尾巴留給下一個字（尾巴＋新鍵要接得上；尾巴越短越好），例如 abe＋v → 上「今」、留 e；
     * 2. 沒有可留的尾巴時，整串切成段數最少的常用字，例如 akjx → 「停水」；
     * 3. 都不行就照舊（純字母或純數字又沒有字時也照舊，當英文或數字）。
     * 已經在打英文單字（4 個字母以上、是英文字典裡單字的開頭）或數字串（4 位以上）時一律照舊。
     * 整串碼的首選是常用字時見 splitCommonMerge（切開要明顯更可能才切）。
     * 回傳 {要上的字, 留下的碼}；照舊時回 null。主執行緒同步呼叫，查詢都經快取。
     * 模擬 80 句（句中都不按空白）：字對 57.3% → 81.0%（research/dayi_lianda_sim.py）。
     */
    public String[] splitForAutoCommit(String rawComposing, char nextKey) {
        if (rawComposing == null || rawComposing.length() < 2 || tablename == null
                || !tablename.startsWith("dayi")) return null;
        String code = rawComposing.toLowerCase(Locale.US);
        String next = String.valueOf(nextKey).toLowerCase(Locale.US);
        if (code.length() >= 4 && (code.matches("[0-9]+") || (code.matches("[a-z]+") && isEnglishWordPrefix(code))))
            return null;
        String prev = lastCommittedChar;
        Mapping whole = topInContext(code, prev);
        // 整串碼的首選是詞（例如選過切分候選學到的 v5a6＝「我們」，字頻 0）：使用者要的就是它，不切
        if (whole != null && whole.getWord() != null
                && whole.getWord().codePointCount(0, whole.getWord().length()) > 1)
            return null;
        if (whole != null && whole.getBasescore() >= RARE_BASESCORE)
            return splitCommonMerge(code, rawComposing, next, prev, whole);
        for (int i = code.length() - 1; i >= 1; i--) {
            if (!canExtendCode(code.substring(i) + next)) continue;
            String head = code.substring(0, i);
            Mapping m = topInContext(head, prev);
            String words = m != null && m.getBasescore() >= RARE_BASESCORE ? m.getWord() : fewestCommonSplit(head, prev);
            if (words != null && !words.isEmpty()) return new String[] { words, rawComposing.substring(i) };
        }
        if (whole == null && (code.matches("[a-z]+") || code.matches("[0-9]+"))) return null;
        String words = fewestCommonSplit(code, prev);
        return words != null ? new String[] { words, "" } : null;
    }

    /** 整串碼的首選是常用字時，切開要比整串可能這麼多倍以上才切（研究：你選過的 11,612 次字一次都不會被切開） */
    static final double MERGE_SPLIT_RATIO = 100;
    private static final Map<String, Long> charFrequencyTotalCache = new ConcurrentHashMap<>();

    /**
     * 整串碼的首選 whole 是常用字（例如一＋起打成 e＋起 接成「徒」）：
     * 1. 找「前段是常用字（或切成常用字）、尾巴＋新鍵是完整的碼」的切法，比
     *    「前段＋尾巴接新鍵的字」與「整串的字＋新鍵的字」；
     * 2. 再比整串切成常用字（段數不限）與整串的字。
     * 分數＝Σlog(字頻／總字頻)＋前後字搭配，切法要高出 log(MERGE_SPLIT_RATIO) 才切；否則回 null（照舊）。
     * 研究 research/dayi_merge_risk.py：80 句測試多對 5 句、0 句變錯。
     */
    private String[] splitCommonMerge(String code, String rawComposing, String next, String prev, Mapping whole) {
        Long cachedTotal = charFrequencyTotalCache.get(tablename);
        long total = cachedTotal != null ? cachedTotal : dbadapter.getCharFrequencyTotal(tablename);
        if (total <= 0) return null;
        if (cachedTotal == null && !dbadapter.isDatabseOnHold()) charFrequencyTotalCache.put(tablename, total);
        double threshold = Math.log(MERGE_SPLIT_RATIO);
        double wholeScore = logFrequency(whole, total) + pairScore(prev, whole.getWord());
        Mapping afterWhole = topInContext(next, lastCharOf(whole.getWord()));
        double nextAfterWhole = logFrequency(afterWhole != null ? afterWhole : whole, total);
        for (int i = code.length() - 1; i >= 1; i--) {
            String rest = code.substring(i);
            if (cachedSegmentWords(rest + next).isEmpty()) continue;
            String head = code.substring(0, i);
            Mapping m = topInContext(head, prev);
            ScoredSplit headSplit = m != null && m.getBasescore() >= RARE_BASESCORE
                    ? new ScoredSplit(m.getWord(), logFrequency(m, total))
                    : bestCommonSplit(head, prev, total);
            if (headSplit == null) continue;
            Mapping tail = topInContext(rest + next, lastCharOf(headSplit.words));
            double tailScore = tail != null ? logFrequency(tail, total) : -99;
            if (headSplit.score + tailScore - (wholeScore + nextAfterWhole) > threshold)
                return new String[] { headSplit.words, rawComposing.substring(i) };
        }
        ScoredSplit split = bestCommonSplit(code, prev, total);
        return split != null && split.score - wholeScore > threshold ? new String[] { split.words, "" } : null;
    }

    /** 候選列用：整串碼明顯比較像幾個常用字（見 splitOverWhole）時回切分候選，否則回 null */
    public Mapping getSplitOverWholeMapping(String rawCode) {
        String words = splitOverWhole(rawCode, lastCommittedChar, true);
        if (words == null) return null;
        Mapping m = new Mapping();
        m.setWord(words);
        m.setCode(rawCode.toLowerCase(Locale.US));
        m.setSegmentedPhraseRecord();
        return m;
    }

    /**
     * 大易連續打幾個字的碼再按空白，整串碼剛好是某個單字的碼（例如一下 ee9＝「征」、大家 vm,＝「稼」）：
     * 切成常用字（Σlog 字頻＋前後字搭配）比整串的字可能 MERGE_SPLIT_RATIO 倍以上時回切開的詞，否則回 null。
     * 整串的首選是詞、或使用者在這個碼選過這個字（分數 > 0）時不切（respectLearned）。
     */
    String splitOverWhole(String rawCode, String prev, boolean respectLearned) {
        if (rawCode == null || rawCode.length() < 2 || tablename == null || !tablename.startsWith("dayi")) return null;
        String code = rawCode.toLowerCase(Locale.US);
        Mapping whole = topInContext(code, prev);
        if (whole == null || whole.getWord() == null
                || whole.getWord().codePointCount(0, whole.getWord().length()) != 1) return null;
        if (respectLearned && whole.getScore() > 0) return null;
        Long cachedTotal = charFrequencyTotalCache.get(tablename);
        long total = cachedTotal != null ? cachedTotal : dbadapter.getCharFrequencyTotal(tablename);
        if (total <= 0) return null;
        if (cachedTotal == null && !dbadapter.isDatabseOnHold()) charFrequencyTotalCache.put(tablename, total);
        double wholeScore = logFrequency(whole, total) + pairScore(prev, whole.getWord());
        ScoredSplit split = bestCommonSplit(code, prev, total);
        return split != null && split.score - wholeScore > Math.log(MERGE_SPLIT_RATIO) ? split.words : null;
    }

    private static final class ScoredSplit {
        final String words;
        final double score;

        ScoredSplit(String words, double score) {
            this.words = words;
            this.score = score;
        }
    }

    private static double logFrequency(Mapping m, long total) {
        return Math.log((Math.max(0, m.getBasescore()) + 1.0) / total);
    }

    /** 前後字搭配加分：0.5·log(1＋前一字後面接這個字的權重) */
    private double pairScore(String prev, String word) {
        if (prev == null || prev.isEmpty() || word == null || word.isEmpty()) return 0;
        Integer w = nextCharWeights(prev).get(word.substring(0, 1));
        return w != null ? 0.5 * Math.log(1.0 + w) : 0;
    }

    private static String lastCharOf(String s) {
        return s == null || s.isEmpty() ? null : s.substring(s.length() - 1);
    }

    /** 每段首選都是常用字、至少 2 段、分數（Σlog 字頻比例＋搭配）最高的切法；切不出回 null */
    private ScoredSplit bestCommonSplit(String code, String prev, long total) {
        int n = code.length();
        double[] score = new double[n + 1];
        String[] words = new String[n + 1];
        String[] last = new String[n + 1];
        int[] segs = new int[n + 1];
        boolean[] ok = new boolean[n + 1];
        ok[0] = true;
        words[0] = "";
        last[0] = prev;
        for (int i = 1; i <= n; i++) {
            for (int len = 1; len <= Math.min(4, i); len++) {
                int j = i - len;
                if (!ok[j]) continue;
                Mapping m = topInContext(code.substring(j, i), last[j]);
                if (m == null || m.getWord() == null || m.getWord().isEmpty()
                        || m.getBasescore() < RARE_BASESCORE) continue;
                double sc = score[j] + logFrequency(m, total) + pairScore(last[j], m.getWord());
                if (!ok[i] || sc > score[i]) {
                    ok[i] = true;
                    score[i] = sc;
                    words[i] = words[j] + m.getWord();
                    last[i] = lastCharOf(m.getWord());
                    segs[i] = segs[j] + 1;
                }
            }
        }
        return ok[n] && segs[n] >= 2 ? new ScoredSplit(words[n], score[n]) : null;
    }

    /** 這段碼自動上字會上的字：智慧選字（前一字之後選過）優先，其次前後字搭配，否則字庫第一個 */
    private Mapping topInContext(String code, String prev) {
        List<Mapping> list = cachedSegmentWords(code);
        if (list.isEmpty()) return null;
        if (prev != null && !prev.isEmpty() && mLIMEPref.getDayiSmartSelectionEnabled()) {
            SmartSelectionManager manager = SmartSelectionManager.getInstance(mContext);
            Mapping best = null;
            int bestCount = 0;
            for (Mapping m : list) {
                if (m.getWord() == null) continue;
                int c = manager.getContextCount(code, m.getWord(), prev);
                if (c > bestCount) {
                    bestCount = c;
                    best = m;
                }
            }
            if (best != null) return best;
            int i = pickByNextCharWeights(list, nextCharWeights(prev), false);
            if (i > 0) return list.get(i);
        }
        return list.get(0);
    }

    /**
     * 把碼切成至少 2 段、每段首選都是常用字的切法：段數最少優先，同段數比 Σlog(字頻＋1)＋前後字搭配。
     * 切不出回 null。
     */
    private String fewestCommonSplit(String code, String prev) {
        int n = code.length();
        int[] segs = new int[n + 1];
        double[] score = new double[n + 1];
        String[] words = new String[n + 1];
        String[] last = new String[n + 1];
        java.util.Arrays.fill(segs, Integer.MAX_VALUE);
        segs[0] = 0;
        words[0] = "";
        last[0] = prev;
        for (int i = 1; i <= n; i++) {
            for (int len = 1; len <= Math.min(4, i); len++) {
                int j = i - len;
                if (segs[j] == Integer.MAX_VALUE) continue;
                Mapping m = topInContext(code.substring(j, i), last[j]);
                if (m == null || m.getWord() == null || m.getWord().isEmpty()
                        || m.getBasescore() < RARE_BASESCORE) continue;
                double sc = score[j] + Math.log(m.getBasescore() + 1.0);
                if (last[j] != null && !last[j].isEmpty()) {
                    Integer w = nextCharWeights(last[j]).get(m.getWord().substring(0, 1));
                    if (w != null) sc += 0.5 * Math.log(1.0 + w);
                }
                if (segs[j] + 1 < segs[i] || (segs[j] + 1 == segs[i] && sc > score[i])) {
                    segs[i] = segs[j] + 1;
                    score[i] = sc;
                    words[i] = words[j] + m.getWord();
                    last[i] = m.getWord().substring(m.getWord().length() - 1);
                }
            }
        }
        return segs[n] != Integer.MAX_VALUE && segs[n] >= 2 ? words[n] : null;
    }

    /**
     * 大易連打模式:取首選字(碼完全相符,沒有時用三碼;主執行緒同步 fallback);無則 null。
     */
    public Mapping getTopExactMapping(String rawCode) {
        if (rawCode == null || rawCode.isEmpty() || !tablename.startsWith("dayi")) return null;
        return cachedTopSegmentWord(rawCode.toLowerCase(Locale.US));
    }

    /**
     * 大易三碼:3 碼 abc 對應的 4 碼單字(碼為 ab?c),只留 Big5 字(與電腦版大易一致);
     * 不是 3 碼回空清單。
     */
    private List<Mapping> threeCodeWords(String code) {
        if (code == null || code.length() != 3) return new LinkedList<>();
        if (threeCodeCache == null) threeCodeCache = newLruMap(MAX_CACHE_ENTRIES);
        String key = tablename + "_" + code;
        List<Mapping> cached = threeCodeCache.get(key);
        if (cached != null) return cached;
        java.nio.charset.CharsetEncoder big5 = null;
        try {
            big5 = java.nio.charset.Charset.forName("Big5").newEncoder();
        } catch (Exception e) {
            Log.w(TAG, "Big5 charset not available: " + e.getMessage());
        }
        List<Mapping> result = new LinkedList<>();
        for (Mapping m : dbadapter.getDayiThreeCodeWords(tablename, code, 50)) {
            if (big5 != null && !big5.canEncode(m.getWord())) continue;
            result.add(m);
        }
        if (!dbadapter.isDatabseOnHold()) threeCodeCache.put(key, result); // 鎖定中查不到不快取
        return result;
    }

    /**
     * 大易三碼沒有任何 Big5 字時,改列 Big5 以外的字(例如 5r5 → 5rj5 珉),簡體字仍不列。
     * 只給候選列補在切開的詞後面用;連打切分不用這些字,避免切出罕用字。
     */
    public List<Mapping> getThreeCodeNonBig5Mappings(String rawCode) {
        List<Mapping> result = new LinkedList<>();
        if (rawCode == null || rawCode.length() != 3 || !tablename.startsWith("dayi")) return result;
        String code = rawCode.toLowerCase(Locale.US);
        if (!threeCodeWords(code).isEmpty()) return result;
        for (Mapping m : dbadapter.getDayiThreeCodeWords(tablename, code, 50))
            if (!hasSimplifiedChar(m.getWord())) result.add(m);
        return result;
    }

    // ---- 切分內部工具(皆經 LRU 快取) ----

    /** 連打切分/連打模式查一段碼的字:碼完全相符的字,沒有時(3 碼)用三碼的字 */
    private List<Mapping> cachedSegmentWords(String code) {
        List<Mapping> exact = cachedTopWords(code);
        if (!exact.isEmpty()) return exact;
        return threeCodeWords(code);
    }

    private Mapping cachedTopSegmentWord(String code) {
        List<Mapping> list = cachedSegmentWords(code);
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 碼串能否逐段切成詞裡每個字的碼(學切分時就是這樣存的)。
     * 用縮碼學來的詞(每字首碼＋末碼)通常切不成,不會被當成切分忘掉。
     */
    private boolean isSegmentationOf(String code, String word) {
        int n = code.length(), w = word.length();
        boolean[][] ok = new boolean[w + 1][n + 1]; // ok[k][i]:前 k 個字用掉 code 前 i 碼
        ok[0][0] = true;
        for (int k = 0; k < w; k++)
            for (int i = 0; i < n; i++) {
                if (!ok[k][i]) continue;
                for (int len = 1; len <= 4 && i + len <= n; len++)
                    if (segmentMapsToWord(code.substring(i, i + len), String.valueOf(word.charAt(k))))
                        ok[k + 1][i + len] = true;
            }
        return ok[w][n];
    }

    /** 這段碼是否對映到此字(完全相符,或 3 碼的三碼) */
    private boolean segmentMapsToWord(String code, String word) {
        if (cachedCodeMapsToWord(code, word)) return true;
        for (Mapping m : threeCodeWords(code))
            if (word.equals(m.getWord())) return true;
        return false;
    }

    private List<Mapping> cachedTopWords(String code) {
        if (topWordsCache == null) topWordsCache = newLruMap(MAX_CACHE_ENTRIES);
        String key = tablename + "_" + code;
        List<Mapping> cached = topWordsCache.get(key);
        if (cached != null) return cached;
        // 多取幾個再去掉簡體字(同一個碼最多 4 個簡體字),連打自動上字不會上簡體字
        List<Mapping> result = new LinkedList<>();
        for (Mapping m : dbadapter.getTopWordsByExactCode(tablename, code, 10)) {
            if (result.size() < 5 && !hasSimplifiedChar(m.getWord())) result.add(m);
        }
        if (!dbadapter.isDatabseOnHold()) topWordsCache.put(key, result); // 鎖定中查不到不快取
        return result;
    }

    /** 字(詞)裡有沒有簡體字(見 LimeHanConverter.getSimplifiedChars) */
    private boolean hasSimplifiedChar(String word) {
        if (word == null || word.isEmpty()) return false;
        java.util.Set<String> set = simplifiedChars;
        if (set == null) {
            set = dbadapter.getSimplifiedChars();
            simplifiedChars = set;
        }
        for (int i = 0; i < word.length(); ) {
            int cp = word.codePointAt(i);
            if (set.contains(new String(Character.toChars(cp)))) return true;
            i += Character.charCount(cp);
        }
        return false;
    }

    private List<String> cachedWordsByCodeAndLength(String code, int wordLength) {
        if (phraseWordsCache == null) phraseWordsCache = newLruMap(MAX_CACHE_ENTRIES);
        String key = tablename + "_" + code + "_" + wordLength;
        List<String> cached = phraseWordsCache.get(key);
        if (cached != null) return cached;
        List<String> result = dbadapter.getWordsByCodeAndLength(tablename, code, wordLength, 3);
        if (!dbadapter.isDatabseOnHold()) phraseWordsCache.put(key, result); // 鎖定中查不到不快取
        return result;
    }

    private boolean cachedCodeMapsToWord(String code, String word) {
        if (pairCache == null) pairCache = newLruMap(MAX_CACHE_ENTRIES);
        String key = tablename + "_" + code + "\0" + word;
        Boolean cached = pairCache.get(key);
        if (cached != null) return cached;
        boolean result = dbadapter.codeMapsToWord(tablename, code, word);
        if (!dbadapter.isDatabseOnHold()) pairCache.put(key, result); // 鎖定中查不到不快取
        return result;
    }

    private void addSegmentedResult(List<Mapping> results, java.util.Set<String> seen,
            String code, String words) {
        if (words == null || words.isEmpty() || words.equals(code) || !seen.add(words)) return;
        Mapping m = new Mapping();
        m.setWord(words);
        m.setCode(code);
        m.setSegmentedPhraseRecord();
        results.add(m);
    }

    /** 逐段取最高分字 */
    private String plainSegmentWords(List<String> segs) {
        StringBuilder sb = new StringBuilder();
        for (String segCode : segs) {
            Mapping top = cachedTopSegmentWord(segCode);
            if (top == null || top.getWord() == null) return null;
            sb.append(top.getWord());
        }
        return sb.toString();
    }

    /**
     * 詞庫優先＋智慧選字挑字:
     * - 相鄰段落先組縮碼(每字首碼+末碼)查詞庫,詞命中且逐字驗證通過就整段採用
     * - 其餘單字段落和連打自動上字一樣挑字(topInContext:智慧選字上下文、前後字搭配,否則字庫第一個)
     */
    private String refineSegmentWords(List<String> segs) {
        StringBuilder sb = new StringBuilder();
        String prevChar = lastCommittedChar;
        int n = segs.size();
        int i = 0;
        while (i < n) {
            boolean matched = false;
            for (int len = Math.min(4, n - i); len >= 2 && !matched; len--) {
                StringBuilder abbr = new StringBuilder();
                for (int j = 0; j < len; j++)
                    abbr.append(net.toload.main.hd.data.DayiCodeSegmenter.abbreviate(segs.get(i + j)));
                for (String phrase : cachedWordsByCodeAndLength(abbr.toString(), len)) {
                    if (phrase.length() != len) continue;
                    boolean ok = true;
                    for (int j = 0; j < len && ok; j++)
                        ok = segmentMapsToWord(segs.get(i + j), String.valueOf(phrase.charAt(j)));
                    if (ok) {
                        sb.append(phrase);
                        prevChar = String.valueOf(phrase.charAt(len - 1));
                        i += len;
                        matched = true;
                        break;
                    }
                }
            }
            if (!matched) {
                Mapping top = topInContext(segs.get(i), prevChar);
                if (top == null || top.getWord() == null) return null;
                String chosen = top.getWord();
                sb.append(chosen);
                if (!chosen.isEmpty())
                    prevChar = String.valueOf(chosen.charAt(chosen.length() - 1));
                i++;
            }
        }
        return sb.toString();
    }

    /**
     * get real code length
     */
    /**
     * 注音選字後，組字裡被這個字用掉幾碼。
     * - 選中的碼不帶聲調：用掉碼長；
     * - 組字以帶聲調的碼開頭（連打時選第一個音節的單字，例如組字 su3cl3 選 su3 的「你」）：用掉碼長，
     *   剩下的 cl3 留著繼續選（原本落到最後的「意外情況」，整串都算用掉，後面的音節就不見了）；
     * - 組字只打了不帶聲調的碼：用掉去掉聲調後的碼長；
     * - 其他：整串都算用掉。
     */
    static int phoneticCodeLengthUsed(String code, String currentCode) {
        String noToneCode = code.replaceAll("[3467 ]", "");
        if (code.equals(noToneCode)) {
            return code.length();
        } else if (currentCode.startsWith(code)) {
            return code.length();
        } else if (currentCode.startsWith(noToneCode)) {
            return noToneCode.length();
        } else {
            return currentCode.length(); // unexpected condition.
        }
    }

    int getRealCodeLength(final Mapping selectedMapping, String currentCode) {
        if (DEBUG)
            Log.i(TAG, "getRealCodeLength()");

        if (selectedMapping == null) return 0;
        String code = selectedMapping.getCode();
        if (code == null) return 0;
        int realCodeLen = code.length();
        if (tablename.equals("phonetic")) {
            realCodeLen = phoneticCodeLengthUsed(code, currentCode);
        }

        // remove elements in suggestionLoL with code length smaller than current code
        // length - submitted code length
        if (realCodeLen < currentCode.length()) {
            Iterator<List<Pair<Mapping, String>>> itl = suggestionLoL.iterator();
            while (itl.hasNext()) {
                List<Pair<Mapping, String>> lpe = itl.next();
                Iterator<Pair<Mapping, String>> it = lpe.iterator();
                while (it.hasNext()) {
                    Pair<Mapping, String> pe = it.next();
                    if (pe.second.length() > currentCode.length() - realCodeLen) {
                        it.remove();
                    }
                }
                if (lpe.isEmpty())
                    itl.remove();
            }
            Iterator<Pair<Mapping, String>> it = bestSuggestionStack.iterator();
            while (it.hasNext()) {
                Pair<Mapping, String> pe = it.next();
                if (pe.second.length() > currentCode.length() - realCodeLen) {
                    it.remove();
                }
            }
        }

        // learn ld phrase if the select mapping is run-time suggestion
        if (selectedMapping != null && selectedMapping.isRuntimeBuiltPhraseRecord() &&
                suggestionLoL != null && !suggestionLoL.isEmpty()) {

            final List<Pair<Mapping, String>> bestSuggestionList = new LinkedList<>(
                    suggestionLoL.get(suggestionLoL.size() - 1));
            final String selectedWord = selectedMapping.getWord();

            backgroundExecutor.execute(new Runnable() {
                public void run() {

                    if (!bestSuggestionList.isEmpty()) {
                        for (int j = 0; j < bestSuggestionList.size(); j++) {
                            // TODO:should learn QP code for phonetic table
                            if (selectedWord.startsWith(bestSuggestionList.get(j).first.getWord())) {
                                if (bestSuggestionList.get(j).first.getWord().length() > 8)
                                    break; // stop learning if word length > 8
                                dbadapter.addOrUpdateMappingRecord(bestSuggestionList.get(j).second,
                                        bestSuggestionList.get(j).first.getWord());
                                removeRemappedCodeCachedMappings(bestSuggestionList.get(j).second);
                            }

                            if ((DEBUG || dumpRunTimeSuggestion))// dump best suggestion list
                                Log.i(TAG, "getRealCodeLength() best suggestion list(" + j + "): word="
                                        + bestSuggestionList.get(j).first.getWord() + ", code="
                                        + bestSuggestionList.get(j).second);

                        }

                    }

                }
            });

        }

        return realCodeLen;
    }

    // Single shared worker for score/phrase learning DB writes. One thread keeps
    // submission order (selection score before finish-input learning) and stops
    // the old pattern of spawning 2+ short-lived threads on every selection.
    private static final java.util.concurrent.ExecutorService backgroundExecutor =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    private static <K, V> Map<K, V> newLruMap(int maxSize) {
        return Collections.synchronizedMap(new LinkedHashMap<K, V>(maxSize, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > maxSize;
            }
        });
    }

    /**
     * This method is to initial/reset the cache of im.
     */
    public void initialCache() {
        try {
            clear();
        } catch (Exception e) {
            // e.printStackTrace();
            Log.e(TAG, e.getMessage());
        }
        cache = newLruMap(MAX_CACHE_ENTRIES);
        engcache = newLruMap(MAX_CACHE_ENTRIES);
        emojicache = newLruMap(MAX_CACHE_ENTRIES);
        keynamecache = newLruMap(MAX_CACHE_ENTRIES);
        relatedcache = newLruMap(MAX_CACHE_ENTRIES);
        nextCharWeightCache = newLruMap(MAX_CACHE_ENTRIES);
        relatedPhraseCache = newLruMap(MAX_CACHE_ENTRIES);
        topWordsCache = newLruMap(MAX_CACHE_ENTRIES);
        prefixCache = newLruMap(MAX_CACHE_ENTRIES);
        englishPrefixCache = newLruMap(MAX_CACHE_ENTRIES);
        charFrequencyTotalCache.clear();
        phraseWordsCache = newLruMap(MAX_CACHE_ENTRIES);
        pairCache = newLruMap(MAX_CACHE_ENTRIES);
        segmentCache = newLruMap(MAX_CACHE_ENTRIES);
        threeCodeCache = newLruMap(MAX_CACHE_ENTRIES);

        // initial exact match stack here
        suggestionLoL = new LinkedList<>();
        bestSuggestionStack = new Stack<>();
    }

    private void updateScoreCache(Mapping cachedMapping) {
        if (cachedMapping == null) return;
        if (DEBUG)
            Log.i(TAG, "updateScoreCache(): code=" + (cachedMapping.getCode() != null ? cachedMapping.getCode() : "null"));

        dbadapter.addScore(cachedMapping);
        // Selection may change related-table scores; drop cached related phrases
        // so the next lookup reflects the new ordering.
        if (relatedcache != null)
            relatedcache.clear();
        if (nextCharWeightCache != null)
            nextCharWeightCache.clear();
        if (relatedPhraseCache != null)
            relatedPhraseCache.clear();
        // Jeremy '11,7,29 update cached here
        if (!cachedMapping.isRelatedPhraseRecord()) {
            String code = cachedMapping.getCode();
            if (code == null) return;
            String codeLower = code.toLowerCase(Locale.US);
            String cachekey = cacheKey(codeLower);
            List<Mapping> cachedList = cache.get(cachekey);
            // null id denotes target is selected from the related list (not exact match)
            if ((cachedMapping.getId() == null || cachedMapping.isPartialMatchToCodeRecord()) // Jeremy '15,6,3 new
                                                                                              // record type to identify
                                                                                              // partial match
                    && cachedList != null && !cachedList.isEmpty()) {
                if (DEBUG)
                    Log.i(TAG, "updateScoreCache(): updating related list");
                if (cache.remove(cachekey) == null) {
                    removeRemappedCodeCachedMappings(codeLower);
                }
                // non null id denotes target is in exact match result list.
            } else if ((cachedMapping.getId() != null || cachedMapping.isExactMatchToCodeRecord()) // Jeremy '15,6,3 new
                                                                                                   // record type to
                                                                                                   // identify exact
                                                                                                   // match
                    && cachedList != null && !cachedList.isEmpty()) {

                boolean sort;
                if (isPhysicalKeyboardPressed)
                    sort = mLIMEPref.getPhysicalKeyboardSortSuggestions();
                else
                    sort = mLIMEPref.getSortSuggestions();

                // 肌肉記憶安全規格:大易候選順序固定,不做使用頻率冒泡重排
                // (分數仍累計入 DB;唯一的順序調整是查詢時的純上下文單一提升)
                if (tablename != null && tablename.startsWith("dayi"))
                    sort = false;

                if (sort) { // Jeremy '12,5,22 do not update the order of exact match list if the sort
                            // option is off
                    int size = cachedList.size();
                    if (DEBUG)
                        Log.i(TAG, "updateScoreCache(): cachedList.size:" + size);
                    // update exact match cache
                    for (int j = 0; j < size; j++) {
                        Mapping cm = cachedList.get(j);
                        if (DEBUG)
                            Log.i(TAG, "updateScoreCache(): cachedList at :" + j + ". score=" + cm.getScore());
                        if (cachedMapping.getId().equals(cm.getId())) {
                            int score = cm.getScore() + 1;
                            if (DEBUG)
                                Log.i(TAG, "updateScoreCache(): cachedMapping found at :" + j + ". new score=" + score);
                            cm.setScore(score);
                            if (j > 0 && score > cachedList.get(j - 1).getScore()) {
                                cachedList.remove(j);
                                for (int k = 0; k < j; k++) {
                                    if (cachedList.get(k).getScore() <= score) {
                                        cachedList.add(k, cm);
                                        break;
                                    }
                                }

                            }
                            break;
                        }
                    }
                }
                // Jeremy '11,7,31
                // exact match score was changed, related list in similar codes should be
                // rebuild
                // (eg. d, de, and def for code, defg)
                updateSimilarCodeCache(code);

            } else {// Jeremy '12,6,5 code not in cache do removeRemappedCodeCachedMappings and
                    // removed cached items of ramped codes.

                removeRemappedCodeCachedMappings(code);
            }
        }

    }

    public void postFinishInput() {

        if (scorelistSnapshot == null)
            scorelistSnapshot = new LinkedList<>();
        else
            scorelistSnapshot.clear();

        if (DEBUG)
            Log.i(TAG, "postFinishInput(), creating offline updating thread");
        // Jeremy '11,7,31 The updating process takes some time. Run it on the
        // shared background worker.
        backgroundExecutor.execute(new Runnable() {
            public void run() {
                // for thread-safe operation, duplicate local copy of scorelist and
                // LDphraselistarray
                // List<Mapping> localScorelist = new LinkedList<Mapping>();
                if (scorelist != null) {
                    scorelistSnapshot.addAll(scorelist);
                    scorelist.clear();
                }
                // Jeremy '11,7,28 combine to adduserdict and addscore
                // Jeremy '11,6,12 do adduserdict and add score if diclist.size > 0 and only
                // adduserdict if diclist.size >1
                // Jeremy '11,6,11, always learn scores, but sorted according preference options

                // Learn the consecutive two words as a related phrase).
                learnRelatedPhrase(scorelistSnapshot);

                ArrayList<List<Mapping>> localLDPhraseListArray = new ArrayList<>();
                if (LDPhraseListArray != null) {
                    localLDPhraseListArray.addAll(LDPhraseListArray);
                    LDPhraseListArray.clear();
                }

                // Learn LD Phrase
                learnLDPhrase(localLDPhraseListArray);

            }
        });

    }

    private void learnRelatedPhrase(List<Mapping> localScorelist) {
        if (localScorelist != null) {
            if (DEBUG)
                Log.i(TAG, "learnRelatedPhrase(), localScorelist.size=" + localScorelist.size());
            if (mLIMEPref.getLearnRelatedWord() && localScorelist.size() > 1) {
                // Learning below changes the related table; drop cached related phrases.
                if (relatedcache != null)
                    relatedcache.clear();
                if (nextCharWeightCache != null)
                    nextCharWeightCache.clear();
                if (relatedPhraseCache != null)
                    relatedPhraseCache.clear();
                for (int i = 0; i < localScorelist.size(); i++) {
                    Mapping unit = localScorelist.get(i);
                    if (unit == null) {
                        continue;
                    }
                    if (i + 1 < localScorelist.size()) {
                        Mapping unit2 = localScorelist.get((i + 1));
                        if (unit2 == null) {
                            continue;
                        }
                        if (unit.getWord() != null && !unit.getWord().equals("")

                                && unit2.getWord() != null && !unit2.getWord().equals("")

                                &&
                                (unit.isExactMatchToCodeRecord() || unit.isPartialMatchToCodeRecord()
                                        || unit.isRelatedPhraseRecord()) // use record type to identify records. Jeremy
                                                                         // '15,6,4

                                &&
                                (unit2.isExactMatchToCodeRecord() || unit2.isPartialMatchToCodeRecord()
                                        || unit.isRelatedPhraseRecord() || unit2.isChinesePunctuationSymbolRecord()
                                        || unit.isEmojiRecord() || unit2.isEmojiRecord())

                        // allow unit2 to be chinese punctuation symbols.
                        // && !unit.getCode().equals(unit.getWord())//Jeremy '12,6,13 avoid learning
                        // mixed mode english
                        // && !unit2.getCode().equals(unit2.getWord())
                        /// && unit2.getId() !=null
                        ) {

                            int score;

                            // if (unit.getId() != null && unit2.getId() != null) //Jeremy '12,7,2 eliminate
                            // learning english words.
                            score = dbadapter.addOrUpdateRelatedPhraseRecord(unit.getWord(), unit2.getWord());
                            if (DEBUG)
                                Log.i(TAG, "learnRelatedPhrase(), the return score = " + score);
                            // Jeremy '12,6,7 learn LD phrase if the score of userdic is > 20
                            if (score > 20 && mLIMEPref.getLearnPhrase()) {
                                addLDPhrase(unit, false);
                                addLDPhrase(unit2, true);
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Jeremy '12,6,9 Rewrite to support word with more than 1 characters
     */

    private void learnLDPhrase(ArrayList<List<Mapping>> localLDPhraseListArray) {
        if (DEBUG)
            Log.i(TAG, "learnLDPhrase()");

        if (localLDPhraseListArray != null && localLDPhraseListArray.size() > 0) {
            if (DEBUG)
                Log.i(TAG, "learnLDPhrase(): LDPhrase learning, arraysize =" + localLDPhraseListArray.size());

            for (List<Mapping> phraselist : localLDPhraseListArray) {
                if (DEBUG)
                    Log.i(TAG, "learnLDPhrase(): LDPhrase learning, current list size =" + phraselist.size());
                if (phraselist.size() > 0 && phraselist.size() < 5) { // Jeremy '12,6,8 limit the phrase to have 4
                                                                      // chracters

                    String baseCode, LDCode = "", QPCode = "", baseWord;

                    Mapping unit1 = phraselist.get(0);

                    if (DEBUG)
                        Log.i(TAG, "learnLDPhrase(): unit1.getId() = " + unit1.getId()
                                + ", unit1.getCode() =" + unit1.getCode()
                                + ", unit1.getWord() =" + unit1.getWord());

                    if (unit1 == null || unit1.getWord().length() == 0
                            || unit1.getCode().equals(unit1.getWord())) // Jeremy '12,6,13 avoid learning mixed mode
                                                                        // english
                    {
                        break;
                    }

                    baseCode = unit1.getCode();
                    baseWord = unit1.getWord();

                    if (baseWord.length() == 1) {
                        if (unit1.getId() == null // Jeremy '12,6,7 break if id is null (selected from related list)
                                || unit1.isPartialMatchToCodeRecord() // Jeremy '15,6,3 new record identification
                                || unit1.getCode() == null // Jeremy '12,6,7 break if code is null (selected from
                                                           // related phrase)
                                || unit1.getCode().length() == 0
                                || unit1.isRelatedPhraseRecord()) {
                            List<Mapping> rMappingList = dbadapter.getMappingByWord(baseWord, tablename);
                            if (rMappingList != null && rMappingList.size() > 0)
                                baseCode = rMappingList.get(0).getCode();
                            else
                                break; // look-up failed, abandon.
                        }
                        if (baseCode != null && baseCode.length() > 0)
                            QPCode += baseCode.substring(0, 1);
                        else
                            break;// abandon the phrase learning process;

                        // if word length >0, lookup all codes and rebuild basecode and QPCode
                    } else if (baseWord.length() > 1 && baseWord.length() < 5) {
                        baseCode = "";
                        for (int i = 0; i < baseWord.length(); i++) {
                            String c = baseWord.substring(i, i + 1);
                            List<Mapping> rMappingList = dbadapter.getMappingByWord(c, tablename);
                            if (rMappingList != null && rMappingList.size() > 0) {
                                baseCode += rMappingList.get(0).getCode();
                                QPCode += rMappingList.get(0).getCode().substring(0, 1);
                            } else {
                                baseCode = ""; // r-lookup failed. abandon the phrase learning
                                break;
                            }
                        }
                    }

                    for (int i = 0; i < phraselist.size(); i++) {
                        if (i + 1 < phraselist.size()) {

                            Mapping unit2 = phraselist.get((i + 1));
                            if (unit2 == null || unit2.getWord().length() == 0 || unit2.isComposingCodeRecord()
                                    || unit2.isEnglishSuggestionRecord()) // Jeremy 15,6,4 exclude composing code
                            // || unit2.getCode().equals(unit2.getWord())) //Jeremy '12,6,13 avoid learning
                            // mixed mode english
                            {
                                break;
                            }

                            String word2 = unit2.getWord();
                            String code2 = unit2.getCode();
                            baseWord += word2;

                            if (word2.length() == 1 && baseWord.length() < 5) { // limit the phrase size to 4
                                if (unit2.getId() == null // Jeremy '12,6,7 break if id is null (selected from related
                                                          // phrase)
                                        || unit2.isPartialMatchToCodeRecord() // Jeremy '15,6,3 new record
                                                                              // identification
                                        || code2 == null // Jeremy '12,6,7 break if code is null (selected from
                                                         // relatedphrase)
                                        || code2.length() == 0
                                        || unit2.isRelatedPhraseRecord()) {
                                    List<Mapping> rMappingList = dbadapter.getMappingByWord(word2, tablename);
                                    if (rMappingList != null && rMappingList.size() > 0)
                                        code2 = rMappingList.get(0).getCode();
                                    else
                                        break;
                                }
                                if (code2 != null && code2.length() > 0) {
                                    baseCode += code2;
                                    QPCode += code2.substring(0, 1);
                                } else
                                    break; // abandon the phrase learning process;

                                // if word length >0, lookup all codes and rebuild basecode and QPCode
                            } else if (word2.length() > 1 && baseWord.length() < 5) {
                                for (int j = 0; j < word2.length(); j++) {
                                    String c = word2.substring(j, j + 1);
                                    List<Mapping> rMappingList = dbadapter.getMappingByWord(c, tablename);
                                    if (rMappingList != null && rMappingList.size() > 0) {
                                        baseCode += rMappingList.get(0).getCode();
                                        QPCode += rMappingList.get(0).getCode().substring(0, 1);
                                    } else // r-lookup failed. abandon the phrase learning
                                        break;
                                }
                            } else // abandon the learing process.
                                break;

                            if (DEBUG)
                                Log.i(TAG, "learnLDPhrase(): code1 = " + unit1.getCode()
                                        + ", code2 = '" + code2
                                        + "', word1 = " + unit1.getWord()
                                        + ", word2 = " + word2
                                        + ", basecode = '" + baseCode
                                        + "', baseWord = " + baseWord
                                        + ", QPcode = '" + QPCode
                                        + "'.");
                            if (i + 1 == phraselist.size() - 1) {// only learn at the end of the phrase word '12,6,8
                                if (tablename.equals("phonetic")) {// remove tone symbol in phonetic table
                                    LDCode = baseCode.replaceAll("[3467 ]", "").toLowerCase(Locale.US);
                                    QPCode = QPCode.toLowerCase(Locale.US);
                                    if (LDCode.length() > 1) {
                                        dbadapter.addOrUpdateMappingRecord(LDCode, baseWord);
                                        removeRemappedCodeCachedMappings(LDCode);
                                        updateSimilarCodeCache(LDCode);
                                    }
                                    if (QPCode.length() > 1) {
                                        dbadapter.addOrUpdateMappingRecord(QPCode, baseWord);
                                        removeRemappedCodeCachedMappings(QPCode);
                                        updateSimilarCodeCache(QPCode);
                                    }
                                } else if (baseCode.length() > 1) {
                                    baseCode = baseCode.toLowerCase(Locale.US);
                                    dbadapter.addOrUpdateMappingRecord(baseCode, baseWord);
                                    removeRemappedCodeCachedMappings(baseCode);
                                    updateSimilarCodeCache(baseCode);
                                }
                                if (DEBUG)
                                    Log.i(TAG, "learnLDPhrase(): LDPhrase learning, baseCode = '" + baseCode
                                            + "', LDCode = '" + LDCode + "', QPCode=" + QPCode + "'."
                                            + ", baseWord" + baseWord);

                            }

                        }
                    }
                }
            }

        }
    }

    /**
     *
     */
    private void removeRemappedCodeCachedMappings(String code) {
        cache.remove(cacheKey(code)); // Jeremy '12,6,6 no remap. remove the code mapping from cache.
    }

    private void updateSimilarCodeCache(String code) {
        if (DEBUG)
            Log.i(TAG, "updateSimilarCodeCache(): code = '" + code + "'");
        String cachekey;
        List<Mapping> cachedList;// = cache.get(cachekey);
        int len = code.length();
        if (len > 5)
            len = 5; // Jeremy '12,6,7 change max backward level to 5.
        for (int k = 1; k < len; k++) {
            String key = code.substring(0, code.length() - k);
            cachekey = cacheKey(key);
            cachedList = cache.get(cachekey);
            if (DEBUG)
                Log.i(TAG, "updateSimilarCodeCache(): cachekey = '" + cachekey + "' cachedList == null :"
                        + (cachedList == null));
            if (cachedList != null) {
                cache.remove(cachekey);
            } else {
                if (DEBUG)
                    Log.i(TAG,
                            "updateSimilarCodeCache(): code not in cache. update to db only on code = '" + key + "'");
                removeRemappedCodeCachedMappings(key);
            }
            if (code.length() == 1)// prefetch if code length ==1
                try {
                    getMappingByCode(code, !isPhysicalKeyboardPressed, true);
                } catch (Exception e) {
                    e.printStackTrace();
                }
        }

        // Between-search results cached under longer codes can include this code's
        // records with the old score; drop those keys too (cache is capped at 512).
        String prefix = cacheKey(code);
        synchronized (cache) {
            java.util.Iterator<String> it = cache.keySet().iterator();
            while (it.hasNext()) {
                String key = it.next();
                if (key.length() > prefix.length() && key.startsWith(prefix)) {
                    it.remove();
                }
            }
        }
    }

    public String keyToKeyname(String code) {
        // Jeremy '11,6,21 Build cache according using cachekey

        String cacheKey = cacheKey(code);
        String result = keynamecache.get(cacheKey);
        if (result == null) {
            // loadDBAdapter(); openLimeDatabase();
            result = dbadapter.keyToKeyname(code, tablename, true);
            keynamecache.put(cacheKey, result);
        }
        return result;
    }

    /**
     * Renamed from addUserDict and pass parameter with mapping directly Jeremy
     * '12,6,5
     * Renamed to learnRelatedPhraseAndUpdateScore Jeremy '15,6,4
     */

    public void learnRelatedPhraseAndUpdateScore(Mapping updateMapping)
            // String id, String code, String word,
            // String pword, int score, boolean isDictionary)
            {
        if (DEBUG)
            Log.i(TAG, "learnRelatedPhraseAndUpdateScore() ");

        if (scorelist == null) {
            scorelist = new ArrayList<>();
        }

        // Temp final Mapping Object For updateMapping thread.
        if (updateMapping != null) {
            final Mapping updateMappingTemp = new Mapping(updateMapping);

            if (tablename.startsWith("dayi") && mLIMEPref.getDayiSmartSelectionEnabled()) {
                // If lastCommittedChar is already the picked word itself (the
                // commit path updated it first), the real context is the char
                // before it.
                String prevTmp = lastCommittedChar;
                if (prevTmp != null && prevTmp.equals(updateMappingTemp.getWord()))
                    prevTmp = prevBeforeLastCommittedChar;
                final String prev = prevTmp;
                backgroundExecutor.execute(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            SmartSelectionManager.getInstance(mContext).recordSelection(
                                    updateMappingTemp.getCode(),
                                    updateMappingTemp.getWord(),
                                    prev
                            );
                        } catch (Exception e) {
                            Log.e(TAG, "Error recording selection in SmartSelectionManager", e);
                        }
                    }
                });
            }

            // Jeremy '11,6,11. Always update score and sort according to preferences.
            scorelist.add(updateMappingTemp);
            backgroundExecutor.execute(new Runnable() {
                public void run() {
                    updateScoreCache(updateMappingTemp);
                }
            });
        }
    }

    public void addLDPhrase(Mapping mapping, // String id, String code, String word, int score,
            boolean ending) {
        if (LDPhraseListArray == null)
            LDPhraseListArray = new ArrayList<>();
        if (LDPhraseList == null)
            LDPhraseList = new LinkedList<>();

        if (mapping != null) { // force interruped if mapping=null
            LDPhraseList.add(mapping);
        }

        if (ending) {
            if (LDPhraseList.size() > 1)
                LDPhraseListArray.add(LDPhraseList);
            LDPhraseList = new LinkedList<>();
        }

        if (DEBUG)
            Log.i(TAG, "addLDPhrase()"// +mapping.getCode() + ". id=" + mapping.getId()
                    + ". ending:" + ending
                    + ". LDPhraseListArray.size=" + LDPhraseListArray.size()
                    + ". LDPhraseList.size=" + LDPhraseList.size());

    }

    public List<KeyboardObj> getKeyboardList() {
        // if(dbadapter == null){dbadapter = new LimeDB(ctx);}
        return dbadapter.getKeyboardList();
    }

    public List<ImObj> getImList() {
        // if(dbadapter == null){dbadapter = new LimeDB(ctx);}
        return dbadapter.getImList();
    }

    public void clear() {
        if (scorelist != null) {
            scorelist.clear();
        }
        if (cache != null) {
            cache.clear();
        }
        if (engcache != null) {
            engcache.clear();
        }
        if (emojicache != null) {
            emojicache.clear();
        }
        if (keynamecache != null) {
            keynamecache.clear();
        }

    }

    /**
     * Release cached lookup tables under memory pressure (e.g. Android 17 RAM-based limits).
     */
    public void trimMemory(int level) {
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            if (engcache != null) engcache.clear();
            if (emojicache != null) emojicache.clear();
            if (relatedPhraseCache != null) relatedPhraseCache.clear();
            if (phraseWordsCache != null) phraseWordsCache.clear();
            if (segmentCache != null) segmentCache.clear();
        }
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            clear();
            clearRelatedCaches();
            if (topWordsCache != null) topWordsCache.clear();
            if (prefixCache != null) prefixCache.clear();
            if (englishPrefixCache != null) englishPrefixCache.clear();
            if (pairCache != null) pairCache.clear();
            if (threeCodeCache != null) threeCodeCache.clear();
            charFrequencyTotalCache.clear();
        }
    }

    public List<Mapping> getEnglishSuggestions(String word) {

        long startTime = 0;
        if (DEBUG || dumpRunTimeSuggestion) {
            startTime = System.currentTimeMillis();
            Log.i(TAG, "getEnglishSuggestions()");
        }

        List<Mapping> result = new LinkedList<>();

        // Jeremy '15,7,16 return zero result if last query returns no result
        if (!(word.length() > 1 && lastEnglishWord != null && word.startsWith(lastEnglishWord)
                && noSuggestionsForLastEnglishWord)) {

            List<Mapping> cacheTemp = engcache.get(word);

            if (cacheTemp != null) {
                result.addAll(cacheTemp);
            } else {
                List<String> tempResult = dbadapter.getEnglishSuggestions(word);
                for (String u : tempResult) {
                    Mapping temp = new Mapping();
                    temp.setWord(u);
                    temp.setEnglishSuggestionRecord();
                    result.add(temp);
                }
                if (result.size() > 0) {
                    engcache.put(word, result);
                }
            }

            noSuggestionsForLastEnglishWord = result.isEmpty();
            lastEnglishWord = word;
        }

        if (DEBUG || dumpRunTimeSuggestion) {
            Log.i(TAG, "getEnglishSuggestions() time elapsed =" + (System.currentTimeMillis() - startTime));
        }

        return result;

    }

    public String getSelkey() {
        if (DEBUG)
            Log.i(TAG, "getSelkey():hasNumber:" + hasNumberMapping + "hasSymbol:" + hasSymbolMapping);
        String selkey;
        String table = tablename;
        if (tablename.equals("phonetic")) {
            table = tablename + mLIMEPref.getPhoneticKeyboardType();
        }
        if (selKeyMap.get(table) == null || selKeyMap.size() == 0) {
            // if(dbadapter == null){dbadapter = new LimeDB(ctx);}
            selkey = dbadapter.getImInfo(tablename, "selkey");
            if (DEBUG)
                Log.i(TAG, "getSelkey():selkey from db:" + selkey);
            boolean validSelkey = true;
            if (selkey != null && selkey.length() == 10) {
                for (int i = 0; i < 10; i++) {
                    if (Character.isLetter(selkey.charAt(i)) ||
                            (hasNumberMapping && Character.isDigit(selkey.charAt(i))))
                        validSelkey = false;

                }
            } else
                validSelkey = false;
            // Jeremy '11,6,19 Rewrite for IM has symbol mapping like ETEN
            if (!validSelkey || tablename.startsWith("dayi") || tablename.equals("phonetic")) {
                if (hasNumberMapping && hasSymbolMapping) {
                    if (tablename.startsWith("dayi") || tablename.equals("phonetic")) {
                        selkey = " []-'^&*(";
                    } else {
                        selkey = "!@#$%^&*()";
                    }
                } else if (hasNumberMapping) {
                    selkey = "'[]-\\^&*()";
                } else {
                    selkey = "1234567890";
                }
            }
            if (DEBUG)
                Log.i(TAG, "getSelkey():selkey:" + selkey);
            selKeyMap.put(table, selkey);
        }
        return selKeyMap.get(table);
    }
}