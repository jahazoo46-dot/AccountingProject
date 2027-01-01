#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
GRADLE="$ROOT/app/build.gradle.kts"
DB="$ROOT/app/src/main/java/ir/setarkhan/accounting/data/Database.kt"
ENC="$ROOT/app/src/main/java/ir/setarkhan/accounting/DbEncryption.kt"
BACKUP="$ROOT/app/src/main/java/ir/setarkhan/accounting/SecurityBackup.kt"
grep -q 'net.zetetic:sqlcipher-android:4.22.0@aar' "$GRADLE"
grep -q 'androidx.sqlite:sqlite:2.7.0' "$GRADLE"
grep -q 'SupportOpenHelperFactory(dbPassphrase)' "$DB"
grep -q 'System.loadLibrary("sqlcipher")' "$ENC"
grep -q 'AndroidKeyStore' "$ENC"
grep -q 'sqlcipher_export' "$ENC"
grep -q 'verifyEncryptedFile' "$ENC"
grep -q 'rollbackPlaintextMigration' "$DB"
grep -q 'exportPlaintextBackup(context)' "$BACKUP"
grep -q 'installPlaintextBackup(context, bytes)' "$BACKUP"
if grep -q 'Room.databaseBuilder(c.applicationContext,AppDb::class.java,"setarkhan.db").*build' "$DB"; then
  echo 'FAIL: found Room builder without SQLCipher integration' >&2; exit 1
fi
echo 'PASS: SQLCipher dependency, Room factory, Keystore wrapping, migration rollback and portable backup paths are wired.'
