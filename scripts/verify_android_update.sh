#!/usr/bin/env bash
# Accept only an install-over upgrade to the actual public 0.11.2 release.
set -euo pipefail
BT="${1:?usage: verify_android_update.sh BUILD_TOOLS CANDIDATE [BASELINE_APK]}"
APK="${2:?missing candidate}"
PREVIOUS="${3:-}"
BASE_SHA='4e812d0f8a1837f780fb886b40682334d7e5017f49da553a9e4c50b999b76bff'

if [[ -z "$PREVIOUS" ]]; then
  owned="$(mktemp -d)"
  trap 'rm -rf "$owned"' EXIT
  PREVIOUS="$owned/korazol-0.11.2.apk"
  curl --fail --silent --show-error --location --retry 3 --retry-delay 2 -o "$PREVIOUS" \
    'https://github.com/fwadh486-lab/kora-.zool/releases/download/android-0.11.2-48050193593/KoraZol-0.11.2.apk'
fi
printf '%s  %s\n' "$BASE_SHA" "$PREVIOUS" | sha256sum -c - >/dev/null

signer() {
  local verified
  verified="$("$BT/apksigner" verify --print-certs "$1")"
  printf '%s\n' "$verified" | sed -nE 's/^(Signer #[0-9]+|V[0-9]+(\.[0-9]+)? Signer( #[0-9]+)?)[: ]+certificate SHA-256 digest: ([[:xdigit:]]{64})$/\4/p' | tr '[:upper:]' '[:lower:]' | sort -u
}
badging() { "$BT/aapt" dump badging "$1" | sed -n '/^package: /p'; }
field() { sed -n "s/.* $2='\([^']*\)'.*/\1/p" <<< "$1"; }
package() { sed -n "s/^package: name='\([^']*\)'.*/\1/p" <<< "$1"; }

OLD_SIGNER="$(signer "$PREVIOUS")"
NEW_SIGNER="$(signer "$APK")"
[[ -n "$OLD_SIGNER" && "$OLD_SIGNER" == "$NEW_SIGNER" ]] || { echo 'Signing certificate mismatch: do not install or publish this APK.' >&2; exit 1; }
OLD_BADGING="$(badging "$PREVIOUS")"; NEW_BADGING="$(badging "$APK")"
[[ "$(package "$OLD_BADGING")" == com.korazol.app && "$(package "$NEW_BADGING")" == com.korazol.app ]]
OLD_CODE="$(field "$OLD_BADGING" versionCode)"; NEW_CODE="$(field "$NEW_BADGING" versionCode)"
[[ "$OLD_CODE" =~ ^[0-9]+$ && "$NEW_CODE" =~ ^[0-9]+$ && "$NEW_CODE" -gt "$OLD_CODE" ]] || { echo 'Version code must increase.' >&2; exit 1; }
echo "Install-over metadata verified: same package and signer; version code $OLD_CODE -> $NEW_CODE."
