#!/bin/bash
# Compila Bose Panel, lo installa sul telefono via adb e lo apre.
# Tutto l'output finisce anche in build/install.log.
cd "$(dirname "$0")" || exit 1
mkdir -p build

# Versione principale di un JDK completo, oppure niente.
jdk_version() {
    [ -x "$1/bin/javac" ] || return
    "$1/bin/java" -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p' | head -1
}

# Cerca un JDK 17 o successivo anche fuori dal PATH; preferisce 21, poi 17.
find_jdk() {
    local home version best="" fallback=""
    for home in "$JAVA_HOME" "$(/usr/libexec/java_home 2>/dev/null)" \
        /Library/Java/JavaVirtualMachines/*/Contents/Home "$HOME"/Library/Java/JavaVirtualMachines/*/Contents/Home \
        /opt/homebrew/opt/openjdk*/libexec/openjdk.jdk/Contents/Home /usr/local/opt/openjdk*/libexec/openjdk.jdk/Contents/Home \
        "$HOME"/.gradle/jdks/*/Contents/Home "$HOME"/.gradle/jdks/*/*/Contents/Home \
        "$HOME"/.sdkman/candidates/java/* "$HOME"/.local/share/mise/installs/java/* "$HOME"/.asdf/installs/java/* \
        /Applications/*.app/Contents/jbr/Contents/Home "$HOME"/Applications/*.app/Contents/jbr/Contents/Home \
        /nix/store/*jdk* /nix/store/*zulu* /nix/store/*temurin*; do
        [ -d "$home" ] || continue
        version=$(jdk_version "$home")
        [ -n "$version" ] && [ "$version" -ge 17 ] 2>/dev/null || continue
        [ "$version" -eq 21 ] && { echo "$home"; return; }
        [ "$version" -eq 17 ] && best=$home
        [ -z "$fallback" ] && fallback=$home
    done
    echo "${best:-$fallback}"
}

# Fotografa lo schermo solo se in primo piano c'è l'app attesa: $2 = pacchetto, $3 = nome del file.
shot() {
    if "$1" shell dumpsys activity activities | grep -m 1 topResumedActivity | grep -q "$2/"; then
        "$1" exec-out screencap -p > "build/schermate/$3.png" && echo "Schermata: $3.png"
    else
        echo "Schermata $3 saltata: in primo piano c'è un'altra app"
    fi
}

run() {
    local sdk adb devices count
    sdk=$(sed -n 's/^sdk\.dir=//p' local.properties 2>/dev/null)
    adb="${sdk:-$ANDROID_HOME}/platform-tools/adb"
    [ -x "$adb" ] || adb=$(command -v adb)

    JAVA_HOME=$(find_jdk)
    if [ -z "$JAVA_HOME" ]; then
        echo "ESITO: nessun JDK 17 o successivo trovato"
        command -v brew >/dev/null && echo "Installalo con: brew install openjdk@21"
        command -v nix >/dev/null && echo "Oppure senza installarlo: nix shell nixpkgs#jdk21 -c $PWD/install.sh"
        return 1
    fi
    export JAVA_HOME
    echo "JDK: $JAVA_HOME"

    echo "== Compilazione"
    ./gradlew testDebugUnitTest assembleDebug --console=plain || { echo "ESITO: compilazione o test falliti"; return 1; }

    echo "== Installazione"
    [ -n "$adb" ] || { echo "ESITO: adb non trovato"; return 1; }
    devices=$("$adb" devices | awk 'NR > 1 && $2 == "device" { print $1 }')
    count=$(printf '%s' "$devices" | grep -c .)
    if [ -z "$ANDROID_SERIAL" ] && [ "$count" -ne 1 ]; then
        echo "ESITO: serve un solo dispositivo collegato, trovati $count (oppure imposta ANDROID_SERIAL)"
        return 1
    fi
    "$adb" install -r app/build/outputs/apk/debug/app-debug.apk || { echo "ESITO: installazione fallita"; return 1; }

    echo "== Telefono"
    echo "Android $("$adb" shell getprop ro.build.version.release)"
    mkdir -p tools/coloros
    local remote
    remote=$("$adb" shell pm path com.oplus.wirelesssettings | sed -n 's/^package://p' | head -1 | tr -d '\r')
    [ -n "$remote" ] && "$adb" pull "$remote" tools/coloros/WirelessSettings.apk

    echo "== Diagnosi (non toccare il telefono per una ventina di secondi)"
    mkdir -p build/schermate
    "$adb" logcat -c
    "$adb" shell am force-stop com.oplus.wirelesssettings
    "$adb" shell am start -a android.settings.BLUETOOTH_SETTINGS
    sleep 6
    shot "$adb" com.oplus.wirelesssettings lista

    "$adb" shell am start -S -n dev.tiaxter.bosepanel/.ui.DeviceActivity
    sleep 10
    local size w h i
    size=$("$adb" shell wm size | tail -1 | sed 's/.*: //' | tr -d '\r')
    w=${size%x*}; h=${size#*x}
    for i in 1 2 3 4; do
        shot "$adb" dev.tiaxter.bosepanel "pannello-$i"
        "$adb" shell input swipe $((w / 2)) $((h * 80 / 100)) $((w / 2)) $((h * 25 / 100)) 900
        sleep 1
    done
    "$adb" logcat -d | grep -E 'BosePanel:|FATAL EXCEPTION|Process: dev.tiaxter.bosepanel| #[a-zA-Z0-9_-]+ [0-9]+ x [0-9]+ vis=' | tail -200
    echo "== Fine diagnosi"
    echo "ESITO: installato"
}

run 2>&1 | tee build/install.log
exit "${PIPESTATUS[0]}"
