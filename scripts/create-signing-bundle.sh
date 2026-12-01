#!/usr/bin/env bash
set -euo pipefail
umask 077

if ! command -v keytool >/dev/null 2>&1; then
  echo "Fehler: Bitte zuerst ein JDK installieren (keytool fehlt)." >&2
  exit 1
fi
if ! command -v openssl >/dev/null 2>&1; then
  echo "Fehler: OpenSSL fehlt. Installiere OpenSSL und starte das Skript erneut." >&2
  exit 1
fi

OUT_DIR="\${1:-"$PWD/entenmusic-signing"}"
mkdir -p "$OUT_DIR"
KEYSTORE="$OUT_DIR/entenmusic-release.jks"
BUNDLE_PAYLOAD="$OUT_DIR/entenmusic-signing-bundle.payload"
SECRET_FILE="$OUT_DIR/ENTENMUSIC_SIGNING_BUNDLE.txt"

if [[ -e "$KEYSTORE" || -e "$BUNDLE_PAYLOAD" || -e "$SECRET_FILE" ]]; then
  echo "Fehler: Im Zielordner liegen bereits Signaturdateien. Bitte einen leeren Ordner verwenden." >&2
  exit 1
fi

ALIAS="entenmusic"
STORE_PASSWORD="$(openssl rand -hex 32)"
KEY_PASSWORD="$STORE_PASSWORD"

echo "Erstelle den dauerhaften EntenMusic-Schlüssel ..."
keytool -genkeypair -noprompt -v \
  -keystore "$KEYSTORE" \
  -storetype JKS \
  -storepass "$STORE_PASSWORD" \
  -keypass "$KEY_PASSWORD" \
  -alias "$ALIAS" \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=EntenMusic, O=EntenMedia, C=DE" >/dev/null

KEYSTORE_BASE64="$(base64 < "$KEYSTORE" | tr -d '\r\n')"
{
  printf '%s\n' "ENTENMUSIC_SIGNING_BUNDLE_V1"
  printf '%s\n' "$ALIAS"
  printf '%s\n' "$STORE_PASSWORD"
  printf '%s\n' "$KEY_PASSWORD"
  printf '%s\n' "$KEYSTORE_BASE64"
} > "$BUNDLE_PAYLOAD"

base64 < "$BUNDLE_PAYLOAD" | tr -d '\r\n' > "$SECRET_FILE"
chmod 600 "$KEYSTORE" "$BUNDLE_PAYLOAD" "$SECRET_FILE"

echo
echo "Fertig. Der Schlüssel wurde erstellt."
echo "Einzige Datei für GitHub Actions:"
echo "$SECRET_FILE"
echo
echo "GitHub: Repository → Settings → Secrets and variables → Actions"
echo "Neues Repository secret mit dem Namen ENTENMUSIC_SIGNING_BUNDLE anlegen."
echo "Den gesamten Inhalt der oben genannten TXT-Datei als Secret-Wert einfügen."
echo
echo "WICHTIG: Bewahre den gesamten Ordner sicher und dauerhaft auf."
echo "Die Dateien enthalten den privaten Schlüssel und Zugangsdaten."
echo "Nicht in GitHub-Dateien, Chats oder öffentliche Cloud-Ordner hochladen."
