#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DB="$ROOT/app/src/main/java/ir/setarkhan/accounting/data/Database.kt"
ENC="$ROOT/app/src/main/java/ir/setarkhan/accounting/DbEncryption.kt"
BACKUP="$ROOT/app/src/main/java/ir/setarkhan/accounting/SecurityBackup.kt"
MANIFEST="$ROOT/app/src/main/AndroidManifest.xml"
BUILD="$ROOT/app/build.gradle.kts"

fail() { echo "FAIL: $*" >&2; exit 1; }

# Release identity and dependency contract.
grep -q 'versionCode = 40; versionName = "0.40.0"' "$BUILD" || fail 'version is not 0.39.0'
grep -q 'net.zetetic:sqlcipher-android:4.22.0@aar' "$BUILD" || fail 'SQLCipher dependency missing'
grep -q 'androidx.sqlite:sqlite:2.7.0' "$BUILD" || fail 'AndroidX SQLite dependency missing'
grep -q 'private const val ITERATIONS = 600_000' "$ROOT/app/src/main/java/ir/setarkhan/accounting/BackupCrypto.kt" || fail 'production PBKDF2 iteration count changed'

# Room must open through SQLCipher and preserve explicit schema migrations.
grep -q 'SupportOpenHelperFactory(dbPassphrase)' "$DB" || fail 'Room SQLCipher factory missing'
grep -q 'prepareRoomPassphrase' "$DB" || fail 'database key preparation missing'
grep -q 'commitPlaintextMigration' "$DB" || fail 'migration commit gate missing'
grep -q 'rollbackPlaintextMigration' "$DB" || fail 'migration rollback gate missing'
if grep -Eq 'fallbackToDestructiveMigration|allowMainThreadQueries' "$DB"; then
  fail 'unsafe Room configuration found'
fi

# Backup path must validate digest before install and close Room before file replacement.
grep -q 'BackupIntegrity.validateDigest(bytes, expected)' "$BACKUP" || fail 'backup digest validation missing'
grep -q 'DbProvider.close()' "$BACKUP" || fail 'Room close before restore missing'
grep -q 'installPlaintextBackup(context, bytes)' "$BACKUP" || fail 'encrypted restore install missing'

# Platform hardening.
grep -q 'android:allowBackup="false"' "$MANIFEST" || fail 'Android backup must remain disabled'
grep -q 'android:usesCleartextTraffic="false"' "$MANIFEST" || fail 'cleartext traffic must remain disabled'
grep -q 'android:dataExtractionRules=' "$MANIFEST" || fail 'data extraction rules missing'

# SQLCipher API arity and repository write boundary.
bash "$ROOT/tools/check_sqlcipher_api_calls.sh"
bash "$ROOT/tools/check_ui_dao_writes.sh"
echo 'PASS: release preflight (version, SQLCipher, Room, backup, manifest, repository boundary)'
