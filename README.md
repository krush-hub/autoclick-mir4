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

O `AutoClique-MIR4-Android.apk` é a versão para celular. O código-fonte fica na pasta `android/` e o `build.sh` compila o APK.

### Como instalar

Baixe pela página de releases do GitHub: https://github.com/krush-hub/autoclick-mir4/releases

O Google Play Protect bloqueia a instalação direta do APK baixado da internet, porque o app usa a acessibilidade para tocar na tela por você. Por isso, na release vai também o **`AutoClique-MIR4-Instalador-PC.zip`**: baixe, extraia a pasta no PC, ative a depuração USB no celular (Configurações > Sobre o telefone > Informações do software > toque 7 vezes em "Número de compilação"; depois Configurações > Opções do desenvolvedor > Depuração USB), conecte o celular no cabo e rode o `Instalar-AutoClique.bat`. Instalando pelo PC, não precisa pausar o Play Protect. O APK avulso também fica na release para quem preferir instalar manualmente.

### Como usar no celular

A tela principal é simples (tema black/noturno): um card para cada modo e o card **Outros**. Toda configuração abre em popup — nada de tela extensa.

1. Toque em **Habilitar** no modo que quiser usar. Na primeira vez, o app guia a ativação da acessibilidade — ligue o **AutoClick by KRUSH** na lista. É isso que permite ao app tocar na tela por você.
2. Com o painel flutuante ligado, abra o MIR4. **Desabilitar** esconde o painel.
3. O painel flutuante é uma barrinha compacta só de ícones (arraste pelo **⠿**): **⊕** adiciona alvo, **⊖** remove o último, **▶/■** inicia/para, **⚙** abre o app e **✕** esconde o painel. Segurar um ícone mostra o nome da função; segurar um alvo remove ele.
4. Toque num alvo (no painel ou na lista de alvos das configurações do modo multi) para ajustar: tipo de ação (**clique** ou **deslize** de A até o marcador B amarelo), atraso antes de executar (ms ou s), duração do toque e duração do deslize (mínimo 300 ms).
5. Toque em **▶** para começar e **■** para parar na hora. Os alvos somem enquanto roda, para não atrapalhar o clique, e o painel mostra só a contagem de cliques ao lado do ■.

### Modos e opções

- **Multi alvos**: vários alvos em sequência, cada um com seu atraso, em loop.
- **Alvo único**: um alvo só, clicando no intervalo que você definir em **ms, segundos ou minutos**.
- **Modo speed**: 1 a 30 cliques por segundo, ignorando os atrasos.
- **Quando parar**: rodar sem parar, parar após N ciclos (voltas completas) ou parar após X minutos.
- **Variação aleatória do intervalo** (opcional, desligada por padrão): soma ou subtrai até esse tanto de segundos de cada espera. Só o tempo varia — o lugar do clique é sempre o mesmo.
- **Primeiro clique em 3s**: tempo para voltar ao jogo antes de começar.
- **Manter a tela acesa enquanto roda** (opcional).
- **Ajustes**: tamanho do alvo e do painel flutuante (pequeno/médio/grande) e valores padrão para alvo novo (tipo, atraso, duração do toque e do deslize).

### Macros no celular

No **Gerenciador de configurações** (card do modo multi alvos): monte os alvos e opções, digite um nome e toque em **Salvar**. Para usar outra configuração, selecione o nome na lista — carrega na hora. Dá para **renomear**, **excluir**, **exportar para um arquivo JSON** e **importar de um arquivo** (para compartilhar a configuração com outra pessoa ou guardar cópia). Como na versão de PC, o app tem memória da última sessão: ao abrir de novo, volta como estava.

### Atualização automática

Ao abrir, o app verifica sozinho se saiu versão nova nas releases do GitHub. Se houver, aparece um aviso com as novidades: toque em **Atualizar** e ele baixa e abre o instalador — sem precisar baixar arquivo na mão. Na primeira atualização, o Android pede uma liberação única para o app instalar atualizações ("Permitir desta fonte"); depois disso é direto. Também dá para verificar na mão em **Outros > Verificar atualização**. Nada é baixado sem você tocar em Atualizar.
