#!/bin/bash
# Firma el APK y el AAB de publicación, comprueba la firma y calcula las sumas SHA-256.
#
#   CHROMA_KEYSTORE=clave.p12 CHROMA_KEYSTORE_PASSWORD=... bash tools/sign.sh app.apk app.aab salida
#
# Es un paso separado de la compilación para que ni Gradle ni sus complementos accedan a la clave.
set -euo pipefail
[ $# -eq 3 ] || { echo "Uso: tools/sign.sh app.apk app.aab salida" >&2; exit 2; }
: "${CHROMA_KEYSTORE:?Falta la ruta de la clave}" "${CHROMA_KEYSTORE_PASSWORD:?Falta la contraseña}" "${ANDROID_HOME:?Falta ANDROID_HOME}"
export CHROMA_KEYSTORE_PASSWORD
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
version=$("$tools/aapt2" dump badging "$1" | sed -n "s/^package:.* versionName='\([^']*\)'.*/\1/p")
[ -n "$version" ] || { echo "No se pudo leer la versión del APK" >&2; exit 1; }
mkdir -p "$3"
apk="$3/CHROMA-$version.apk"
aab="$3/CHROMA-$version.aab"
"$tools/zipalign" -f -P 16 4 "$1" "$apk"
"$tools/apksigner" sign --ks "$CHROMA_KEYSTORE" --ks-key-alias chroma --ks-pass env:CHROMA_KEYSTORE_PASSWORD "$apk"
rm -f "$apk.idsig"
"$tools/zipalign" -c -P 16 4 "$apk"
certs=$("$tools/apksigner" verify --print-certs "$apk")
if grep -q "CN=Android Debug" <<< "$certs"; then echo "La clave es de depuración" >&2; exit 1; fi
jarsigner -keystore "$CHROMA_KEYSTORE" -storepass:env CHROMA_KEYSTORE_PASSWORD -signedjar "$aab" "$2" chroma > /dev/null
jarsigner -verify "$aab" | grep -q "jar verified"
sed -n 's/.*certificate SHA-256 digest: //p' <<< "$certs" | head -1 > "$3/certificado.txt"
(cd "$3" && if command -v sha256sum > /dev/null; then sha256sum "CHROMA-$version.apk"; else shasum -a 256 "CHROMA-$version.apk"; fi > "CHROMA-$version.apk.sha256")
echo "CHROMA $version firmada. Certificado SHA-256: $(cat "$3/certificado.txt")"
