#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="$ROOT/app/src/main/java/ir/setarkhan/accounting"
# AppScreen is the composition root; BackupScreen is the explicit Room infrastructure exception.
# Child screens must receive read/write repositories, never AppDb or raw DAO handles.
CHILD_UI=("$SRC/CorrectionsScreen.kt")
for file in "${CHILD_UI[@]}"; do
  if grep -nE 'AppDb|db\.[A-Za-z0-9_]+\(\)' "$file"; then
    echo "FAIL: child UI has direct database access: $file" >&2; exit 1
  fi
done
# In MainActivity, only AppScreen and BackupScreen may mention AppDb; other child screens use repositories.
if grep -nE 'private fun (AccessControlScreen|CashBookScreen|LedgerScreen|ExtraChargeScreen)\([^)]*AppDb|private fun (AccessControlScreen|CashBookScreen|LedgerScreen|ExtraChargeScreen)\([^)]*db:' "$SRC/MainActivity.kt"; then
  echo "FAIL: child screen accepts AppDb" >&2; exit 1
fi
if grep -n 'AuthorizationService\.execute' "$SRC/MainActivity.kt" "$SRC/CorrectionsScreen.kt" "$SRC/ReportsScreen.kt"; then
  echo "FAIL: UI bypasses AuthorizedRepository" >&2; exit 1
fi
if grep -nE '(^|[^A-Za-z])AppDb([^A-Za-z]|$)|(^|[^A-Za-z])db\.[A-Za-z0-9_]+\(' "$SRC/ReportsScreen.kt"; then
  echo "FAIL: ReportsScreen has direct database access" >&2; exit 1
fi
if grep -nE 'fun [A-Za-z0-9_]+\(\)\s*:\s*[A-Za-z0-9]+Dao|suspend fun (insert|update|delete|add|addAll|upsert)' "$SRC/AccountingReadRepository.kt"; then
  echo "FAIL: read facade exposes a DAO/write method" >&2; exit 1
fi
for method in observeUnits countChargesForMonth cashAccount cashMovementBalance chargesForUnit paymentsForUnit allPayments allExpenses allCashTransactions allAuditLogs allCharges allExtraAssessments allPaymentAllocations allCashAccounts allUnits extraAllocationsForUnit auditLogsForAuthentication; do
  grep -q "fun $method" "$SRC/AccountingReadRepository.kt" || { echo "FAIL: missing read facade method $method"; exit 1; }
done
echo "PASS: child UI screens use repositories; only composition/backup infrastructure retains AppDb"
