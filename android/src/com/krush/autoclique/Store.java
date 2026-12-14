package com.krush.autoclique;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class Store {
    public static class Point {
        public int x;
        public int y;
        public double waitSeconds;
        public Point(int x, int y, double waitSeconds) {
            this.x = x;
            this.y = y;
            this.waitSeconds = waitSeconds;
        }
    }

    public static class State {
        public String macroName = "Macro 1";
        public List<Point> points = new ArrayList<>();
        public boolean speed = false;
        public int cps = 10;
        public double variation = 0;
        public int repeats = 0;
        public boolean firstFast = true;
    }

    private static final String PREFS = "autoclique";
    private static final String KEY_LAST = "ultimaSessao";
    private static final String KEY_MACROS = "macros";

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static JSONObject stateToJson(State s) {
        try {
            JSONObject o = new JSONObject();
            o.put("nome", s.macroName);
            JSONArray pts = new JSONArray();
            for (Point p : s.points) {
                JSONObject po = new JSONObject();
                po.put("x", p.x);
                po.put("y", p.y);
                po.put("tempo", p.waitSeconds);
                pts.put(po);
            }
            o.put("pontos", pts);
            o.put("speed", s.speed);
            o.put("cps", s.cps);
            o.put("variacao", s.variation);
            o.put("repeticoes", s.repeats);
            o.put("primeiroRapido", s.firstFast);
            return o;
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public static State stateFromJson(JSONObject o) {
        State s = new State();
        if (o == null) return s;
        s.macroName = o.optString("nome", "Macro 1");
        JSONArray pts = o.optJSONArray("pontos");
        if (pts != null) {
            for (int i = 0; i < pts.length(); i++) {
                JSONObject po = pts.optJSONObject(i);
                if (po == null) continue;
                s.points.add(new Point(po.optInt("x"), po.optInt("y"), po.optDouble("tempo", 5)));
            }
        }
        s.speed = o.optBoolean("speed", false);
        s.cps = Math.max(1, Math.min(30, o.optInt("cps", 10)));
        s.variation = o.optDouble("variacao", 0);
        s.repeats = o.optInt("repeticoes", 0);
        s.firstFast = o.optBoolean("primeiroRapido", true);
        return s;
    }

    public static void saveLast(Context ctx, State s) {
        prefs(ctx).edit().putString(KEY_LAST, stateToJson(s).toString()).apply();
    }

    public static State loadLast(Context ctx) {
        String raw = prefs(ctx).getString(KEY_LAST, null);
        if (raw == null) return new State();
        try {
            return stateFromJson(new JSONObject(raw));
        } catch (Exception e) {
            return new State();
        }
    }

    public static JSONObject loadMacros(Context ctx) {
        String raw = prefs(ctx).getString(KEY_MACROS, null);
        if (raw == null) return new JSONObject();
        try {
            return new JSONObject(raw);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public static void saveMacro(Context ctx, State s) {
        JSONObject macros = loadMacros(ctx);
        try {
            macros.put(s.macroName, stateToJson(s));
        } catch (Exception ignored) {
        }
        prefs(ctx).edit().putString(KEY_MACROS, macros.toString()).apply();
        saveLast(ctx, s);
    }

    public static void deleteMacro(Context ctx, String name) {
        JSONObject macros = loadMacros(ctx);
        macros.remove(name);
        prefs(ctx).edit().putString(KEY_MACROS, macros.toString()).apply();
    }

    public static List<String> macroNames(Context ctx) {
        List<String> names = new ArrayList<>();
        Iterator<String> it = loadMacros(ctx).keys();
        while (it.hasNext()) names.add(it.next());
        java.util.Collections.sort(names);
        return names;
    }
}
