<# :
@echo off
title AutoClique MIR4
set "AUTOCLIQUE_FILE=%~f0"
net session >nul 2>&1
if %errorlevel% neq 0 (
  echo Pedindo permissao de administrador ^(necessario para o clique chegar no jogo^)...
  powershell -NoProfile -Command "Start-Process -FilePath $env:AUTOCLIQUE_FILE -Verb RunAs"
  exit /b
)
powershell -NoProfile -ExecutionPolicy Bypass -Command "Invoke-Expression (Get-Content -LiteralPath $env:AUTOCLIQUE_FILE -Raw)"
exit /b
#>

# AutoClique simples para Windows - arquivo unico, sem instalar nada.
# F8 adiciona ponto | F9 inicia a contagem | F10 para | F7 testa o ponto selecionado
# O tempo de cada ponto e a espera ANTES de clicar nele: a contagem zera e o clique acontece.

Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing

Add-Type @"
using System;
using System.Runtime.InteropServices;
public static class AutoClickNative {
    [DllImport("user32.dll")]
    public static extern short GetAsyncKeyState(int vKey);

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
    public struct INPUT {
        public uint type;
        public MOUSEINPUT mi;
    }

    [DllImport("user32.dll", SetLastError = true)]
    public static extern uint SendInput(uint nInputs, INPUT[] pInputs, int cbSize);

    public static void SendMouse(uint flags) {
        INPUT[] inputs = new INPUT[1];
        inputs[0].type = 0; // INPUT_MOUSE
        inputs[0].mi.dwFlags = flags;
        SendInput(1, inputs, Marshal.SizeOf(typeof(INPUT)));
    }
}
"@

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
$script:random = New-Object System.Random

$form = New-Object System.Windows.Forms.Form
$form.Text = "AutoClique - MIR4"
$form.Size = New-Object System.Drawing.Size(470, 680)
$form.StartPosition = "CenterScreen"
$form.FormBorderStyle = "FixedSingle"
$form.MaximizeBox = $false

$lblHelp = New-Object System.Windows.Forms.Label
$lblHelp.Text = "1. Abra o MIR4 e coloque o mouse onde quer clicar.`r`n2. Aperte F8 para salvar esse ponto (pode salvar varios).`r`n3. Ajuste o tempo de espera de cada ponto.`r`n4. F9 comeca a contagem: ao zerar, clica. F10 para. F7 testa o ponto."
$lblHelp.Location = New-Object System.Drawing.Point(15, 12)
$lblHelp.Size = New-Object System.Drawing.Size(425, 68)
$form.Controls.Add($lblHelp)

$lblList = New-Object System.Windows.Forms.Label
$lblList.Text = "Pontos na sequencia (selecione, mude o tempo e clique Aplicar):"
$lblList.Location = New-Object System.Drawing.Point(15, 86)
$lblList.Size = New-Object System.Drawing.Size(425, 20)
$form.Controls.Add($lblList)

$list = New-Object System.Windows.Forms.ListBox
$list.Location = New-Object System.Drawing.Point(15, 108)
$list.Size = New-Object System.Drawing.Size(425, 130)
$list.Font = New-Object System.Drawing.Font("Consolas", 10)
$form.Controls.Add($list)

$lblInterval = New-Object System.Windows.Forms.Label
$lblInterval.Text = "Tempo ate o clique (segundos):"
$lblInterval.Location = New-Object System.Drawing.Point(15, 252)
$lblInterval.Size = New-Object System.Drawing.Size(230, 22)
$form.Controls.Add($lblInterval)

$numInterval = New-Object System.Windows.Forms.NumericUpDown
$numInterval.Location = New-Object System.Drawing.Point(250, 248)
$numInterval.Size = New-Object System.Drawing.Size(90, 26)
$numInterval.Minimum = [decimal]0.2
$numInterval.Maximum = [decimal]3600
$numInterval.DecimalPlaces = 1
$numInterval.Increment = [decimal]0.5
$numInterval.Value = [decimal]5
$form.Controls.Add($numInterval)

$btnApplyInterval = New-Object System.Windows.Forms.Button
$btnApplyInterval.Text = "Aplicar"
$btnApplyInterval.Location = New-Object System.Drawing.Point(348, 248)
$btnApplyInterval.Size = New-Object System.Drawing.Size(92, 26)
$form.Controls.Add($btnApplyInterval)

$lblVar = New-Object System.Windows.Forms.Label
$lblVar.Text = "Variacao aleatoria +/- (segundos):"
$lblVar.Location = New-Object System.Drawing.Point(15, 284)
$lblVar.Size = New-Object System.Drawing.Size(230, 22)
$form.Controls.Add($lblVar)

$numVar = New-Object System.Windows.Forms.NumericUpDown
$numVar.Location = New-Object System.Drawing.Point(250, 280)
$numVar.Size = New-Object System.Drawing.Size(90, 26)
$numVar.Minimum = [decimal]0
$numVar.Maximum = [decimal]60
$numVar.DecimalPlaces = 1
$numVar.Increment = [decimal]0.5
$numVar.Value = [decimal]0
$form.Controls.Add($numVar)

$lblCycles = New-Object System.Windows.Forms.Label
$lblCycles.Text = "Repetir a sequencia (0 = sem parar):"
$lblCycles.Location = New-Object System.Drawing.Point(15, 316)
$lblCycles.Size = New-Object System.Drawing.Size(230, 22)
$form.Controls.Add($lblCycles)

$numCycles = New-Object System.Windows.Forms.NumericUpDown
$numCycles.Location = New-Object System.Drawing.Point(250, 312)
$numCycles.Size = New-Object System.Drawing.Size(90, 26)
$numCycles.Minimum = [decimal]0
$numCycles.Maximum = [decimal]100000
$numCycles.Value = [decimal]0
$form.Controls.Add($numCycles)

$chkReturn = New-Object System.Windows.Forms.CheckBox
$chkReturn.Text = "Voltar o mouse para onde estava apos cada clique"
$chkReturn.Location = New-Object System.Drawing.Point(15, 348)
$chkReturn.Size = New-Object System.Drawing.Size(425, 22)
$form.Controls.Add($chkReturn)

$chkMinimize = New-Object System.Windows.Forms.CheckBox
$chkMinimize.Text = "Minimizar esta janela ao iniciar"
$chkMinimize.Location = New-Object System.Drawing.Point(15, 372)
$chkMinimize.Size = New-Object System.Drawing.Size(425, 22)
$chkMinimize.Checked = $true
$form.Controls.Add($chkMinimize)

$chkTop = New-Object System.Windows.Forms.CheckBox
$chkTop.Text = "Manter esta janela sempre por cima"
$chkTop.Location = New-Object System.Drawing.Point(15, 396)
$chkTop.Size = New-Object System.Drawing.Size(425, 22)
$form.Controls.Add($chkTop)

$chkFirstFast = New-Object System.Windows.Forms.CheckBox
$chkFirstFast.Text = "Primeiro clique em 3s (sem esperar o tempo do ponto)"
$chkFirstFast.Location = New-Object System.Drawing.Point(15, 420)
$chkFirstFast.Size = New-Object System.Drawing.Size(425, 22)
$form.Controls.Add($chkFirstFast)

$btnAdd = New-Object System.Windows.Forms.Button
$btnAdd.Text = "Adicionar ponto (F8)"
$btnAdd.Location = New-Object System.Drawing.Point(15, 452)
$btnAdd.Size = New-Object System.Drawing.Size(140, 36)
$form.Controls.Add($btnAdd)

$btnRemove = New-Object System.Windows.Forms.Button
$btnRemove.Text = "Remover selecionado"
$btnRemove.Location = New-Object System.Drawing.Point(163, 452)
$btnRemove.Size = New-Object System.Drawing.Size(140, 36)
$form.Controls.Add($btnRemove)

$btnClear = New-Object System.Windows.Forms.Button
$btnClear.Text = "Limpar tudo"
$btnClear.Location = New-Object System.Drawing.Point(311, 452)
$btnClear.Size = New-Object System.Drawing.Size(129, 36)
$form.Controls.Add($btnClear)

$btnStart = New-Object System.Windows.Forms.Button
$btnStart.Text = "INICIAR (F9)"
$btnStart.Location = New-Object System.Drawing.Point(15, 498)
$btnStart.Size = New-Object System.Drawing.Size(210, 44)
$btnStart.Font = New-Object System.Drawing.Font("Segoe UI", 11, [System.Drawing.FontStyle]::Bold)
$form.Controls.Add($btnStart)

$btnStop = New-Object System.Windows.Forms.Button
$btnStop.Text = "PARAR (F10)"
$btnStop.Location = New-Object System.Drawing.Point(235, 498)
$btnStop.Size = New-Object System.Drawing.Size(205, 44)
$btnStop.Font = New-Object System.Drawing.Font("Segoe UI", 11, [System.Drawing.FontStyle]::Bold)
$btnStop.Enabled = $false
$form.Controls.Add($btnStop)

$lblCountdown = New-Object System.Windows.Forms.Label
$lblCountdown.Text = "--:--.-"
$lblCountdown.Location = New-Object System.Drawing.Point(15, 550)
$lblCountdown.Size = New-Object System.Drawing.Size(425, 40)
$lblCountdown.Font = New-Object System.Drawing.Font("Segoe UI", 20, [System.Drawing.FontStyle]::Bold)
$lblCountdown.TextAlign = [System.Drawing.ContentAlignment]::MiddleCenter
$form.Controls.Add($lblCountdown)

$lblStatus = New-Object System.Windows.Forms.Label
$lblStatus.Text = "Parado. Aperte F8 sobre o jogo para salvar o primeiro ponto."
$lblStatus.Location = New-Object System.Drawing.Point(15, 594)
$lblStatus.Size = New-Object System.Drawing.Size(425, 40)
$form.Controls.Add($lblStatus)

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
        [void]$list.Items.Add(("{0}. X={1}  Y={2}  -> espera {3}s e clica" -f ($i + 1), $p.X, $p.Y, $p.Interval))
    }
    if ($selected -ge 0 -and $selected -lt $list.Items.Count) {
        $list.SelectedIndex = $selected
    }
    $script:updatingUI = $false
}

function Add-Point {
    if ($script:running) { return }
    $pos = [System.Windows.Forms.Cursor]::Position
    $point = [PSCustomObject]@{
        X = $pos.X
        Y = $pos.Y
        Interval = [double]$numInterval.Value
    }
    [void]$script:points.Add($point)
    Refresh-List
    $list.SelectedIndex = $script:points.Count - 1
    $lblStatus.Text = "Ponto $($script:points.Count) salvo em X=$($pos.X), Y=$($pos.Y). F8 salva outro, F9 inicia a contagem."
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
    $lblCountdown.Text = "--:--.-"
    $lblStatus.Text = "Parado. Cliques executados nesta sessao: $($script:clickCount)."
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
    $lblStatus.Text = "Contando... ao zerar, clica no ponto 1 de $($script:points.Count). Deixe o jogo em foco. F10 para."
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

function Invoke-ClickAt($x, $y) {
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

$btnAdd.Add_Click({ Add-Point })

$btnRemove.Add_Click({
    if ($list.SelectedIndex -ge 0) {
        $script:points.RemoveAt($list.SelectedIndex)
        Refresh-List
        $lblStatus.Text = "Ponto removido."
    }
})

$btnClear.Add_Click({
    $script:points.Clear()
    Refresh-List
    $lblStatus.Text = "Lista limpa."
})

$btnStart.Add_Click({ Start-AutoClick })
$btnStop.Add_Click({ Stop-AutoClick })

$chkTop.Add_CheckedChanged({ $form.TopMost = $chkTop.Checked })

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
            Invoke-ClickAt $point.X $point.Y
            $lblCountdown.Text = "--:--.-"
            $lblStatus.Text = "Teste executado as $(Get-Date -Format 'HH:mm:ss') em X=$($point.X), Y=$($point.Y). Se o jogo nao reagiu, me avise."
        }
        return
    }

    if (-not $script:running) { return }

    $remaining = ($script:nextClickAt - $now).TotalSeconds
    $lblCountdown.Text = Format-Countdown $remaining
    if ($remaining -gt 0) { return }

    # Contagem zerou: executa o clique do ponto atual
    $point = $script:points[$script:currentIndex]
    $clickedIndex = $script:currentIndex
    Invoke-ClickAt $point.X $point.Y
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
    $lblStatus.Text = "Clicou no ponto $($clickedIndex + 1) as $lastClickTime (total: $($script:clickCount)). Contando para o ponto $($script:currentIndex + 1) de $($script:points.Count). F10 para."
})

$form.Add_FormClosing({ $timer.Stop() })
$timer.Start()
[void]$form.ShowDialog()
