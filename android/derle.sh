#!/usr/bin/env bash
# APK'yı derler. Gerekenler (Ubuntu/Debian):
#   sudo apt-get install default-jdk-headless aapt dalvik-exchange apksigner zipalign libandroid-23-java android-sdk-platform-23
# İmza: IMZA_DOSYA ve IMZA_SIFRE verilirse o anahtar, yoksa yeni üretilen geçici bir anahtar kullanılır.
set -euo pipefail
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
D=$(mktemp -d); trap 'rm -rf "$D"' EXIT
mkdir -p "$D/gen" "$D/sinif" ../cikti
aapt package -f -m -J "$D/gen" -M AndroidManifest.xml -S res -I "$JAR" -F "$D/ham.apk"
javac -nowarn -Xlint:-options -encoding UTF-8 -source 8 -target 8 -bootclasspath "$JAR" -d "$D/sinif" $(find src "$D/gen" -name '*.java')
dalvik-exchange --dex --min-sdk-version=26 --output="$D/classes.dex" "$D/sinif"
(cd "$D" && aapt add ham.apk classes.dex >/dev/null)
zipalign -f 4 "$D/ham.apk" "$D/hizali.apk"
if [ -z "${IMZA_DOSYA:-}" ]; then
  IMZA_DOSYA="$D/gecici.jks"; IMZA_SIFRE=gecici1
  keytool -genkeypair -keystore "$IMZA_DOSYA" -storepass "$IMZA_SIFRE" -alias kumanda -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Uzaktan Kumanda" 2>/dev/null
fi
export IMZA_SIFRE
apksigner sign --ks "$IMZA_DOSYA" --ks-pass env:IMZA_SIFRE --ks-key-alias kumanda --out ../cikti/UzaktanKumanda.apk "$D/hizali.apk"
rm -f ../cikti/*.idsig
apksigner verify --min-sdk-version 26 ../cikti/UzaktanKumanda.apk && echo "Hazır: cikti/UzaktanKumanda.apk"
