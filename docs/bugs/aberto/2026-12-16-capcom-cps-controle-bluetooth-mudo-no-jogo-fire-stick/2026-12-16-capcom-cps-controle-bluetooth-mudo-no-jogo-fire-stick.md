---
fecha_por: dono
---
# [BUG] Jogos da Capcom (CPS) abrem, mas não respondem ao controle Bluetooth no Fire Stick; PS1 e Mega Drive respondem

**Data:** 2026-12-16
**Severidade:** media — os três sistemas Capcom ficam injogáveis para a cliente; ela cobrou retorno e segue sem resposta
**Complexidade:** baixa se for falta de ficha (orientação na tela); media se for entrada do FBNeo
**Branch:** version10
**Problema:** #77
**Origem:** triagem do chamado de suporte #598 (sessão `240441010208892@lid`)

## Sintoma

Fire Stick 4K, APK armv7 instalado em 2026-12-14, controle de Xbox One por Bluetooth. O controle anda na tela inicial e no
app. Nos jogos das três plataformas Capcom o jogo abre e nenhum botão responde.

## Evidencia

`Wpp_proccess`, UTC, 2026-12-14:

- `[239443]` 20:56 *"Andou vou ver se joga"* (controle funciona dentro do app)
- `[239445]` 20:57 *"Eu abri o street figter mais o controle não funcionou nao"*; `[239448]` *"Tentei todos os botões do controle"*
- `[239462]` 21:01 *"Ele entra o jogo mais não responde ao controle"*
- `[239466]` 21:03 *"Com o crash no PlayStation funcionou"*; `[239520]` 21:21 Mega Drive funcionou; `[239530]` Rayman funcionou
- `[239482]` print com "Hyper Street Fighter II: The Anniversary Edition" selecionado; `[239484]` vídeo (o agente não o lê)
- `[239504]` 21:11 *"me aparece 3 plataformas Capcom certo os jogos baixam direitinho eles só não rodam sob comando do controle"*

Versão do app: não lida no aparelho. Publicada na data: `publicado/1.17.47` (2026-12-11).
Telemetria (`errors`, `retrogamesystem%`, 20:35–22:30, mensagem com "neo"): nenhuma linha.

Código aberto: `GameSystem.kt`, blocos `SystemID.CPS1` e `CPS2`: core `FBNEO`, porta 0 com `FB_NEO_6`/`FB_NEO_4`.
`ControllerConfigs.kt::FB_NEO_6` não define `libretroId` nem `libretroDescriptor`.

## Hipoteses — nenhuma verificada

1. **Falta ficha.** Arcade só aceita Start depois de Select (INSERT COIN), e nada avisa quem não conhece fliperama. "Tentei todos os botões" não exclui:
   é preciso Select e depois Start, nessa ordem.
2. **Entrada do FBNeo com controle físico.** O tipo do controle não é aplicado na porta 0, ou Select do controle de Xbox
   (botão View) não chega ao core.

## O que fazer

1. Num Fire TV ou TV Box, com controle de Xbox por Bluetooth, abrir `Hyper Street Fighter II`: apertar View (Select) e
   depois Menu (Start). Se entrar, é a hipótese 1: mostrar "Aperte SELECT para pôr ficha" ao abrir arcade na TV.
2. Se não entrar, capturar `adb logcat` (`INPUT_DIAG` e "Controls setting") e comparar CPS com PS1.
3. Assistir ao vídeo `[239484]` da cliente pelo painel: mostra se a tela pede ficha.

## Validacao

Pendente.

## Veja tambem

- `2026-11-18-marvel-vs-capcom-2-sem-audio-e-sem-start`: Start sem resposta, mas no Dreamcast e no toque. Outro core.
