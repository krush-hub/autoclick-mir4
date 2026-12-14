package com.krush.autoclique;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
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
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_EXPORT = 1001;
    private static final int REQ_IMPORT = 1002;

    private Store.State state;
    private LinearLayout pointsLayout;
    private TextView statusView;
    private EditText macroNameInput;
    private Spinner macroSpinner;

    private RadioGroup modeGroup;
    private RadioButton modeSingleRadio;
    private RadioButton modeMultiRadio;
    private LinearLayout singleIntervalRow;
    private EditText singleIntervalInput;
    private Spinner singleIntervalUnit;

    private CheckBox speedCheck;
    private EditText cpsInput;
    private CheckBox variationCheck;
    private EditText variationInput;
    private Spinner stopSpinner;
    private EditText stopCyclesInput;
    private EditText stopMinutesInput;
    private CheckBox firstFastCheck;
    private CheckBox keepAwakeCheck;

    private Spinner targetSizeSpinner;
    private Spinner panelSizeSpinner;
    private Spinner defaultTypeSpinner;
    private EditText defaultDelayInput;
    private EditText defaultTouchInput;
    private EditText defaultSwipeInput;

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

    private Spinner spinner(String[] items) {
        Spinner s = new Spinner(this);
        s.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, items));
        return s;
    }

    private CheckBox check(String text) {
        CheckBox c = new CheckBox(this);
        c.setText(text);
        c.setTextColor(Color.WHITE);
        return c;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF10243E);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(24));
        scroll.addView(root);

        root.addView(label("AutoClick by KRUSH", 22, 0xFF2FD8C8));
        root.addView(label("1. Ative a acessibilidade do AutoClick by KRUSH (botão abaixo).\n"
                + "2. Mostre os controles flutuantes e abra o MIR4.\n"
                + "3. Toque em + Alvo e arraste o alvo para onde quer clicar.\n"
                + "4. Toque num alvo para configurar ele (clique ou deslize, atrasos).\n"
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
                Toast.makeText(this, "Ative a acessibilidade do AutoClick by KRUSH primeiro.", Toast.LENGTH_LONG).show();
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

        // ---------- Modo ----------
        root.addView(label("Modo de uso", 16, 0xFF2FD8C8));
        modeGroup = new RadioGroup(this);
        modeGroup.setOrientation(LinearLayout.HORIZONTAL);
        modeMultiRadio = new RadioButton(this);
        modeMultiRadio.setText("Multi alvos");
        modeMultiRadio.setTextColor(Color.WHITE);
        modeSingleRadio = new RadioButton(this);
        modeSingleRadio.setText("Alvo único");
        modeSingleRadio.setTextColor(Color.WHITE);
        modeGroup.addView(modeMultiRadio);
        modeGroup.addView(modeSingleRadio);
        modeGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (loading) return;
            state.mode = checkedId == modeSingleRadio.getId()
                    ? Store.MODE_SINGLE : Store.MODE_MULTI;
            Store.saveLast(this, state);
            updateModeVisibility();
            refreshPoints();
            syncOverlay();
        });
        root.addView(modeGroup);

        root.addView(label("Intervalo entre cliques (modo alvo único):", 14, Color.WHITE));
        singleIntervalRow = row();
        singleIntervalInput = numberInput("1", true);
        singleIntervalInput.setLayoutParams(new LinearLayout.LayoutParams(dp(110),
                LinearLayout.LayoutParams.WRAP_CONTENT));
        singleIntervalRow.addView(singleIntervalInput);
        singleIntervalUnit = spinner(new String[]{"ms", "s", "min"});
        singleIntervalRow.addView(singleIntervalUnit);
        root.addView(singleIntervalRow);

        // ---------- Macros ----------
        root.addView(label("Macro (configuração salva)", 16, 0xFF2FD8C8));
        macroNameInput = new EditText(this);
        macroNameInput.setTextColor(Color.WHITE);
        macroNameInput.setHint("Nome da macro");
        macroNameInput.setHintTextColor(0xFF8AA5C4);
        root.addView(macroNameInput);

        LinearLayout macroRow = row();
        Button saveMacroBtn = button("Salvar");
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
        Button renameMacroBtn = button("Renomear");
        renameMacroBtn.setOnClickListener(v -> renameMacroDialog());
        macroRow.addView(renameMacroBtn);
        Button deleteMacroBtn = button("Excluir");
        deleteMacroBtn.setOnClickListener(v -> {
            String name = macroNameInput.getText().toString().trim();
            Store.deleteMacro(this, name);
            refreshMacroSpinner();
            Toast.makeText(this, "Macro '" + name + "' excluída.", Toast.LENGTH_SHORT).show();
        });
        macroRow.addView(deleteMacroBtn);
        root.addView(macroRow);

        LinearLayout macroRow2 = row();
        Button exportBtn = button("Exportar para arquivo");
        exportBtn.setOnClickListener(v -> exportMacro());
        macroRow2.addView(exportBtn);
        Button importBtn = button("Importar de arquivo");
        importBtn.setOnClickListener(v -> importMacro());
        macroRow2.addView(importBtn);
        root.addView(macroRow2);

        root.addView(label("Carregar macro salva:", 14, Color.WHITE));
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
                    syncOverlay();
                    Toast.makeText(MainActivity.this, "Macro '" + name + "' carregada.", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        root.addView(macroSpinner);

        // ---------- Alvos ----------
        root.addView(label("Alvos (toque em Configurar para ajustar cada um)", 16, 0xFF2FD8C8));
        pointsLayout = new LinearLayout(this);
        pointsLayout.setOrientation(LinearLayout.VERTICAL);
        root.addView(pointsLayout);

        Button addPointBtn = button("Adicionar alvo no centro da tela");
        addPointBtn.setOnClickListener(v -> {
            saveFromUi();
            if (state.mode == Store.MODE_SINGLE && !state.points.isEmpty()) {
                Toast.makeText(this, "Modo alvo único: já existe um alvo.", Toast.LENGTH_SHORT).show();
                return;
            }
            int w = getResources().getDisplayMetrics().widthPixels;
            int h = getResources().getDisplayMetrics().heightPixels;
            state.points.add(Store.newPoint(state, w / 2, h / 2));
            Store.saveLast(this, state);
            refreshPoints();
            syncOverlay();
        });
        root.addView(addPointBtn);

        // ---------- Opcoes ----------
        root.addView(label("Opções", 16, 0xFF2FD8C8));

        speedCheck = check("Modo speed (cliques por segundo, ignora os atrasos)");
        root.addView(speedCheck);
        root.addView(label("Cliques por segundo (1 a 30):", 14, Color.WHITE));
        cpsInput = numberInput("10", false);
        root.addView(cpsInput);

        variationCheck = check("Variação aleatória do intervalo (só o tempo, nunca o lugar do clique)");
        root.addView(variationCheck);
        root.addView(label("Variação +/- (segundos):", 14, Color.WHITE));
        variationInput = numberInput("0", true);
        root.addView(variationInput);

        root.addView(label("Quando parar:", 14, Color.WHITE));
        stopSpinner = spinner(new String[]{
                "Rodar sem parar",
                "Parar após N ciclos (voltas completas)",
                "Parar após X minutos"});
        root.addView(stopSpinner);
        root.addView(label("Ciclos (para a opção de ciclos):", 14, Color.WHITE));
        stopCyclesInput = numberInput("0", false);
        root.addView(stopCyclesInput);
        root.addView(label("Minutos (para a opção de tempo):", 14, Color.WHITE));
        stopMinutesInput = numberInput("0", true);
        root.addView(stopMinutesInput);

        firstFastCheck = check("Primeiro clique em 3s (tempo para voltar ao jogo)");
        root.addView(firstFastCheck);
        keepAwakeCheck = check("Manter a tela acesa enquanto roda");
        root.addView(keepAwakeCheck);

        // ---------- Ajustes ----------
        root.addView(label("Ajustes", 16, 0xFF2FD8C8));
        root.addView(label("Tamanho do alvo:", 14, Color.WHITE));
        targetSizeSpinner = spinner(new String[]{"Pequeno", "Médio", "Grande"});
        root.addView(targetSizeSpinner);
        root.addView(label("Tamanho do painel flutuante:", 14, Color.WHITE));
        panelSizeSpinner = spinner(new String[]{"Pequeno", "Médio", "Grande"});
        root.addView(panelSizeSpinner);

        root.addView(label("Valores padrão para alvo novo:", 14, Color.WHITE));
        defaultTypeSpinner = spinner(new String[]{"Clique", "Deslize (arrastar de A até B)"});
        root.addView(defaultTypeSpinner);
        root.addView(label("Atraso padrão (segundos):", 14, Color.WHITE));
        defaultDelayInput = numberInput("5", true);
        root.addView(defaultDelayInput);
        root.addView(label("Duração do toque padrão (ms):", 14, Color.WHITE));
        defaultTouchInput = numberInput("60", false);
        root.addView(defaultTouchInput);
        root.addView(label("Duração do deslize padrão (ms, mínimo 300):", 14, Color.WHITE));
        defaultSwipeInput = numberInput("400", false);
        root.addView(defaultSwipeInput);

        Button saveBtn = button("Salvar opções e ajustes");
        saveBtn.setOnClickListener(v -> {
            saveFromUi();
            syncOverlay();
            Toast.makeText(this, "Salvo.", Toast.LENGTH_SHORT).show();
        });
        root.addView(saveBtn);

        // ---------- Tutorial ----------
        root.addView(label("Tutorial: ativar a acessibilidade", 16, 0xFF2FD8C8));
        root.addView(label(
                "É a acessibilidade que permite ao AutoClick by KRUSH tocar na tela por você, "
                + "por cima do jogo. Sem ela, o app não consegue clicar.\n\n"
                + "1. Toque no botão \"Ativar acessibilidade\" aqui em cima.\n"
                + "2. Na lista que abrir, procure \"AutoClick by KRUSH\" (pode estar dentro de "
                + "\"Apps instalados\" ou \"Serviços instalados\", dependendo do celular).\n"
                + "3. Toque nele e ligue a chave. Se o Android mostrar um aviso explicando "
                + "o que o serviço pode fazer, confirme em \"Permitir\".\n"
                + "4. Volte para este app: a mensagem no topo vai dizer que está ativada.\n"
                + "5. Toque em \"Mostrar controles flutuantes\", abra o MIR4 e monte os alvos "
                + "com o botão + Alvo do painel.\n\n"
                + "Se a chave estiver travada com o aviso de \"configuração restrita\", abra "
                + "Configurações > Apps > AutoClick by KRUSH, toque nos três pontinhos no canto "
                + "superior e escolha \"Permitir configurações restritas\". Depois volte e "
                + "ligue a acessibilidade.", 14, Color.WHITE));

        // ---------- Solucao de problemas ----------
        root.addView(label("Solução de problemas", 16, 0xFF2FD8C8));
        root.addView(label(
                "• O painel não aparece: confira se a acessibilidade continua ligada e toque "
                + "de novo em \"Mostrar controles flutuantes\". Alguns celulares desligam o "
                + "serviço quando o app é fechado da lista de recentes; nesse caso, ligue a "
                + "acessibilidade outra vez.\n\n"
                + "• O clique não chega no jogo: veja se o alvo está exatamente sobre o botão "
                + "do jogo e se o jogo está em primeiro plano. Se o toque for curto demais "
                + "para o jogo registrar, aumente a duração do toque do alvo (toque no alvo "
                + "para configurar).\n\n"
                + "• Parou sozinho: confira a condição de parada nas Opções (ciclos ou "
                + "minutos) e se a bateria do celular não está encerrando o app em segundo "
                + "plano. Nas configurações de bateria do celular, deixe o AutoClick by KRUSH como "
                + "\"sem restrições\" se isso acontecer.\n\n"
                + "• A tela apagou rodando: ligue \"Manter a tela acesa enquanto roda\" nas Opções.\n\n"
                + "• Os alvos ficaram no lugar errado: eles são posições fixas da tela. Se "
                + "girar o celular ou mudar a resolução, arraste os alvos de novo.\n\n"
                + "• Nada resolveu: desligue e ligue a acessibilidade do AutoClick by KRUSH de novo; "
                + "se ainda assim não funcionar, reinicie o celular.", 14, Color.WHITE));

        root.addView(label("Automação pode violar as regras do jogo e gerar punição na conta. Use por sua conta e risco.", 12, 0xFF8AA5C4));

        setContentView(scroll);
    }

    private void syncOverlay() {
        if (ClickService.instance != null && ClickService.instance.isOverlayShowing()) {
            ClickService.instance.showOverlay();
        }
    }

    private void updateModeVisibility() {
        singleIntervalRow.setVisibility(
                state.mode == Store.MODE_SINGLE ? View.VISIBLE : View.GONE);
    }

    // ---------- Renomear / exportar / importar ----------

    private void renameMacroDialog() {
        String oldName = macroNameInput.getText().toString().trim();
        if (oldName.isEmpty() || !Store.loadMacros(this).has(oldName)) {
            Toast.makeText(this, "Selecione uma macro salva para renomear.", Toast.LENGTH_LONG).show();
            return;
        }
        EditText input = new EditText(this);
        input.setText(oldName);
        input.setSelectAllOnFocus(true);
        new AlertDialog.Builder(this)
                .setTitle("Renomear macro")
                .setView(input)
                .setPositiveButton("Renomear", (d, w) -> {
                    String newName = input.getText().toString().trim();
                    if (Store.renameMacro(this, oldName, newName)) {
                        state.macroName = newName;
                        Store.saveLast(this, state);
                        refreshAll();
                        Toast.makeText(this, "Macro renomeada para '" + newName + "'.", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "Não deu: nome vazio ou já existe uma macro com esse nome.", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void exportMacro() {
        saveFromUi();
        String name = state.macroName.isEmpty() ? "autoclique" : state.macroName;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, name + ".json");
        try {
            startActivityForResult(intent, REQ_EXPORT);
        } catch (Exception e) {
            Toast.makeText(this, "Não foi possível abrir o seletor de arquivos.", Toast.LENGTH_LONG).show();
        }
    }

    private void importMacro() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        try {
            startActivityForResult(intent, REQ_IMPORT);
        } catch (Exception e) {
            Toast.makeText(this, "Não foi possível abrir o seletor de arquivos.", Toast.LENGTH_LONG).show();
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
                    refreshAll();
                    syncOverlay();
                    Toast.makeText(this, "Configuração '" + state.macroName + "' importada.", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, "Arquivo inválido: não é uma configuração do AutoClick by KRUSH.", Toast.LENGTH_LONG).show();
                }
            } catch (Exception e) {
                Toast.makeText(this, "Não foi possível importar.", Toast.LENGTH_LONG).show();
            }
        }
    }

    // ---------- Configurar um alvo pela lista ----------

    private void pointConfigDialog(final int index) {
        if (index < 0 || index >= state.points.size()) return;
        final Store.Point p = state.points.get(index);

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(8));

        form.addView(label("Tipo de ação:", 14, Color.BLACK));
        final Spinner typeSpinner = spinner(new String[]{"Clique", "Deslize (arrastar de A até B)"});
        typeSpinner.setSelection(p.type);
        form.addView(typeSpinner);

        form.addView(label("Atraso antes de executar:", 14, Color.BLACK));
        LinearLayout delayRow = row();
        boolean delayInMs = p.waitSeconds < 1;
        final EditText delayInput = numberInput(
                delayInMs ? String.valueOf((long) (p.waitSeconds * 1000))
                        : trimNumber(p.waitSeconds), true);
        delayInput.setTextColor(Color.BLACK);
        delayInput.setLayoutParams(new LinearLayout.LayoutParams(dp(110),
                LinearLayout.LayoutParams.WRAP_CONTENT));
        delayRow.addView(delayInput);
        final Spinner delayUnit = spinner(new String[]{"ms", "s"});
        delayUnit.setSelection(delayInMs ? 0 : 1);
        delayRow.addView(delayUnit);
        form.addView(delayRow);

        form.addView(label("Duração do toque (ms):", 14, Color.BLACK));
        final EditText touchInput = numberInput(String.valueOf(p.touchMs), false);
        touchInput.setTextColor(Color.BLACK);
        form.addView(touchInput);

        form.addView(label("Duração do deslize (ms, mínimo 300):", 14, Color.BLACK));
        final EditText swipeInput = numberInput(String.valueOf(p.swipeMs), false);
        swipeInput.setTextColor(Color.BLACK);
        form.addView(swipeInput);

        form.addView(label("No deslize, o alvo numerado é o começo (A) e o marcador B amarelo, "
                + "no painel flutuante, é o fim. Arraste os dois para onde quiser.", 12, Color.DKGRAY));

        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);

        new AlertDialog.Builder(this)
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
                    refreshPoints();
                    syncOverlay();
                })
                .setNeutralButton("Excluir alvo", (d, w) -> {
                    state.points.remove(index);
                    Store.saveLast(this, state);
                    refreshPoints();
                    syncOverlay();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ---------- Atualizacao da tela ----------

    private boolean accessibilityEnabled() {
        String enabled = Settings.Secure.getString(
                getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return enabled != null && enabled.contains(getPackageName());
    }

    private void refreshAll() {
        loading = true;
        statusView.setText(accessibilityEnabled()
                ? "Acessibilidade ativada. Pronto para mostrar os controles."
                : "Acessibilidade ainda não ativada: toque no botão abaixo e ligue o AutoClick by KRUSH.");
        macroNameInput.setText(state.macroName);
        modeGroup.check(state.mode == Store.MODE_SINGLE
                ? modeSingleRadio.getId() : modeMultiRadio.getId());
        singleIntervalInput.setText(trimNumber(state.singleInterval));
        singleIntervalUnit.setSelection(state.singleIntervalUnit);
        updateModeVisibility();
        speedCheck.setChecked(state.speed);
        cpsInput.setText(String.valueOf(state.cps));
        variationCheck.setChecked(state.variationEnabled);
        variationInput.setText(trimNumber(state.variation));
        stopSpinner.setSelection(state.stopMode);
        stopCyclesInput.setText(String.valueOf(state.stopCycles));
        stopMinutesInput.setText(trimNumber(state.stopMinutes));
        firstFastCheck.setChecked(state.firstFast);
        keepAwakeCheck.setChecked(state.keepAwake);
        targetSizeSpinner.setSelection(state.targetSize);
        panelSizeSpinner.setSelection(state.panelSize);
        defaultTypeSpinner.setSelection(state.defaultType);
        defaultDelayInput.setText(trimNumber(state.defaultDelaySeconds));
        defaultTouchInput.setText(String.valueOf(state.defaultTouchMs));
        defaultSwipeInput.setText(String.valueOf(state.defaultSwipeMs));
        refreshPoints();
        refreshMacroSpinner();
        loading = false;
    }

    private String trimNumber(double v) {
        if (v == Math.floor(v)) return String.valueOf((long) v);
        return String.format(Locale.US, "%.2f", v);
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
            pointsLayout.addView(label("Nenhum alvo ainda. Use os controles flutuantes sobre o jogo, ou o botão abaixo.", 14, Color.WHITE));
            return;
        }
        int count = state.mode == Store.MODE_SINGLE
                ? Math.min(1, state.points.size())
                : state.points.size();
        for (int i = 0; i < count; i++) {
            final int index = i;
            Store.Point p = state.points.get(i);
            LinearLayout row = row();

            TextView info = new TextView(this);
            String tipo = p.type == Store.TYPE_SWIPE ? "deslize" : "clique";
            String atraso = p.waitSeconds < 1
                    ? (long) (p.waitSeconds * 1000) + "ms"
                    : trimNumber(p.waitSeconds) + "s";
            info.setText((i + 1) + ". " + tipo + " X=" + p.x + " Y=" + p.y
                    + (p.type == Store.TYPE_SWIPE ? " até X=" + p.endX + " Y=" + p.endY : "")
                    + "  atraso " + atraso);
            info.setTextColor(Color.WHITE);
            info.setTextSize(14);
            info.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            row.addView(info);

            Button configBtn = button("Configurar");
            configBtn.setOnClickListener(v -> pointConfigDialog(index));
            row.addView(configBtn);

            Button removeBtn = button("Remover");
            removeBtn.setOnClickListener(v -> {
                saveFromUi();
                state.points.remove(index);
                Store.saveLast(this, state);
                refreshPoints();
                syncOverlay();
            });
            row.addView(removeBtn);
            pointsLayout.addView(row);
        }
        if (state.mode == Store.MODE_SINGLE && state.points.size() > 1) {
            pointsLayout.addView(label("Modo alvo único usa só o alvo 1; os outros ficam guardados para o modo multi alvos.", 12, 0xFF8AA5C4));
        }
    }

    private void saveFromUi() {
        state.macroName = macroNameInput.getText().toString().trim();
        state.mode = modeGroup.getCheckedRadioButtonId() == modeSingleRadio.getId()
                ? Store.MODE_SINGLE : Store.MODE_MULTI;
        try {
            state.singleInterval = Math.max(0,
                    Double.parseDouble(singleIntervalInput.getText().toString()));
        } catch (Exception ignored) {
        }
        state.singleIntervalUnit = singleIntervalUnit.getSelectedItemPosition();
        state.speed = speedCheck.isChecked();
        try {
            state.cps = Math.max(1, Math.min(30, Integer.parseInt(cpsInput.getText().toString())));
        } catch (Exception ignored) {
        }
        state.variationEnabled = variationCheck.isChecked();
        try {
            state.variation = Math.max(0, Double.parseDouble(variationInput.getText().toString()));
        } catch (Exception ignored) {
        }
        state.stopMode = stopSpinner.getSelectedItemPosition();
        try {
            state.stopCycles = Math.max(0, Integer.parseInt(stopCyclesInput.getText().toString()));
        } catch (Exception ignored) {
        }
        try {
            state.stopMinutes = Math.max(0, Double.parseDouble(stopMinutesInput.getText().toString()));
        } catch (Exception ignored) {
        }
        state.repeats = state.stopMode == Store.STOP_CYCLES ? state.stopCycles : 0;
        state.firstFast = firstFastCheck.isChecked();
        state.keepAwake = keepAwakeCheck.isChecked();
        state.targetSize = targetSizeSpinner.getSelectedItemPosition();
        state.panelSize = panelSizeSpinner.getSelectedItemPosition();
        state.defaultType = defaultTypeSpinner.getSelectedItemPosition() == Store.TYPE_SWIPE
                ? Store.TYPE_SWIPE : Store.TYPE_CLICK;
        try {
            state.defaultDelaySeconds = Math.max(0,
                    Double.parseDouble(defaultDelayInput.getText().toString()));
        } catch (Exception ignored) {
        }
        try {
            state.defaultTouchMs = Math.max(10, Integer.parseInt(defaultTouchInput.getText().toString()));
        } catch (Exception ignored) {
        }
        try {
            state.defaultSwipeMs = Math.max(300, Integer.parseInt(defaultSwipeInput.getText().toString()));
        } catch (Exception ignored) {
        }
        Store.saveLast(this, state);
    }
}
