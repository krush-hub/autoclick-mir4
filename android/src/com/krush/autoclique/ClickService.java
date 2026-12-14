package com.krush.autoclique;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class ClickService extends AccessibilityService {
    public static ClickService instance;

    private WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();

    private LinearLayout panel;
    private WindowManager.LayoutParams panelParams;
    private TextView counterView;
    private TextView startStopIcon;
    private int builtPanelSize = -1;

    private final List<View> markers = new ArrayList<>();

    private Store.State state;
    private boolean running = false;
    private int currentIndex = 0;
    private int cyclesDone = 0;
    private int clickCount = 0;
    private long deadlineMs = 0;
    private PowerManager.WakeLock wakeLock;
    private final Runnable tickRunnable = this::tick;
    private final Runnable deadlineRunnable = () -> {
        if (running) stopEngine();
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        state = Store.loadLast(this);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
        stopEngine();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        stopEngine();
        hideOverlay();
        instance = null;
        return super.onUnbind(intent);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private WindowManager.LayoutParams overlayParams(int w, int h, int x, int y) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                w, h,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.x = x;
        p.y = y;
        return p;
    }

    // ---------- Overlay: painel + marcadores ----------

    public void showOverlay() {
        state = Store.loadLast(this);
        if (panel != null && builtPanelSize != state.panelSize) {
            int x = panelParams.x;
            int y = panelParams.y;
            try { wm.removeView(panel); } catch (Exception ignored) { }
            panel = null;
            buildPanel(x, y);
        } else if (panel == null) {
            buildPanel(dp(16), dp(80));
        }
        refreshMarkers();
        updateStatus();
    }

    public void hideOverlay() {
        stopEngine();
        removeMarkers();
        if (panel != null) {
            try { wm.removeView(panel); } catch (Exception ignored) { }
            panel = null;
            builtPanelSize = -1;
        }
    }

    public boolean isOverlayShowing() {
        return panel != null;
    }

    private int iconBoxSize() {
        return dp(state.panelSize == 0 ? 36 : state.panelSize == 2 ? 50 : 42);
    }

    private float iconTextSize() {
        return state.panelSize == 0 ? 17 : state.panelSize == 2 ? 24 : 20;
    }

    private GradientDrawable pillBg(int color, int strokeColor) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(999));
        if (strokeColor != 0) bg.setStroke(Math.max(1, dp(1)), strokeColor);
        return bg;
    }

    /** Icone tocavel da barra compacta: simbolo grande, sem texto. */
    private TextView panelIcon(String glyph, int color, String hint, Runnable action) {
        TextView icon = new TextView(this);
        icon.setText(glyph);
        icon.setTextColor(color);
        icon.setTextSize(iconTextSize());
        icon.setGravity(Gravity.CENTER);
        icon.setContentDescription(hint);
        int box = iconBoxSize();
        icon.setLayoutParams(new LinearLayout.LayoutParams(box, box));
        icon.setOnClickListener(v -> {
            v.performHapticFeedback(1); // VIRTUAL_KEY
            action.run();
        });
        icon.setOnLongClickListener(v -> {
            Toast.makeText(this, hint, Toast.LENGTH_SHORT).show();
            return true;
        });
        return icon;
    }

    private void buildPanel(int x, int y) {
        builtPanelSize = state.panelSize;
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.HORIZONTAL);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setBackground(pillBg(0xD9141414, 0xFF2FD8C8));
        panel.setPadding(dp(4), dp(3), dp(4), dp(3));

        TextView dragIcon = new TextView(this);
        dragIcon.setText("⠿");
        dragIcon.setTextColor(0xFF9E9E9E);
        dragIcon.setTextSize(iconTextSize());
        dragIcon.setGravity(Gravity.CENTER);
        dragIcon.setContentDescription("Arraste para mover");
        int box = iconBoxSize();
        dragIcon.setLayoutParams(new LinearLayout.LayoutParams(dp(26), box));
        panel.addView(dragIcon);

        panel.addView(panelIcon("⊕", Color.WHITE, "Adicionar alvo", this::addPointAtCenter));
        panel.addView(panelIcon("⊖", Color.WHITE, "Remover último", this::removeLastPoint));

        startStopIcon = panelIcon("▶", 0xFF2FD8C8, "Iniciar/Parar", () -> {
            if (running) stopEngine(); else startEngine();
        });
        panel.addView(startStopIcon);

        counterView = new TextView(this);
        counterView.setTextColor(0xFF2FD8C8);
        counterView.setTextSize(12);
        counterView.setGravity(Gravity.CENTER);
        counterView.setPadding(dp(2), 0, dp(4), 0);
        counterView.setVisibility(View.GONE);
        panel.addView(counterView);

        panel.addView(panelIcon("⚙", Color.WHITE, "Configurações", () -> {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        }));
        panel.addView(panelIcon("✕", 0xFFBDBDBD, "Fechar painel", this::hideOverlay));

        panelParams = overlayParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                x, y);
        wm.addView(panel, panelParams);
        makePanelDraggable(dragIcon);
        makePanelDraggable(panel);
        panel.post(this::clampPanelToScreen);
    }

    /** Arrastar a barra (pelo icone ⠿ ou pelo fundo), sem sair da tela. */
    private void makePanelDraggable(View view) {
        view.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY;
            private float touchX, touchY;
            private long downAt;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = panelParams.x;
                        startY = panelParams.y;
                        touchX = e.getRawX();
                        touchY = e.getRawY();
                        downAt = System.currentTimeMillis();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (e.getRawX() - touchX);
                        int dy = (int) (e.getRawY() - touchY);
                        if (Math.abs(dx) > 8 || Math.abs(dy) > 8) moved = true;
                        if (moved) {
                            panelParams.x = startX + dx;
                            panelParams.y = startY + dy;
                            clampPanelToScreen();
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved && System.currentTimeMillis() - downAt > 450) {
                            Toast.makeText(ClickService.this,
                                    "Arraste para mover", Toast.LENGTH_SHORT).show();
                        }
                        return true;
                }
                return false;
            }
        });
    }

    private void clampPanelToScreen() {
        if (panel == null || panelParams == null) return;
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int w = panel.getWidth() > 0 ? panel.getWidth() : dp(260);
        int h = panel.getHeight() > 0 ? panel.getHeight() : iconBoxSize();
        panelParams.x = Math.max(0, Math.min(panelParams.x, Math.max(0, screenW - w)));
        panelParams.y = Math.max(0, Math.min(panelParams.y, Math.max(0, screenH - h)));
        try { wm.updateViewLayout(panel, panelParams); } catch (Exception ignored) { }
    }

    /** Estado sem texto longo: ▶ teal parado; ■ em destaque + contador rodando. */
    private void updateStatus() {
        if (startStopIcon != null) {
            startStopIcon.setText(running ? "■" : "▶");
            startStopIcon.setTextColor(running ? Color.WHITE : 0xFF2FD8C8);
            startStopIcon.setBackground(running ? pillBg(0xFFE5484D, 0) : null);
        }
        if (counterView != null) {
            counterView.setVisibility(running ? View.VISIBLE : View.GONE);
            if (running) counterView.setText(String.valueOf(clickCount));
        }
    }

    public void addPointAtCenter() {
        if (running) return;
        state = Store.loadLast(this);
        if (state.mode == Store.MODE_SINGLE && !state.points.isEmpty()) {
            Toast.makeText(this, "Modo alvo único: já existe um alvo. Arraste ele para o lugar do clique.", Toast.LENGTH_SHORT).show();
            return;
        }
        int w = getResources().getDisplayMetrics().widthPixels;
        int h = getResources().getDisplayMetrics().heightPixels;
        state.points.add(Store.newPoint(state, w / 2, h / 2));
        Store.saveLast(this, state);
        refreshMarkers();
        updateStatus();
        Toast.makeText(this, "Alvo " + state.points.size() + " adicionado. Arraste para o lugar certo; toque nele para configurar.", Toast.LENGTH_SHORT).show();
    }

    public void removeLastPoint() {
        if (running) return;
        state = Store.loadLast(this);
        if (state.points.isEmpty()) {
            Toast.makeText(this, "Nenhum alvo para remover.", Toast.LENGTH_SHORT).show();
            return;
        }
        state.points.remove(state.points.size() - 1);
        Store.saveLast(this, state);
        refreshMarkers();
        updateStatus();
        Toast.makeText(this, "Último alvo removido.", Toast.LENGTH_SHORT).show();
    }

    private void removeMarkers() {
        for (View m : markers) {
            try { wm.removeView(m); } catch (Exception ignored) { }
        }
        markers.clear();
    }

    private int markerSize() {
        return dp(state.targetSize == 0 ? 44 : state.targetSize == 2 ? 72 : 56);
    }

    private TextView buildMarker(String text, int color, int size) {
        TextView marker = new TextView(this);
        marker.setText(text);
        marker.setTextColor(Color.WHITE);
        marker.setTextSize(state.targetSize == 0 ? 14 : state.targetSize == 2 ? 22 : 18);
        marker.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(color);
        bg.setStroke(dp(2), Color.WHITE);
        marker.setBackground(bg);
        return marker;
    }

    private void refreshMarkers() {
        removeMarkers();
        if (running) return;
        int size = markerSize();
        int count = state.mode == Store.MODE_SINGLE
                ? Math.min(1, state.points.size())
                : state.points.size();
        for (int i = 0; i < count; i++) {
            final int index = i;
            Store.Point p = state.points.get(i);

            TextView marker = buildMarker(String.valueOf(i + 1), 0xAA2FD8C8, size);
            WindowManager.LayoutParams params = overlayParams(size, size, p.x - size / 2, p.y - size / 2);
            wm.addView(marker, params);
            markers.add(marker);
            makeDraggable(marker, params, () -> {
                Store.Point pt = state.points.get(index);
                pt.x = params.x + size / 2;
                pt.y = params.y + size / 2;
                Store.saveLast(this, state);
            });
            marker.setOnClickListener(v -> {
                if (!running) showPointConfig(index);
            });
            marker.setOnLongClickListener(v -> {
                if (running) return true;
                state.points.remove(index);
                Store.saveLast(this, state);
                refreshMarkers();
                updateStatus();
                Toast.makeText(this, "Alvo removido.", Toast.LENGTH_SHORT).show();
                return true;
            });

            if (p.type == Store.TYPE_SWIPE) {
                TextView endMarker = buildMarker((i + 1) + "B", 0xAAFFD166, size);
                WindowManager.LayoutParams endParams = overlayParams(
                        size, size, p.endX - size / 2, p.endY - size / 2);
                wm.addView(endMarker, endParams);
                markers.add(endMarker);
                makeDraggable(endMarker, endParams, () -> {
                    Store.Point pt = state.points.get(index);
                    pt.endX = endParams.x + size / 2;
                    pt.endY = endParams.y + size / 2;
                    Store.saveLast(this, state);
                });
                endMarker.setOnClickListener(v -> {
                    if (!running) showPointConfig(index);
                });
            }
        }
    }

    // ---------- Configuracao de um alvo (tocando nele) ----------

    private EditText dialogInput(String value, boolean decimal) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setInputType(InputType.TYPE_CLASS_NUMBER
                | (decimal ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        e.setSelectAllOnFocus(true);
        return e;
    }

    private TextView dialogLabel(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setPadding(0, dp(10), 0, dp(2));
        return t;
    }

    public void showPointConfig(final int index) {
        state = Store.loadLast(this);
        if (index < 0 || index >= state.points.size()) return;
        final Store.Point p = state.points.get(index);

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(8));

        form.addView(dialogLabel("Tipo de ação:"));
        final Spinner typeSpinner = new Spinner(this);
        typeSpinner.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Clique", "Deslize (arrastar de A até B)"}));
        typeSpinner.setSelection(p.type);
        form.addView(typeSpinner);

        form.addView(dialogLabel("Atraso antes de executar:"));
        LinearLayout delayRow = new LinearLayout(this);
        delayRow.setOrientation(LinearLayout.HORIZONTAL);
        boolean delayInMs = p.waitSeconds < 1;
        final EditText delayInput = dialogInput(
                delayInMs ? String.valueOf((long) (p.waitSeconds * 1000))
                        : trimNumber(p.waitSeconds), true);
        delayInput.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        delayRow.addView(delayInput);
        final Spinner delayUnit = new Spinner(this);
        delayUnit.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{"ms", "s"}));
        delayUnit.setSelection(delayInMs ? 0 : 1);
        delayRow.addView(delayUnit);
        form.addView(delayRow);

        form.addView(dialogLabel("Duração do toque (ms):"));
        final EditText touchInput = dialogInput(String.valueOf(p.touchMs), false);
        form.addView(touchInput);

        form.addView(dialogLabel("Duração do deslize (ms, mínimo 300):"));
        final EditText swipeInput = dialogInput(String.valueOf(p.swipeMs), false);
        form.addView(swipeInput);

        TextView hint = dialogLabel("No deslize, o alvo numerado é o começo (A) e o marcador B amarelo é o fim. Arraste os dois para onde quiser.");
        hint.setTextSize(12);
        form.addView(hint);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Configurar alvo " + (index + 1))
                .setView(scroll)
                .setPositiveButton("Salvar", (d, w) -> {
                    try {
                        double delay = Double.parseDouble(delayInput.getText().toString());
                        p.waitSeconds = delayUnit.getSelectedItemPosition() == 0
                                ? Math.max(0, delay / 1000.0)
                                : Math.max(0, delay);
                    } catch (Exception ignored) {
                    }
                    try {
                        p.touchMs = Math.max(10, Integer.parseInt(touchInput.getText().toString()));
                    } catch (Exception ignored) {
                    }
                    try {
                        p.swipeMs = Math.max(300, Integer.parseInt(swipeInput.getText().toString()));
                    } catch (Exception ignored) {
                    }
                    p.type = typeSpinner.getSelectedItemPosition() == Store.TYPE_SWIPE
                            ? Store.TYPE_SWIPE : Store.TYPE_CLICK;
                    Store.saveLast(this, state);
                    refreshMarkers();
                    updateStatus();
                    Toast.makeText(this, "Alvo " + (index + 1) + " salvo.", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Excluir alvo", (d, w) -> {
                    state.points.remove(index);
                    Store.saveLast(this, state);
                    refreshMarkers();
                    updateStatus();
                })
                .setNegativeButton("Cancelar", null)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY);
        }
        dialog.show();
    }

    private String trimNumber(double v) {
        if (v == Math.floor(v)) return String.valueOf((long) v);
        return String.format(Locale.US, "%.2f", v);
    }

    private void makeDraggable(View view, WindowManager.LayoutParams params, Runnable onDrop) {
        view.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY;
            private float touchX, touchY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = params.x;
                        startY = params.y;
                        touchX = e.getRawX();
                        touchY = e.getRawY();
                        moved = false;
                        return false;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (e.getRawX() - touchX);
                        int dy = (int) (e.getRawY() - touchY);
                        if (Math.abs(dx) > 8 || Math.abs(dy) > 8) moved = true;
                        if (moved) {
                            params.x = startX + dx;
                            params.y = startY + dy;
                            try { wm.updateViewLayout(view, params); } catch (Exception ignored) { }
                        }
                        return moved;
                    case MotionEvent.ACTION_UP:
                        if (moved && onDrop != null) onDrop.run();
                        return moved;
                }
                return false;
            }
        });
    }

    // ---------- Motor de cliques ----------

    private int effectiveCount() {
        return state.mode == Store.MODE_SINGLE
                ? Math.min(1, state.points.size())
                : state.points.size();
    }

    public void startEngine() {
        state = Store.loadLast(this);
        if (state.points.isEmpty()) {
            Toast.makeText(this, "Nenhum alvo salvo. Toque em ⊕ e arraste o alvo.", Toast.LENGTH_LONG).show();
            return;
        }
        running = true;
        currentIndex = 0;
        cyclesDone = 0;
        clickCount = 0;
        deadlineMs = 0;
        removeMarkers();
        acquireWakeLock();
        if (state.stopMode == Store.STOP_MINUTES && state.stopMinutes > 0) {
            long totalMs = (long) (state.stopMinutes * 60000);
            deadlineMs = System.currentTimeMillis() + totalMs;
            handler.postDelayed(deadlineRunnable, totalMs);
        }
        updateStatus();
        long firstDelay;
        if (state.firstFast) firstDelay = 3000;
        else if (state.speed) firstDelay = 500;
        else if (state.mode == Store.MODE_SINGLE) firstDelay = 500;
        else firstDelay = waitMillis(state.points.get(0));
        handler.postDelayed(tickRunnable, firstDelay);
    }

    public void stopEngine() {
        boolean wasRunning = running;
        running = false;
        deadlineMs = 0;
        handler.removeCallbacks(tickRunnable);
        handler.removeCallbacks(deadlineRunnable);
        releaseWakeLock();
        if (panel != null) {
            refreshMarkers();
            updateStatus();
        }
        if (wasRunning) {
            Toast.makeText(this, "Parado. Cliques executados: " + clickCount, Toast.LENGTH_SHORT).show();
        }
    }

    public boolean isRunning() {
        return running;
    }

    private void acquireWakeLock() {
        if (!state.keepAwake) return;
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            wakeLock = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ON_AFTER_RELEASE,
                    "autoclique:rodando");
            long timeout = state.stopMode == Store.STOP_MINUTES && state.stopMinutes > 0
                    ? (long) (state.stopMinutes * 60000) + 60000
                    : 12L * 60 * 60 * 1000;
            wakeLock.acquire(timeout);
        } catch (Exception ignored) {
            wakeLock = null;
        }
    }

    private void releaseWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (Exception ignored) {
        }
        wakeLock = null;
    }

    private long applyVariation(long baseMs, long minMs) {
        if (!state.variationEnabled || state.variation <= 0) return baseMs;
        double deltaMs = (random.nextDouble() * 2 - 1) * state.variation * 1000;
        return Math.max(minMs, baseMs + (long) deltaMs);
    }

    private long waitMillis(Store.Point p) {
        return applyVariation((long) (p.waitSeconds * 1000), 200);
    }

    private long nextDelayMillis(Store.Point next) {
        if (state.speed) {
            return Math.max(33, 1000 / Math.max(1, state.cps));
        }
        if (state.mode == Store.MODE_SINGLE) {
            return applyVariation(state.singleIntervalMs(), 40);
        }
        return waitMillis(next);
    }

    private void tick() {
        if (!running) return;
        if (deadlineMs > 0 && System.currentTimeMillis() >= deadlineMs) {
            stopEngine();
            return;
        }
        int count = effectiveCount();
        if (count == 0) {
            stopEngine();
            return;
        }
        if (currentIndex >= count) currentIndex = 0;
        Store.Point p = state.points.get(currentIndex);
        long gestureMs = execute(p);
        clickCount++;

        boolean isLast = currentIndex == count - 1;
        if (isLast) {
            cyclesDone++;
            if (state.stopMode == Store.STOP_CYCLES
                    && state.stopCycles > 0 && cyclesDone >= state.stopCycles) {
                stopEngine();
                return;
            }
            currentIndex = 0;
        } else {
            currentIndex++;
        }
        updateStatus();
        long delay = nextDelayMillis(state.points.get(currentIndex));
        // Espera o gesto terminar antes de contar o proximo atraso (sem sobrepor).
        if (!state.speed) delay += gestureMs;
        handler.postDelayed(tickRunnable, delay);
    }

    /** Executa o alvo e retorna a duracao do gesto em ms. */
    private long execute(Store.Point p) {
        Path path = new Path();
        path.moveTo(p.x, p.y);
        long duration;
        if (p.type == Store.TYPE_SWIPE) {
            path.lineTo(p.endX, p.endY);
            duration = Math.max(300, p.swipeMs);
        } else {
            duration = state.speed ? 20 : Math.max(10, p.touchMs);
        }
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, duration))
                .build();
        dispatchGesture(gesture, null, null);
        return duration;
    }
}
