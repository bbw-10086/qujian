package com.pickup.qujian;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 取件记录，存在本机 SharedPreferences 里，不联网、不上传。 */
public final class Store {

    private static final String PREF = "pickup";
    private static final String KEY = "items";
    private static final int MAX = 30;
    /** 标记「已取走」后再留三天，够你反悔。 */
    private static final long DONE_KEEP_MS = 3L * 24 * 3600 * 1000;

    private Store() {
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static synchronized List<JSONObject> all(Context c) {
        List<JSONObject> out = new ArrayList<JSONObject>();
        try {
            JSONArray a = new JSONArray(sp(c).getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) out.add(a.getJSONObject(i));
        } catch (Exception ignored) {
        }
        return out;
    }

    public static synchronized List<JSONObject> pending(Context c) {
        List<JSONObject> out = new ArrayList<JSONObject>();
        for (JSONObject o : all(c)) {
            if (!o.optBoolean("done", false)) out.add(o);
        }
        return out;
    }

    private static synchronized void save(Context c, List<JSONObject> items) {
        JSONArray a = new JSONArray();
        for (JSONObject o : items) a.put(o);
        sp(c).edit().putString(KEY, a.toString()).apply();
    }

    /** 同一取件码不重复记，只更新时间。返回记录 id。 */
    public static synchronized String add(Context c, String code, String station,
                                          String body, String sender) {
        return addAt(c, code, station, body, sender, System.currentTimeMillis());
    }

    /** 取件码统一成「去横杠、大写」，好比较。 */
    private static String normCode(String s) {
        if (s == null) return "";
        return s.replace("-", "").replace(" ", "").replace("　", "").toUpperCase();
    }

    private static boolean samePlace(String a, String b) {
        if (a == null || b == null || a.length() == 0 || b.length() == 0) return false;
        return a.equals(b) || a.contains(b) || b.contains(a);
    }

    /**
     * 指定时间入库（补录旧短信时用）。
     * 去重规则：同一取件码；或者同一个取件点、24 小时内、其中一边没码。
     * 淘宝通知和驿站短信同时来的时候，只会留一张卡。
     */
    public static synchronized String addAt(Context c, String code, String station,
                                            String body, String sender, long time) {
        List<JSONObject> items = all(c);
        String id = String.valueOf(System.currentTimeMillis());
        String key = normCode(code);

        JSONObject merged = null;
        for (JSONObject o : items) {
            if (o.optBoolean("done", false)) continue;
            String oKey = normCode(o.optString("code"));
            String oStation = o.optString("station");
            boolean near = Math.abs(time - o.optLong("time", time)) < 24L * 3600 * 1000;

            if (key.length() > 0 && key.equals(oKey)) {
                merged = o;
                break;
            }
            if (key.length() > 0 && oKey.length() == 0 && near
                    && samePlace(station, oStation)) {
                merged = o;
                break;
            }
            if (key.length() == 0 && oKey.length() > 0 && near
                    && samePlace(station, oStation)) {
                merged = o;
                break;
            }
        }

        if (merged != null) {
            try {
                if (key.length() > 0) merged.put("code", code);
                if (station.length() > 0) merged.put("station", station);
                if (body.length() > merged.optString("body").length()) {
                    merged.put("body", body);
                }
                long old = merged.optLong("time", time);
                merged.put("time", Math.min(old, time));
            } catch (Exception ignored) {
            }
            save(c, items);
            return merged.optString("id", id);
        }

        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("code", code);
            o.put("station", station);
            o.put("body", body);
            o.put("sender", sender);
            o.put("time", time);
            o.put("done", false);
        } catch (Exception ignored) {
        }
        items.add(0, o);
        while (items.size() > MAX) items.remove(items.size() - 1);
        save(c, items);
        return id;
    }

    /** 这条短信原文是不是已经记过了（含已取走的）。 */
    public static synchronized boolean hasBody(Context c, String body) {
        if (body == null || body.length() == 0) return true;
        for (JSONObject o : all(c)) {
            if (body.equals(o.optString("body"))) return true;
        }
        return false;
    }

    public static synchronized void markUndone(Context c, String id) {
        List<JSONObject> items = all(c);
        for (JSONObject o : items) {
            if (id.equals(o.optString("id"))) {
                try {
                    o.put("done", false);
                    o.remove("doneAt");
                } catch (Exception ignored) {
                }
            }
        }
        save(c, items);
    }

    /** 清掉标记「已取走」超过三天的记录。 */
    public static synchronized void purge(Context c) {
        List<JSONObject> items = all(c);
        List<JSONObject> keep = new ArrayList<JSONObject>();
        long cutoff = System.currentTimeMillis() - DONE_KEEP_MS;
        for (JSONObject o : items) {
            if (o.optBoolean("done", false)) {
                long at = o.optLong("doneAt", o.optLong("time", 0));
                if (at > 0 && at < cutoff) continue;
            }
            keep.add(o);
        }
        if (keep.size() != items.size()) save(c, keep);
    }

    public static synchronized void markDone(Context c, String id) {
        List<JSONObject> items = all(c);
        for (JSONObject o : items) {
            if (id.equals(o.optString("id"))) {
                try {
                    o.put("done", true);
                    o.put("doneAt", System.currentTimeMillis());
                } catch (Exception ignored) {
                }
            }
        }
        save(c, items);
    }
}
