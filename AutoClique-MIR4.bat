<# :
@echo off
set "AUTOCLIQUE_FILE=%~f0"
net session >nul 2>&1
if %errorlevel% neq 0 (
  powershell -NoProfile -WindowStyle Hidden -Command "Start-Process -FilePath $env:AUTOCLIQUE_FILE -Verb RunAs -WindowStyle Hidden"
  exit /b
)
start "" powershell -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -Command "Invoke-Expression (Get-Content -LiteralPath $env:AUTOCLIQUE_FILE -Raw)"
exit /b
#>

# AutoClique MIR4 by KRUSH - arquivo unico, sem instalar nada, sem janela de CMD.
# F8 adiciona ponto | F9 inicia a contagem | F10 para | F7 testa o ponto selecionado
# Macros: salve configuracoes prontas (pontos + tempos + opcoes) e selecione na lista.
# Ao fechar e abrir de novo, a ultima sessao volta exatamente como estava.

Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing

Add-Type @"
using System;
using System.Runtime.InteropServices;
public static class AutoClickNative {
    [DllImport("user32.dll")]
    public static extern short GetAsyncKeyState(int vKey);

    [DllImport("kernel32.dll")]
    public static extern IntPtr GetConsoleWindow();

    [DllImport("user32.dll")]
    public static extern bool ShowWindow(IntPtr hWnd, int nCmdShow);

    [StructLayout(LayoutKind.Sequential)]
    public struct POINT {
        public int x;
        public int y;
    }

    [DllImport("user32.dll")]
    public static extern IntPtr WindowFromPoint(POINT point);

    [DllImport("user32.dll")]
    public static extern IntPtr GetAncestor(IntPtr hWnd, uint gaFlags);

    [DllImport("user32.dll")]
    public static extern bool SetForegroundWindow(IntPtr hWnd);

    [DllImport("user32.dll")]
    public static extern IntPtr GetForegroundWindow();

    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    public static extern int GetWindowText(IntPtr hWnd, System.Text.StringBuilder text, int count);

    [StructLayout(LayoutKind.Sequential)]
    public struct MOUSEINPUT {
        public int dx;
        public int dy;
        public uint mouseData;
        public uint dwFlags;
        public uint time;
        public IntPtr dwExtraInfo;
    }

    [StructLayout(LayoutKind.Sequential)]
    public struct KEYBDINPUT {
        public ushort wVk;
        public ushort wScan;
        public uint dwFlags;
        public uint time;
        public IntPtr dwExtraInfo;
    }

    [StructLayout(LayoutKind.Explicit, Size = 40)]
    public struct INPUT {
        [FieldOffset(0)] public uint type;
        [FieldOffset(8)] public MOUSEINPUT mi;
        [FieldOffset(8)] public KEYBDINPUT ki;
    }

    [DllImport("user32.dll", SetLastError = true)]
    public static extern uint SendInput(uint nInputs, INPUT[] pInputs, int cbSize);

    public static void SendMouse(uint flags) {
        INPUT[] inputs = new INPUT[1];
        inputs[0].type = 0; // INPUT_MOUSE
        inputs[0].mi.dwFlags = flags;
        SendInput(1, inputs, Marshal.SizeOf(typeof(INPUT)));
    }

    public static uint SendKey(ushort vk, ushort scan, bool extended, bool keyUp) {
        // Tecla virtual pura (sem scan code): com KEYEVENTF_SCANCODE
        // o MIR4 ignorava o ESC, entao o envio vai pelo codigo virtual.
        INPUT[] inputs = new INPUT[1];
        inputs[0].type = 1; // INPUT_KEYBOARD
        inputs[0].ki.wVk = vk;
        inputs[0].ki.wScan = 0;
        uint flags = 0;
        if (extended) flags |= 0x0001; // KEYEVENTF_EXTENDEDKEY
        if (keyUp) flags |= 0x0002; // KEYEVENTF_KEYUP
        inputs[0].ki.dwFlags = flags;
        return SendInput(1, inputs, Marshal.SizeOf(typeof(INPUT)));
    }

    public static uint SendKeyScan(ushort scan, bool extended, bool keyUp) {
        INPUT[] inputs = new INPUT[1];
        inputs[0].type = 1; // INPUT_KEYBOARD
        inputs[0].ki.wVk = 0;
        inputs[0].ki.wScan = scan;
        uint flags = 0x0008; // KEYEVENTF_SCANCODE
        if (extended) flags |= 0x0001;
        if (keyUp) flags |= 0x0002;
        inputs[0].ki.dwFlags = flags;
        return SendInput(1, inputs, Marshal.SizeOf(typeof(INPUT)));
    }

    [DllImport("user32.dll")]
    public static extern void keybd_event(byte bVk, byte bScan, uint dwFlags, UIntPtr dwExtraInfo);

    [DllImport("user32.dll")]
    public static extern bool PostMessage(IntPtr hWnd, uint msg, IntPtr wParam, IntPtr lParam);

    [DllImport("user32.dll")]
    public static extern IntPtr SendMessage(IntPtr hWnd, uint msg, IntPtr wParam, IntPtr lParam);

    public static string ForegroundTitle() {
        IntPtr hWnd = GetForegroundWindow();
        System.Text.StringBuilder sb = new System.Text.StringBuilder(256);
        GetWindowText(hWnd, sb, 256);
        return sb.ToString();
    }
}
"@

# Garante que nenhuma janela de console fique atras do programa
[void][AutoClickNative]::ShowWindow([AutoClickNative]::GetConsoleWindow(), 0)

[System.Windows.Forms.Application]::EnableVisualStyles()

$script:points = New-Object System.Collections.ArrayList
$script:running = $false
$script:nextClickAt = $null
$script:currentIndex = 0
$script:cyclesDone = 0
$script:clickCount = 0
$script:testAt = $null
$script:testPoint = $null
$script:prevF7 = $false
$script:prevF8 = $false
$script:prevF9 = $false
$script:prevF10 = $false
$script:updatingUI = $false
$script:loading = $false
$script:random = New-Object System.Random
$script:macros = @{}
$script:currentMacroName = ""

# Arquivo de memoria: fica ao lado do .bat (portatil). Se a pasta nao aceitar
# gravacao, usa a pasta de dados do usuario.
function Get-ConfigPath {
    if ($env:AUTOCLIQUE_FILE) {
        $dir = Split-Path -Parent $env:AUTOCLIQUE_FILE
        if ($dir -and (Test-Path $dir)) {
            return (Join-Path $dir "AutoClique-MIR4-macros.json")
        }
    }
    $fallback = Join-Path $env:APPDATA "AutoCliqueMIR4"
    if (-not (Test-Path $fallback)) {
        New-Item -ItemType Directory -Path $fallback -Force | Out-Null
    }
    return (Join-Path $fallback "AutoClique-MIR4-macros.json")
}
$script:configPath = Get-ConfigPath

$form = New-Object System.Windows.Forms.Form
$form.Text = "AutoClique MIR4 by KRUSH"
$form.Size = New-Object System.Drawing.Size(470, 810)
$form.StartPosition = "CenterScreen"
$form.FormBorderStyle = "FixedSingle"
$form.MaximizeBox = $false

$lblHelp = New-Object System.Windows.Forms.Label
$lblHelp.Text = "1. Abra o MIR4 e coloque o mouse onde quer clicar.`r`n2. Aperte F8 para salvar esse ponto (pode salvar varios).`r`n3. Ajuste o tempo de espera de cada ponto.`r`n4. F9 comeca a contagem: ao zerar, clica. F10 para. F7 testa o ponto."
$lblHelp.Location = New-Object System.Drawing.Point(15, 12)
$lblHelp.Size = New-Object System.Drawing.Size(425, 68)
$form.Controls.Add($lblHelp)

$lblMacro = New-Object System.Windows.Forms.Label
$lblMacro.Text = "Macro (configuracao salva): selecione para carregar, ou digite um nome e salve"
$lblMacro.Location = New-Object System.Drawing.Point(15, 86)
$lblMacro.Size = New-Object System.Drawing.Size(425, 20)
$form.Controls.Add($lblMacro)

$comboMacro = New-Object System.Windows.Forms.ComboBox
$comboMacro.Location = New-Object System.Drawing.Point(15, 108)
$comboMacro.Size = New-Object System.Drawing.Size(250, 26)
$comboMacro.DropDownStyle = [System.Windows.Forms.ComboBoxStyle]::DropDown
$comboMacro.Text = "Macro 1"
$form.Controls.Add($comboMacro)

$btnSaveMacro = New-Object System.Windows.Forms.Button
$btnSaveMacro.Text = "Salvar macro"
$btnSaveMacro.Location = New-Object System.Drawing.Point(273, 108)
$btnSaveMacro.Size = New-Object System.Drawing.Size(88, 26)
$form.Controls.Add($btnSaveMacro)

$btnDeleteMacro = New-Object System.Windows.Forms.Button
$btnDeleteMacro.Text = "Excluir"
$btnDeleteMacro.Location = New-Object System.Drawing.Point(369, 108)
$btnDeleteMacro.Size = New-Object System.Drawing.Size(71, 26)
$form.Controls.Add($btnDeleteMacro)

$lblList = New-Object System.Windows.Forms.Label
$lblList.Text = "Passos da sequencia - cliques e teclas (selecione, mude o tempo e clique Aplicar):"
$lblList.Location = New-Object System.Drawing.Point(15, 144)
$lblList.Size = New-Object System.Drawing.Size(425, 20)
$form.Controls.Add($lblList)

$list = New-Object System.Windows.Forms.ListBox
$list.Location = New-Object System.Drawing.Point(15, 166)
$list.Size = New-Object System.Drawing.Size(425, 130)
$list.Font = New-Object System.Drawing.Font("Consolas", 10)
$form.Controls.Add($list)

$lblInterval = New-Object System.Windows.Forms.Label
$lblInterval.Text = "Tempo de espera (segundos):"
$lblInterval.Location = New-Object System.Drawing.Point(15, 310)
$lblInterval.Size = New-Object System.Drawing.Size(230, 22)
$form.Controls.Add($lblInterval)

$numInterval = New-Object System.Windows.Forms.NumericUpDown
$numInterval.Location = New-Object System.Drawing.Point(250, 306)
$numInterval.Size = New-Object System.Drawing.Size(90, 26)
$numInterval.Minimum = [decimal]0.2
$numInterval.Maximum = [decimal]3600
$numInterval.DecimalPlaces = 1
$numInterval.Increment = [decimal]0.5
$numInterval.Value = [decimal]5
$form.Controls.Add($numInterval)

$btnApplyInterval = New-Object System.Windows.Forms.Button
$btnApplyInterval.Text = "Aplicar"
$btnApplyInterval.Location = New-Object System.Drawing.Point(348, 306)
$btnApplyInterval.Size = New-Object System.Drawing.Size(92, 26)
$form.Controls.Add($btnApplyInterval)

$lblVar = New-Object System.Windows.Forms.Label
$lblVar.Text = "Variacao aleatoria +/- (segundos):"
$lblVar.Location = New-Object System.Drawing.Point(15, 342)
$lblVar.Size = New-Object System.Drawing.Size(230, 22)
$form.Controls.Add($lblVar)

$numVar = New-Object System.Windows.Forms.NumericUpDown
$numVar.Location = New-Object System.Drawing.Point(250, 338)
$numVar.Size = New-Object System.Drawing.Size(90, 26)
$numVar.Minimum = [decimal]0
$numVar.Maximum = [decimal]60
$numVar.DecimalPlaces = 1
$numVar.Increment = [decimal]0.5
$numVar.Value = [decimal]0
$form.Controls.Add($numVar)

$lblCycles = New-Object System.Windows.Forms.Label
$lblCycles.Text = "Repetir a sequencia (0 = sem parar):"
$lblCycles.Location = New-Object System.Drawing.Point(15, 374)
$lblCycles.Size = New-Object System.Drawing.Size(230, 22)
$form.Controls.Add($lblCycles)

$numCycles = New-Object System.Windows.Forms.NumericUpDown
$numCycles.Location = New-Object System.Drawing.Point(250, 370)
$numCycles.Size = New-Object System.Drawing.Size(90, 26)
$numCycles.Minimum = [decimal]0
$numCycles.Maximum = [decimal]100000
$numCycles.Value = [decimal]0
$form.Controls.Add($numCycles)

$chkReturn = New-Object System.Windows.Forms.CheckBox
$chkReturn.Text = "Voltar o mouse para onde estava apos cada clique"
$chkReturn.Location = New-Object System.Drawing.Point(15, 406)
$chkReturn.Size = New-Object System.Drawing.Size(425, 22)
$form.Controls.Add($chkReturn)

$chkMinimize = New-Object System.Windows.Forms.CheckBox
$chkMinimize.Text = "Minimizar esta janela ao iniciar"
$chkMinimize.Location = New-Object System.Drawing.Point(15, 430)
$chkMinimize.Size = New-Object System.Drawing.Size(425, 22)
$chkMinimize.Checked = $true
$form.Controls.Add($chkMinimize)

$chkTop = New-Object System.Windows.Forms.CheckBox
$chkTop.Text = "Manter esta janela sempre por cima"
$chkTop.Location = New-Object System.Drawing.Point(15, 454)
$chkTop.Size = New-Object System.Drawing.Size(425, 22)
$form.Controls.Add($chkTop)

$chkFirstFast = New-Object System.Windows.Forms.CheckBox
$chkFirstFast.Text = "Primeiro clique em 3s (sem esperar o tempo do ponto)"
$chkFirstFast.Location = New-Object System.Drawing.Point(15, 478)
$chkFirstFast.Size = New-Object System.Drawing.Size(425, 22)
$form.Controls.Add($chkFirstFast)

$btnAdd = New-Object System.Windows.Forms.Button
$btnAdd.Text = "Adicionar ponto (F8)"
$btnAdd.Location = New-Object System.Drawing.Point(15, 510)
$btnAdd.Size = New-Object System.Drawing.Size(140, 36)
$form.Controls.Add($btnAdd)

$btnRemove = New-Object System.Windows.Forms.Button
$btnRemove.Text = "Remover selecionado"
$btnRemove.Location = New-Object System.Drawing.Point(163, 510)
$btnRemove.Size = New-Object System.Drawing.Size(140, 36)
$form.Controls.Add($btnRemove)

$btnClear = New-Object System.Windows.Forms.Button
$btnClear.Text = "Limpar tudo"
$btnClear.Location = New-Object System.Drawing.Point(311, 510)
$btnClear.Size = New-Object System.Drawing.Size(129, 36)
$form.Controls.Add($btnClear)

$lblKey = New-Object System.Windows.Forms.Label
$lblKey.Text = "Adicionar tecla na sequencia:"
$lblKey.Location = New-Object System.Drawing.Point(15, 556)
$lblKey.Size = New-Object System.Drawing.Size(175, 22)
$form.Controls.Add($lblKey)

$comboKey = New-Object System.Windows.Forms.ComboBox
$comboKey.Location = New-Object System.Drawing.Point(195, 552)
$comboKey.Size = New-Object System.Drawing.Size(120, 26)
$comboKey.DropDownStyle = [System.Windows.Forms.ComboBoxStyle]::DropDownList
foreach ($keyName in @("ESC","Enter","Espaco","Tab","1","2","3","4","5","6","7","8","9","0","Q","W","E","R","T","A","S","D","F","G","Z","X","C","V","B","Seta cima","Seta baixo","Seta esquerda","Seta direita")) {
    [void]$comboKey.Items.Add($keyName)
}
$comboKey.SelectedIndex = 0
$form.Controls.Add($comboKey)

$btnAddKey = New-Object System.Windows.Forms.Button
$btnAddKey.Text = "Adicionar tecla"
$btnAddKey.Location = New-Object System.Drawing.Point(323, 552)
$btnAddKey.Size = New-Object System.Drawing.Size(117, 26)
$form.Controls.Add($btnAddKey)

$btnStart = New-Object System.Windows.Forms.Button
$btnStart.Text = "INICIAR (F9)"
$btnStart.Location = New-Object System.Drawing.Point(15, 590)
$btnStart.Size = New-Object System.Drawing.Size(210, 44)
$btnStart.Font = New-Object System.Drawing.Font("Segoe UI", 11, [System.Drawing.FontStyle]::Bold)
$form.Controls.Add($btnStart)

$btnStop = New-Object System.Windows.Forms.Button
$btnStop.Text = "PARAR (F10)"
$btnStop.Location = New-Object System.Drawing.Point(235, 590)
$btnStop.Size = New-Object System.Drawing.Size(205, 44)
$btnStop.Font = New-Object System.Drawing.Font("Segoe UI", 11, [System.Drawing.FontStyle]::Bold)
$btnStop.Enabled = $false
$form.Controls.Add($btnStop)

$lblCountdown = New-Object System.Windows.Forms.Label
$lblCountdown.Text = "--:--.-"
$lblCountdown.Location = New-Object System.Drawing.Point(15, 642)
$lblCountdown.Size = New-Object System.Drawing.Size(425, 40)
$lblCountdown.Font = New-Object System.Drawing.Font("Segoe UI", 20, [System.Drawing.FontStyle]::Bold)
$lblCountdown.TextAlign = [System.Drawing.ContentAlignment]::MiddleCenter
$form.Controls.Add($lblCountdown)

$lblStatus = New-Object System.Windows.Forms.Label
$lblStatus.Text = "Parado. Aperte F8 sobre o jogo para salvar o primeiro ponto."
$lblStatus.Location = New-Object System.Drawing.Point(15, 686)
$lblStatus.Size = New-Object System.Drawing.Size(425, 40)
$form.Controls.Add($lblStatus)

$lblBrand = New-Object System.Windows.Forms.Label
$lblBrand.Text = "AutoClique MIR4 by KRUSH"
$lblBrand.Location = New-Object System.Drawing.Point(15, 732)
$lblBrand.Size = New-Object System.Drawing.Size(425, 22)
$lblBrand.Font = New-Object System.Drawing.Font("Segoe UI", 10, [System.Drawing.FontStyle]::Bold)
$lblBrand.TextAlign = [System.Drawing.ContentAlignment]::MiddleRight
$form.Controls.Add($lblBrand)

function Format-Countdown($seconds) {
    if ($seconds -lt 0) { $seconds = 0 }
    $minutes = [Math]::Floor($seconds / 60)
    $rest = $seconds - ($minutes * 60)
    return ("{0:00}:{1:00.0}" -f [int]$minutes, $rest)
}

function Refresh-List {
    $selected = $list.SelectedIndex
    $script:updatingUI = $true
    $list.Items.Clear()
    for ($i = 0; $i -lt $script:points.Count; $i++) {
        $p = $script:points[$i]
        if ($p.Type -eq "tecla") {
            [void]$list.Items.Add(("{0}. TECLA {1}  -> espera {2}s e aperta" -f ($i + 1), $p.Key, $p.Interval))
        } else {
            [void]$list.Items.Add(("{0}. CLIQUE X={1}  Y={2}  -> espera {3}s e clica" -f ($i + 1), $p.X, $p.Y, $p.Interval))
        }
    }
    if ($selected -ge 0 -and $selected -lt $list.Items.Count) {
        $list.SelectedIndex = $selected
    }
    $script:updatingUI = $false
}

# ---------- Memoria: macros + ultima sessao ----------

function Get-CurrentState {
    return [ordered]@{
        nome = $comboMacro.Text.Trim()
        pontos = @($script:points | ForEach-Object {
            [ordered]@{ tipo = [string]$_.Type; tecla = [string]$_.Key; x = [int]$_.X; y = [int]$_.Y; tempo = [double]$_.Interval }
        })
        variacao = [double]$numVar.Value
        repeticoes = [int]$numCycles.Value
        voltarMouse = [bool]$chkReturn.Checked
        minimizar = [bool]$chkMinimize.Checked
        semprePorCima = [bool]$chkTop.Checked
        primeiroRapido = [bool]$chkFirstFast.Checked
    }
}

function Save-ConfigFile {
    if ($script:loading) { return }
    try {
        $data = [ordered]@{
            ultimaMacro = $script:currentMacroName
            ultimaSessao = Get-CurrentState
            macros = $script:macros
        }
        $json = $data | ConvertTo-Json -Depth 6
        Set-Content -LiteralPath $script:configPath -Value $json -Encoding UTF8
    } catch {
        # Se a pasta do .bat nao aceitar gravacao, tenta a pasta do usuario
        try {
            $fallback = Join-Path $env:APPDATA "AutoCliqueMIR4"
            if (-not (Test-Path $fallback)) {
                New-Item -ItemType Directory -Path $fallback -Force | Out-Null
            }
            $script:configPath = Join-Path $fallback "AutoClique-MIR4-macros.json"
            $data = [ordered]@{
                ultimaMacro = $script:currentMacroName
                ultimaSessao = Get-CurrentState
                macros = $script:macros
            }
            $json = $data | ConvertTo-Json -Depth 6
            Set-Content -LiteralPath $script:configPath -Value $json -Encoding UTF8
        } catch {
            $lblStatus.Text = "Nao consegui salvar a memoria em arquivo."
        }
    }
}

function Refresh-MacroCombo {
    $text = $comboMacro.Text
    $script:updatingUI = $true
    $comboMacro.Items.Clear()
    foreach ($name in ($script:macros.Keys | Sort-Object)) {
        [void]$comboMacro.Items.Add($name)
    }
    $comboMacro.Text = $text
    $script:updatingUI = $false
}

function Apply-State($state) {
    if ($null -eq $state) { return }
    $script:loading = $true
    $script:points.Clear()
    foreach ($p in @($state.pontos)) {
        if ($null -eq $p) { continue }
        $tipo = "clique"
        if ($p.tipo -eq "tecla") { $tipo = "tecla" }
        [void]$script:points.Add([PSCustomObject]@{
            Type = $tipo
            Key = [string]$p.tecla
            X = [int]$p.x
            Y = [int]$p.y
            Interval = [double]$p.tempo
        })
    }
    if ($null -ne $state.variacao) { $numVar.Value = [decimal]$state.variacao }
    if ($null -ne $state.repeticoes) { $numCycles.Value = [decimal]$state.repeticoes }
    $chkReturn.Checked = [bool]$state.voltarMouse
    $chkMinimize.Checked = [bool]$state.minimizar
    $chkTop.Checked = [bool]$state.semprePorCima
    $chkFirstFast.Checked = [bool]$state.primeiroRapido
    $form.TopMost = $chkTop.Checked
    if ($state.nome) {
        $comboMacro.Text = [string]$state.nome
        $script:currentMacroName = [string]$state.nome
    }
    Refresh-List
    if ($list.Items.Count -gt 0) {
        $list.SelectedIndex = 0
        $numInterval.Value = [decimal]$script:points[0].Interval
    }
    $script:loading = $false
}

function Load-ConfigFile {
    if (-not (Test-Path $script:configPath)) { return $false }
    try {
        $data = Get-Content -LiteralPath $script:configPath -Raw | ConvertFrom-Json
    } catch {
        return $false
    }
    if ($null -ne $data.macros) {
        foreach ($prop in $data.macros.PSObject.Properties) {
            $script:macros[$prop.Name] = $prop.Value
        }
    }
    Refresh-MacroCombo
    if ($null -ne $data.ultimaSessao) {
        Apply-State $data.ultimaSessao
        return $true
    }
    if ($data.ultimaMacro -and $script:macros.ContainsKey([string]$data.ultimaMacro)) {
        Apply-State $script:macros[[string]$data.ultimaMacro]
        return $true
    }
    return $false
}

function Save-Macro {
    $name = $comboMacro.Text.Trim()
    if (-not $name) {
        $lblStatus.Text = "Digite um nome para a macro (ex.: Macro 1) e clique Salvar macro."
        $comboMacro.Focus()
        return
    }
    $script:macros[$name] = Get-CurrentState
    $script:currentMacroName = $name
    Refresh-MacroCombo
    $comboMacro.Text = $name
    Save-ConfigFile
    $lblStatus.Text = "Macro '$name' salva com $($script:points.Count) ponto(s). Selecione ela na lista para carregar quando quiser."
}

function Delete-Macro {
    $name = $comboMacro.Text.Trim()
    if (-not $name -or -not $script:macros.ContainsKey($name)) {
        $lblStatus.Text = "Selecione uma macro salva na lista para excluir."
        return
    }
    $script:macros.Remove($name)
    if ($script:currentMacroName -eq $name) { $script:currentMacroName = "" }
    Refresh-MacroCombo
    $comboMacro.Text = ""
    Save-ConfigFile
    $lblStatus.Text = "Macro '$name' excluida. Os pontos na tela continuam como estao."
}

# ---------- Pontos e execucao ----------

function Add-Point {
    if ($script:running) { return }
    $pos = [System.Windows.Forms.Cursor]::Position
    $point = [PSCustomObject]@{
        Type = "clique"
        Key = ""
        X = $pos.X
        Y = $pos.Y
        Interval = [double]$numInterval.Value
    }
    [void]$script:points.Add($point)
    Refresh-List
    $list.SelectedIndex = $script:points.Count - 1
    Save-ConfigFile
    $lblStatus.Text = "Passo $($script:points.Count): clique em X=$($pos.X), Y=$($pos.Y). F8 adiciona outro clique, ou adicione uma tecla."
}

# Mapa de teclas: nome -> codigo virtual, codigo fisico (scan) e tecla estendida
$script:keyMap = @{
    "ESC" = @(0x1B, 0x01, $false)
    "Enter" = @(0x0D, 0x1C, $false)
    "Espaco" = @(0x20, 0x39, $false)
    "Tab" = @(0x09, 0x0F, $false)
    "1" = @(0x31, 0x02, $false); "2" = @(0x32, 0x03, $false); "3" = @(0x33, 0x04, $false)
    "4" = @(0x34, 0x05, $false); "5" = @(0x35, 0x06, $false); "6" = @(0x36, 0x07, $false)
    "7" = @(0x37, 0x08, $false); "8" = @(0x38, 0x09, $false); "9" = @(0x39, 0x0A, $false)
    "0" = @(0x30, 0x0B, $false)
    "Q" = @(0x51, 0x10, $false); "W" = @(0x57, 0x11, $false); "E" = @(0x45, 0x12, $false)
    "R" = @(0x52, 0x13, $false); "T" = @(0x54, 0x14, $false)
    "A" = @(0x41, 0x1E, $false); "S" = @(0x53, 0x1F, $false); "D" = @(0x44, 0x20, $false)
    "F" = @(0x46, 0x21, $false); "G" = @(0x47, 0x22, $false)
    "Z" = @(0x5A, 0x2C, $false); "X" = @(0x58, 0x2D, $false); "C" = @(0x43, 0x2E, $false)
    "V" = @(0x56, 0x2F, $false); "B" = @(0x42, 0x30, $false)
    "Seta cima" = @(0x26, 0x48, $true)
    "Seta baixo" = @(0x28, 0x50, $true)
    "Seta esquerda" = @(0x25, 0x4B, $true)
    "Seta direita" = @(0x27, 0x4D, $true)
}

function Add-KeyStep {
    if ($script:running) { return }
    $keyName = [string]$comboKey.SelectedItem
    if (-not $keyName) { $keyName = "ESC" }
    $step = [PSCustomObject]@{
        Type = "tecla"
        Key = $keyName
        X = 0
        Y = 0
        Interval = [double]$numInterval.Value
    }
    [void]$script:points.Add($step)
    Refresh-List
    $list.SelectedIndex = $script:points.Count - 1
    Save-ConfigFile
    $lblStatus.Text = "Passo $($script:points.Count): tecla $keyName apos esperar $($numInterval.Value)s. Monte a sequencia e aperte F9."
}

function Get-WaitSeconds($point) {
    $wait = [double]$point.Interval
    $variation = [double]$numVar.Value
    if ($variation -gt 0) {
        $wait += ($script:random.NextDouble() * 2 * $variation) - $variation
        if ($wait -lt 0.2) { $wait = 0.2 }
    }
    return $wait
}

function Schedule-NextClick {
    $point = $script:points[$script:currentIndex]
    $wait = Get-WaitSeconds $point
    $script:nextClickAt = (Get-Date).AddSeconds($wait)
}

function Stop-AutoClick {
    $script:running = $false
    $script:testAt = $null
    $script:testPoint = $null
    $btnStart.Enabled = $true
    $btnStop.Enabled = $false
    $btnAdd.Enabled = $true
    $btnRemove.Enabled = $true
    $btnClear.Enabled = $true
    $btnApplyInterval.Enabled = $true
    $btnSaveMacro.Enabled = $true
    $btnDeleteMacro.Enabled = $true
    $comboMacro.Enabled = $true
    $btnAddKey.Enabled = $true
    $comboKey.Enabled = $true
    $lblCountdown.Text = "--:--.-"
    $lblStatus.Text = "Parado. Cliques executados nesta sessao: $($script:clickCount)."
    Save-ConfigFile
}

function Start-AutoClick {
    if ($script:running) { return }
    if ($script:points.Count -eq 0) {
        $lblStatus.Text = "Nenhum ponto salvo. Coloque o mouse no lugar e aperte F8."
        return
    }
    $script:testAt = $null
    $script:running = $true
    $script:currentIndex = 0
    $script:cyclesDone = 0
    if ($chkFirstFast.Checked) {
        $script:nextClickAt = (Get-Date).AddSeconds(3)
    } else {
        Schedule-NextClick
    }
    $btnStart.Enabled = $false
    $btnStop.Enabled = $true
    $btnAdd.Enabled = $false
    $btnRemove.Enabled = $false
    $btnClear.Enabled = $false
    $btnApplyInterval.Enabled = $false
    $btnSaveMacro.Enabled = $false
    $btnDeleteMacro.Enabled = $false
    $comboMacro.Enabled = $false
    $btnAddKey.Enabled = $false
    $comboKey.Enabled = $false
    $lblStatus.Text = "Contando... ao zerar, executa o passo 1 de $($script:points.Count). Deixe o jogo em foco. F10 para."
    Save-ConfigFile
    if ($chkMinimize.Checked) {
        $form.WindowState = [System.Windows.Forms.FormWindowState]::Minimized
    }
}

function Move-MouseSmooth($targetX, $targetY) {
    $start = [System.Windows.Forms.Cursor]::Position
    $steps = 12
    for ($i = 1; $i -le $steps; $i++) {
        $x = [int]($start.X + (($targetX - $start.X) * $i / $steps))
        $y = [int]($start.Y + (($targetY - $start.Y) * $i / $steps))
        [System.Windows.Forms.Cursor]::Position = New-Object System.Drawing.Point($x, $y)
        Start-Sleep -Milliseconds 15
    }
}

$script:lastClickX = 0
$script:lastClickY = 0
$script:lastKeyDiag = ""
$script:keyMethod = 0

function Invoke-ClickAt($x, $y) {
    $script:lastClickX = $x
    $script:lastClickY = $y
    $original = [System.Windows.Forms.Cursor]::Position
    Move-MouseSmooth $x $y
    Start-Sleep -Milliseconds 150
    [AutoClickNative]::SendMouse(0x0002)  # botao esquerdo pressiona
    Start-Sleep -Milliseconds 130
    [AutoClickNative]::SendMouse(0x0004)  # botao esquerdo solta
    Start-Sleep -Milliseconds 150
    $script:clickCount++
    if ($chkReturn.Checked) {
        Move-MouseSmooth $original.X $original.Y
    }
}

function Invoke-Step($step, $isTest = $false) {
    if ($step.Type -eq "tecla") {
        $codes = $script:keyMap[[string]$step.Key]
        if ($null -eq $codes) { $codes = $script:keyMap["ESC"] }
        # Tecla vai para a janela em foco: garante que e a janela do jogo
        # (a que esta embaixo do ultimo clique), nao a do autoclique.
        if ($script:lastClickX -eq 0 -and $script:lastClickY -eq 0) {
            foreach ($s in $script:points) {
                if ($s.Type -ne "tecla") {
                    $script:lastClickX = $s.X
                    $script:lastClickY = $s.Y
                    break
                }
            }
        }
        $hwnd = [IntPtr]::Zero
        if ($script:lastClickX -ne 0 -or $script:lastClickY -ne 0) {
            $pt = New-Object AutoClickNative+POINT
            $pt.x = $script:lastClickX
            $pt.y = $script:lastClickY
            $hwnd = [AutoClickNative]::WindowFromPoint($pt)
            if ($hwnd -ne [IntPtr]::Zero) {
                $root = [AutoClickNative]::GetAncestor($hwnd, 2)
                if ($root -ne [IntPtr]::Zero) { $hwnd = $root }
                [void][AutoClickNative]::SetForegroundWindow($hwnd)
            }
        }
        Start-Sleep -Milliseconds 150
        # Metodos de envio da tecla. O F7 (teste) alterna o metodo a cada uso
        # para descobrir qual o jogo aceita; a macro usa o metodo atual.
        $methodNames = @("virtual", "scan", "keybd_event", "PostMessage", "SendMessage")
        if ($isTest) {
            $method = $script:keyMethod % 5
            $script:keyMethod++
        } elseif ($script:keyMethod -gt 0) {
            # A macro usa o ultimo metodo testado no F7
            $method = ($script:keyMethod - 1) % 5
        } else {
            $method = 0
        }
        $vk = [ushort]$codes[0]
        $scan = [ushort]$codes[1]
        $ext = [bool]$codes[2]
        $diag = ""
        switch ($method) {
            0 {
                $d = [AutoClickNative]::SendKey($vk, $scan, $ext, $false)
                Start-Sleep -Milliseconds 180
                $u = [AutoClickNative]::SendKey($vk, $scan, $ext, $true)
                $diag = "envio=$d/$u"
            }
            1 {
                $d = [AutoClickNative]::SendKeyScan($scan, $ext, $false)
                Start-Sleep -Milliseconds 180
                $u = [AutoClickNative]::SendKeyScan($scan, $ext, $true)
                $diag = "envio=$d/$u"
            }
            2 {
                $flagsDown = 0
                if ($ext) { $flagsDown = 1 }
                [AutoClickNative]::keybd_event([byte]$vk, [byte]$scan, [uint32]$flagsDown, [UIntPtr]::Zero)
                Start-Sleep -Milliseconds 180
                [AutoClickNative]::keybd_event([byte]$vk, [byte]$scan, [uint32]($flagsDown -bor 2), [UIntPtr]::Zero)
                $diag = "keybd_event ok"
            }
            3 {
                $lDown = [IntPtr](($scan -shl 16) -bor 1)
                $lUp = [IntPtr](($scan -shl 16) -bor 0xC0000001)
                $okD = [AutoClickNative]::PostMessage($hwnd, 0x0100, [IntPtr]$vk, $lDown)
                Start-Sleep -Milliseconds 180
                $okU = [AutoClickNative]::PostMessage($hwnd, 0x0101, [IntPtr]$vk, $lUp)
                $diag = "post=$okD/$okU"
            }
            4 {
                $lDown = [IntPtr](($scan -shl 16) -bor 1)
                $lUp = [IntPtr](($scan -shl 16) -bor 0xC0000001)
                [void][AutoClickNative]::SendMessage($hwnd, 0x0100, [IntPtr]$vk, $lDown)
                Start-Sleep -Milliseconds 180
                [void][AutoClickNative]::SendMessage($hwnd, 0x0101, [IntPtr]$vk, $lUp)
                $diag = "sendmessage ok"
            }
        }
        Start-Sleep -Milliseconds 250
        $script:lastKeyDiag = "metodo $($method + 1)/5 ($($methodNames[$method])), $diag, janela: $([AutoClickNative]::ForegroundTitle())"
        $script:clickCount++
    } else {
        Invoke-ClickAt $step.X $step.Y
    }
}

function Start-TestClick {
    if ($script:running) { return }
    if ($script:points.Count -eq 0) {
        $lblStatus.Text = "Nenhum ponto salvo para testar. Aperte F8 sobre o jogo primeiro."
        return
    }
    $index = $list.SelectedIndex
    if ($index -lt 0) { $index = 0 }
    $script:testPoint = $script:points[$index]
    $script:testAt = (Get-Date).AddSeconds(3)
    $lblStatus.Text = "Teste: clicando no ponto $($index + 1) em 3 segundos. Deixe o jogo em foco."
    if ($chkMinimize.Checked) {
        $form.WindowState = [System.Windows.Forms.FormWindowState]::Minimized
    }
}

# ---------- Eventos ----------

$btnAdd.Add_Click({ Add-Point })
$btnAddKey.Add_Click({ Add-KeyStep })
$btnSaveMacro.Add_Click({ Save-Macro })
$btnDeleteMacro.Add_Click({ Delete-Macro })

$comboMacro.Add_SelectedIndexChanged({
    if ($script:updatingUI -or $script:loading -or $script:running) { return }
    $name = $comboMacro.Text.Trim()
    if ($name -and $script:macros.ContainsKey($name)) {
        Apply-State $script:macros[$name]
        Save-ConfigFile
        $lblStatus.Text = "Macro '$name' carregada com $($script:points.Count) ponto(s). F9 inicia."
    }
})

$btnRemove.Add_Click({
    if ($list.SelectedIndex -ge 0) {
        $script:points.RemoveAt($list.SelectedIndex)
        Refresh-List
        Save-ConfigFile
        $lblStatus.Text = "Ponto removido."
    }
})

$btnClear.Add_Click({
    $script:points.Clear()
    Refresh-List
    Save-ConfigFile
    $lblStatus.Text = "Lista limpa."
})

$btnStart.Add_Click({ Start-AutoClick })
$btnStop.Add_Click({ Stop-AutoClick })

$chkTop.Add_CheckedChanged({
    $form.TopMost = $chkTop.Checked
    Save-ConfigFile
})
$chkReturn.Add_CheckedChanged({ Save-ConfigFile })
$chkMinimize.Add_CheckedChanged({ Save-ConfigFile })
$chkFirstFast.Add_CheckedChanged({ Save-ConfigFile })
$numVar.Add_ValueChanged({ Save-ConfigFile })
$numCycles.Add_ValueChanged({ Save-ConfigFile })

$list.Add_SelectedIndexChanged({
    if ($script:updatingUI) { return }
    if ($list.SelectedIndex -ge 0) {
        $script:updatingUI = $true
        $numInterval.Value = [decimal]$script:points[$list.SelectedIndex].Interval
        $script:updatingUI = $false
    }
})

$btnApplyInterval.Add_Click({
    if ($list.SelectedIndex -ge 0 -and -not $script:running) {
        $script:points[$list.SelectedIndex].Interval = [double]$numInterval.Value
        Refresh-List
        Save-ConfigFile
        $lblStatus.Text = "Tempo do ponto $($list.SelectedIndex + 1) atualizado para $($numInterval.Value)s."
    } else {
        $lblStatus.Text = "Selecione um ponto da lista primeiro."
    }
})

$timer = New-Object System.Windows.Forms.Timer
$timer.Interval = 50

$timer.Add_Tick({
    # Teclas globais: F7 = 0x76, F8 = 0x77, F9 = 0x78, F10 = 0x79
    $f7 = (([AutoClickNative]::GetAsyncKeyState(0x76) -band 0x8000) -ne 0)
    if ($f7 -and -not $script:prevF7) { Start-TestClick }
    $script:prevF7 = $f7

    $f8 = (([AutoClickNative]::GetAsyncKeyState(0x77) -band 0x8000) -ne 0)
    if ($f8 -and -not $script:prevF8) { Add-Point }
    $script:prevF8 = $f8

    $f9 = (([AutoClickNative]::GetAsyncKeyState(0x78) -band 0x8000) -ne 0)
    if ($f9 -and -not $script:prevF9) { Start-AutoClick }
    $script:prevF9 = $f9

    $f10 = (([AutoClickNative]::GetAsyncKeyState(0x79) -band 0x8000) -ne 0)
    if ($f10 -and -not $script:prevF10) { Stop-AutoClick }
    $script:prevF10 = $f10

    $now = Get-Date

    # Clique de teste (F7)
    if ($null -ne $script:testAt) {
        $remaining = ($script:testAt - $now).TotalSeconds
        $lblCountdown.Text = Format-Countdown $remaining
        if ($remaining -le 0) {
            $point = $script:testPoint
            $script:testAt = $null
            $script:testPoint = $null
            Invoke-Step $point $true
            $lblCountdown.Text = "--:--.-"
            if ($point.Type -eq "tecla") {
                $lblStatus.Text = "Teste da tecla $($point.Key) ($script:lastKeyDiag). Nao funcionou? F7 de novo testa o proximo metodo."
            } else {
                $lblStatus.Text = "Teste executado as $(Get-Date -Format 'HH:mm:ss') em X=$($point.X), Y=$($point.Y). Se o jogo nao reagiu, me avise."
            }
        }
        return
    }

    if (-not $script:running) { return }

    $remaining = ($script:nextClickAt - $now).TotalSeconds
    $lblCountdown.Text = Format-Countdown $remaining
    if ($remaining -gt 0) { return }

    # Contagem zerou: executa o passo atual (clique ou tecla)
    $point = $script:points[$script:currentIndex]
    $clickedIndex = $script:currentIndex
    Invoke-Step $point
    $lastClickTime = Get-Date -Format 'HH:mm:ss'

    $isLast = ($script:currentIndex -eq ($script:points.Count - 1))
    if ($isLast) {
        $script:cyclesDone++
        $limit = [int]$numCycles.Value
        if ($limit -gt 0 -and $script:cyclesDone -ge $limit) {
            Stop-AutoClick
            $lblStatus.Text = "Terminou: $limit repeticao(oes). Cliques executados: $($script:clickCount)."
            if ($form.WindowState -eq [System.Windows.Forms.FormWindowState]::Minimized) {
                $form.WindowState = [System.Windows.Forms.FormWindowState]::Normal
            }
            return
        }
        $script:currentIndex = 0
    } else {
        $script:currentIndex++
    }

    Schedule-NextClick
    $lblStatus.Text = "Executou o passo $($clickedIndex + 1) as $lastClickTime (total: $($script:clickCount)). Contando para o passo $($script:currentIndex + 1) de $($script:points.Count). F10 para."
})

$form.Add_FormClosing({
    Save-ConfigFile
    $timer.Stop()
})

# Restaura a memoria (ultima sessao) antes de mostrar a janela
if (Load-ConfigFile) {
    if ($script:points.Count -gt 0) {
        $macroLabel = $comboMacro.Text.Trim()
        if ($macroLabel) {
            $lblStatus.Text = "Memoria restaurada: '$macroLabel' com $($script:points.Count) ponto(s), pronto para o F9."
        } else {
            $lblStatus.Text = "Memoria restaurada com $($script:points.Count) ponto(s), pronto para o F9."
        }
    }
}

$timer.Start()
[void]$form.ShowDialog()
