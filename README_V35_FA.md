# نسخه ۰٫۳۵ – کنترل کیفیت و ساخت خودکار

نسخه ۰٫۳۵ ادامه مستقیم نسخه ۰٫۳۴ است. ساختار داده و قابلیت‌های قبلی حفظ شده‌اند.

## اجرای آزمون‌ها
```bash
bash tools/run_pure_tests.sh
bash tools/check_release_preflight.sh
bash tools/check_android_security_baseline.sh
bash tools/check_sqlcipher_integration.sh
```

## ساخت خودکار APK
پس از قرار دادن پروژه در مخزن GitHub و Push یا اجرای دستی Workflow با عنوان `Android build verification`، ابتدا آزمون‌های Kotlin و کنترل‌های ایستا اجرا می‌شوند و سپس Debug APK ساخته می‌شود. Artifact در صورت موفقیت با نام `setarkhan-accounting-v0.35-debug` منتشر می‌شود.

## هشدار بهره‌برداری
Debug APK برای انتشار عمومی یا ورود اطلاعات مالی واقعی تأییدشده نیست. پیش از بهره‌برداری، آزمون روی گوشی، بررسی مهاجرت و بازیابی، امضای Release و کنترل مانده‌های مالی الزامی است.
