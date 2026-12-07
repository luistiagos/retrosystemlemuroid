# Início ▸ Descubra com rolagem infinita

Pedido do dono: na fileira "Descubra" da tela inicial, carregar sempre mais títulos ao passar para o lado.

## Análise

### Símbolos abertos
- `mobile/feature/home/HomeViewModel.kt::discoveryGames` — pegava os 300 mais populares com capa
  (`selectTopPopularWithCovers`), sorteava 1 por sistema entre os 10 primeiros, embaralhava e cortava em 10.
  Como a query é um `Flow`, qualquer escrita em `games` (favoritar, jogar) sorteava a fileira de novo.
- `HomeLayouts.kt::gamesRow` — `LazyRow` única para Recentes, Favoritos e Descubra, em pé (`HomePortrait`) e
  deitado (`HomeLandscape`). `HomeLayoutData.heroGame` usa o primeiro da Descubra quando não há recentes.
- `HomeScreen.kt` — monta o `HomeLayoutData`; o que não vem do `UIState` entra por `HomeExtras`.
- TV (Leanback, `tv/home/TVHomeFragment.kt`): **não tem fileira Descubra**; fora do escopo.

### Medição (prebuilt-db do build, `python sqlite3`)
- Capa + `popularityIndex > 0`: 4.468 jogos; com `isRepresentative = 1`: **2.811**, em 41 sistemas.
- A consulta `SELECT id, systemId … ORDER BY popularityIndex DESC, id` leva 18 ms no PC (usa o índice
  `index_games_popularityIndex`).
- Os 300 mais populares cobrem 24 sistemas (são os que aparecem na primeira tela hoje).

### Desenho
- Uma sequência de ids por sessão (semente fixa no ViewModel), montada em **rodadas**: 1 jogo por sistema por
  rodada, os mais populares primeiro (blocos de 10 embaralhados). A 1ª rodada só tem os sistemas dos 300 mais
  populares, para a primeira tela continuar como era.
- A tela mostra um prefixo da sequência (20, depois de 20 em 20), pedido quando faltam 5 capas para o fim.
- Só representantes: sem isso as variantes do mesmo título se repetiriam na rolagem.
- Mudança no catálogo (ex.: "Excluir do catálogo") preserva o que já está na tela.
- Busca das linhas em blocos de 500 ids: Android antigo aceita no máximo 999 variáveis num `IN (...)`.

### Descartado
- Paging 3 sobre a query: não faz o rodízio por sistema (viraria uma fileira quase só de PSX, 631 jogos).
- Carregar os 2.811 `Game` de uma vez: memória à toa em aparelho de 1 GB.
- Repetir a lista ao chegar no fim: 2.811 itens já bastam, e repetir quebraria a chave única da `LazyRow`.

## Tasks
1. `GameDao`: `selectDiscoverCandidates()` e `observeByIds(ids)`.
2. `home/DiscoverFeed.kt` (lógica pura) + `DiscoverFeedTest` (sem repetição, cobre tudo, rodízio, prefixo preservado).
3. `HomeViewModel`: sequência + limite + `loadMoreDiscovery`.
4. `HomeScreen` / `HomeLayouts`: gatilho de fim de fileira só na Descubra.
5. Validar no aparelho ou AVD: rolar a fileira em pé e deitado.

## Validação (2026-12-07, AVD `lemu_api25_2gb`, Android 7.1)
- `:lemuroid-app:testFreeBundleDebugUnitTest --tests '*DiscoverFeedTest'`: 6 testes, 0 falhas.
- `ktlintCheck` completo e `assembleFreeBundleDebug`: passaram.
- Em pé: fileira rolada com centenas de arrastos, sem erro no logcat; posição mantida ao trocar de aba e voltar.
- Build temporário com `DISCOVER_PAGE_SIZE = 1200` (força a consulta em blocos acima de 999 ids): sem
  `SQLiteException`; fonte restaurada depois.
- Deitado (`wm size 1920x1080`): a fileira carrega mais ao rolar.
- Não testado: aparelho físico (nenhum conectado) e navegação por D-pad.
