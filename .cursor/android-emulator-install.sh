#!/usr/bin/env bash
# Idempotent Android emulator baseline for Cloud Agent builds.
# Kit scripts are vendored under .cursor/scripts/ and installed to /usr/local/bin unchanged.
set -euo pipefail

cd /tmp
REPO_ROOT=""
for cand in /workspace /agent/repos/2026-12-23-pocket-lab; do
  if [ -f "$cand/.cursor/android-emulator-install.sh" ]; then
    REPO_ROOT="$cand"
    break
  fi
done
if [ -z "$REPO_ROOT" ]; then
  echo "FAIL: repository root not found" >&2
  exit 1
fi

export HOME=/home/ubuntu
export ANDROID_HOME="${ANDROID_HOME:-/home/ubuntu/android-sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export ANDROID_AVD_HOME="${ANDROID_AVD_HOME:-/home/ubuntu/.android/avd}"

STAGE_START=$SECONDS
log_stage() {
  local now=$SECONDS
  local delta=$((now - STAGE_START))
  echo "STAGE: $* elapsed=${delta}s"
  STAGE_START=$now
}

CMDLINE_ZIP_URL="https://dl.google.com/android/repository/commandlinetools-linux-17093898_latest.zip"
CMDLINE_ZIP_SHA="c71a5ad028f8cd0ed744b0876beb0007f93d082a7ba3e215685bb2b6420da9d3"

log_stage "begin install repo=$REPO_ROOT"

# OS packages
APT_MARK="/var/lib/android-emulator-baseline/apt.done"
if [ ! -f "$APT_MARK" ]; then
  sudo mkdir -p "$(dirname "$APT_MARK")"
  sudo apt-get update
  sudo DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends \
    ca-certificates curl unzip git openjdk-21-jdk-headless python3 python3-pil \
    libpulse0 pulseaudio pulseaudio-utils libglu1-mesa libgl1 libdrm2 \
    libx11-6 libxcb1 libnss3 libxi6 libxext6 libxkbfile1 util-linux \
    cpu-checker
  sudo touch "$APT_MARK"
fi
log_stage "apt packages"

# KVM group access when device exists
if [ -e /dev/kvm ]; then
  if ! sudo test -f /etc/udev/rules.d/65-kvm.rules 2>/dev/null; then
    echo 'KERNEL=="kvm", GROUP="kvm", MODE="0660", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/65-kvm.rules >/dev/null
    sudo udevadm control --reload-rules
    sudo udevadm trigger --name-match=kvm
  fi
  sudo groupadd -f kvm
  sudo usermod -aG kvm ubuntu 2>/dev/null || true
  sudo chgrp kvm /dev/kvm 2>/dev/null || true
  sudo chmod 660 /dev/kvm 2>/dev/null || true
fi
log_stage "kvm permissions"

mkdir -p "$ANDROID_HOME/cmdline-tools" "$ANDROID_AVD_HOME"

# Command-line tools (pinned checksum)
NEED_TOOLS=1
if [ -x "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" ]; then
  NEED_TOOLS=0
fi
if [ "$NEED_TOOLS" = 1 ]; then
  dl_start=$SECONDS
  tmp_dl=$(mktemp -d)
  curl --proto '=https' --tlsv1.2 -fL --retry 4 \
    -o "$tmp_dl/cmdline.zip" "$CMDLINE_ZIP_URL"
  echo "${CMDLINE_ZIP_SHA}  $tmp_dl/cmdline.zip" | sha256sum -c
  unzip -q "$tmp_dl/cmdline.zip" -d "$tmp_dl/extract"
  rm -rf "$ANDROID_HOME/cmdline-tools/latest"
  mv "$tmp_dl/extract/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
  rm -rf "$tmp_dl"
  log_stage "command-line tools downloaded seconds=$((SECONDS - dl_start))"
fi

export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"

if [ ! -f /etc/profile.d/android-sdk.sh ]; then
  sudo tee /etc/profile.d/android-sdk.sh >/dev/null <<PROFILE
export ANDROID_HOME=$ANDROID_HOME
export ANDROID_SDK_ROOT=$ANDROID_HOME
export ANDROID_AVD_HOME=$ANDROID_AVD_HOME
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export PATH="\$JAVA_HOME/bin:\$ANDROID_HOME/cmdline-tools/latest/bin:\$ANDROID_HOME/platform-tools:\$ANDROID_HOME/emulator:\$PATH"
PROFILE
  sudo chmod 644 /etc/profile.d/android-sdk.sh
fi
# shellcheck source=/dev/null
. /etc/profile.d/android-sdk.sh

log_stage "sdk profile"

SDK_PKGS=(
  platform-tools
  emulator
  "platforms;android-36"
  "platforms;android-37.2"
  "build-tools;36.0.0"
  "build-tools;37.0.0"
  "system-images;android-36;google_apis_playstore;x86_64"
  "system-images;android-37.2;google_apis_playstore;x86_64"
)

sdk_start=$SECONDS
sdk_ready=1
[ -x "$ANDROID_HOME/platform-tools/adb" ] || sdk_ready=0
[ -x "$ANDROID_HOME/emulator/emulator" ] || sdk_ready=0
[ -d "$ANDROID_HOME/platforms/android-36" ] || sdk_ready=0
[ -d "$ANDROID_HOME/platforms/android-37.2" ] || sdk_ready=0
[ -d "$ANDROID_HOME/build-tools/36.0.0" ] || sdk_ready=0
[ -d "$ANDROID_HOME/build-tools/37.0.0" ] || sdk_ready=0
[ -d "$ANDROID_HOME/system-images/android-36/google_apis_playstore/x86_64" ] || sdk_ready=0
[ -d "$ANDROID_HOME/system-images/android-37.2/google_apis_playstore/x86_64" ] || sdk_ready=0
if [ "$sdk_ready" = 0 ]; then
  yes | sdkmanager --sdk_root="$ANDROID_HOME" --licenses >/dev/null
  sdkmanager --sdk_root="$ANDROID_HOME" "${SDK_PKGS[@]}"
else
  echo "SKIP: sdk packages already present"
fi
log_stage "sdk packages seconds=$((SECONDS - sdk_start))"

test -d "$ANDROID_HOME/system-images/android-36/google_apis_playstore/x86_64"
test -d "$ANDROID_HOME/system-images/android-37.2/google_apis_playstore/x86_64"

# Device profile: pixel_10a or pixel_9a only
devices_out=$(avdmanager list device)
if ! echo "$devices_out" | grep -qE 'pixel_10a|pixel_9a'; then
  echo "FAIL: neither pixel_10a nor pixel_9a is listed by avdmanager list device" >&2
  echo "$devices_out" >&2
  exit 1
fi
PIXEL_DEVICE=$(
  python3 - <<'PY'
import re, subprocess, sys
devices = subprocess.check_output(["avdmanager", "list", "device"], text=True)
available = re.findall(r'"([^"]+)"', devices)
for name in ["pixel_10a", "pixel_9a"]:
    if name in available:
        print(name)
        sys.exit(0)
sys.exit("FAIL: pixel_10a and pixel_9a are both missing")
PY
)
log_stage "device profile $PIXEL_DEVICE"

# Create / configure four AVDs (keep any extra AVDs untouched)
python3 - "$PIXEL_DEVICE" <<'PY'
import os, pathlib, subprocess, sys

pixel = sys.argv[1]
home = pathlib.Path(os.environ["ANDROID_AVD_HOME"])
for api, image in [("36", "36"), ("37", "37.2")]:
    for phone in ["pixel10a", "s26ultra"]:
        name = f"emu_{phone}_api{api}"
        ini = home / f"{name}.ini"
        if not ini.exists():
            subprocess.run(
                [
                    "avdmanager", "create", "avd", "-n", name,
                    "-k", f"system-images;android-{image};google_apis_playstore;x86_64",
                    "-d", pixel,
                ],
                input="no\n",
                text=True,
                check=True,
            )
        p = home / f"{name}.avd" / "config.ini"
        values = {
            "hw.lcd.width": "1080", "hw.lcd.height": "2424", "hw.lcd.density": "420",
            "hw.lcd.x_density": "422", "hw.lcd.y_density": "422",
            "hw.initialOrientation": "portrait", "hw.ramSize": "3072",
            "hw.cpu.ncore": "2", "disk.dataPartition.size": "8G",
            "hw.gpu.enabled": "yes", "hw.gpu.mode": "swiftshader_indirect",
            "hw.audioInput": "yes", "hw.audioOutput": "yes",
            "hw.camera.back": "virtualscene", "hw.camera.front": "emulated",
            "showDeviceFrame": "no", "fastboot.forceColdBoot": "no",
            "PlayStore.enabled": "true",
        }
        if phone == "s26ultra":
            values.update({
                "hw.lcd.height": "2340", "hw.lcd.density": "450",
                "hw.lcd.x_density": "374", "hw.lcd.y_density": "374",
            })
        lines = [ln for ln in p.read_text().splitlines() if ln.split("=", 1)[0] not in values]
        p.write_text("\n".join(lines + [f"{k}={v}" for k, v in values.items()]) + "\n")
        print("configured", name)
PY
log_stage "avds configured"

# Install kit scripts (content fixed in repo; do not edit at install time)
for script in emu-start.sh env-doctor emu-shot; do
  src="$REPO_ROOT/.cursor/scripts/$script"
  sha_src=$(sha256sum "$src" | awk '{print $1}')
  case "$script" in
    emu-start.sh) want=939cc0e21565910928ad898f70419976ca9c984a98cad8039c6be5be47f6770f ;;
    env-doctor) want=ab4c87638543dc4b7b5891e05be3d4eeecfa4b0c4f4afb5195f74256de9ba061 ;;
    emu-shot) want=882278e92d4e56737b8f12ae61af5d45b4cb2512d6b21661ae1f7b0c64c2d6b4 ;;
  esac
  if [ "$sha_src" != "$want" ]; then
    echo "FAIL: $script sha mismatch (report kit bug; do not patch in install)" >&2
    exit 1
  fi
  sudo install -m 755 "$src" "/usr/local/bin/$script"
done
log_stage "kit scripts installed"

# Golden snapshots when KVM is available at build time
if [ -r /dev/kvm ] && [ -w /dev/kvm ] && emulator -accel-check >/dev/null 2>&1; then
  for avd in emu_pixel10a_api36 emu_pixel10a_api37 emu_s26ultra_api36 emu_s26ultra_api37; do
    snap="$ANDROID_AVD_HOME/$avd.avd/snapshots/golden"
    if [ -d "$snap" ]; then
      echo "SKIP: golden snapshot exists for $avd"
      continue
    fi
    bake_start=$SECONDS
    emu-start.sh --bake "$avd"
    log_stage "bake $avd seconds=$((SECONDS - bake_start))"
  done
else
  echo "SKIP: no usable /dev/kvm; golden snapshots deferred to first KVM runtime"
fi

log_stage "install complete"
emulator -list-avds 2>/dev/null || true
df -h / | tail -1