# یادداشت آزمون نسخه ۰٫۴۰٫۰

## موفق
- ReportArchiveRulesTest: فیلتر دسته‌بندی، جست‌وجوی متن، ترتیب زمانی و شمارش PDF/CSV.
- FinancialRulesSmokeTest، FinancialReportRulesTest، UnitStatementRulesTest، CashLedgerAuditTest، ComplexStructureTest، AuthorizationPolicyTest، LoginThrottlePolicyTest و BackupIntegrityTest در اجرای ثبت‌شده موفق شدند.
- کنترل‌های Android security baseline، SQLCipher integration، SQLCipher API calls، UI DAO writes و release preflight موفق شدند.

## محدودیت آزمون
- اجرای کامل run_pure_tests.sh در این محیط هنگام اجرای BackupCryptoTest به محدودیت زمان اجرا برخورد کرد؛ بنابراین موفقیت کامل مجموعه آزمون‌ها ادعا نمی‌شود.
- ساخت Gradle/APK و آزمون روی دستگاه اندرویدی انجام نشده است.
