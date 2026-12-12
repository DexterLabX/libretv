#!/usr/bin/env bash
# release-check.sh [serial]
#
# Compila a release, instala no dispositivo (adb) e confirma que a app
# arranca e fica viva ~15 s sem crash. Sem keystore local, usa a debug key
# só para esta verificação.
#
# Sai com código != 0 se: build falhar, install falhar, a actividade não
# arrancar, o processo morrer, ou o logcat mostrar FATAL EXCEPTION /
# AndroidRuntime desde o lançamento.

set -euo pipefail
cd "$(dirname "$0")/.."

START=$SECONDS
log() { echo "[release-check] $*"; }
dur() { echo "$((SECONDS - START))s"; }

SERIAL="${1:-}"
if [ -z "$SERIAL" ]; then
  SERIAL=$(adb devices | awk '$2 == "device" {print $1; exit}')
fi
if [ -z "$SERIAL" ]; then
  echo "Nenhum dispositivo adb ligado. Liga a TV/emulador ou passa o serial como argumento." >&2
  exit 1
fi
log "dispositivo: $SERIAL"

# --- build -----------------------------------------------------------------
if [ -f keystore.properties ]; then
  log "keystore local encontrado — assembleRelease"
  BUILD_START=$SECONDS
  ./gradlew :app:assembleRelease
  APK=$(ls -t app/build/outputs/apk/release/*.apk | head -n1)
  log "build release em $((SECONDS - BUILD_START))s: $APK"
else
  log "sem keystore local — assembleDebug com debug key (só verificação)"
  BUILD_START=$SECONDS
  ./gradlew :app:assembleDebug
  APK=$(ls -t app/build/outputs/apk/debug/*.apk | head -n1)
  log "build debug em $((SECONDS - BUILD_START))s: $APK"
fi

# --- install ---------------------------------------------------------------
# Pacote vem do APK (aapt2 se existir); senão inferido da variante.
PKG=""
AAPT2=$(command -v aapt2 || ls "$HOME"/Android/Sdk/build-tools/*/aapt2 2>/dev/null | sort -V | tail -n1 || true)
if [ -n "${AAPT2:-}" ]; then
  PKG=$(python3 - "$APK" "$AAPT2" <<'PY'
import subprocess, sys, re
try:
    out = subprocess.run([sys.argv[2], "dump", "packagename", sys.argv[1]], capture_output=True, text=True, timeout=30).stdout
    m = re.search(r"package:\s*(\S+)", out)
    print(m.group(1) if m else "")
except Exception:
    print("")
PY
)
fi
if [ -z "$PKG" ]; then
  case "$APK" in *release*) PKG="io.github.libretv.libretv" ;; *) PKG="io.github.libretv.libretv.debug" ;; esac
fi

INSTALL_START=$SECONDS
adb -s "$SERIAL" install -r "$APK"
log "install em $((SECONDS - INSTALL_START))s (pacote $PKG)"

# --- launch + observação ---------------------------------------------------
adb -s "$SERIAL" logcat -c
adb -s "$SERIAL" shell am force-stop "$PKG" || true
adb -s "$SERIAL" shell am start -W -n "$PKG/io.github.libretv.libretv.LibreTVActivity"

log "a observar durante 15 s…"
sleep 15

PID=$(adb -s "$SERIAL" shell pidof "$PKG" || true)
if [ -z "$PID" ]; then
  echo "FALHOU: o processo $PKG morreu depois do arranque." >&2
  adb -s "$SERIAL" logcat -d | grep -E "FATAL EXCEPTION|AndroidRuntime" | head -n 20 >&2 || true
  exit 1
fi

CRASHES=$(adb -s "$SERIAL" logcat -d | grep -c -E "FATAL EXCEPTION|AndroidRuntime" || true)
if [ "$CRASHES" != "0" ]; then
  echo "FALHOU: $CRASHES linhas de crash no logcat desde o lançamento." >&2
  adb -s "$SERIAL" logcat -d | grep -E "FATAL EXCEPTION|AndroidRuntime" | head -n 20 >&2
  exit 1
fi

log "OK — processo vivo (pid $PID), sem crashes. Duração total: $(dur)"
