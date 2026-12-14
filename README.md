# AutoClique MIR4 by KRUSH

Autoclique simples para Windows, em um único arquivo (`AutoClique-MIR4.bat`), sem instalar nada e sem janela de CMD atrás. Você marca os pontos da tela, define o tempo de espera de cada um e ele clica na sequência, em loop, com um contador visível até o próximo clique.

<p align="center">
  <img src="screenshot.png" alt="AutoClique em execução, com o contador até o próximo clique" width="380">
</p>

## Como usar

1. Baixe o `AutoClique-MIR4.bat` e abra com dois cliques. Só abre a janelinha do programa, sem CMD atrás.
2. Aceite o pedido de permissão de administrador logo de cara — é necessário para o clique chegar no jogo.
3. Abra o MIR4, coloque o mouse onde quer clicar e aperte **F8** para salvar o ponto. Pode salvar vários pontos, em lugares diferentes.
4. Ajuste o **tempo de espera** de cada ponto (selecione o ponto na lista, mude o tempo e clique em **Aplicar**).
5. Aperte **F9** para começar: o contador roda e, ao zerar, o clique acontece. Depois ele já começa a contar para o próximo ponto.
6. Aperte **F10** para parar.

## Macros (configurações salvas)

Monte os pontos e as opções do seu jeito, digite um nome no campo **Macro** (ex.: `Macro 1`, `Invocação`, `Coleta`) e clique em **Salvar macro**. Para usar outra configuração pronta, é só selecionar o nome na lista — pontos, tempos e opções carregam na hora. O botão **Excluir** apaga a macro selecionada.

Além disso, o programa tem memória: ao fechar e abrir de novo, ele volta exatamente como estava, com os pontos e opções da última sessão, pronto para apertar o F9. As macros ficam guardadas no arquivo `AutoClique-MIR4-macros.json`, criado ao lado do `.bat` — se mover o programa de pasta, leve esse arquivo junto para manter suas macros.

## Modo speed (cliques por segundo)

Para situações em que precisa clicar muito rápido no mesmo lugar — por exemplo, gastar pontos em uma técnica — marque **Modo speed** e escolha quantos **cliques por segundo** (de 1 a 50; 5, 10, 15...). Nesse modo os tempos de espera de cada ponto são ignorados: ele clica nos pontos da sequência nesse ritmo, sem parar, até apertar **F10**. Com um ponto só, é clique atrás de clique no mesmo lugar.

O modo speed e a velocidade escolhida também ficam salvos na macro e na memória da última sessão.

## Teclas de atalho do programa

| Tecla | Ação |
|---|---|
| **F7** | Testa o ponto selecionado (clica uma vez, após 3 segundos) |
| **F8** | Salva a posição atual do mouse como um ponto |
| **F9** | Inicia a contagem |
| **F10** | Para |

## Opções

- **Variação aleatória +/-**: soma ou subtrai até esse tanto de segundos de cada espera.
- **Repetir a sequência**: número de voltas completas (0 = sem parar).
- **Voltar o mouse**: após cada clique, o mouse retorna para onde estava.
- **Minimizar ao iniciar** e **sempre por cima**: comportamento da janela.
- **Primeiro clique em 3s**: pula a espera do primeiro ponto na largada.

## Observações

- Os pontos são posições fixas da tela: se mover a janela do jogo ou mudar a resolução, salve os pontos de novo.
- Deixe o jogo em foco durante a contagem; se a janela do autoclique tomar o foco, o jogo pode ignorar o clique.
- A janela mostra quantos cliques já foram executados e a hora do último.

> ⚠️ Automação pode violar as regras do jogo e gerar punição na conta. Use por sua conta e risco.

## Versão Android (MIR4 mobile)

O `AutoClique-MIR4-Android.apk` é a versão para celular, com as mesmas ideias da versão de PC: pontos em sequência com tempo de espera, modo speed em cliques por segundo, macros salvas e memória da última sessão. O código-fonte fica na pasta `android/` e o `build.sh` compila o APK.

Como usar no celular:

1. Instale o APK (o Android vai pedir permissão para instalar de fonte desconhecida).
2. Abra o app e toque em **Ativar acessibilidade** — ligue o **AutoClique MIR4** na lista. É isso que permite ao app tocar na tela por você.
3. Volte ao app, toque em **Mostrar controles flutuantes** e abra o MIR4.
4. No painel flutuante, toque em **+ Ponto** e arraste o alvo numerado para onde quer clicar. Repita para vários pontos. Segurar um alvo remove ele.
5. Ajuste os tempos de espera de cada ponto no app, ou ligue o **modo speed** (1 a 30 cliques por segundo).
6. No painel flutuante, toque em **Iniciar** para começar e **Parar** para parar na hora. Os alvos somem enquanto roda, para não atrapalhar o clique.
