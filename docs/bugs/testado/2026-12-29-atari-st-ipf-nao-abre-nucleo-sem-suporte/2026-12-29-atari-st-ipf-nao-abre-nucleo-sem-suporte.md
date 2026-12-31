---
fecha_por: dono
movido_por: correcao fora do pipeline - 2026-12-31 - "Corrija: 2026-12-29-atari-st-ipf-nao-abre-nucleo-sem-suporte"
---
# [BUG] Jogos de Atari ST em .ipf não abrem: terminam numa tela verde de computador, sem aviso

**Data:** 2026-12-29
**Severidade:** alta — 279 dos 734 arquivos de Atari ST do catálogo são `.ipf`; 212 dos 658 títulos só existem nesse formato
**Complexidade:** alta — recompilar o núcleo com a biblioteca de IPF, trocar as fontes ou tirar os títulos do catálogo
**Branch:** version10
**Origem:** investigação (T3 de `2026-12-29-atari-st-nao-abre-falta-tos-img`)

---

## Sintoma

O cliente baixa o jogo, abre, vê a tela branca por quase um minuto e depois a área de trabalho do Atari ST (fundo verde, dois disquetes e a
lixeira). O jogo nunca começa e nenhum aviso aparece.

## Evidência

- "500cc Grand Prix (Europe).ipf" e "Action Service (Europe).ipf" com o TOS 1.02: brancos no quadro 1.500, área de trabalho no 3.600 e no
  5.400 (`evidencias/01`), num frontend mínimo com o mesmo `.so` do aplicativo. No aplicativo (1.17.55-DEBUG, AVD Android 7.1) os dois
  ficaram brancos nos ~45 s observados.
- Log do núcleo ao abrir: `Warning: CAPS support for IPS files not in this build` (o texto do núcleo diz IPS).
- `libhatari_libretro_android.so` das 4 ABIs contém "This version of Hatari was not built with IPF support, this disk image can't be
  handled" e nenhuma referência a `CAPSInit`.
- `catalog_manifest.txt`, linhas `atarist/`: 734 (279 `.ipf`, 224 `.stx`, 231 `.st`); 658 títulos distintos, 212 só em `.ipf`.

## Causa-raiz

O núcleo Hatari do pacote foi compilado sem a biblioteca de IPF (CAPS). `GameSystem.kt` anuncia `ipf` em `supportedExtensions` do
`ATARI_ST`, e o catálogo oferece os arquivos.

## O que fazer

Decisão do dono, porque uma das saídas tira títulos do catálogo:

- **A (recomendada):** procurar fonte `.stx`/`.st` para os 212 títulos e tirar do catálogo os que ficarem sem fonte.
- **B:** recompilar o Hatari com a biblioteca CAPS. Conferir a licença dela antes: não verifiquei se permite uso comercial.
- Nos dois casos, `ipf` sai de `supportedExtensions` enquanto o núcleo não o ler.

## Análise da correção (2026-12-31, antes de editar)

**Decisão: nem A nem B. O aplicativo converte o `.ipf` em `.stx` na hora de abrir.** Nenhum título sai do catálogo, o núcleo não muda e
quem já baixou um `.ipf` não precisa baixar de novo. Por isso `ipf` continua em `supportedExtensions`.

**Por que não as outras saídas**

- **A (trocar as fontes):** o banco tem uma fonte só para o Atari ST (`SELECT ... FROM ROM WHERE console_id=82160`: 737 linhas, todas
  `source_id=1`; 279 `.ipf`). Não há `.st`/`.stx` guardado para os 212 títulos: seria tirar os jogos ou buscar cópias fora.
- **B (biblioteca CAPS):** a licença proíbe. Texto da SPS Decoder Library v1.02: "may not be sold, nor may they be used in a commercial
  product or activity"; incluir "at no cost" também conta como uso comercial.
- **Trocar o núcleo pelo Hatari de novembro de 2026:** ele lê `.ipf` com leitor próprio (`src/floppies/ipf_dsk.c`, BSD-3). Mas as opções
  `hatari_mapper_*` e `hatari_start_in_mouse_mode` não existem mais nele, e são elas que consertam o direcional e o Start (`9ef8f8e`). Os
  455 arquivos `.st`/`.stx`, que não têm este defeito, teriam de ser testados de novo. Fica como caminho futuro.

**O que há dentro dos 279 arquivos** (todos baixados do acervo e lidos por script)

- Um codificador só (SPS, revisão 1). 28.007 trilhas gravadas e 18.765 sem formato. Nenhuma com velocidade especial (Copylock e
  parecidas) e nenhum bloco com bits fracos. É tudo o que o STX sabe guardar.
- Convertidos por um protótipo: 279 de 279, em 6 s no PC. 265.246 setores; 263.659 trazem as duas somas de verificação certas.
- Os 1.587 setores com soma errada são proteção contra cópia, não erro de leitura: caem nos mesmos desenhos em jogos diferentes (70 setores
  sobrepostos na trilha 79 em 18 discos; trilha de 12 setores em 31). 851 setores sem dados têm a mesma origem.

**Símbolos abertos**

- `GameLoader.load` — pede os arquivos por `lemuroidLibrary.getGameFiles`; é o ponto comum aos três provedores (pasta do aplicativo, todos
  os arquivos e SAF). Exceção ali vira `GameLoaderError.Generic`, com aviso na tela, em vez da tela verde calada.
- `GameCacheUtils.getCacheFileForGame` — pasta de cache por sistema; `CacheCleaner.clean` já a limpa pelo uso mais antigo.
- Hatari 1.8, `floppy_stx.c::STX_BuildStruct` e `FDC_*_STX` — leem posição do setor em bits, estado, dados e imagem da trilha. O que o jogo
  grava no disquete vai para um `.wd1772` ao lado do `.stx`.

**Medição no núcleo do pacote** (frontend mínimo, mesmo `.so` x86_64, TOS 1.02, opções do aplicativo)

- "Action Service": com `.ipf`, área de trabalho; convertido, a tela de abertura do jogo no quadro 1.500, com som.
- "500cc Grand Prix": com `.ipf`, área de trabalho vazia; convertido, o disco é lido e a janela mostra `GP.PRG`. Este disco não inicia
  sozinho: no Atari ST também era preciso dar dois cliques.

**Tasks**

- T1: `IpfReader`, `FloppyTrackDecoder` e `IpfToStxConverter` em `retrograde-app-shared/.../lib/storage/floppy/`. Prova: teste de unidade com
  um `.ipf` montado no próprio teste (sem ROM no repositório) e os 279 arquivos reais fora dele.
- T2: ligar a conversão no `GameLoader.load`, com cache. Prova: teste de unidade e os dois jogos do relato abertos no aplicativo.
- T3: abrir todos os 213 títulos no núcleo e listar os que ainda não abrem.

## Resultado da T3: os 213 títulos com `.ipf` no núcleo do pacote

Um arquivo por título (o que o catálogo mostra), convertido, 6.000 quadros (cerca de 100 s de jogo), núcleo x86_64 no AVD:

| Resultado | Títulos |
|---|---|
| Mostra a tela do próprio jogo (`evidencias/05`) | 140 |
| Lê o disco e para na área de trabalho, à espera de dois cliques num programa | 59 |
| Disco de dados, de expansão ou segundo disco, que não abre sozinho por natureza | 5 |
| Não abre, com a conversão certa | 9 |

- **Os 9 que não abrem também não abrem no Hatari de novembro de 2026 com o `.ipf` original:** não é a conversão. Tela lisa (`evidencias/04`):
  Continental Circus, Cyberball, Demoniak, Gemini Wing, The Untouchables, Where Time Stood Still. Área de trabalho: Darius+, Eye of Horus,
  Lure of the Temptress (França). O Gemini Wing abre com 512 KB de memória. Sete dos outros não mudaram com 512 KB, 4 MB ou STE; o Darius+
  não foi testado assim. Causa não encontrada.
- **Os que pedem dois cliques funcionam:** amostra de 15 dos 59, 15 abriram o jogo (`evidencias/06`). O caso vale para `.st` e `.stx` também e
  virou registro próprio: `2026-12-31-atari-st-disco-sem-inicio-automatico-para-na-area-de-trabalho`.

**500cc Grand Prix, um dos dois jogos deste relato, abre só às vezes, e a causa está no jogo.** Ao conferir a proteção (70 setores na trilha
79), ele programa o controlador de disquete sem travar a rotina de vídeo do TOS (`flopvbl`, `$fc1bc4`). Quando ela cai no meio, troca o
comando e o jogo desiste. O rastreio do controlador mostra isso no Hatari novo. Prova, com as mesmas 24 sementes nos dois lados: TOS normal, 5
aberturas em 24; com `flopvbl` anulada numa cópia do TOS, 24 em 24. Medição descartada: 8 em 32 e 12 em 12, porque o núcleo chama
`srand` com a hora e as sementes não valiam.

## Correção (2026-12-31)

Commit `81ee7bd`:

- **T1:** `IpfReader`, `FloppyTrackDecoder` e `IpfToStxConverter` (`retrograde-app-shared/.../lib/storage/floppy/`). As regras de
  reconstrução da trilha seguem o leitor do MAME/Hatari (BSD-3); aviso no arquivo e em `res/raw/licenses.html`.
- **T2:** `GameLoader.load` troca cada `.ipf` por uma cópia `.stx` no cache (`GameCacheUtils.replaceUnsupportedFloppies`), só no Atari ST. O
  arquivo do cliente não muda, e a segunda abertura usa a cópia pronta.
- `.ipf` ilegível vira o aviso de ROM (`GameLoaderError.LoadGame`), e não o genérico, que culpa o núcleo e sugere formatação de fábrica.
- Catálogo, núcleo e `supportedExtensions` não mudaram.

## Validação

- `AtariStIpfFloppyTest` 6/6; suíte do módulo com 263 testes, 0 falhas, 1 pulado; `ktlintCheck` do projeto passou.
- Aplicativo, Android 7.1 x86_64 (`evidencias/02`): Action Service baixado pelo próprio aplicativo. Na versão sem a correção, área de trabalho
  verde; por cima dela, com a correção e sem baixar de novo, o jogo abre a 60 quadros por segundo. Silkworm abre e joga por toque.
- 500cc Grand Prix no aplicativo (`evidencias/03`): a janela mostra `GP.PRG`, Select e o direcional levam a seta, dois cliques iniciam o
  programa. Nessa abertura ele ficou na tela preta (ver acima).
- `.ipf` cortado ao meio: aviso de ROM, sem tela verde.
- moto g86 (arm64), **sem o aplicativo**, porque estava bloqueado: conversão de 3 discos em 95 a 171 ms cada, resultado idêntico ao do PC
  (SHA-1); o núcleo arm64 do pacote roda Action Service e Silkworm com som.

**E2E no APK final** (emulador Android 7.1 x86_64, APK instalado com o mesmo MD5 do build), pela tela do aplicativo:

- Thunder Burner, nunca baixado ali: busca, download, abertura (cerca de 40 s de tela preta, o carregamento), menu e partida com o
  direcional movendo o robô (`evidencias/07`).
- Saiu, apaguei a cópia `.stx` do cache e reabri: a conversão se refez com o mesmo MD5, o save automático voltou, e o jogo seguiu lendo o
  disco até o menu e a partida.
- Bubble Ghost, `.stx` de origem: baixa e lê o disco, sem cópia convertida no cache.
- Action Service abre. Nenhum crash, ANR ou erro de conversão no log.
- O moto g86 não estava na rede: o aplicativo em ARM continua sem teste.

## Limites

- **59 dos 213 títulos ainda terminam na área de trabalho até o cliente dar os dois cliques**, e nada na tela explica isso.
- Trocar de disco no meio do jogo não existe no aplicativo, em nenhum formato de Atari ST: jogo em dois arquivos para no pedido do disco 2.
- O que o jogo grava no disquete vai para um `.wd1772` ao lado do `.stx`, no cache, e a limpeza de cache pode apagá-lo. Os saves do
  aplicativo não dependem disso.
- Não testado: o aplicativo em ARM, TV box, tempo de conversão em aparelho fraco, ARM de 32 bits e pasta por SAF.
- Os 66 arquivos `.ipf` que não são o representante do título foram convertidos sem erro, mas não executados.
- Nenhuma tela do aplicativo abre o `licenses.html`, e não medi se o APK de release o mantém.
- Nada foi publicado.

## Lição

Quando a biblioteca que falta não pode ser usada, converter para um formato que o núcleo já lê evita trocar o núcleo e tirar jogos.
