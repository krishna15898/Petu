#!/usr/bin/env bash
set -euo pipefail
umask 077

fail() { echo "Petu Dev signing failed. $1" >&2; exit 1; }
: "${DEV_KEYSTORE_BASE64:?Missing Dev keystore}" "${DEV_KEYSTORE_PASSWORD:?Missing Dev password}"
export -n DEV_KEYSTORE_BASE64 DEV_KEYSTORE_PASSWORD
pin=${DEV_CERT_SHA256//:/}
pin=${pin,,}
[[ $pin =~ ^[a-f0-9]{64}$ ]] || fail "Set DEV_CERT_SHA256."
case "$pin" in
    ec33962697c27891cd86bee8aa17f623d852659207efbbb9b4e3d978266293f2|962e299f24ba64d168a7c9176050c6a62c9315f757b30343c4f2b0121d05dd20)
        fail "Use a dedicated Dev certificate."
        ;;
esac

tools="$ANDROID_HOME/build-tools/36.0.0"
apk="$RUNNER_TEMP/unsigned/app-dev-unsigned.apk"
out="$RUNNER_TEMP/petu-dev-$GITHUB_RUN_NUMBER-$GITHUB_RUN_ATTEMPT.apk"
[[ -f $apk && ! -L $apk && ! -e $out ]] || fail "Check input and output paths."
work=$(mktemp -d "$RUNNER_TEMP/dev-sign.XXXXXXXX")
trap 'rm -rf -- "$work"' EXIT
"$tools/aapt" dump badging "$apk" > "$work/badging"
grep -Fq "package: name='com.mrperfectlyfine.petu.preview' versionCode='$GITHUB_RUN_NUMBER' versionName='dev.$GITHUB_RUN_NUMBER'" "$work/badging" || fail "Unexpected package or version."
grep -Fxq "application-label:'Petu Dev'" "$work/badging" || fail "Unexpected app name."
"$tools/zipalign" -c -P 16 4 "$apk"
if "$tools/apksigner" verify "$apk" >/dev/null 2>&1; then
    fail "Expected an unsigned APK."
fi

printf '%s' "$DEV_KEYSTORE_BASE64" | base64 --decode > "$work/dev.p12"
unset DEV_KEYSTORE_BASE64
export DEV_KEYSTORE_PASSWORD
if ! keytool -exportcert -keystore "$work/dev.p12" -storetype PKCS12 -alias petu-dev \
    -storepass:env DEV_KEYSTORE_PASSWORD > "$work/cert" 2>/dev/null; then
    fail "Check the Dev keystore, alias and password."
fi
[[ $(sha256sum "$work/cert" | cut -d' ' -f1) == "$pin" ]] || fail "Wrong signing certificate."
"$tools/apksigner" sign --ks "$work/dev.p12" --ks-type PKCS12 --ks-key-alias petu-dev \
    --ks-pass env:DEV_KEYSTORE_PASSWORD --key-pass env:DEV_KEYSTORE_PASSWORD \
    --v4-signing-enabled false --out "$work/signed.apk" "$apk" >/dev/null 2>&1 || fail "Unable to sign APK."
unset DEV_KEYSTORE_PASSWORD
"$tools/apksigner" verify --print-certs "$work/signed.apk" > "$work/result"
actual=$(sed -nE 's/^Signer #[0-9]+ certificate SHA-256 digest: //p' "$work/result")
[[ $actual == "$pin" ]] || fail "Unexpected APK signer."
"$tools/zipalign" -c -P 16 4 "$work/signed.apk"
mv "$work/signed.apk" "$out"
