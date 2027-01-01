# گزارش کنترل نسخه ۰٫۳۴

## کنترل‌های محلی مورد انتظار
- `bash tools/check_release_preflight.sh`
- `bash tools/run_pure_tests.sh`
- `bash tools/check_android_security_baseline.sh`
- `bash tools/check_sqlcipher_integration.sh`

## کنترل ساخت Android
Workflow در `.github/workflows/android-build.yml` محیط مستقل با JDK 17، Gradle 8.9 و Android SDK 35 فراهم می‌کند و فرمان زیر را اجرا می‌کند:

```bash
gradle --no-daemon :app:assembleDebug
```

APK فقط در صورت موفقیت واقعی Job در بخش Artifacts منتشر می‌شود. این بسته حاوی APK تأییدشده نیست.

## آزمون‌های الزامی پس از ساخت
1. نصب تازه روی Emulator و گوشی فیزیکی.
2. ارتقای کپی آزمایشی داده نسخه ۰٫۳۱/۰٫۳۲/۰٫۳۳ به ۰٫۳۴.
3. بررسی حفظ تعداد رکوردها، مانده صندوق، مانده بانک و تخصیص پرداخت‌ها.
4. پشتیبان‌گیری رمزدار و بازیابی روی دستگاه دوم.
5. رمز اشتباه، فایل دستکاری‌شده، فضای ذخیره‌سازی ناکافی و قطع برنامه حین مهاجرت/بازیابی.
6. بررسی اینکه فایل اصلی DB با SQLite عادی قابل خواندن نیست.

## وضعیت محیط فعلی
این محیط Android SDK و Gradle ندارد. در نتیجه ساخت APK و آزمون Runtime اجرا نشده است. گزارش نهایی CI و نتایج گوشی باید جداگانه ثبت شوند.
