#!/usr/bin/env bash
# Full per-AVD verification (run only on hosts with usable /dev/kvm).
set -euo pipefail
export HOME=/home/ubuntu
if [ -f /etc/profile.d/android-sdk.sh ]; then
  # shellcheck source=/dev/null
  . /etc/profile.d/android-sdk.sh
fi
export PATH="$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"

if [ ! -r /dev/kvm ] || [ ! -w /dev/kvm ]; then
  echo "FAIL: /dev/kvm not usable" >&2
  exit 1
fi

echo "=== emulator -accel-check ==="
emulator -accel-check

echo "=== audio ==="
export XDG_RUNTIME_DIR="/tmp/golden-audio-$(id -u)"
export PULSE_SERVER="unix:$XDG_RUNTIME_DIR/native"
pactl list short sinks 2>/dev/null || true
pactl list short sources 2>/dev/null || true

verify_avd() {
  local avd=$1
  local expect_size=$2
  local expect_density=$3
  local snap="$ANDROID_AVD_HOME/$avd.avd/snapshots/golden"
  echo "=== VERIFY $avd ==="
  if [ ! -d "$snap" ]; then
    echo "FAIL: golden snapshot missing for $avd" >&2
    return 1
  fi
  local t0=$SECONDS
  emu-start.sh "$avd"
  local elapsed=$((SECONDS - t0))
  local mode=""
  read -r _ _ mode elapsed_from_state < /tmp/golden-emulator.state || true
  if [ -n "${elapsed_from_state:-}" ]; then elapsed=$elapsed_from_state; fi
  echo "boot_seconds=$elapsed mode=${mode:-unknown}"
  if [ "${mode:-}" = snapshot ]; then
    if (( elapsed > 60 )); then
      echo "FAIL: snapshot boot ${elapsed}s > 60s" >&2
      adb -s emulator-5554 emu kill >/dev/null 2>&1 || true
      return 1
    elif (( elapsed > 30 )); then
      echo "WARN: snapshot boot ${elapsed}s > 30s"
    fi
  fi
  boot=$(adb -s emulator-5554 shell getprop sys.boot_completed | tr -d '\r')
  api=$(adb -s emulator-5554 shell getprop ro.build.version.sdk | tr -d '\r')
  size=$(adb -s emulator-5554 shell wm size | tr -d '\r')
  density=$(adb -s emulator-5554 shell wm density | tr -d '\r')
  anim=$(adb -s emulator-5554 shell settings get global window_animation_scale | tr -d '\r')
  prov=$(adb -s emulator-5554 shell settings get global device_provisioned | tr -d '\r')
  setup=$(adb -s emulator-5554 shell settings get secure user_setup_complete | tr -d '\r')
  echo "sys.boot_completed=$boot api=$api wm_size=$size wm_density=$density"
  echo "animations=$anim device_provisioned=$prov user_setup_complete=$setup"
  case "$size" in *"$expect_size"*) ;; *)
    echo "FAIL: expected wm size $expect_size got $size" >&2
    adb -s emulator-5554 emu kill >/dev/null 2>&1 || true
    return 1
    ;;
  esac
  case "$density" in *"$expect_density"*) ;; *)
    echo "FAIL: expected density $expect_density got $density" >&2
    adb -s emulator-5554 emu kill >/dev/null 2>&1 || true
    return 1
    ;;
  esac
  emu-shot emulator-5554 "/tmp/verify-$avd.png"
  adb -s emulator-5554 emu kill >/dev/null 2>&1 || true
  for _ in $(seq 1 30); do
    if ! adb devices | awk '/^emulator-/{found=1} END{exit !found}'; then break; fi
    sleep 1
  done
}

verify_avd emu_pixel10a_api36 "1080x2424" "420"
verify_avd emu_pixel10a_api37 "1080x2424" "420"
verify_avd emu_s26ultra_api36 "1080x2340" "450"
verify_avd emu_s26ultra_api37 "1080x2340" "450"

echo "=== env-doctor ==="
env-doctor

echo "VERIFY: PASS"