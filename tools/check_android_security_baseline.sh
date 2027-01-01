#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MANIFEST="$ROOT/app/src/main/AndroidManifest.xml"
ACTIVITY="$ROOT/app/src/main/java/ir/setarkhan/accounting/MainActivity.kt"
RULES="$ROOT/app/src/main/res/xml/data_extraction_rules.xml"
grep -q 'android:allowBackup="false"' "$MANIFEST"
grep -q 'android:fullBackupContent="false"' "$MANIFEST"
grep -q 'android:usesCleartextTraffic="false"' "$MANIFEST"
grep -q 'android:dataExtractionRules="@xml/data_extraction_rules"' "$MANIFEST"
grep -q 'FLAG_SECURE' "$ACTIVITY"
grep -q '<cloud-backup>' "$RULES"
grep -q '<device-transfer>' "$RULES"
for domain in root file database sharedpref external; do
  grep -q "<exclude domain=\"$domain\" path=\".\"" "$RULES"
done
echo 'Android security baseline checks passed.'
