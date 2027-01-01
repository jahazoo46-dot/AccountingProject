#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="${TMPDIR:-/tmp}/setarkhan-pure-tests-v38.jar"
kotlinc \
  "$ROOT/app/src/main/java/ir/setarkhan/accounting/data/FinancialRules.kt" \
  "$ROOT/app/src/main/java/ir/setarkhan/accounting/data/FinancialReportRules.kt" \
  "$ROOT/app/src/main/java/ir/setarkhan/accounting/data/UnitStatementRules.kt" \
  "$ROOT/app/src/main/java/ir/setarkhan/accounting/data/ReportArchiveRules.kt" \
  "$ROOT/app/src/main/java/ir/setarkhan/accounting/data/CashLedgerAudit.kt" \
  "$ROOT/app/src/main/java/ir/setarkhan/accounting/data/ComplexStructure.kt" \
  "$ROOT/app/src/main/java/ir/setarkhan/accounting/AuthorizationPolicy.kt" \
  "$ROOT/app/src/main/java/ir/setarkhan/accounting/LoginThrottlePolicy.kt" \
  "$ROOT/app/src/main/java/ir/setarkhan/accounting/BackupIntegrity.kt" \
  "$ROOT/app/src/main/java/ir/setarkhan/accounting/BackupCrypto.kt" \
  "$ROOT/tools/BackupCryptoTest.kt" \
  "$ROOT/tools/FinancialRulesSmokeTest.kt" \
  "$ROOT/tools/FinancialReportRulesTest.kt" \
  "$ROOT/tools/UnitStatementRulesTest.kt" \
  "$ROOT/tools/ReportArchiveRulesTest.kt" \
  "$ROOT/tools/CashLedgerAuditTest.kt" \
  "$ROOT/tools/ComplexStructureTest.kt" \
  "$ROOT/tools/AuthorizationPolicyTest.kt" \
  "$ROOT/tools/LoginThrottlePolicyTest.kt" \
  "$ROOT/tools/BackupIntegrityTest.kt" \
  -include-runtime -d "$OUT"
java -cp "$OUT" FinancialRulesSmokeTestKt
java -cp "$OUT" FinancialReportRulesTestKt
java -cp "$OUT" UnitStatementRulesTestKt
java -cp "$OUT" ReportArchiveRulesTestKt
java -cp "$OUT" CashLedgerAuditTestKt
java -cp "$OUT" ComplexStructureTestKt
java -cp "$OUT" AuthorizationPolicyTestKt
java -cp "$OUT" LoginThrottlePolicyTestKt
java -cp "$OUT" BackupIntegrityTestKt

java -cp "$OUT" BackupCryptoTestKt
