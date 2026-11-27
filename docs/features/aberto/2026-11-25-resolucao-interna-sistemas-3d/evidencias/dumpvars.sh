#!/bin/bash
# uso: dumpvars.sh <nome> <gameId>
export MSYS_NO_PATHCONV=1
E=/c/projects/lemuroid/Lemuroid/docs/features/aberto/2026-11-25-resolucao-interna-sistemas-3d/evidencias
adb shell am force-stop app.retrogamesystem.debug
adb logcat -c
adb shell am start -W -a android.intent.action.VIEW -d "retrogamesystem://app.retrogamesystem.debug/play-game/id/$2" >/dev/null
for i in $(seq 1 90); do
  adb logcat -d | grep -q "Libretro variable:" && break
  adb logcat -d | grep -qE "FATAL|GameLaunchTaskHandler" && break
  sleep 2
done
sleep 3
adb logcat -d | grep "Libretro variable:" | sed 's/.*Libretro variable: //' > "$E/variaveis-$1.txt"
echo "$1: $(wc -l < "$E/variaveis-$1.txt") variaveis"
adb logcat -d | grep -E "FATAL|GameLaunchTaskHandler|signal [0-9]" | head -5
