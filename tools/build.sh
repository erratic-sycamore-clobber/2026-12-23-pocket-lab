#!/bin/bash
# No package manager, network discovery, dependencies or signing.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_PLATFORM:?Use the approved API 35 platform path}"
: "${ANDROID_TOOLS:?Use the approved Build Tools 35.0.0 path}"
: "${BUILD_OUT:?Give a fresh output directory}"
test ! -e "$BUILD_OUT"
export TZ=UTC LC_ALL=C
mkdir -p "$BUILD_OUT/gen" "$BUILD_OUT/classes" "$BUILD_OUT/dex"
"$ANDROID_TOOLS/aapt2" compile --dir res -o "$BUILD_OUT/resources.zip"
"$ANDROID_TOOLS/aapt2" link -I "$ANDROID_PLATFORM/android.jar" --manifest AndroidManifest.xml -A assets \
    --java "$BUILD_OUT/gen" -o "$BUILD_OUT/base.apk" "$BUILD_OUT/resources.zip"
mapfile -t inputs < <(find src "$BUILD_OUT/gen" -type f -name '*.java' | sort)
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -source 8 -target 8 -Xlint:-options \
    -cp "$ANDROID_PLATFORM/android.jar" -d "$BUILD_OUT/classes" "${inputs[@]}"
mapfile -t classes < <(find "$BUILD_OUT/classes" -name '*.class' -type f | sort)
"$ANDROID_TOOLS/d8" --release --min-api 26 --lib "$ANDROID_PLATFORM/android.jar" --output "$BUILD_OUT/dex" "${classes[@]}"
python3 - "$BUILD_OUT" <<'PY'
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED
import sys
p=Path(sys.argv[1])
with ZipFile(p/"base.apk") as original, ZipFile(p/"unaligned.apk","w") as target:
    for file in sorted(original.infolist(),key=lambda v:v.filename):
        clean=ZipInfo(file.filename,(2000,1,1,0,0,0))
        clean.compress_type=file.compress_type
        target.writestr(clean,original.read(file))
    dex=ZipInfo("classes.dex",(2000,1,1,0,0,0))
    dex.compress_type=ZIP_DEFLATED
    target.writestr(dex,(p/"dex/classes.dex").read_bytes())
PY
"$ANDROID_TOOLS/zipalign" -f 4 "$BUILD_OUT/unaligned.apk" "$BUILD_OUT/unsigned.apk"
"$ANDROID_TOOLS/zipalign" -c 4 "$BUILD_OUT/unsigned.apk"
sha256sum "$BUILD_OUT/unsigned.apk"
