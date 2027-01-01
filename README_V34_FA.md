# نسخه ۰٫۳۴ – آماده‌سازی ساخت و کنترل پیش از انتشار

این نسخه ادامه مستقیم سورس ۰٫۳۳ است و معماری و داده‌های قبلی را حفظ می‌کند.

## تغییرات اصلی
1. افزودن GitHub Actions در `.github/workflows/android-build.yml`.
2. ساخت خودکار APK آزمایشی با JDK 17، Gradle 8.9 و Android SDK 35 در CI.
3. افزودن کنترل‌های پیش‌نیاز انتشار در `tools/check_release_preflight.sh`.
4. افزایش شناسه نسخه به ۰٫۳۴٫۰.

## اجرای کنترل محلی
```bash
bash tools/check_release_preflight.sh
bash tools/run_pure_tests.sh
bash tools/check_android_security_baseline.sh
bash tools/check_sqlcipher_integration.sh
```

## ساخت APK در GitHub Actions
- پروژه را در یک مخزن خصوصی GitHub قرار دهید.
- پس از Push یا اجرای دستی Workflow با نام `Android build verification`، منتظر پایان Job بمانید.
- در صورت موفقیت، APK با نام Artifact `setarkhan-accounting-v0.34-debug` قابل دریافت خواهد بود.
- در صورت شکست، متن کامل Build Log را برای اصلاح ارسال کنید.

## نکته امنیتی
APK خروجی CI نسخه Debug است و برای توزیع عمومی/استفاده عملیاتی مالی تأیید نشده است. پیش از استفاده واقعی باید امضای Release، نگهداری امن کلید امضا، آزمون دستگاه واقعی، مهاجرت از نسخه قبلی، پشتیبان‌گیری و بازیابی کامل بررسی شود.

## دامنه آزمون
کنترل‌های اسکریپتی این مخزن، آزمون‌های ایستا و آزمون‌های Kotlin مستقل هستند. آن‌ها جایگزین کامپایل Android، اجرای Room/SQLCipher یا آزمون واقعی گوشی نیستند.
