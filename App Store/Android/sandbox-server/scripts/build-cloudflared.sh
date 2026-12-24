#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VERSION="2026.12.2"
SHA="e3d378cd68010c3f911b9ca33b3b3ea434de21ad5b0863ed5ceecaa311247a4a"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to an installed Android NDK}"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
curl --fail --location --retry 3 --connect-timeout 20 --output "$TMP/cloudflared.tar.gz" "https://github.com/cloudflare/cloudflared/archive/refs/tags/$VERSION.tar.gz"
echo "$SHA  $TMP/cloudflared.tar.gz" | sha256sum -c -
tar -xzf "$TMP/cloudflared.tar.gz" -C "$TMP"
SRC="$TMP/cloudflared-$VERSION"
TOOL="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
OUT="$ROOT/app/src/main/jniLibs/arm64-v8a"
ASSETS="$ROOT/app/src/main/assets/cloudflared-licenses"
mkdir -p "$OUT" "$ASSETS"
cd "$SRC"
# Upstream cloudflared, built as an Android ARM64 position-independent executable.
# Package it under an Android native-library filename; Android extracts it into
# its read-only executable nativeLibraryDir at install time.
GOOS=android GOARCH=arm64 CGO_ENABLED=1 CC="$TOOL/aarch64-linux-android26-clang" CXX="$TOOL/aarch64-linux-android26-clang++" \
    go build -trimpath -buildmode=pie -ldflags="-s -w -X main.Version=$VERSION" \
    -o "$OUT/libcloudflared.so" ./cmd/cloudflared
"$TOOL/llvm-readelf" -h -l -d "$OUT/libcloudflared.so"
"$TOOL/llvm-readelf" -l "$OUT/libcloudflared.so" | grep -F '/system/bin/linker64'
cp LICENSE "$ASSETS/cloudflared-LICENSE.txt"
if [ -f NOTICE ]; then cp NOTICE "$ASSETS/cloudflared-NOTICE.txt"; fi
printf 'cloudflared %s (Apache-2.0)\nUpstream source: https://github.com/cloudflare/cloudflared/tree/%s\n' "$VERSION" "$VERSION" > "$ASSETS/UPSTREAM.txt"
# Preserve dependency license and notice files from the vendored source.
if [ -d vendor ]; then
  python3 - "$SRC/vendor" "$ASSETS/vendor" <<'PY'
from pathlib import Path
import shutil, sys
root, dest = map(Path, sys.argv[1:])
for p in root.rglob('*'):
    if p.is_file() and p.name.upper().startswith(('LICENSE','LICENCE','NOTICE','COPYING')):
        target = dest / p.relative_to(root)
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(p, target)
PY
fi
