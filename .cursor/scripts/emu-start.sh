#!/usr/bin/env bash
# emu-start.sh [--bake] [AVD]
# Starts one emulator. Default AVD: emu_pixel10a_api36.
set -euo pipefail
export HOME=/home/ubuntu
if [ -f /etc/profile.d/android-sdk.sh ]; then . /etc/profile.d/android-sdk.sh; fi
export ANDROID_HOME="${ANDROID_HOME:-/home/ubuntu/android-sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export ANDROID_AVD_HOME="${ANDROID_AVD_HOME:-/home/ubuntu/.android/avd}"
export PATH="$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"

bake=0
if [ "${1:-}" = --bake ]; then bake=1; shift; fi
avd="${1:-emu_pixel10a_api36}"
if ! emulator -list-avds 2>/dev/null | grep -Fxq "$avd"; then
  echo "FAIL: unknown AVD $avd" >&2
  exit 2
fi
if [ ! -r /dev/kvm ] || [ ! -w /dev/kvm ]; then
  echo "UI tests: use the emulator env" >&2
  echo "FAIL: /dev/kvm unavailable" >&2
  exit 2
fi
if ! emulator -accel-check >/dev/null 2>&1; then
  echo "FAIL: emulator -accel-check failed" >&2
  exit 2
fi

exec 9>/tmp/golden-emulator.lock
flock -n 9 || { echo "FAIL: another emulator start is in progress" >&2; exit 2; }
adb start-server >/dev/null 9>&-
if adb devices | awk '/^emulator-/{found=1} END{exit !found}'; then
  echo "FAIL: an emulator is already running" >&2
  exit 2
fi

export XDG_RUNTIME_DIR="/tmp/golden-audio-$(id -u)"
mkdir -p "$XDG_RUNTIME_DIR"
chmod 700 "$XDG_RUNTIME_DIR"
export PULSE_SERVER="unix:$XDG_RUNTIME_DIR/native"
if ! pactl info >/dev/null 2>&1; then
  pulseaudio --daemonize=yes --exit-idle-time=-1 -n \
    --load="module-native-protocol-unix socket=$XDG_RUNTIME_DIR/native auth-anonymous=0" \
    --load="module-null-sink sink_name=emu_out" \
    --load="module-remap-source master=emu_out.monitor source_name=emu_mic" 9>&- || true
  for _ in $(seq 1 20); do
    if pactl info >/dev/null 2>&1; then break; fi
    sleep 0.25
  done
fi
if ! pactl info >/dev/null 2>&1; then
  echo "FAIL: host audio unavailable" >&2
  exit 2
fi
pactl set-default-sink emu_out >/dev/null 2>&1 || true
pactl set-default-source emu_mic >/dev/null 2>&1 || true
if ! pactl list short sinks | grep -q .; then
  echo "FAIL: no audio sink" >&2
  exit 2
fi

snap="$ANDROID_AVD_HOME/$avd.avd/snapshots/golden"
log="/tmp/$avd.log"
mode=snapshot
pid=""
start=$SECONDS

stop() {
  timeout 15 adb -s emulator-5554 emu kill >/dev/null 2>&1 || true
  local i
  for i in $(seq 1 30); do
    if ! adb devices | awk '/^emulator-/{found=1} END{exit !found}'; then
      if [ -z "${pid:-}" ] || ! kill -0 "$pid" 2>/dev/null; then
        if ! pgrep -f 'qemu-system' >/dev/null 2>&1; then
          return 0
        fi
      fi
    fi
    sleep 1
  done
  if [ -n "${pid:-}" ]; then kill "$pid" 2>/dev/null || true; fi
  pkill -f 'qemu-system' >/dev/null 2>&1 || true
  for i in $(seq 1 15); do
    if ! adb devices | awk '/^emulator-/{found=1} END{exit !found}'; then
      return 0
    fi
    sleep 1
  done
  echo "WARN: emulator still listed after stop" >&2
}
trap stop EXIT

launch() {
  local kind=$1
  local args=(
    -avd "$avd" -port 5554 -no-window -no-boot-anim -accel on
    -gpu swiftshader_indirect -audio pa -allow-host-audio
    -camera-back virtualscene -camera-front emulated
  )
  if [ "$kind" = snapshot ]; then
    args+=(-snapshot golden -no-snapshot-save)
  elif [ "$bake" = 1 ]; then
    args+=(-no-snapshot -wipe-data)
  else
    args+=(-no-snapshot)
  fi
  nohup emulator "${args[@]}" >"$log" 2>&1 9>&- &
  pid=$!
}

wait_boot() {
  local began=$SECONDS
  while (( SECONDS - began < 180 )); do
    if ! kill -0 "$pid" 2>/dev/null; then
      echo "FAIL: emulator exited during boot" >&2
      return 1
    fi
    local boot
    boot=$(timeout 5 adb -s emulator-5554 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)
    if [ "$boot" = 1 ]; then
      return 0
    fi
    sleep 2
  done
  return 1
}

[ -d "$snap" ] || mode=cold
[ "$bake" = 0 ] || mode=cold
launch "$mode"
if ! wait_boot; then
  tail -n 80 "$log" >&2 || true
  if [ "$mode" = snapshot ]; then
    echo "WARN: snapshot boot failed; one cold boot" >&2
    stop
    mode=cold
    launch cold
    wait_boot || { tail -n 80 "$log" >&2 || true; exit 1; }
  else
    exit 1
  fi
fi

adb -s emulator-5554 shell settings put global device_provisioned 1 || true
adb -s emulator-5554 shell settings put secure user_setup_complete 1 || true
for key in window_animation_scale transition_animation_scale animator_duration_scale; do
  adb -s emulator-5554 shell settings put global "$key" 0 || true
done
adb -s emulator-5554 shell svc power stayon true || true
adb -s emulator-5554 shell input keyevent KEYCODE_WAKEUP || true
adb -s emulator-5554 shell wm dismiss-keyguard || true
adb -s emulator-5554 shell input keyevent KEYCODE_HOME || true
settled=0
for _ in $(seq 1 5); do
  focus=$(timeout 5 adb -s emulator-5554 shell dumpsys window 2>/dev/null | tr -d '' || true)
  case "$focus" in
    *launcher*|*Launcher*) settled=1; break ;;
  esac
  sleep 1
done
if [ "$settled" = 0 ]; then
  sleep 5
fi

rm -f /tmp/golden-emulator.state
emu-shot emulator-5554 "/tmp/$avd-boot.png"

elapsed=$((SECONDS-start))
if [ "$bake" = 1 ]; then
  result=$(adb -s emulator-5554 emu avd snapshot save golden || true)
  echo "$result"
  case "$result" in *KO*) echo "FAIL: snapshot save" >&2; exit 1 ;; esac
  test -d "$snap"
  stop
  trap - EXIT
  echo "PASS: clean snapshot saved for $avd seconds=$elapsed"
  exit 0
fi

printf '%s %s %s %s\n' "$pid" "$avd" "$mode" "$elapsed" > /tmp/golden-emulator.state
trap - EXIT
echo "PASS: $avd emulator-5554 mode=$mode seconds=$elapsed"
