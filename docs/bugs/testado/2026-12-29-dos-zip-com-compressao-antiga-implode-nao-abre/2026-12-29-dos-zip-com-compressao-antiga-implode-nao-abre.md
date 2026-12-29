---
fecha_por: dono
movido_por: correcao fora do pipeline - 2026-12-29 - "termine os bugs [...] faça as provas que faltam, mova para testado/ e dê push do commit aa5f89c"
---
# [BUG] Jogo de DOS baixa e não abre quando o zip usa a compressão antiga "implode"

**Data:** 2026-12-29
**Severidade:** baixa — 1 título confirmado; numa amostra de 158 outros zips de DOS, nenhum tem o problema
**Complexidade:** baixa — evitar abrir o zip à toa, ou tratar o erro, na escolha da ROM de dentro do zip
**Branch:** version10
**Origem:** investigação (prova da correção de `2026-12-28-neo-geo-pocket-24-jogos-baixam-e-nao-abrem-arquivo-cru-com-nome-zip`)

---

## Sintoma

O cliente abre "'Nam 1965-1975" (DOS), já baixado, e recebe a tela "Parece que o núcleo do Libretro teve um problema
inesperado". Repetir ou limpar o cache não muda.

Visto no AVD `lemu_api25_2gb` (Android 7.1, x86_64), arquivo posto por `adb push` no caminho do catálogo e aberto pelo deep link.
Em outras versões do Android não foi medido.

## Evidência

- Arquivo: `dos/'Nam 1965-1975 (En)(De)(Fr)(It) (1991)(Domark Software Ltd.) [Strategy].zip`, 777.456 bytes, zip de verdade.
  Pelo `zipfile` do Python: 48 entradas, 45 com método 6 (implode), 2 com 0 e 1 com 8.
- **Falha igual antes e depois** da correção de 2026-12-28, então não veio dela: 1.17.53-DEBUG e 1.17.55-DEBUG dão
  `java.util.zip.ZipException: invalid CEN header (bad compression method)`.
- Pilha na 1.17.53: `ZipFile.<init>` <- `GameCacheUtils.findInnerRomEntry` <- `AllFilesStorageProvider.resolveZipEntryName` <-
  `getGameRom`.
- **Alcance:** 160 títulos sorteados dos 11.966 de `dos/` em `assets/catalog_manifest.txt`, lendo o índice do zip por HTTP Range:
  158 lidos por inteiro, 0 com método diferente de 0 e 8; 2 lidos só em parte. É amostra: diz que é raro, não quantos são.

## Causa-raiz

`getGameRom` abre todo `.zip` com `java.util.zip.ZipFile` para procurar dentro dele uma ROM com a extensão do sistema. No Android, o
`ZipFile` recusa o arquivo inteiro se uma entrada usa método diferente de 0 e 8. O erro sobe até o `GameLoader`, que mostra a tela
genérica.

## Hipóteses descartadas

- **Regressão da correção de 2026-12-28:** a versão anterior falha igual, com o mesmo erro.
- **Arquivo cru com nome de zip:** o arquivo começa com `PK` e o índice é válido.

## O que fazer

Aprovado pelo dono em 2026-12-29. Vai na mesma mudança de `2026-12-29-amiga-varios-disquetes-provedor-de-arquivo-nao-e-fixo`.

- **O núcleo tem o descompactador:** `Zip_ImplodeUnpacker` aparece em `libdosbox_pure_libretro_android.so` nas 4 ABIs. Falta ver o
  jogo abrir.
- **T1:** na função única de `GameCacheUtils`, se o `ZipFile` recusa o arquivo e o sistema declara `zip` (o núcleo lê zip sozinho),
  entregar o arquivo inteiro. Nos outros sistemas o erro continua subindo.
- **T2:** `GameLaunchTaskHandler.isRomFileActuallyCorrupted` trata qualquer `ZipException` como arquivo estragado e apaga a ROM. Passa a
  poupar o zip cujo índice está inteiro.
- **T3:** teste JVM com zip de método 6; na tela, este título antes e depois, e um DOS comum como controle.

## Correção

Commit `aa5f89c`. `GameCacheUtils.resolveLocalRom` entrega o zip inteiro quando o `ZipFile` o recusa, o núcleo lê zip e o índice está
completo (`hasCompleteZipIndex`). `isRomFileActuallyCorrupted` usa a mesma checagem e não apaga mais esse zip.

## Validação (2026-12-29, AVD `lemu_api25_2gb`, Android 7.1 x86_64)

- **Antes:** `ZipException` e tela de erro. **Depois:** menu do DOSBox Pure com `NAM.EXE` e `NAMEGA.BAT` (`evidencias/01`), e o zip
  continua na pasta com 777.456 bytes.
- **`NAM.EXE` pelo botão B:** o programa inicia, e o jogo congela ao trocar o modo de vídeo. Não vem do zip: o mesmo jogo regravado com
  compressão comum (48 arquivos, CRC igual) congela com a tela idêntica pixel a pixel. É outro defeito, que atinge também zip comum:
  `2026-12-29-dos-congela-quando-o-jogo-troca-o-modo-de-video`.
- **Descompactação provada:** com a espera daquele defeito anulada na memória do processo de teste, o 'Nam, do zip original, chega à
  abertura com a arte e a escolha de idioma (`evidencias/02`).
- **Controle:** "Commander Keen 7" do catálogo (zip comum) abre o menu e roda o `KEEN7.BAT` como antes. O mesmo jogo regravado inteiro em
  "implode" (21 arquivos, conferidos pelo 7-Zip) roda até a tela de título, também com a espera anulada (`evidencias/03`).
- Suíte: 248 testes, 0 falhas, 1 pulado.

## Estado

Corrigido e provado no emulador. Não publicado. O 'Nam também congelava depois de iniciar, por outro defeito, corrigido no commit
`cb104c3` (`2026-12-29-dos-congela-quando-o-jogo-troca-o-modo-de-video`). Com os dois, chega à abertura.
