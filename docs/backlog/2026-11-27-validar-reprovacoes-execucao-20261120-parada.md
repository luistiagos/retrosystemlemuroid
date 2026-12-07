# [BACKLOG] `pipeline.py validar` com 11 reprovações: finalização da execução 20261120-2117 parada há ~6 dias

**Data:** 2026-11-27
**Origem:** sessão da TASK-0022 (`docs/bugs/aberto/2026-11-26-gamecube-mario-kart-double-dash-trava-tela-dolby-s20-fe/`),
fora do escopo dela. O dono pediu para outra sessão organizar.

Nada aqui é defeito de código do app: as 11 reprovações são pastas de estado diferentes da que o motor deriva do git.

## Comandos (raiz do repo)

```
H="C:/Python314/python.exe $HOME/.claude/skills/pipeline-global/scripts/pipeline.py --projeto ."
$H status     # estado das execuções
$H validar    # as reprovações abaixo
$H gerar      # move tasks e reescreve README/STATUS; recusa com execução aberta
```

## O que foi medido (2026-11-27, `HEAD` = `4ebeda5`)

`$H status`:

```
execucao 20261120-2117  fluxo principal origin/version10  ondas: 3  slot de teste: livre  fila: -
   1 desdobrada  2026-11-20-publicacao-manual-sem-commit-versao-duplicada
   2 desdobrada  2026-11-20-publicacao-sobrescreve-apk-antes-do-anuncio
   3..8 retest   TASK-0011, TASK-0012, TASK-0013, TASK-0014, TASK-0015, TASK-0016
PARADO (sem cutucadas): finalizacao/finalizacao ha 9273 min, 2 cutucadas sem transicao; precisa do dono (`claude attach`; `reconcile --fix` cutuca de novo)
finalizacao: rodando
relatorio da execucao: C:\projects\lemuroid\.bugfix-pipeline-Lemuroid\runs\20261120-2117-relatorio.md
```

`$H gerar` → `ERRO: execucao 20261120-2117 aberta (a finalizacao esta rodando): o gerar nao move pasta nem reescreve
README com lane viva (EARS-9); nada foi escrito.`

`$H validar` → `11 reprovacao(oes) em 153 demanda(s), 22 task(s)`, em três grupos:

### Grupo A — execução 20261120-2117 (8), já existiam antes de 2026-11-26

| Item | Pasta | Derivada | Motivo do motor |
|---|---|---|---|
| `docs/bugs/testado/2026-11-20-publicacao-manual-sem-commit-versao-duplicada/` | `testado/` | `no-ar/` | Aceitação passou e `publicado/1.17.40` contém todas as tasks |
| ↳ `TASK-0011`, `TASK-0012`, `TASK-0015` | `tasks/implementado/` | `no-ar/` | concluídas e publicadas em `publicado/1.17.40` |
| `docs/bugs/testado/2026-11-20-publicacao-sobrescreve-apk-antes-do-anuncio/` | `testado/` | `no-ar/` | idem |
| ↳ `TASK-0013`, `TASK-0014`, `TASK-0016` | `tasks/implementado/` | `no-ar/` | idem |

Quem move: a Finalização da execução (o `gerar --finalizacao` na lane dela).

### Grupo B — demanda do MKDD (2), novas e esperadas

| Item | Pasta | Derivada | Motivo |
|---|---|---|---|
| `docs/bugs/aberto/2026-11-26-gamecube-mario-kart-double-dash-trava-tela-dolby-s20-fe/` | `aberto/` | `implementado/` | tasks implementadas, sem `evidencias/aceitacao.md` |
| ↳ `TASK-0022` | `tasks/aberto/` | `implementado/` | `chore: concluir TASK-0022` em `28e9c16`; sem tag `publicado/*` |

Quem move: `$H gerar` (sem `--finalizacao`), que hoje recusa por causa do grupo A.

### Grupo C — feature de resolução interna (1), trabalho sem commit de outra sessão

- `docs/features/aberto/2026-11-25-resolucao-interna-sistemas-3d/tasks/aberto/TASK-0021-desmume-padrao-do-ds.md`: a task
  cita a demanda em `demandas`, mas o `tasks:` da demanda não lista `TASK-0021`. Em 2026-11-27 o arquivo estava
  **não versionado** (`??`), junto com edições sem commit em `design.md`, `spec.md` e `TASK-0018`: há outra sessão
  trabalhando nessa feature no mesmo checkout.

## O que fazer (em ordem)

1. **Destravar ou encerrar a execução 20261120-2117.** Ler o relatório da execução (caminho acima) e o `status` para
   entender por que a finalização não transiciona; o próprio motor sugere `claude attach` (sessão da finalização) ou
   `$H reconcile --fix` (cutuca de novo). As duas demandas já estão publicadas na `1.17.40`: o esperado da finalização é
   movê-las, com as 6 tasks, para `no-ar/`. **Decisão do dono** se a finalização não andar.
2. Com a execução fechada (`status` sem lane viva): `$H gerar`. Esperado: TASK-0022 → `tasks/implementado/`, README da
   demanda do MKDD e `docs/STATUS.md` reescritos. A demanda do MKDD **continua** derivando `implementado/` até a
   Aceitação (teste da cliente depois da publicação; ver a demanda). Se o `gerar` não mover a pasta da demanda, é o
   esperado: ele só move demanda com `--finalizacao`.
3. `$H validar` de novo e commitar o que o `gerar` mudou, **arquivo por arquivo**.
4. Grupo C: **não mexer** sem combinar com a sessão da feature. Quem cria a TASK-0021 acrescenta o id ao `tasks:` da
   demanda `2026-11-25-resolucao-interna-sistemas-3d` no mesmo commit da task. Se a outra sessão já tiver acabado e o
   arquivo continuar solto, perguntar ao dono.
5. Fechar este backlog: `$H validar` sem reprovação dos grupos A e B.

## Regras que valem aqui (do roteiro do motor, `~/.claude/skills/pipeline-global/modos/bug.md`)

- Nunca `git mv` de estado à mão sem o carimbo `movido_por: <nome> - <AAAA-MM-DD> - "<frase do dono>"`, e só a pedido do
  dono. Nunca editar o `README.md` gerado da demanda nem o `docs/STATUS.md`.
- Outras sessões usam o mesmo checkout (memória `sessoes-paralelas-mesmo-checkout`): `git status` antes de cada commit e
  `git add` só dos arquivos tocados.
- O branch `version10` estava 3 commits à frente de `origin/version10` (`812345a`, `28e9c16`, `4ebeda5`, TASK-0022), sem
  push. Push só a pedido do dono.

## Passo 1: resultado da análise (2026-11-27, `HEAD` = `914461e`)

**A finalização não está travada em trabalho: ela terminou tudo menos o portão `final-done`, que recusa por bug do
motor.** Nada nela anda retomando a sessão.

- Ledger (`C:\projects\lemuroid\.bugfix-pipeline-Lemuroid\state.json`, `final`): `publicar` gravado em
  2026-11-20T22:19 (docs `f637a0c4d8`, as duas demandas para `testado/`, publicação `sem-publicacao`, telemetria
  `sem-candidatas`); `sync` em 23:23 sem pendência; briefing em `runs/20261120-2117-briefing.md`; `nudges: 2`.
- Última mensagem da sessão `ef173999` (transcript
  `~/.claude/projects/c--projects-lemuroid-Lemuroid/ef173999-bc79-4083-b338-bc3c223cc009.jsonl`): "o portão ainda
  recusa no C4: ele procura as duas demandas desdobradas em `docs/bugs/aberto/<id>`, mas elas estão em `testado/`.
  Nenhum comando do helper corrige isso, e o roteiro proíbe editar o `state.json`. Retomar de novo sem corrigir o
  helper vai dar o mesmo resultado." `claude logs ef173999` não responde (`connect ENOENT \.\pipe\cc-daemon-*`):
  a sessão nem está viva no gerenciador.
- `$H final-check` hoje:
  - `[FALTA] C2`: árvore principal ahead 4, 11 arquivos sem commit (os da feature de resolução interna, de outra
    sessão, mais este backlog). O remédio que o motor sugere (`final-sync-main`) commita por pathspec o que outras
    sessões deixaram e faz push: **não rodar** sem o dono e sem a sessão da feature ter commitado.
  - `[FALTA] C4` ×2: `docs/bugs/aberto/<demanda> nao existe em origin/version10`.
  - C1, C3, C5, C7 OK.
- Causa do C4 (ponteiro, não verificado a fundo): `pipeline.py` (motor em `C:\projects\pipeline-global\skill`,
  `dd0bd6d`), bloco `# C4` de `final-check` (~linha 9783): item desdobrado tem `want = "open"` e só procura no ciclo
  legado `("open", "retest", "done")`, que não tem `testado/`. Bug já registrado, **sem commit**, em
  `C:\projects\retrobatnew\source\docs\bugs\aberto\pipeline-c4-segue-caminho-antigo-de-demanda-desdobrada-mascarado-por-readme-orfao_2026-11-20\`.
- Descartado: `reconcile --fix` (só cutuca a sessão, que vai parar no mesmo C4) e `stop-final` (só para a sessão; a
  execução continua aberta, e o `gerar` continua recusando). Não há comando que feche a execução sem o `final-done`.

**Decisão do dono pendente:** corrigir o C4 no motor (projeto pipeline-global) e então fechar com `final-sync-main`
+ `final-done`, ou outro caminho.

## Passagem de bastão (2026-11-27)

O dono mandou a correção para a próxima sessão. Passos, em ordem:

1. **Corrigir o C4 no motor** (outro projeto: `C:\projects\pipeline-global`, o `~/.claude/skills/pipeline-global` é
   symlink para `skill/`). Ler antes o bug doc no retrobatnew (caminho na seção acima) e o fluxo do projeto do motor.
   Abrir `pipeline.py::cmd_final_check`, bloco `# C4`, e também `docs_do_ledger_na_lane` (~linha 9115), que devia ter
   regravado o `doc`/`dir` das demandas desdobradas para `testado/` no `final-publicar` e, pelo jeito, não regravou.
   Teste que prova: `$H final-check` no Lemuroid sem os dois `[FALTA] C4`.
2. **C2:** só depois que a sessão da feature `2026-11-25-resolucao-interna-sistemas-3d` commitar o trabalho dela
   (`git status`; se os arquivos continuarem soltos, perguntar ao dono). Com o OK do dono para o push (os 4 commits
   locais vão junto): `$H final-sync-main`, depois `$H final-check` todo `[OK]` e `$H final-done --note "..."`.
3. Seguir os passos 2 a 5 de "O que fazer" acima (`gerar`, `validar`, commit arquivo por arquivo, grupo C).

### Passo 1 feito (2026-11-27)

- C4 corrigido no motor: `pipeline-global` `06be62f` no `main` local (**sem push**; 1 commit à frente do origin). A
  junction `~/.claude/skills/pipeline-global` já usa o motor novo. Análise, implementação e validação no bug doc do
  retrobatnew (`docs/bugs/bloqueado/pipeline-c4-segue-caminho-antigo-...-orfao_2026-11-20/`, seções "Correcao" e
  "Validacao"; edição sem commit no retrobatnew).
- `$H final-check` agora: C1, C3, **C4**, C5, C7 `[OK]`; só `[FALTA] C2` (árvore principal ahead 6, 1 arquivo sem
  commit). O ledger continua com o `doc` envenenado (`docs/bugs/aberto/<id>`): o C4 novo acha a demanda pelo id e não
  depende dele.
- **Próximo:** passo 2 acima (C2: `final-sync-main` só com o OK do dono para o push e depois de a sessão da feature de
  resolução interna commitar), depois `final-done`.
