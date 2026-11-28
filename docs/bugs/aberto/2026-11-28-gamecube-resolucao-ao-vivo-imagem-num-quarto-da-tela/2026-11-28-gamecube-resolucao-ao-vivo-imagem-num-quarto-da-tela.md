# [BUG] GameCube: trocar a resolucao interna durante o jogo deixa a imagem num quarto da tela

**Data:** 2026-11-28
**Severidade:** media
**Complexidade:** alta
**Branch:** version10
**Origem:** investigacao (E2E da TASK-0019 da feature `2026-11-25-resolucao-interna-sistemas-3d`; o dono pediu demanda
separada para "ampliar a tela para o tamanho correto")

## Sintoma

Durante um jogo de GameCube, o usuario abre o menu ▸ Configuracoes ▸ "Resolucao interna" e troca o valor. Ao voltar ao
jogo, a imagem nao ocupa mais a tela inteira:

- **Nativa ▸ 2x:** o quadro inteiro do jogo encolhe para o quarto inferior esquerdo da tela e o resto fica preto.
- **2x ▸ Nativa:** so o quarto inferior esquerdo do jogo aparece, ampliado e pixelado, ocupando a tela toda.

Fica assim ate fechar e abrir o jogo de novo. Depois de reiniciar, a resolucao escolhida vale e a imagem fica certa.
Enquanto o bug nao e corrigido, o titulo da opcao avisa: "Resolucao interna (reiniciar)" (`setting_dolphin_internal_resolution`,
TASK-0019).

Aparelho: moto g86 (ZY32LMNN9B), Android 17, toque; APK debug do commit `c074701`; Mario Kart - Double Dash!! (gameId
76326). Nao foi testado em TV box nem com controle.

## Evidencia

Logcat gravado em arquivo antes de abrir o jogo (`adb logcat -v time`), 2026-11-28 02:05-02:19. As linhas estao em
`docs/features/aberto/2026-11-25-resolucao-interna-sistemas-3d/evidencias/gc-ao-vivo-videoframes.txt`. A linha
`VIDEOFRAMES` (`libretrodroid.cpp:63`) sai a cada 180 quadros HW, com o tamanho que o core passou no `video_cb`.

| Boot com | Troca ao vivo | Linhas | `VIDEOFRAMES size` depois da troca | Print |
|----------|---------------|--------|------------------------------------|-------|
| 2x | Nativa | `02:15:13.332 Updating core variable: dolphin_efb_scale 1`, `02:15:13.351 Core changed AV timing` | `1280x1056` (VIDEOFRAMES 6840 a 7560, igual ao boot) | `evidencias/gc-ao-vivo-2x-para-nativa.png` |
| Nativa | 2x | `02:18:45.880 Updating core variable: dolphin_efb_scale 2`, `02:18:45.899 Core changed AV timing` | `640x528` (VIDEOFRAMES 1440, igual ao boot) | `evidencias/gc-ao-vivo-nativa-para-2x.png` |

Os prints estao na pasta de evidencias da feature (`docs/features/aberto/2026-11-25-resolucao-interna-sistemas-3d/evidencias/`),
junto com `gc-2x-ao-vivo-quarto-da-tela.png` (o primeiro registro, de 2026-11-27) e `gc-2x-reiniciado.png` (2x depois de
reiniciar, tela certa).
