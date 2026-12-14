package com.krush.autoclique;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class Store {
    public static final int TYPE_CLICK = 0;
    public static final int TYPE_SWIPE = 1;

    public static final int MODE_MULTI = 0;
    public static final int MODE_SINGLE = 1;

    public static final int STOP_NONE = 0;
    public static final int STOP_CYCLES = 1;
    public static final int STOP_MINUTES = 2;

    public static final int UNIT_MS = 0;
    public static final int UNIT_SECONDS = 1;
    public static final int UNIT_MINUTES = 2;

    public static class Point {
        public int x;
        public int y;
        /** Atraso (espera) antes de executar este alvo, em segundos. */
        public double waitSeconds;
        public int type = TYPE_CLICK;
        /** Ponto final do deslize (marcador B). */
        public int endX;
        public int endY;
        /** Duracao do deslize em ms (minimo 300). */
        public int swipeMs = 400;
        /** Duracao do toque em ms. */
        public int touchMs = 60;

        public Point(int x, int y, double waitSeconds) {
            this.x = x;
            this.y = y;
            this.waitSeconds = waitSeconds;
            this.endX = x;
            this.endY = y + 200;
        }
    }

    public static class State {
        public String macroName = "Macro 1";
        public List<Point> points = new ArrayList<>();

        /** MODE_MULTI ou MODE_SINGLE. */
        public int mode = MODE_MULTI;
        /** Intervalo entre cliques no modo alvo unico. */
        public double singleInterval = 1;
        public int singleIntervalUnit = UNIT_SECONDS;

        public boolean speed = false;
        public int cps = 10;

        /** Variacao aleatoria do intervalo (+/- segundos), opcional. */
        public boolean variationEnabled = false;
        public double variation = 0;

        /** Condicao de parada: STOP_NONE, STOP_CYCLES ou STOP_MINUTES. */
        public int stopMode = STOP_NONE;
        public int stopCycles = 0;
        public double stopMinutes = 0;
        /** Campo antigo "repeticoes", mantido para compatibilidade. */
        public int repeats = 0;

        public boolean firstFast = true;
        public boolean keepAwake = false;

        /** 0 pequeno, 1 medio, 2 grande. */
        public int targetSize = 1;
        public int panelSize = 1;

        /** Valores padrao para alvo novo. */
        public int defaultType = TYPE_CLICK;
        public double defaultDelaySeconds = 5;
        public int defaultTouchMs = 60;
        public int defaultSwipeMs = 400;

        public long singleIntervalMs() {
            double v = singleInterval;
            if (singleIntervalUnit == UNIT_MS) return Math.max(40, (long) v);
            if (singleIntervalUnit == UNIT_MINUTES) return Math.max(40, (long) (v * 60000));
            return Math.max(40, (long) (v * 1000));
        }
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
            o.put("app", "AutoClique MIR4");
            o.put("versao", 2);
            o.put("nome", s.macroName);
            JSONArray pts = new JSONArray();
            for (Point p : s.points) {
                JSONObject po = new JSONObject();
                po.put("x", p.x);
                po.put("y", p.y);
                po.put("tempo", p.waitSeconds);
                po.put("tipo", p.type);
                po.put("fimX", p.endX);
                po.put("fimY", p.endY);
                po.put("deslizeMs", p.swipeMs);
                po.put("toqueMs", p.touchMs);
                pts.put(po);
            }
            o.put("pontos", pts);
            o.put("modo", s.mode);
            o.put("intervaloUnico", s.singleInterval);
            o.put("intervaloUnicoUnidade", s.singleIntervalUnit);
            o.put("speed", s.speed);
            o.put("cps", s.cps);
            o.put("variacaoLigada", s.variationEnabled);
            o.put("variacao", s.variation);
            o.put("parada", s.stopMode);
            o.put("paradaCiclos", s.stopCycles);
            o.put("paradaMinutos", s.stopMinutes);
            // Compatibilidade com versoes antigas do app.
            o.put("repeticoes", s.stopMode == STOP_CYCLES ? s.stopCycles : 0);
            o.put("primeiroRapido", s.firstFast);
            o.put("telaAcesa", s.keepAwake);
            o.put("tamanhoAlvo", s.targetSize);
            o.put("tamanhoPainel", s.panelSize);
            o.put("padraoTipo", s.defaultType);
            o.put("padraoAtraso", s.defaultDelaySeconds);
            o.put("padraoToqueMs", s.defaultTouchMs);
            o.put("padraoDeslizeMs", s.defaultSwipeMs);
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
                Point p = new Point(po.optInt("x"), po.optInt("y"), po.optDouble("tempo", 5));
                p.type = po.optInt("tipo", TYPE_CLICK) == TYPE_SWIPE ? TYPE_SWIPE : TYPE_CLICK;
                p.endX = po.optInt("fimX", p.x);
                p.endY = po.optInt("fimY", p.y + 200);
                p.swipeMs = Math.max(300, po.optInt("deslizeMs", 400));
                p.touchMs = Math.max(10, po.optInt("toqueMs", 60));
                s.points.add(p);
            }
        }
        s.mode = o.optInt("modo", MODE_MULTI) == MODE_SINGLE ? MODE_SINGLE : MODE_MULTI;
        s.singleInterval = o.optDouble("intervaloUnico", 1);
        s.singleIntervalUnit = clamp(o.optInt("intervaloUnicoUnidade", UNIT_SECONDS), 0, 2);
        s.speed = o.optBoolean("speed", false);
        s.cps = Math.max(1, Math.min(30, o.optInt("cps", 10)));
        s.variation = Math.max(0, o.optDouble("variacao", 0));
        // Macro antiga: variacao > 0 significava variacao ligada.
        s.variationEnabled = o.has("variacaoLigada")
                ? o.optBoolean("variacaoLigada", false)
                : s.variation > 0;
        s.repeats = Math.max(0, o.optInt("repeticoes", 0));
        if (o.has("parada")) {
            s.stopMode = clamp(o.optInt("parada", STOP_NONE), 0, 2);
            s.stopCycles = Math.max(0, o.optInt("paradaCiclos", 0));
            s.stopMinutes = Math.max(0, o.optDouble("paradaMinutos", 0));
        } else if (s.repeats > 0) {
            // Macro antiga: repeticoes vira "parar apos N ciclos".
            s.stopMode = STOP_CYCLES;
            s.stopCycles = s.repeats;
        }
        s.firstFast = o.optBoolean("primeiroRapido", true);
        s.keepAwake = o.optBoolean("telaAcesa", false);
        s.targetSize = clamp(o.optInt("tamanhoAlvo", 1), 0, 2);
        s.panelSize = clamp(o.optInt("tamanhoPainel", 1), 0, 2);
        s.defaultType = o.optInt("padraoTipo", TYPE_CLICK) == TYPE_SWIPE ? TYPE_SWIPE : TYPE_CLICK;
        s.defaultDelaySeconds = Math.max(0, o.optDouble("padraoAtraso", 5));
        s.defaultTouchMs = Math.max(10, o.optInt("padraoToqueMs", 60));
        s.defaultSwipeMs = Math.max(300, o.optInt("padraoDeslizeMs", 400));
        return s;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    /** Cria um alvo novo usando os valores padrao da configuracao. */
    public static Point newPoint(State s, int x, int y) {
        Point p = new Point(x, y, s.defaultDelaySeconds);
        p.type = s.defaultType;
        p.touchMs = s.defaultTouchMs;
        p.swipeMs = s.defaultSwipeMs;
        p.endX = x;
        p.endY = y + 200;
        return p;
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

    private static void saveMacros(Context ctx, JSONObject macros) {
        prefs(ctx).edit().putString(KEY_MACROS, macros.toString()).apply();
    }

    public static void saveMacro(Context ctx, State s) {
        JSONObject macros = loadMacros(ctx);
        try {
            macros.put(s.macroName, stateToJson(s));
        } catch (Exception ignored) {
        }
        saveMacros(ctx, macros);
        saveLast(ctx, s);
    }

    public static void deleteMacro(Context ctx, String name) {
        JSONObject macros = loadMacros(ctx);
        macros.remove(name);
        saveMacros(ctx, macros);
    }

    /** Renomeia uma macro salva. Retorna false se o nome novo ja existe ou o antigo nao existe. */
    public static boolean renameMacro(Context ctx, String oldName, String newName) {
        if (oldName == null || newName == null || newName.trim().isEmpty()) return false;
        newName = newName.trim();
        JSONObject macros = loadMacros(ctx);
        JSONObject macro = macros.optJSONObject(oldName);
        if (macro == null || macros.has(newName)) return false;
        try {
            macro.put("nome", newName);
            macros.remove(oldName);
            macros.put(newName, macro);
        } catch (Exception e) {
            return false;
        }
        saveMacros(ctx, macros);
        return true;
    }

    public static List<String> macroNames(Context ctx) {
        List<String> names = new ArrayList<>();
        Iterator<String> it = loadMacros(ctx).keys();
        while (it.hasNext()) names.add(it.next());
        java.util.Collections.sort(names);
        return names;
    }

    /**
     * Importa o conteudo de um arquivo JSON exportado.
     * Aceita uma configuracao unica (com "pontos") ou um mapa de macros.
     * Retorna a configuracao importada (para virar a sessao atual) ou null se invalido.
     */
    public static State importJson(Context ctx, String raw) {
        try {
            JSONObject o = new JSONObject(raw);
            if (o.has("pontos")) {
                State s = stateFromJson(o);
                if (s.macroName == null || s.macroName.trim().isEmpty()) s.macroName = "Importada";
                saveMacro(ctx, s);
                return s;
            }
            // Mapa nome -> configuracao: importa todas, usa a primeira.
            State first = null;
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String key = it.next();
                JSONObject cfg = o.optJSONObject(key);
                if (cfg == null || !cfg.has("pontos")) continue;
                State s = stateFromJson(cfg);
                if (s.macroName == null || s.macroName.trim().isEmpty()) s.macroName = key;
                saveMacro(ctx, s);
                if (first == null) first = s;
            }
            if (first != null) saveLast(ctx, first);
            return first;
        } catch (Exception e) {
            return null;
        }
    }
}
