# AutoClique — MIR4

Autoclique simples para Windows, em um único arquivo (`AutoClique-MIR4.bat`), sem instalar nada. Você marca os pontos da tela, define o tempo de espera de cada um e ele clica na sequência, em loop, com um contador visível até o próximo clique.

<p align="center">
  <img src="screenshot.png" alt="AutoClique em execução, com o contador até o próximo clique" width="380">
</p>

## Como usar

1. Baixe o `AutoClique-MIR4.bat` e abra com dois cliques.
2. Aceite o pedido de permissão de administrador — é necessário para o clique chegar no jogo.
3. Abra o MIR4, coloque o mouse onde quer clicar e aperte **F8** para salvar o ponto. Pode salvar vários pontos, em lugares diferentes.
4. Ajuste o **tempo de espera** de cada ponto (selecione o ponto na lista, mude o tempo e clique em **Aplicar**).
5. Aperte **F9** para começar: o contador roda e, ao zerar, o clique acontece. Depois ele já começa a contar para o próximo ponto.
6. Aperte **F10** para parar.

## Teclas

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
