#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ENC="$ROOT/app/src/main/java/ir/setarkhan/accounting/DbEncryption.kt"
# sqlcipher-android 4.22.0 openOrCreateDatabase(File, password, factory, handler, hook)
COUNT="$(grep -c 'SQLiteDatabase.openOrCreateDatabase' "$ENC")"
[[ "$COUNT" -eq 3 ]] || { echo "FAIL: expected 3 SQLCipher openOrCreateDatabase calls, found $COUNT" >&2; exit 1; }
grep -Fq 'openOrCreateDatabase(source, passphrase, null, null, null)' "$ENC"
grep -Fq 'openOrCreateDatabase(source, "".toByteArray(Charsets.UTF_8), null, null, null)' "$ENC"
grep -Fq 'openOrCreateDatabase(file, passphrase, null, null, null)' "$ENC"
if grep -Eq 'SQLiteDatabase\.openOrCreateDatabase\([^\n]*, null, null\)' "$ENC"; then
  echo 'FAIL: found a 4-argument SQLCipher openOrCreateDatabase call' >&2; exit 1
fi
echo 'PASS: all SQLCipher openOrCreateDatabase calls use the five-argument API.'
