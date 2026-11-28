# [BUG] GameCube: Animal Crossing (USA, Canada) fica em tela preta e não passa do boot no moto g86

**Data:** 2026-11-27
**Severidade:** media — um título conhecido do GameCube não abre; o resto do app e os outros jogos de GameCube seguem funcionando
**Complexidade:** media (provisória; a passada 2 decide)
**Branch:** version10
**Origem:** investigação (achado no E2E da TASK-0019, feature `2026-11-25-resolucao-interna-sistemas-3d`)

---

## Sintoma

No **moto g86** (Android 16, arm64, toque, sem controle físico), com o APK debug do `c074701`, o **Animal Crossing
(USA, Canada)** de GameCube (`gc/Animal Crossing (USA, Canada).rvz`, id 26051 no banco do aparelho) abre numa tela
preta e fica assim por **mais de 5 minutos** (aberto às 17:45:59 de 2026-11-27). Não aparece imagem, mensagem de erro
nem tela de crash. Nas mesmas condições, outro jogo de GameCube (Mario Kart: Double Dash!! (Europe), id 76326) abriu
normalmente e foi usado no resto do teste.

## Evidência

### O arquivo está inteiro: medido, não é ROM truncada

No relatório da TASK-0019 (achado 5), escrevi que a ROM estava truncada só porque o arquivo tinha 19 MB. Essa hipótese
é **falsa**, e a medição abaixo a derruba:

- **Banco central (romsrepository, tabela `ROM`)**, `sanitizar_acervo.executar_sql`:
  `SELECT rom_id, console_id, source_id, path, link, format, size FROM ROM WHERE path LIKE 'Animal Crossing%'`

  | rom_id | path | size (banco) |
  |--------|------|--------------|
  | 383265 | `Animal Crossing (USA, Canada).rvz` | `19 MB` |
  | 383263 | `Animal Crossing (Australia).rvz` | `19 MB` |
  | 383264 | `Animal Crossing (Europe) (En,Fr,De,Es,It).rvz` | `78 MB` |

  As três estão em `huggingface.co/datasets/luistiagos/gamecube`, com `console_id 82825` e `source_id 1`.
- **Cabeçalho RVZ lido do servidor**, com `GET` e `Range: bytes=0-95`. A magia é `RVZ\x01`. O offset `0x24` tem dois
  u64 big-endian, `iso_file_size` e `wia_file_size`, e `wia_file_size` é o tamanho que o próprio arquivo declara ter:

  | arquivo | HTTP | Content-Range (total) | `iso_file_size` | `wia_file_size` |
  |---------|------|-----------------------|-----------------|-----------------|
  | USA, Canada | 206 | 19.459.780 | 1.459.978.240 | **19.459.780** |
  | Australia | 206 | 19.422.828 | 1.459.978.240 | **19.422.828** |
  | Europe | 206 | 81.985.812 | 1.459.978.240 | **81.985.812** |

  Nas três versões, o tamanho servido é igual ao declarado. Ser pequeno é normal no RVZ: o formato descarta o enchimento
  do disco de 1,46 GB, e a versão europeia é maior porque tem 5 idiomas.
- **No aparelho**, `/storage/emulated/0/Android/data/app.retrogamesystem.debug/files/roms/gc/Animal Crossing (USA, Canada).rvz`
  tem 19.459.780 bytes, o mesmo valor do servidor e do cabeçalho. O download terminou inteiro.

**Limite da medição:** ela prova que o arquivo não está cortado, mas não prova que o conteúdo está correto. Faltam o
hash do disco contra o Redump e o *Verify* do Dolphin.

### Mesmo jogo travado em produção

Em `docs/bugs/aberto/2026-08-09-anr-inicializar-jogo-runongl-thread/…md` (seção "Confirmação em produção (1.17.25)"),
os erros **9519–9522** da telemetria vêm do **Animal Crossing de GameCube** num Samsung SM-X620 (Galaxy Tab S10 FE),
entre 17:32 e 17:40 de 2026-10-07. Foram quatro `serializeSRAM` seguidos, em `exit-save` e `background-save`, e o dump
mostra `GLThread 1 state=RUNNABLE` em `LibretroDroid.step`. É o mesmo desenho do MKDD no S20 FE
(`docs/bugs/aberto/2026-11-26-gamecube-mario-kart-double-dash-trava-tela-dolby-s20-fe/`). Por isso este bug fica
registrado como **parente** daquele, mas isso é pista, não causa.

### O que não foi coletado

- Logcat do boot: o Dolphin não registra `VIDEOFRAMES`, e eu não gravei `adb logcat` em arquivo antes de abrir o jogo
  (ver a Lição do bug do MKDD).
- Teste com o modo dual-core desligado (`dolphin_main_cpu_thread`, opção exposta pela TASK-0022).
- Teste com a versão Australia ou Europe.

O aparelho saiu do adb com 1% de bateria logo depois.

## O que fazer

### 1. Validação de ROM pelo tamanho na skill `sanitizar-acervo` (pedido do dono, 2026-11-27)

Pedido explícito do dono: o tamanho passa a ser validado na skill de sanitização que já existe, aplicada direto no
romsrepository. **Ela não corrige este bug**: o Animal Crossing passa nas duas regras abaixo, como mostra a Evidência.
O que ela faz é pegar a causa que eu supus aqui (upload cortado ou `size` errado no banco) no acervo inteiro, antes de
ela chegar ao cliente.

O conserto fica em outro repo: `retrobatnew`, `source/skills/sanitizar-acervo/` (fonte única da skill, ligada por
junction em `~/.claude/skills`). Símbolos abertos em 2026-11-27:

- `scripts/sanitizar_acervo.py::cmd_auditar`: já busca `size` em cada linha (`_buscar_rows_rom`, que faz
  `SELECT rom_id, console_id, source_id, path, link, format, size`), mas hoje só grava o `content_length` HTTP em
  `auditoria-completa.tsv` e **nunca o compara com nada**.
- `checar_link_http` devolve `(status, tamanho)`. Primeiro tenta `HEAD` e, se receber 405/501, repete com
  `GET Range: bytes=0-0`. O tamanho vem de `_extrair_tamanho_headers`, que prefere o total do `Content-Range` e depois
  o `Content-Length`. Se a requisição falhar, o tamanho volta `None`.
- `provar_download` só confere o tamanho exato quando alguém passa o `size` (fluxos `buscar-fontes`/`corrigir-urls`),
  nunca na auditoria.

Regras a acrescentar ao `auditar`, com veredito novo `veredito_tamanho` por linha:

1. **`size` do banco contra o tamanho HTTP.** Contagem medida na tabela `ROM`, com 201.247 linhas:

   | formato de `size` | linhas |
   |-------------------|--------|
   | vazio | 62.043 |
   | `N unidade` (`19 MB`, `31.6MB`, `3.02 GB`) | 101.103 |
   | só dígitos | 10.736 |
   | outro (ex.: `24.02 KiB`) | 27.365 |

   O parser precisa aceitar `B/K/KB/KiB/M/MB/MiB/G/GB/GiB`, com ou sem espaço. A fonte usa `MB` como MiB: `78 MB` é
   81.985.812 bytes = 78,19 MiB. Por isso a tolerância é o arredondamento do último dígito escrito, nas duas
   convenções (10^n e 2^n). Linha divergente fica `TAMANHO_DIVERGENTE`; `size` vazio fica `SEM_SIZE`, que é aviso e
   não erro.
2. **Tamanho que o próprio arquivo declara contra o tamanho HTTP** (pega upload cortado mesmo com o banco certo).
   - RVZ/WIA: Range dos primeiros 96 bytes, magia `RVZ\x01`/`WIA\x01` e u64 big-endian `wia_file_size` em `0x2C`.
   - ZIP: Range no fim do arquivo, com o EOCD (`PK\x05\x06`) presente e coerente.
   - 7z: o *start header* dá `next_header_offset + next_header_size + 32`.
   - CHD e demais formatos: `NAO_MEDIDO`, nunca `OK`.

   Divergência fica `TRUNCADA`.
3. **Saídas:** colunas `size_banco`, `size_declarado` e `veredito_tamanho` em `auditoria-completa.tsv`, um arquivo novo
   `tamanho-divergente.tsv` com o schema do `backup-mortas.tsv` e contagens por sistema no `resumo.json`. A Etapa 1 do
   `SKILL.md` passa a documentar isso.
4. **Aplicar no romsrepository** segue as regras da skill: dry-run, backup TSV em `%TEMP%\sanitizar-acervo\` e OK do
   dono. Com `TAMANHO_DIVERGENTE` e arquivo íntegro, corrige-se o `size` do banco. Com `TRUNCADA`, a linha vira candidata
   a reposição (Etapa 3) ou a `apagar_linhas_mortas.py --sem-exigir-404 --motivo "..."`.
5. **Testes** em `tests/test_sanitizar_acervo.py`, offline, com o `_FakeResponse` que o arquivo já tem:
   - parser de `size` nos quatro formatos medidos;
   - RVZ com o cabeçalho dos três Animal Crossing acima, que deve dar `OK`;
   - o mesmo RVZ com `Content-Range` menor que `wia_file_size`, que deve dar `TRUNCADA`;
   - ZIP sem EOCD, que deve dar `TRUNCADA`;
   - CHD, que deve dar `NAO_MEDIDO`.

   Controle positivo: o teste de `TRUNCADA` falha no código atual.

### 2. Causa da tela preta (passada 2, ainda não feita)

Investigar no aparelho, gravando `adb logcat` em arquivo **antes** de abrir o jogo (linhas `I[BOOT]` do Dolphin).
Depois repetir com o dual-core desligado e com a versão Australia ou Europe.

## Passada 2 (2026-11-28): análise antes de editar

**Item 2 (tela preta) não avançou:** `adb devices` vazio; o moto g86 não está conectado. Segue pendente, com o mesmo
roteiro.

**Item 1 (skill `sanitizar-acervo`)**, símbolos abertos em `retrobatnew/source/skills/sanitizar-acervo/`
(a pasta `retrobatnew` **não é repositório git**: a mudança não tem commit, fica só no disco):

- `scripts/sanitizar_acervo.py::cmd_auditar`: deduplica URLs, roda `checar_link_http` num `ThreadPoolExecutor` com
  `requests.Session` por thread, grava `auditoria-completa.tsv` (8 colunas, `content_length` sem comparação),
  `backup-mortas.tsv` (`rom_id, console, source_id, path, link`) e `resumo.json`. Retorna o dict do resumo.
- `checar_link_http`: devolve `(status, tamanho)`; em erro devolve `("TIMEOUT"|"ERRO:*", None)`, sem exceção.
- `catalogs/tools/romsrepository/apagar_linhas_mortas.py` lê o TSV por `csv.DictReader` (nome de coluna): colunas a
  mais no `tamanho-divergente.tsv` não quebram o consumo.
- Testes existentes de `auditar` mockam `checar_link_http` com links `.ngc`/`.iso`/`.zip` morto: com a medição de
  cabeçalho só para `.rvz/.wia/.zip/.7z` **vivos**, nenhum deles passa a fazer rede.

Tasks:
1. `interpretar_size_banco`/`size_banco_confere` (regra 1), aceitando `round` ou `floor` do último dígito, nas bases
   1000 e 1024. Teste: os quatro formatos medidos.
2. `medir_tamanho_declarado` (regra 2): RVZ/WIA (`wia_file_size` u64 BE em `0x2C`), ZIP (EOCD no sufixo de 65.557
   bytes, `cd_offset + cd_size == posição do EOCD`; ZIP64 só presença), 7z (start header). Resposta que não seja 206 →
   `NAO_MEDIDO`. Teste: os 3 Animal Crossing `OK`, RVZ cortado `TRUNCADA`, ZIP sem EOCD `TRUNCADA`, CHD `NAO_MEDIDO`.
3. `cmd_auditar`: colunas `size_banco`, `size_declarado`, `veredito_tamanho`; `tamanho-divergente.tsv`; contagens no
   `resumo.json`; flag `--sem-cabecalho` para pular a regra 2. `SKILL.md` Etapa 1 documenta.

## Correção do item 1 (2026-11-28)

Feita como planejada em `retrobatnew/source/skills/sanitizar-acervo/` (sem git: só no disco, sem commit):
`scripts/sanitizar_acervo.py` ganhou `interpretar_size_banco`, `size_banco_confere`, `medir_tamanho_declarado`
(+ `tamanho_declarado_zip`, `tamanho_declarado_cabecalho`, `_ler_range`) e `veredito_tamanho`; o `cmd_auditar` grava
`size_banco`/`size_declarado`/`veredito_tamanho`, o `tamanho-divergente.tsv` e as contagens no `resumo.json`; flag
`--sem-cabecalho`. `SKILL.md` Etapa 1 ganhou a subseção "Validacao de tamanho". Desvio: `SIZE_ILEGIVEL` (aviso) para
`size` que o parser não entende, que o plano não previa.

**Validação:**
- `python -m pytest tests/test_sanitizar_acervo.py`: 28 passaram (8 novos em `TamanhoTests`, incluindo um `cmd_auditar`
  ponta a ponta). Controle positivo: contra o script de antes, 10 falham.
- Real, só leitura (`executar_sql` + `checar_link_http` + `medir_tamanho_declarado`), `path LIKE 'Animal Crossing%'`:
  os três `.rvz` dão `OK` com `size_declarado` = HTTP (19.459.780 / 19.422.828 / 81.985.812), o
  `Animal Crossing - Amiibo Festival (Europe) … .zip` (`3.02 GB`, 3.246.070.134 bytes) dá `OK` pelo EOCD, e o rom_id
  466969 (HTTP 403, `size` nulo) fica `SEM_SIZE`.
- **Não rodado:** a auditoria do acervo inteiro e qualquer escrita no romsrepository (Etapa 4 exige dry-run, backup e
  OK do dono).

## Passagem de bastão (2026-11-28)

**Feito:** item 1. **Falta:** item 2 (causa da tela preta), que precisa do moto g86 no adb (estava desconectado).
Próximo passo exato: conectar o g86; `adb logcat > arquivo` (filtrar `I[BOOT]`/`Dolphin`) **antes** de abrir o
deep link do id 26051; anotar onde o boot para; repetir com "Modo dual-core" desligado (menu ▸ Configurações,
TASK-0022) e com a versão Australia ou Europe. Opcional ao dono: rodar `auditar` no acervo inteiro para ver quantas
linhas caem em `TRUNCADA`/`TAMANHO_DIVERGENTE`.
