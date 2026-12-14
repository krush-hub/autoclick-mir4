package com.krush.autoclique;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private Store.State state;
    private LinearLayout pointsLayout;
    private TextView statusView;
    private EditText macroNameInput;
    private Spinner macroSpinner;
    private CheckBox speedCheck;
    private EditText cpsInput;
    private EditText variationInput;
    private EditText repeatsInput;
    private CheckBox firstFastCheck;
    private boolean loading = false;

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        state = Store.loadLast(this);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        state = Store.loadLast(this);
        refreshAll();
    }

    private TextView label(String text, float size, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, dp(10), 0, dp(4));
        return t;
    }

    private Button button(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        return b;
    }

    private EditText numberInput(String value, boolean decimal) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setTextColor(Color.WHITE);
        e.setInputType(InputType.TYPE_CLASS_NUMBER
                | (decimal ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        e.setSelectAllOnFocus(true);
        return e;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF10243E);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(24));
        scroll.addView(root);

        TextView title = label("AutoClique MIR4 by KRUSH", 22, 0xFF2FD8C8);
        root.addView(title);
        root.addView(label("1. Ative a acessibilidade do AutoClique (botão abaixo).\n"
                + "2. Mostre os controles flutuantes e abra o MIR4.\n"
                + "3. Toque em + Ponto e arraste o alvo para onde quer clicar.\n"
                + "4. Ajuste os tempos aqui, ou ligue o modo speed.\n"
                + "5. No painel flutuante, toque em Iniciar. Parar para na hora.", 14, Color.WHITE));

        statusView = label("", 14, 0xFFFFD166);
        root.addView(statusView);

        Button accessibilityBtn = button("Ativar acessibilidade");
        accessibilityBtn.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        root.addView(accessibilityBtn);

        Button overlayBtn = button("Mostrar / esconder controles flutuantes");
        overlayBtn.setOnClickListener(v -> {
            if (ClickService.instance == null) {
                Toast.makeText(this, "Ative a acessibilidade do AutoClique primeiro.", Toast.LENGTH_LONG).show();
                return;
            }
            if (ClickService.instance.isOverlayShowing()) {
                ClickService.instance.hideOverlay();
            } else {
                saveFromUi();
                ClickService.instance.showOverlay();
                Toast.makeText(this, "Controles na tela. Agora abra o MIR4.", Toast.LENGTH_LONG).show();
            }
        });
        root.addView(overlayBtn);

        root.addView(label("Macro (configuração salva)", 16, 0xFF2FD8C8));
        macroNameInput = new EditText(this);
        macroNameInput.setTextColor(Color.WHITE);
        macroNameInput.setHint("Nome da macro");
        macroNameInput.setHintTextColor(0xFF8AA5C4);
        root.addView(macroNameInput);

        LinearLayout macroRow = new LinearLayout(this);
        macroRow.setOrientation(LinearLayout.HORIZONTAL);
        Button saveMacroBtn = button("Salvar macro");
        saveMacroBtn.setOnClickListener(v -> {
            saveFromUi();
            if (state.macroName.isEmpty()) {
                Toast.makeText(this, "Digite um nome para a macro.", Toast.LENGTH_SHORT).show();
                return;
            }
            Store.saveMacro(this, state);
            refreshMacroSpinner();
            Toast.makeText(this, "Macro '" + state.macroName + "' salva.", Toast.LENGTH_SHORT).show();
        });
        macroRow.addView(saveMacroBtn);
        Button deleteMacroBtn = button("Excluir macro");
        deleteMacroBtn.setOnClickListener(v -> {
            String name = macroNameInput.getText().toString().trim();
            Store.deleteMacro(this, name);
            refreshMacroSpinner();
            Toast.makeText(this, "Macro '" + name + "' excluída.", Toast.LENGTH_SHORT).show();
        });
        macroRow.addView(deleteMacroBtn);
        root.addView(macroRow);

        macroSpinner = new Spinner(this);
        macroSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (loading) return;
                String name = (String) parent.getItemAtPosition(position);
                JSONObject macros = Store.loadMacros(MainActivity.this);
                JSONObject macro = macros.optJSONObject(name);
                if (macro != null) {
                    state = Store.stateFromJson(macro);
                    Store.saveLast(MainActivity.this, state);
                    refreshAll();
                    Toast.makeText(MainActivity.this, "Macro '" + name + "' carregada.", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        root.addView(macroSpinner);

        root.addView(label("Pontos da sequência (tempo de espera antes de cada clique)", 16, 0xFF2FD8C8));
        pointsLayout = new LinearLayout(this);
        pointsLayout.setOrientation(LinearLayout.VERTICAL);
        root.addView(pointsLayout);

        Button addPointBtn = button("Adicionar ponto no centro da tela");
        addPointBtn.setOnClickListener(v -> {
            saveFromUi();
            int w = getResources().getDisplayMetrics().widthPixels;
            int h = getResources().getDisplayMetrics().heightPixels;
            double wait = state.points.isEmpty() ? 5
                    : state.points.get(state.points.size() - 1).waitSeconds;
            state.points.add(new Store.Point(w / 2, h / 2, wait));
            Store.saveLast(this, state);
            refreshPoints();
            if (ClickService.instance != null && ClickService.instance.isOverlayShowing()) {
                ClickService.instance.showOverlay();
            }
        });
        root.addView(addPointBtn);

        root.addView(label("Opções", 16, 0xFF2FD8C8));

        speedCheck = new CheckBox(this);
        speedCheck.setText("Modo speed (cliques por segundo, ignora os tempos)");
        speedCheck.setTextColor(Color.WHITE);
        root.addView(speedCheck);

        root.addView(label("Cliques por segundo (1 a 30):", 14, Color.WHITE));
        cpsInput = numberInput("10", false);
        root.addView(cpsInput);

        root.addView(label("Variação aleatória +/- (segundos):", 14, Color.WHITE));
        variationInput = numberInput("0", true);
        root.addView(variationInput);

        root.addView(label("Repetir a sequência (0 = sem parar):", 14, Color.WHITE));
        repeatsInput = numberInput("0", false);
        root.addView(repeatsInput);

        firstFastCheck = new CheckBox(this);
        firstFastCheck.setText("Primeiro clique em 3s (tempo para voltar ao jogo)");
        firstFastCheck.setTextColor(Color.WHITE);
        root.addView(firstFastCheck);

        Button saveBtn = button("Salvar opções");
        saveBtn.setOnClickListener(v -> {
            saveFromUi();
            Toast.makeText(this, "Opções salvas.", Toast.LENGTH_SHORT).show();
        });
        root.addView(saveBtn);

        root.addView(label("Automação pode violar as regras do jogo e gerar punição na conta. Use por sua conta e risco.", 12, 0xFF8AA5C4));

        setContentView(scroll);
    }

    private boolean accessibilityEnabled() {
        String enabled = Settings.Secure.getString(
                getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return enabled != null && enabled.contains(getPackageName());
    }

    private void refreshAll() {
        loading = true;
        statusView.setText(accessibilityEnabled()
                ? "Acessibilidade ativada. Pronto para mostrar os controles."
                : "Acessibilidade ainda não ativada: toque no botão abaixo e ligue o AutoClique MIR4.");
        macroNameInput.setText(state.macroName);
        speedCheck.setChecked(state.speed);
        cpsInput.setText(String.valueOf(state.cps));
        variationInput.setText(trimNumber(state.variation));
        repeatsInput.setText(String.valueOf(state.repeats));
        firstFastCheck.setChecked(state.firstFast);
        refreshPoints();
        refreshMacroSpinner();
        loading = false;
    }

    private String trimNumber(double v) {
        if (v == Math.floor(v)) return String.valueOf((int) v);
        return String.format(Locale.US, "%.1f", v);
    }

    private void refreshMacroSpinner() {
        List<String> names = Store.macroNames(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, names);
        macroSpinner.setAdapter(adapter);
        int pos = names.indexOf(state.macroName);
        if (pos >= 0) macroSpinner.setSelection(pos);
    }

    private void refreshPoints() {
        pointsLayout.removeAllViews();
        if (state.points.isEmpty()) {
            pointsLayout.addView(label("Nenhum ponto ainda. Use os controles flutuantes sobre o jogo, ou o botão abaixo.", 14, Color.WHITE));
            return;
        }
        for (int i = 0; i < state.points.size(); i++) {
            final int index = i;
            Store.Point p = state.points.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            TextView info = new TextView(this);
            info.setText((i + 1) + ". X=" + p.x + " Y=" + p.y + "  espera");
            info.setTextColor(Color.WHITE);
            info.setTextSize(14);
            row.addView(info);

            EditText waitInput = numberInput(trimNumber(p.waitSeconds), true);
            waitInput.setLayoutParams(new LinearLayout.LayoutParams(dp(70),
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            waitInput.setOnFocusChangeListener((v, hasFocus) -> {
                if (!hasFocus) {
                    try {
                        state.points.get(index).waitSeconds =
                                Math.max(0.2, Double.parseDouble(waitInput.getText().toString()));
                        Store.saveLast(this, state);
                    } catch (Exception ignored) {
                    }
                }
            });
            row.addView(waitInput);

            TextView sec = new TextView(this);
            sec.setText("s");
            sec.setTextColor(Color.WHITE);
            row.addView(sec);

            Button removeBtn = button("Remover");
            removeBtn.setOnClickListener(v -> {
                saveFromUi();
                state.points.remove(index);
                Store.saveLast(this, state);
                refreshPoints();
                if (ClickService.instance != null && ClickService.instance.isOverlayShowing()) {
                    ClickService.instance.showOverlay();
                }
            });
            row.addView(removeBtn);
            pointsLayout.addView(row);
        }
    }

    private void saveFromUi() {
        state.macroName = macroNameInput.getText().toString().trim();
        state.speed = speedCheck.isChecked();
        try {
            state.cps = Math.max(1, Math.min(30, Integer.parseInt(cpsInput.getText().toString())));
        } catch (Exception ignored) {
        }
        try {
            state.variation = Math.max(0, Double.parseDouble(variationInput.getText().toString()));
        } catch (Exception ignored) {
        }
        try {
            state.repeats = Math.max(0, Integer.parseInt(repeatsInput.getText().toString()));
        } catch (Exception ignored) {
        }
        state.firstFast = firstFastCheck.isChecked();
        Store.saveLast(this, state);
    }
}
