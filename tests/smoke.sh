#!/bin/bash
# Smoke test on an emulator: install, open every screen, take pictures, look for crashes.
P=com.hkfatalx.maxos
mkdir -p shots
adb install -r app/build/outputs/apk/release/app-release.apk || exit 1
adb logcat -c
shot() { sleep 6; adb exec-out screencap -p > "shots/$1.png"; }
read -r W H < <(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1 | tr x ' ')
adb shell am start -n $P/.SetupActivity; shot 1-setup-sem-padrao
adb shell cmd package set-home-activity $P/.MainActivity
adb shell cmd role add-role-holder android.app.role.HOME $P
adb shell appops set $P GET_USAGE_STATS allow
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
right() { adb shell input swipe $((W/6)) $((H*3/5)) $((W*5/6)) $((H*3/5)) 150; sleep 2; }
left() { adb shell input swipe $((W*5/6)) $((H*3/5)) $((W/6)) $((H*3/5)) 150; sleep 2; }
adb shell input keyevent BACK
adb shell input keyevent HOME; sleep 8; shot 2-inicio
right; shot 3-widgets
adb shell input keyevent HOME; sleep 2; left; left; left; shot 4-biblioteca
adb shell input keyevent HOME; sleep 2
adb shell input swipe $((W/2)) $((H/4)) $((W/2)) $((H*3/4)) 300; shot 5-central
adb shell input keyevent BACK
adb shell am start -n $P/.SetupActivity; shot 6-config
adb shell am start -n $P/.SetupActivity --es page look; shot 7-aparencia
adb shell am start -n $P/.SetupActivity --es page game; shot 8-assistente
# Busca: deslizar para baixo no lado esquerdo do inicio.
adb shell input keyevent HOME; sleep 2
adb shell input swipe $((W/4)) $((H*2/5)) $((W/4)) $((H*4/5)) 300; shot 9-busca
adb shell input keyevent BACK; adb shell input keyevent BACK; sleep 1
adb shell input swipe $((W/2)) $((H*7/10)) $((W/2)) $((H*7/10)) 900; shot a-editar
adb root; sleep 5
# Assistente: marca o app Configuracoes como jogo, liga o servico e abre esse app.
adb shell am force-stop $P
adb shell "sed -i 's#</map>#<boolean name=\"game\" value=\"true\" /><set name=\"games\"><string>com.android.settings</string></set></map>#' /data/data/$P/shared_prefs/layout.xml"
adb shell am start -n $P/.SetupActivity; sleep 8
adb shell am start -a android.settings.SETTINGS; shot b-botao-no-jogo
adb shell input swipe 45 $((H/4+150)) 45 $((H/4+150)) 1200; shot c-menu-no-jogo
adb shell dumpsys activity services $P | grep -E "ServiceRecord|isForeground" | tee shots/servico.txt
adb logcat -d | grep -E -A25 "FATAL EXCEPTION|ANR in $P" > shots/crash.txt
if grep -q "$P" shots/crash.txt; then cat shots/crash.txt; exit 1; fi
echo "Sem falhas"
