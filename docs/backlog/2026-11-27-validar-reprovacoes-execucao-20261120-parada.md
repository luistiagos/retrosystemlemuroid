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
