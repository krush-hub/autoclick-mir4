package com.krush.autoclique;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class ClickService extends AccessibilityService {
    public static ClickService instance;

    private WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();

    private LinearLayout panel;
    private WindowManager.LayoutParams panelParams;
    private TextView statusView;
    private Button startStopBtn;

    private final List<View> markers = new ArrayList<>();
    private final List<WindowManager.LayoutParams> markerParams = new ArrayList<>();

    private Store.State state;
    private boolean running = false;
    private int currentIndex = 0;
    private int cyclesDone = 0;
    private int clickCount = 0;
    private final Runnable tickRunnable = this::tick;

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
    public boolean onUnbind(android.content.Intent intent) {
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
        if (panel == null) buildPanel();
        refreshMarkers();
        updateStatus();
    }

    public void hideOverlay() {
        stopEngine();
        removeMarkers();
        if (panel != null) {
            try { wm.removeView(panel); } catch (Exception ignored) { }
            panel = null;
        }
    }

    public boolean isOverlayShowing() {
        return panel != null;
    }

    private Button panelButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(13);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF1B3A5C);
        bg.setCornerRadius(dp(8));
        b.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(40));
        lp.setMargins(dp(2), dp(2), dp(2), dp(2));
        b.setLayoutParams(lp);
        b.setPadding(dp(8), 0, dp(8), 0);
        return b;
    }

    private void buildPanel() {
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xE610243E);
        bg.setCornerRadius(dp(12));
        panel.setBackground(bg);
        panel.setPadding(dp(6), dp(4), dp(6), dp(4));

        TextView title = new TextView(this);
        title.setText("AutoClique MIR4  (arraste para mover)");
        title.setTextColor(0xFF2FD8C8);
        title.setTextSize(12);
        panel.addView(title);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        Button addBtn = panelButton("+ Ponto");
        addBtn.setOnClickListener(v -> addPointAtCenter());
        row.addView(addBtn);

        startStopBtn = panelButton("Iniciar");
        startStopBtn.setOnClickListener(v -> {
            if (running) stopEngine(); else startEngine();
        });
        row.addView(startStopBtn);

        Button closeBtn = panelButton("Fechar");
        closeBtn.setOnClickListener(v -> hideOverlay());
        row.addView(closeBtn);

        panel.addView(row);

        statusView = new TextView(this);
        statusView.setTextColor(Color.WHITE);
        statusView.setTextSize(12);
        panel.addView(statusView);

        panelParams = overlayParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                dp(16), dp(80));
        wm.addView(panel, panelParams);
        makeDraggable(panel, panelParams, null);
    }

    private void updateStatus() {
        if (statusView == null) return;
        if (running) {
            statusView.setText(state.speed
                    ? "Speed: " + state.cps + " cliques/s - total " + clickCount
                    : "Rodando - cliques: " + clickCount);
        } else {
            statusView.setText(state.points.size() + " ponto(s). Arraste os alvos; segure um alvo para remover.");
        }
        if (startStopBtn != null) startStopBtn.setText(running ? "Parar" : "Iniciar");
    }

    public void addPointAtCenter() {
        state = Store.loadLast(this);
        int w = getResources().getDisplayMetrics().widthPixels;
        int h = getResources().getDisplayMetrics().heightPixels;
        double wait = state.points.isEmpty() ? 5
                : state.points.get(state.points.size() - 1).waitSeconds;
        state.points.add(new Store.Point(w / 2, h / 2, wait));
        Store.saveLast(this, state);
        refreshMarkers();
        updateStatus();
        Toast.makeText(this, "Ponto " + state.points.size() + " adicionado. Arraste o alvo para o lugar do clique.", Toast.LENGTH_SHORT).show();
    }

    private void removeMarkers() {
        for (View m : markers) {
            try { wm.removeView(m); } catch (Exception ignored) { }
        }
        markers.clear();
        markerParams.clear();
    }

    private void refreshMarkers() {
        removeMarkers();
        if (running) return;
        int size = dp(56);
        for (int i = 0; i < state.points.size(); i++) {
            final int index = i;
            Store.Point p = state.points.get(i);
            TextView marker = new TextView(this);
            marker.setText(String.valueOf(i + 1));
            marker.setTextColor(Color.WHITE);
            marker.setTextSize(18);
            marker.setGravity(Gravity.CENTER);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(0xAA2FD8C8);
            bg.setStroke(dp(2), Color.WHITE);
            marker.setBackground(bg);

            WindowManager.LayoutParams params = overlayParams(size, size, p.x - size / 2, p.y - size / 2);
            wm.addView(marker, params);
            markers.add(marker);
            markerParams.add(params);
            makeDraggable(marker, params, () -> {
                // fim do arrasto: salva a nova posicao (centro do alvo)
                Store.Point pt = state.points.get(index);
                pt.x = params.x + size / 2;
                pt.y = params.y + size / 2;
                Store.saveLast(this, state);
            });
            marker.setOnLongClickListener(v -> {
                if (running) return true;
                state.points.remove(index);
                Store.saveLast(this, state);
                refreshMarkers();
                updateStatus();
                Toast.makeText(this, "Ponto removido.", Toast.LENGTH_SHORT).show();
                return true;
            });
        }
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

    public void startEngine() {
        state = Store.loadLast(this);
        if (state.points.isEmpty()) {
            Toast.makeText(this, "Nenhum ponto salvo. Toque em + Ponto e arraste o alvo.", Toast.LENGTH_LONG).show();
            return;
        }
        running = true;
        currentIndex = 0;
        cyclesDone = 0;
        removeMarkers();
        updateStatus();
        long firstDelay;
        if (state.firstFast) firstDelay = 3000;
        else if (state.speed) firstDelay = 500;
        else firstDelay = waitMillis(state.points.get(0));
        handler.postDelayed(tickRunnable, firstDelay);
    }

    public void stopEngine() {
        boolean wasRunning = running;
        running = false;
        handler.removeCallbacks(tickRunnable);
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

    private long waitMillis(Store.Point p) {
        double wait = p.waitSeconds;
        if (state.variation > 0) {
            wait += (random.nextDouble() * 2 * state.variation) - state.variation;
            if (wait < 0.2) wait = 0.2;
        }
        return (long) (wait * 1000);
    }

    private void tick() {
        if (!running) return;
        Store.Point p = state.points.get(currentIndex);
        tap(p.x, p.y, state.speed ? 20 : 60);
        clickCount++;

        boolean isLast = currentIndex == state.points.size() - 1;
        if (isLast) {
            cyclesDone++;
            if (state.repeats > 0 && cyclesDone >= state.repeats) {
                stopEngine();
                return;
            }
            currentIndex = 0;
        } else {
            currentIndex++;
        }
        updateStatus();
        long delay = state.speed
                ? Math.max(33, 1000 / Math.max(1, state.cps))
                : waitMillis(state.points.get(currentIndex));
        handler.postDelayed(tickRunnable, delay);
    }

    private void tap(int x, int y, long durationMs) {
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, durationMs))
                .build();
        dispatchGesture(gesture, null, null);
    }
}
