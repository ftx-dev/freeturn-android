#!/bin/bash
# Клиентский freeturn.aar: upstream v4.2.1 плюс patches/vk-account.patch
# (креды вошедшего аккаунта VK). Кладёт aar и install.sh в app/libs
# для сборки с -PfreeturnAar=local. Нужны Go и ANDROID_NDK_HOME.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="$ROOT/build/free-turn-proxy"
PATCH="$ROOT/patches/vk-account.patch"

rm -rf "$SRC"
git clone --depth 1 --branch v4.2.1 https://github.com/hackdiaz-dev/free-turn-proxy.git "$SRC"
git -C "$SRC" apply "$PATCH"

if [ -z "${ANDROID_NDK_HOME:-}" ]; then
  SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
  if [ -n "$SDK" ]; then
    ANDROID_NDK_HOME="$(find "$SDK/ndk" -mindepth 1 -maxdepth 1 -type d 2>/dev/null | sort -V | tail -n1 || true)"
  fi
fi
if [ -z "${ANDROID_NDK_HOME:-}" ] || [ ! -d "$ANDROID_NDK_HOME" ]; then
  echo "build-client-aar: задайте ANDROID_NDK_HOME" >&2
  exit 1
fi
export ANDROID_NDK_HOME

GOMOBILE_VERSION="${GOMOBILE_VERSION:-v0.0.0-20260821190718-4776eadac327}"
go install "golang.org/x/mobile/cmd/gomobile@${GOMOBILE_VERSION}"
go install "golang.org/x/mobile/cmd/gobind@${GOMOBILE_VERSION}"
export PATH="$(go env GOPATH)/bin:${PATH}"
gomobile init

mkdir -p "$ROOT/app/libs"
(
  cd "$SRC"
  gomobile bind \
    -target android/arm64,android/arm \
    -androidapi 24 \
    -javapkg com.freeturn.core \
    -ldflags "-checklinkname=0 -s -w -X github.com/samosvalishe/free-turn-proxy/mobile.version=v4.2.1" \
    -o "$ROOT/app/libs/freeturn.aar" \
    ./mobile
)
cp "$SRC/scripts/install.sh" "$ROOT/app/libs/install.sh"
echo "готово: $ROOT/app/libs/freeturn.aar"
