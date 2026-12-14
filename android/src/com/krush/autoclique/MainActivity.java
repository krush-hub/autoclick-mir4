package com.krush.autoclique;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * Tela principal clean (tema black/noturno): só os cards dos modos e de
 * "Outros". Toda configuração abre em popup (AlertDialog escuro), para a
 * tela inicial ter pouca informação. Também verifica atualização no GitHub.
 */
public class MainActivity extends Activity {
    private static final int REQ_EXPORT = 1001;
    private static final int REQ_IMPORT = 1002;

    private static final int BG = 0xFF000000;
    private static final int CARD = 0xFF161616;
    private static final int CARD_STROKE = 0xFF2A2A2A;
    private static final int TEAL = 0xFF2FD8C8;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int MUTED = 0xFF9E9E9E;

    private static final String UPDATE_API =
            "https://api.github.com/repos/krush-hub/autoclick-mir4/releases/latest";

    private Store.State state;
    private Button singleEnableBtn;
    private Button multiEnableBtn;
    private TextView statusView;

    /** Arquivo baixado aguardando liberação de "instalar apps desconhecidos". */
    private File pendingInstallFile;
    private volatile boolean downloadCancelled;

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        state = Store.loadLast(this);
        buildUi();
        checkForUpdate(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        state = Store.loadLast(this);
        refreshHome();
        if (pendingInstallFile != null && canInstallPackages()) {
            File f = pendingInstallFile;
            pendingInstallFile = null;
            launchInstaller(f);
        }
    }

    // ------------------------------------------------------------------
    // Componentes visuais
    // ------------------------------------------------------------------

    private TextView label(String text, float size, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private GradientDrawable rounded(int fill, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(rounded(CARD, CARD_STROKE, 14));
        c.setPadding(dp(18), dp(16), dp(18), dp(18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView cardTitle(String text) {
        TextView t = label(text, 15, TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLetterSpacing(0.04f);
        t.setPadding(0, 0, 0, dp(10));
        return t;
    }

    /** Linha clicável de card (ícone simples + texto), abre um popup. */
    private View menuRow(String icon, String text, View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(11), 0, dp(11));
        row.setClickable(true);
        row.setOnClickListener(listener);

        TextView ic = label(icon, 17, TEAL);
        ic.setGravity(Gravity.CENTER);
        ic.setLayoutParams(new LinearLayout.LayoutParams(dp(36),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(ic);

        TextView tx = label(text, 16, TEXT);
        tx.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(tx);

        TextView chevron = label("›", 20, MUTED);
        row.addView(chevron);
        return row;
    }

    private Button enableButton() {
        Button b = new Button(this);
        b.setAllCaps(true);
        b.setTextSize(16);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        lp.topMargin = dp(12);
        b.setLayoutParams(lp);
        return b;
    }

    private void styleEnableButton(Button b, boolean enabled) {
        b.setText(enabled ? "Desabilitar" : "Habilitar");
        if (enabled) {
            b.setBackground(rounded(0xFF222222, TEAL, 10));
            b.setTextColor(TEAL);
        } else {
            b.setBackground(rounded(TEAL, 0, 10));
            b.setTextColor(Color.BLACK);
        }
    }

    private EditText numberInput(String value, boolean decimal) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setInputType(InputType.TYPE_CLASS_NUMBER
                | (decimal ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        e.setSelectAllOnFocus(true);
        return e;
    }

    private EditText textInput(String value, String hint) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setHint(hint);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setSingleLine(true);
        return e;
    }

    private Spinner spinner(String[] items) {
        Spinner s = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, items) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                ((TextView) v).setTextColor(TEXT);
                return v;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(adapter);
        return s;
    }

    private CheckBox check(String text) {
        CheckBox c = new CheckBox(this);
        c.setText(text);
        c.setTextColor(TEXT);
        c.setPadding(0, dp(6), 0, dp(6));
        return c;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    private TextView fieldLabel(String text) {
        TextView t = label(text, 14, MUTED);
        t.setPadding(0, dp(12), 0, dp(2));
        return t;
    }

    private Button smallButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(TEAL);
        b.setBackground(rounded(0xFF222222, CARD_STROKE, 8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1);
        lp.rightMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private AlertDialog.Builder darkDialog(String title) {
        return new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(title);
    }

    /** Formulário rolável de popup, fundo escuro. */
    private ScrollView dialogScroll(LinearLayout form) {
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(22), dp(6), dp(22), dp(14));
        form.setBackgroundColor(0xFF141414);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF141414);
        scroll.addView(form);
        return scroll;
    }

    // ------------------------------------------------------------------
    // Tela principal clean
    // ------------------------------------------------------------------

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(16), dp(18), dp(16), dp(16));

        TextView title = label("AutoClick by KRUSH", 21, TEAL);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(4), 0, 0, dp(2));
        root.addView(title);

        statusView = label("", 13, MUTED);
        statusView.setPadding(dp(4), 0, 0, dp(14));
        root.addView(statusView);

        // Card alvo único
        LinearLayout single = card();
        single.addView(cardTitle("MODO ALVO ÚNICO"));
        single.addView(menuRow("⚙", "Configurações", v -> singleConfigDialog()));
        singleEnableBtn = enableButton();
        singleEnableBtn.setOnClickListener(v -> toggleMode(Store.MODE_SINGLE));
        single.addView(singleEnableBtn);
        root.addView(single);

        // Card multi alvos
        LinearLayout multi = card();
        multi.addView(cardTitle("MODO MULTI ALVOS"));
        multi.addView(menuRow("⚙", "Configurações", v -> multiConfigDialog()));
        multi.addView(menuRow("ⓘ", "Instruções", v -> instructionsDialog()));
        multi.addView(menuRow("🔧", "Gerenciador de configurações", v -> managerDialog()));
        multiEnableBtn = enableButton();
        multiEnableBtn.setOnClickListener(v -> toggleMode(Store.MODE_MULTI));
        multi.addView(multiEnableBtn);
        root.addView(multi);

        // Card outros
        LinearLayout others = card();
        others.addView(cardTitle("OUTROS"));
        others.addView(menuRow("⚙", "Configurações padrão", v -> defaultsDialog()));
        others.addView(menuRow("?", "Solução de problemas", v -> troubleshootingDialog()));
        others.addView(menuRow("⬆", "Verificar atualização", v -> checkForUpdate(true)));
        root.addView(others);

        TextView version = label("Versão " + currentVersionName(), 13, MUTED);
        version.setGravity(Gravity.CENTER);
        version.setPadding(0, dp(6), 0, 0);
        root.addView(version);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.addView(root);
        setContentView(scroll);
        refreshHome();
    }

    private void refreshHome() {
        if (statusView == null) return;
        boolean showing = ClickService.instance != null
                && ClickService.instance.isOverlayShowing();
        styleEnableButton(singleEnableBtn, showing && state.mode == Store.MODE_SINGLE);
        styleEnableButton(multiEnableBtn, showing && state.mode == Store.MODE_MULTI);
        statusView.setText(accessibilityEnabled()
                ? (showing ? "Painel flutuante ligado. Abra o jogo e use os alvos."
                           : "Escolha um modo e toque em Habilitar.")
                : "Acessibilidade desligada: toque em Habilitar para ativar.");
    }

    private void toggleMode(int mode) {
        if (ClickService.instance == null || !accessibilityEnabled()) {
            accessibilityGuideDialog();
            return;
        }
        boolean showing = ClickService.instance.isOverlayShowing();
        if (showing && state.mode == mode) {
            ClickService.instance.hideOverlay();
        } else {
            state.mode = mode;
            Store.saveLast(this, state);
            ClickService.instance.showOverlay();
            Toast.makeText(this, "Controles na tela. Agora abra o jogo.", Toast.LENGTH_LONG).show();
        }
        refreshHome();
    }

    private void syncOverlay() {
        if (ClickService.instance != null && ClickService.instance.isOverlayShowing()) {
            ClickService.instance.showOverlay();
        }
        refreshHome();
    }

    private boolean accessibilityEnabled() {
        String enabled = Settings.Secure.getString(
                getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return enabled != null && enabled.contains(getPackageName());
    }

    private void accessibilityGuideDialog() {
        LinearLayout form = new LinearLayout(this);
        form.addView(label(
                "É a acessibilidade que permite ao AutoClick by KRUSH tocar na tela "
                + "por você, por cima do jogo. Sem ela, o app não consegue clicar.\n\n"
                + "1. Toque em \"Abrir acessibilidade\" abaixo.\n"
                + "2. Na lista, procure \"AutoClick by KRUSH\" (pode estar em "
                + "\"Apps instalados\" ou \"Serviços instalados\").\n"
                + "3. Ligue a chave e confirme em \"Permitir\".\n"
                + "4. Volte aqui e toque em Habilitar no modo que quiser.\n\n"
                + "Se a chave estiver travada com \"configuração restrita\": "
                + "Configurações > Apps > AutoClick by KRUSH > três pontinhos > "
                + "\"Permitir configurações restritas\". Depois volte e ligue a acessibilidade.",
                15, TEXT));
        darkDialog("Ativar acessibilidade")
                .setView(dialogScroll(form))
                .setPositiveButton("Abrir acessibilidade", (d, w) ->
                        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton("Agora não", null)
                .show();
    }

    // ------------------------------------------------------------------
    // Campos compartilhados dos popups de configuração
    // ------------------------------------------------------------------

    private static class StopFields {
        Spinner spinner;
        EditText cycles;
        EditText minutes;
    }

    private StopFields addStopFields(LinearLayout form) {
        StopFields f = new StopFields();
        form.addView(fieldLabel("Quando parar:"));
        f.spinner = spinner(new String[]{
                "Rodar sem parar",
                "Parar após N ciclos (voltas completas)",
                "Parar após X minutos"});
        f.spinner.setSelection(state.stopMode);
        form.addView(f.spinner);
        form.addView(fieldLabel("Ciclos (para a opção de ciclos):"));
        f.cycles = numberInput(String.valueOf(state.stopCycles), false);
        form.addView(f.cycles);
        form.addView(fieldLabel("Minutos (para a opção de tempo):"));
        f.minutes = numberInput(trimNumber(state.stopMinutes), true);
        form.addView(f.minutes);
        return f;
    }

    private void readStopFields(StopFields f) {
        state.stopMode = f.spinner.getSelectedItemPosition();
        try {
            state.stopCycles = Math.max(0, Integer.parseInt(f.cycles.getText().toString()));
        } catch (Exception ignored) {
        }
        try {
            state.stopMinutes = Math.max(0, Double.parseDouble(f.minutes.getText().toString()));
        } catch (Exception ignored) {
        }
        state.repeats = state.stopMode == Store.STOP_CYCLES ? state.stopCycles : 0;
    }

    private static class VariationFields {
        CheckBox check;
        EditText input;
    }

    private VariationFields addVariationFields(LinearLayout form) {
        VariationFields f = new VariationFields();
        f.check = check("Variação aleatória do intervalo (só o tempo, nunca o lugar)");
        f.check.setChecked(state.variationEnabled);
        form.addView(f.check);
        form.addView(fieldLabel("Variação +/- (segundos):"));
        f.input = numberInput(trimNumber(state.variation), true);
        form.addView(f.input);
        return f;
    }

    private void readVariationFields(VariationFields f) {
        state.variationEnabled = f.check.isChecked();
        try {
            state.variation = Math.max(0, Double.parseDouble(f.input.getText().toString()));
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------
    // Popup: configurações do alvo único
    // ------------------------------------------------------------------

    private void singleConfigDialog() {
        LinearLayout form = new LinearLayout(this);

        form.addView(fieldLabel("Intervalo entre cliques:"));
        LinearLayout intervalRow = row();
        final EditText intervalInput = numberInput(trimNumber(state.singleInterval), true);
        intervalInput.setLayoutParams(new LinearLayout.LayoutParams(dp(110),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        intervalRow.addView(intervalInput);
        final Spinner intervalUnit = spinner(new String[]{"ms", "s", "min"});
        intervalUnit.setSelection(state.singleIntervalUnit);
        intervalRow.addView(intervalUnit);
        form.addView(intervalRow);

        final StopFields stop = addStopFields(form);
        final VariationFields variation = addVariationFields(form);

        final CheckBox keepAwake = check("Manter a tela acesa enquanto roda");
        keepAwake.setChecked(state.keepAwake);
        form.addView(keepAwake);

        form.addView(fieldLabel("O alvo é o de número 1. Posicione ele pelo painel "
                + "flutuante, arrastando sobre o jogo."));

        darkDialog("Alvo único — configurações")
                .setView(dialogScroll(form))
                .setPositiveButton("Salvar", (d, w) -> {
                    try {
                        state.singleInterval = Math.max(0,
                                Double.parseDouble(intervalInput.getText().toString()));
                    } catch (Exception ignored) {
                    }
                    state.singleIntervalUnit = intervalUnit.getSelectedItemPosition();
                    readStopFields(stop);
                    readVariationFields(variation);
                    state.keepAwake = keepAwake.isChecked();
                    state.mode = Store.MODE_SINGLE;
                    Store.saveLast(this, state);
                    syncOverlay();
                    Toast.makeText(this, "Salvo.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ------------------------------------------------------------------
    // Popup: configurações multi alvos (+ lista de alvos)
    // ------------------------------------------------------------------

    private void multiConfigDialog() {
        LinearLayout form = new LinearLayout(this);

        final CheckBox speedCheck = check("Modo speed (cliques por segundo, ignora os atrasos)");
        speedCheck.setChecked(state.speed);
        form.addView(speedCheck);
        form.addView(fieldLabel("Cliques por segundo (1 a 30):"));
        final EditText cpsInput = numberInput(String.valueOf(state.cps), false);
        form.addView(cpsInput);

        final StopFields stop = addStopFields(form);
        final VariationFields variation = addVariationFields(form);

        final CheckBox firstFast = check("Primeiro clique em 3s (tempo para voltar ao jogo)");
        firstFast.setChecked(state.firstFast);
        form.addView(firstFast);
        final CheckBox keepAwake = check("Manter a tela acesa enquanto roda");
        keepAwake.setChecked(state.keepAwake);
        form.addView(keepAwake);

        form.addView(fieldLabel("Alvos:"));
        final LinearLayout pointsLayout = new LinearLayout(this);
        pointsLayout.setOrientation(LinearLayout.VERTICAL);
        form.addView(pointsLayout);

        final Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> refreshPoints(pointsLayout, refresh[0]);
        refresh[0].run();

        Button addBtn = smallButton("Adicionar alvo no centro da tela");
        addBtn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        addBtn.setOnClickListener(v -> {
            int w = getResources().getDisplayMetrics().widthPixels;
            int h = getResources().getDisplayMetrics().heightPixels;
            state.points.add(Store.newPoint(state, w / 2, h / 2));
            Store.saveLast(this, state);
            refresh[0].run();
            syncOverlay();
        });
        form.addView(addBtn);

        darkDialog("Multi alvos — configurações")
                .setView(dialogScroll(form))
                .setPositiveButton("Salvar", (d, w) -> {
                    state.speed = speedCheck.isChecked();
                    try {
                        state.cps = Math.max(1, Math.min(30,
                                Integer.parseInt(cpsInput.getText().toString())));
                    } catch (Exception ignored) {
                    }
                    readStopFields(stop);
                    readVariationFields(variation);
                    state.firstFast = firstFast.isChecked();
                    state.keepAwake = keepAwake.isChecked();
                    state.mode = Store.MODE_MULTI;
                    Store.saveLast(this, state);
                    syncOverlay();
                    Toast.makeText(this, "Salvo.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void refreshPoints(LinearLayout pointsLayout, Runnable refresh) {
        pointsLayout.removeAllViews();
        if (state.points.isEmpty()) {
            TextView empty = label("Nenhum alvo ainda. Adicione abaixo ou pelo botão "
                    + "+ Alvo do painel flutuante sobre o jogo.", 14, MUTED);
            empty.setPadding(0, dp(4), 0, dp(8));
            pointsLayout.addView(empty);
            return;
        }
        for (int i = 0; i < state.points.size(); i++) {
            final int index = i;
            Store.Point p = state.points.get(i);
            LinearLayout row = row();
            row.setPadding(0, dp(4), 0, dp(4));

            String tipo = p.type == Store.TYPE_SWIPE ? "deslize" : "clique";
            String atraso = p.waitSeconds < 1
                    ? (long) (p.waitSeconds * 1000) + "ms"
                    : trimNumber(p.waitSeconds) + "s";
            TextView info = label((i + 1) + ". " + tipo + " X=" + p.x + " Y=" + p.y
                    + (p.type == Store.TYPE_SWIPE ? " até X=" + p.endX + " Y=" + p.endY : "")
                    + "  atraso " + atraso, 14, TEXT);
            info.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            row.addView(info);

            Button configBtn = smallButton("Configurar");
            configBtn.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)));
            configBtn.setOnClickListener(v -> pointConfigDialog(index, refresh));
            row.addView(configBtn);

            Button removeBtn = smallButton("Remover");
            removeBtn.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)));
            removeBtn.setOnClickListener(v -> {
                state.points.remove(index);
                Store.saveLast(this, state);
                refresh.run();
                syncOverlay();
            });
            row.addView(removeBtn);
            pointsLayout.addView(row);
        }
    }

    private void pointConfigDialog(final int index, final Runnable refresh) {
        if (index < 0 || index >= state.points.size()) return;
        final Store.Point p = state.points.get(index);
        LinearLayout form = new LinearLayout(this);

        form.addView(fieldLabel("Tipo de ação:"));
        final Spinner typeSpinner = spinner(new String[]{"Clique", "Deslize (arrastar de A até B)"});
        typeSpinner.setSelection(p.type);
        form.addView(typeSpinner);

        form.addView(fieldLabel("Atraso antes de executar:"));
        LinearLayout delayRow = row();
        boolean delayInMs = p.waitSeconds < 1;
        final EditText delayInput = numberInput(
                delayInMs ? String.valueOf((long) (p.waitSeconds * 1000))
                        : trimNumber(p.waitSeconds), true);
        delayInput.setLayoutParams(new LinearLayout.LayoutParams(dp(110),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        delayRow.addView(delayInput);
        final Spinner delayUnit = spinner(new String[]{"ms", "s"});
        delayUnit.setSelection(delayInMs ? 0 : 1);
        delayRow.addView(delayUnit);
        form.addView(delayRow);

        form.addView(fieldLabel("Duração do toque (ms):"));
        final EditText touchInput = numberInput(String.valueOf(p.touchMs), false);
        form.addView(touchInput);

        form.addView(fieldLabel("Duração do deslize (ms, mínimo 300):"));
        final EditText swipeInput = numberInput(String.valueOf(p.swipeMs), false);
        form.addView(swipeInput);

        form.addView(fieldLabel("No deslize, o alvo numerado é o começo (A) e o marcador B "
                + "amarelo, no painel flutuante, é o fim. Arraste os dois para onde quiser."));

        darkDialog("Configurar alvo " + (index + 1))
                .setView(dialogScroll(form))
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
                    if (refresh != null) refresh.run();
                    syncOverlay();
                })
                .setNeutralButton("Excluir alvo", (d, w) -> {
                    state.points.remove(index);
                    Store.saveLast(this, state);
                    if (refresh != null) refresh.run();
                    syncOverlay();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ------------------------------------------------------------------
    // Popup: instruções
    // ------------------------------------------------------------------

    private void instructionsDialog() {
        LinearLayout form = new LinearLayout(this);
        form.addView(label(
                "ANTES DE TUDO\n"
                + "Ligue a acessibilidade do AutoClick by KRUSH (toque em Habilitar em "
                + "qualquer modo que o app guia você). É ela que permite tocar na tela "
                + "por cima do jogo.\n\n"
                + "MODO ALVO ÚNICO\n"
                + "1. Em Configurações, defina o intervalo entre cliques (ms, s ou min) "
                + "e quando parar.\n"
                + "2. Toque em HABILITAR e abra o jogo.\n"
                + "3. Arraste o alvo para onde quer clicar e toque em Iniciar no painel.\n\n"
                + "MODO MULTI ALVOS\n"
                + "1. Toque em HABILITAR e abra o jogo.\n"
                + "2. No painel flutuante, + Alvo adiciona um alvo; arraste cada um para "
                + "o lugar. - Último remove o último; segurar um alvo também remove.\n"
                + "3. Toque num alvo para configurar: clique ou deslize (de A até o "
                + "marcador B), atraso antes de executar e duração do toque.\n"
                + "4. Iniciar roda a sequência em loop; Parar para na hora. Os alvos "
                + "somem enquanto roda, para não atrapalhar o clique.\n\n"
                + "Suas configurações ficam salvas sozinhas (última sessão). Para guardar "
                + "várias, use o Gerenciador de configurações.",
                15, TEXT));
        darkDialog("Instruções")
                .setView(dialogScroll(form))
                .setPositiveButton("Entendi", null)
                .show();
    }

    // ------------------------------------------------------------------
    // Popup: gerenciador de configurações (macros)
    // ------------------------------------------------------------------

    private void managerDialog() {
        LinearLayout form = new LinearLayout(this);

        form.addView(fieldLabel("Nome da configuração atual:"));
        final EditText nameInput = textInput(state.macroName, "Nome da configuração");
        form.addView(nameInput);

        LinearLayout row1 = row();
        row1.setPadding(0, dp(10), 0, 0);
        Button saveBtn = smallButton("Salvar");
        Button renameBtn = smallButton("Renomear");
        Button deleteBtn = smallButton("Excluir");
        deleteBtn.setLayoutParams(new LinearLayout.LayoutParams(0, dp(46), 1));
        row1.addView(saveBtn);
        row1.addView(renameBtn);
        row1.addView(deleteBtn);
        form.addView(row1);

        LinearLayout row2 = row();
        row2.setPadding(0, dp(8), 0, 0);
        Button exportBtn = smallButton("Exportar arquivo");
        Button importBtn = smallButton("Importar arquivo");
        importBtn.setLayoutParams(new LinearLayout.LayoutParams(0, dp(46), 1));
        row2.addView(exportBtn);
        row2.addView(importBtn);
        form.addView(row2);

        form.addView(fieldLabel("Carregar configuração salva:"));
        final Spinner macroSpinner = new Spinner(this);
        form.addView(macroSpinner);

        final boolean[] loading = {true};
        final Runnable refreshSpinner = () -> {
            loading[0] = true;
            List<String> names = Store.macroNames(this);
            ArrayAdapter<String> adapter = new ArrayAdapter<String>(this,
                    android.R.layout.simple_spinner_item, names) {
                @Override
                public View getView(int position, View convertView, ViewGroup parent) {
                    View v = super.getView(position, convertView, parent);
                    ((TextView) v).setTextColor(TEXT);
                    return v;
                }
            };
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            macroSpinner.setAdapter(adapter);
            int pos = names.indexOf(state.macroName);
            if (pos >= 0) macroSpinner.setSelection(pos);
            loading[0] = false;
        };
        refreshSpinner.run();

        macroSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (loading[0]) return;
                String name = (String) parent.getItemAtPosition(position);
                JSONObject macro = Store.loadMacros(MainActivity.this).optJSONObject(name);
                if (macro != null) {
                    state = Store.stateFromJson(macro);
                    Store.saveLast(MainActivity.this, state);
                    nameInput.setText(state.macroName);
                    syncOverlay();
                    Toast.makeText(MainActivity.this,
                            "Configuração '" + name + "' carregada.", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        saveBtn.setOnClickListener(v -> {
            state.macroName = nameInput.getText().toString().trim();
            if (state.macroName.isEmpty()) {
                Toast.makeText(this, "Digite um nome para a configuração.", Toast.LENGTH_SHORT).show();
                return;
            }
            Store.saveMacro(this, state);
            refreshSpinner.run();
            Toast.makeText(this, "Configuração '" + state.macroName + "' salva.",
                    Toast.LENGTH_SHORT).show();
        });
        renameBtn.setOnClickListener(v ->
                renameMacroDialog(nameInput.getText().toString().trim(), nameInput, refreshSpinner));
        deleteBtn.setOnClickListener(v -> {
            String name = nameInput.getText().toString().trim();
            Store.deleteMacro(this, name);
            refreshSpinner.run();
            Toast.makeText(this, "Configuração '" + name + "' excluída.", Toast.LENGTH_SHORT).show();
        });
        exportBtn.setOnClickListener(v -> {
            state.macroName = nameInput.getText().toString().trim();
            Store.saveLast(this, state);
            exportMacro();
        });
        importBtn.setOnClickListener(v -> importMacro());

        darkDialog("Gerenciador de configurações")
                .setView(dialogScroll(form))
                .setPositiveButton("Fechar", null)
                .show();
    }

    private void renameMacroDialog(String oldName, EditText nameInput, Runnable refreshSpinner) {
        if (oldName.isEmpty() || !Store.loadMacros(this).has(oldName)) {
            Toast.makeText(this, "Selecione uma configuração salva para renomear.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        EditText input = textInput(oldName, "Novo nome");
        input.setSelectAllOnFocus(true);
        darkDialog("Renomear configuração")
                .setView(input)
                .setPositiveButton("Renomear", (d, w) -> {
                    String newName = input.getText().toString().trim();
                    if (Store.renameMacro(this, oldName, newName)) {
                        state.macroName = newName;
                        Store.saveLast(this, state);
                        nameInput.setText(newName);
                        refreshSpinner.run();
                        Toast.makeText(this, "Renomeada para '" + newName + "'.",
                                Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this,
                                "Não deu: nome vazio ou já existe uma com esse nome.",
                                Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void exportMacro() {
        String name = state.macroName.isEmpty() ? "autoclique" : state.macroName;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, name + ".json");
        try {
            startActivityForResult(intent, REQ_EXPORT);
        } catch (Exception e) {
            Toast.makeText(this, "Não foi possível abrir o seletor de arquivos.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void importMacro() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        try {
            startActivityForResult(intent, REQ_IMPORT);
        } catch (Exception e) {
            Toast.makeText(this, "Não foi possível abrir o seletor de arquivos.",
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_EXPORT) {
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                String json = Store.stateToJson(state).toString(2);
                out.write(json.getBytes(StandardCharsets.UTF_8));
                Toast.makeText(this, "Configuração exportada.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Não foi possível exportar.", Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_IMPORT) {
            try (InputStream in = getContentResolver().openInputStream(uri);
                 BufferedReader reader = new BufferedReader(
                         new InputStreamReader(in, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) sb.append(line).append('\n');
                Store.State imported = Store.importJson(this, sb.toString());
                if (imported != null) {
                    state = imported;
                    syncOverlay();
                    Toast.makeText(this, "Configuração '" + state.macroName + "' importada.",
                            Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this,
                            "Arquivo inválido: não é uma configuração do AutoClick by KRUSH.",
                            Toast.LENGTH_LONG).show();
                }
            } catch (Exception e) {
                Toast.makeText(this, "Não foi possível importar.", Toast.LENGTH_LONG).show();
            }
        }
    }

    // ------------------------------------------------------------------
    // Popup: configurações padrão
    // ------------------------------------------------------------------

    private void defaultsDialog() {
        LinearLayout form = new LinearLayout(this);

        form.addView(fieldLabel("Tamanho do alvo:"));
        final Spinner targetSize = spinner(new String[]{"Pequeno", "Médio", "Grande"});
        targetSize.setSelection(state.targetSize);
        form.addView(targetSize);

        form.addView(fieldLabel("Tamanho do painel flutuante:"));
        final Spinner panelSize = spinner(new String[]{"Pequeno", "Médio", "Grande"});
        panelSize.setSelection(state.panelSize);
        form.addView(panelSize);

        form.addView(fieldLabel("Valores padrão para alvo novo:"));
        final Spinner defaultType = spinner(new String[]{"Clique", "Deslize (arrastar de A até B)"});
        defaultType.setSelection(state.defaultType);
        form.addView(defaultType);

        form.addView(fieldLabel("Atraso padrão (segundos):"));
        final EditText defaultDelay = numberInput(trimNumber(state.defaultDelaySeconds), true);
        form.addView(defaultDelay);

        form.addView(fieldLabel("Duração do toque padrão (ms):"));
        final EditText defaultTouch = numberInput(String.valueOf(state.defaultTouchMs), false);
        form.addView(defaultTouch);

        form.addView(fieldLabel("Duração do deslize padrão (ms, mínimo 300):"));
        final EditText defaultSwipe = numberInput(String.valueOf(state.defaultSwipeMs), false);
        form.addView(defaultSwipe);

        darkDialog("Configurações padrão")
                .setView(dialogScroll(form))
                .setPositiveButton("Salvar", (d, w) -> {
                    state.targetSize = targetSize.getSelectedItemPosition();
                    state.panelSize = panelSize.getSelectedItemPosition();
                    state.defaultType = defaultType.getSelectedItemPosition() == Store.TYPE_SWIPE
                            ? Store.TYPE_SWIPE : Store.TYPE_CLICK;
                    try {
                        state.defaultDelaySeconds = Math.max(0,
                                Double.parseDouble(defaultDelay.getText().toString()));
                    } catch (Exception ignored) {
                    }
                    try {
                        state.defaultTouchMs = Math.max(10,
                                Integer.parseInt(defaultTouch.getText().toString()));
                    } catch (Exception ignored) {
                    }
                    try {
                        state.defaultSwipeMs = Math.max(300,
                                Integer.parseInt(defaultSwipe.getText().toString()));
                    } catch (Exception ignored) {
                    }
                    Store.saveLast(this, state);
                    syncOverlay();
                    Toast.makeText(this, "Salvo.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ------------------------------------------------------------------
    // Popup: solução de problemas
    // ------------------------------------------------------------------

    private void troubleshootingDialog() {
        LinearLayout form = new LinearLayout(this);
        form.addView(label(
                "• O painel não aparece: confira se a acessibilidade continua ligada e "
                + "toque em Habilitar de novo. Alguns celulares desligam o serviço quando "
                + "o app sai da lista de recentes; ligue a acessibilidade outra vez.\n\n"
                + "• O clique não chega no jogo: veja se o alvo está exatamente sobre o "
                + "botão do jogo e se o jogo está em primeiro plano. Se o toque for curto "
                + "demais, aumente a duração do toque do alvo (toque nele para configurar).\n\n"
                + "• Parou sozinho: confira a condição de parada nas configurações do modo "
                + "(ciclos ou minutos) e a bateria: deixe o AutoClick by KRUSH como "
                + "\"sem restrições\" nas configurações de bateria do celular.\n\n"
                + "• A tela apagou rodando: ligue \"Manter a tela acesa enquanto roda\" nas "
                + "configurações do modo.\n\n"
                + "• Os alvos ficaram no lugar errado: são posições fixas da tela. Se girar "
                + "o celular ou mudar a resolução, arraste os alvos de novo.\n\n"
                + "• Nada resolveu: desligue e ligue a acessibilidade de novo; se ainda "
                + "assim não funcionar, reinicie o celular.\n\n"
                + "Automação pode violar as regras do jogo e gerar punição na conta. "
                + "Use por sua conta e risco.",
                15, TEXT));
        darkDialog("Solução de problemas")
                .setView(dialogScroll(form))
                .setPositiveButton("Entendi", null)
                .show();
    }

    // ------------------------------------------------------------------
    // Atualização automática via GitHub
    // ------------------------------------------------------------------

    private String currentVersionName() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (info.versionName != null) return info.versionName;
        } catch (Exception ignored) {
        }
        return "1.2.0";
    }

    /** Compara versões "x.y.z": positivo se a > b. */
    private static int compareVersions(String a, String b) {
        String[] pa = a.split("\\.");
        String[] pb = b.split("\\.");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int va = i < pa.length ? parseIntSafe(pa[i]) : 0;
            int vb = i < pb.length ? parseIntSafe(pb[i]) : 0;
            if (va != vb) return va - vb;
        }
        return 0;
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9]", ""));
        } catch (Exception e) {
            return 0;
        }
    }

    private void checkForUpdate(final boolean manual) {
        if (manual) {
            Toast.makeText(this, "Verificando atualização…", Toast.LENGTH_SHORT).show();
        }
        new Thread(() -> {
            String latestVersion = null;
            String notes = "";
            String apkUrl = null;
            boolean ok = false;
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(UPDATE_API).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("User-Agent", "AutoClick-by-KRUSH/" + currentVersionName());
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                if (conn.getResponseCode() == 200) {
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                            conn.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null) sb.append(line);
                    }
                    JSONObject release = new JSONObject(sb.toString());
                    String tag = release.optString("tag_name", "");
                    latestVersion = tag.replaceFirst("^android-", "").replaceFirst("^v", "");
                    notes = release.optString("body", "");
                    JSONArray assets = release.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject asset = assets.optJSONObject(i);
                            if (asset != null && asset.optString("name", "")
                                    .toLowerCase(Locale.US).endsWith(".apk")) {
                                apkUrl = asset.optString("browser_download_url", null);
                                break;
                            }
                        }
                    }
                    ok = !latestVersion.isEmpty();
                }
            } catch (Exception ignored) {
                // Checagem automática falha em silêncio.
            } finally {
                if (conn != null) conn.disconnect();
            }

            final boolean success = ok;
            final String version = latestVersion;
            final String body = notes;
            final String url = apkUrl;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (!success) {
                    if (manual) {
                        Toast.makeText(this,
                                "Não foi possível verificar agora. Confira a internet.",
                                Toast.LENGTH_LONG).show();
                    }
                    return;
                }
                if (compareVersions(version, currentVersionName()) > 0 && url != null) {
                    showUpdateDialog(version, body, url);
                } else if (manual) {
                    Toast.makeText(this, "Você já está na versão mais recente ("
                            + currentVersionName() + ").", Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    private void showUpdateDialog(String version, String notes, final String apkUrl) {
        String summary = notes == null ? "" : notes.trim();
        if (summary.length() > 600) summary = summary.substring(0, 600) + "…";
        LinearLayout form = new LinearLayout(this);
        form.addView(label("Versão atual: " + currentVersionName()
                + "\nNova versão: " + version
                + (summary.isEmpty() ? "" : "\n\n" + summary), 15, TEXT));
        darkDialog("Nova versão " + version + " disponível")
                .setView(dialogScroll(form))
                .setPositiveButton("Atualizar", (d, w) -> downloadUpdate(apkUrl))
                .setNegativeButton("Agora não", null)
                .show();
    }

    private void downloadUpdate(final String apkUrl) {
        downloadCancelled = false;
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(22), dp(14), dp(22), dp(14));
        form.setBackgroundColor(0xFF141414);
        final TextView progressText = label("Baixando atualização… 0%", 15, TEXT);
        form.addView(progressText);
        final ProgressBar bar = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setPadding(0, dp(12), 0, 0);
        form.addView(bar);

        final AlertDialog dialog = darkDialog("Atualizando")
                .setView(form)
                .setCancelable(false)
                .setNegativeButton("Cancelar", (d, w) -> downloadCancelled = true)
                .show();

        new Thread(() -> {
            File outFile = null;
            String error = null;
            HttpURLConnection conn = null;
            try {
                File dir = getExternalFilesDir(null);
                if (dir == null) dir = getCacheDir();
                outFile = new File(dir, "update.apk");
                conn = (HttpURLConnection) new URL(apkUrl).openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(30000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", "AutoClick-by-KRUSH/" + currentVersionName());
                if (conn.getResponseCode() != 200) {
                    throw new Exception("HTTP " + conn.getResponseCode());
                }
                long total = conn.getContentLengthLong();
                long done = 0;
                try (InputStream in = conn.getInputStream();
                     OutputStream out = new FileOutputStream(outFile)) {
                    byte[] buffer = new byte[16384];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        if (downloadCancelled) throw new Exception("cancelado");
                        out.write(buffer, 0, read);
                        done += read;
                        if (total > 0) {
                            final int pct = (int) (done * 100 / total);
                            runOnUiThread(() -> {
                                bar.setProgress(pct);
                                progressText.setText("Baixando atualização… " + pct + "%");
                            });
                        }
                    }
                }
            } catch (Exception e) {
                error = e.getMessage();
                outFile = null;
            } finally {
                if (conn != null) conn.disconnect();
            }

            final File downloaded = outFile;
            final String failure = error;
            runOnUiThread(() -> {
                if (dialog.isShowing()) dialog.dismiss();
                if (isFinishing() || isDestroyed()) return;
                if (downloadCancelled) return;
                if (downloaded == null) {
                    Toast.makeText(this, "Falha ao baixar a atualização"
                            + (failure != null ? " (" + failure + ")" : "")
                            + ". Tente de novo.", Toast.LENGTH_LONG).show();
                    return;
                }
                installUpdate(downloaded);
            });
        }).start();
    }

    private boolean canInstallPackages() {
        return getPackageManager().canRequestPackageInstalls();
    }

    private void installUpdate(File apk) {
        if (!canInstallPackages()) {
            pendingInstallFile = apk;
            LinearLayout form = new LinearLayout(this);
            form.addView(label(
                    "Para instalar a atualização, o Android pede uma liberação única: "
                    + "permitir que o AutoClick by KRUSH instale apps.\n\n"
                    + "Toque em \"Liberar\" e ligue a chave \"Permitir desta fonte\". "
                    + "Ao voltar, a instalação continua sozinha.",
                    15, TEXT));
            darkDialog("Liberar instalação")
                    .setView(dialogScroll(form))
                    .setPositiveButton("Liberar", (d, w) -> {
                        try {
                            Intent intent = new Intent(
                                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + getPackageName()));
                            startActivity(intent);
                        } catch (Exception e) {
                            Toast.makeText(this,
                                    "Abra Configurações > Apps > AutoClick by KRUSH > "
                                    + "Instalar apps desconhecidos e permita.",
                                    Toast.LENGTH_LONG).show();
                        }
                    })
                    .setNegativeButton("Agora não", (d, w) -> pendingInstallFile = null)
                    .show();
            return;
        }
        launchInstaller(apk);
    }

    private void launchInstaller(File apk) {
        try {
            Uri uri = Uri.parse("content://" + ApkProvider.AUTHORITY + "/" + apk.getName());
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Não foi possível abrir o instalador. "
                    + "Baixe a atualização pela página de releases do GitHub.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private String trimNumber(double v) {
        if (v == Math.floor(v)) return String.valueOf((long) v);
        return String.format(Locale.US, "%.2f", v);
    }
}
