---
tipo: analise
demandas: [2026-11-25-resolucao-interna-sistemas-3d]
depende_de: [TASK-0017]
---

# TASK-0018 — Capturar, no aparelho, os valores que cada core declara e se aplica na hora

- **Criterio:** EARS-4, EARS-5
- **Toca:** `docs/features/aberto/2026-11-25-resolucao-interna-sistemas-3d/design.md` — tabela "Valores declarados
  pelos cores". Nenhum código.
- **Como:** com o APK da TASK-0017 no moto g86, abrir um jogo de PS1, GameCube, DS, Saturn, 3DO e N64; em Opções do
  core, anotar a lista crua de cada opção de resolução, na ordem (é a `description` que o core reporta; a leitura
  estática do `.so` não a dá com segurança). Trocar para o 2º valor e ver, por print, se a nitidez muda na hora ou só
  depois de reiniciar o jogo. Se uma opção **não aparecer**, o core não reporta a chave: registrar e voltar ao dono
  antes da TASK-0019.
- **Testes novos:** -- (análise; a lista capturada vira o dado do teste `valoresContidosNosDeclaradosPeloCore` da TASK-0019)
- **Testes existentes:** --
- **Pronto local:** tabela do design preenchida, com prints em `evidencias/` e a linha de logcat
  `Updating core variable` de cada troca
- **Publicacao:** n/a — análise
- **Rollback:** n/a

#### Execucao
- Build: `./gradlew :lemuroid-app:assembleFreeBundleDebug` (commit `68316e8`), APK arm64 instalado no moto g86 como
  `app.retrogamesystem.debug`.
- Como as ROMs chegaram: URL do `find_by_file` (mesmo endpoint do `RomOnDemandManager`), download no host e
  `adb push` para `files/roms/<systemId>/`. `fileUri`/ids conferidos no banco copiado por `run-as`.
- Captura 1/2 (valores): **feita** para PS1, GameCube, Saturn, 3DO e N64 (tabela do design, `evidencias/variaveis-*.txt`).
  Abrir pelo deep link basta: o debug imprime `Libretro variable:` com a `description` de cada opção.
- **Achado — DS:** o jogo abriu no melonDS, padrão de `CoresSelection.getDefaultCoreForSystem` para o NDS. O melonDS não
  declara resolução. A lista do DeSmuME ficou sem captura. Dono decidiu (2026-11-27): melonDS segue padrão e a opção
  fica só no DeSmuME (nota "Premissa errada sobre o DS" no design; TASK-0021 descartada).
- Captura 2/2 (aplica na hora ou não): **pendente**. O aparelho estava travado por digital/PIN. A `GameActivity` abre
  sobre a tela de bloqueio, mas o menu do jogo não: o toque no botão de menu não abriu nada, e o BACK caiu na tela de
  bloqueio. Só há o print "antes" do N64 (`evidencias/n64-antes-320x240.png`).
- Próximo passo, com o aparelho destravado: para cada sistema, `dumpvars`/deep link → menu ▸ Opções do core ▸ 2º valor
  → print + `adb logcat | grep "Updating core variable"`; depois Ajustes ▸ core do DS = DeSmuME e repetir o DS.
- E2E da TASK-0017 (opção visível com o valor nativo marcado): pendente pelo mesmo motivo (menu atrás do bloqueio).
- Desvios do design: premissa do core do DS (acima).
- Continuacao: ver "Passagem de bastao (2026-11-27)" na TASK-0019 (passos 1-6 fecham esta task). Script de captura
  copiado para `evidencias/dumpvars.sh`.
