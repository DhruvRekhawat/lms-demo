#!/usr/bin/env bash
# Creates the demo release key: android/demo-release.keystore and android/keystore.properties.
# Both are git-ignored. Keep a copy somewhere safe: an APK signed with another key cannot
# update the installed app (uninstall first). This is a demo key, not a Play Store key.
set -euo pipefail
cd "$(dirname "$0")/../android"
if [ -f keystore.properties ]; then
  echo "android/keystore.properties already exists; not overwriting the demo key."
  exit 0
fi
pass=$(head -c 24 /dev/urandom | od -An -tx1 | tr -d ' \n')
keytool -genkeypair -keystore demo-release.keystore -storetype PKCS12 -alias practicepal-demo \
  -keyalg RSA -keysize 3072 -validity 3650 -storepass "$pass" -keypass "$pass" \
  -dname "CN=Practice Pal demo, O=Demo, C=IN" >/dev/null 2>&1
umask 077
{
  echo "# Demo release signing (git-ignored). Created by scripts/make-demo-keystore.sh."
  echo "storeFile=demo-release.keystore"
  echo "storePassword=$pass"
  echo "keyAlias=practicepal-demo"
  echo "keyPassword=$pass"
} > keystore.properties
echo "Created android/demo-release.keystore and android/keystore.properties (both git-ignored)."
