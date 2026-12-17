# صفحة عرض الملصقات — تطبيق WebView جاهز للبناء عبر GitHub Actions

## ماذا يحتوي هذا المستودع

| المسار | المحتوى |
|--------|---------|
| `lottie-viewer/index.html` | واجهة عرض الملصقات (HTML/CSS/JS، بالعربية) |
| `lottie-app/AndroidManifest.xml` | إعدادات تطبيق أندرويد |
| `lottie-app/build.sh` | سكريبت البناء手وي (javac + d8 + aapt2 + apksigner) |
| `lottie-app/src/com/lottie/gallery/MainActivity.java` | نقطة دخول التطبيق (WebView + AndroidBridge) |
| `lottie-app/src/com/lottie/gallery/AndroidBridge.java` | جسر بين الصفحة والنظام (اختيار مجلد، قراءة/كتابة ملفات، مشاركة) |
| `lottie-app/src/com/lottie/gallery/CacheFileProvider.java` | مزود ملفات مؤقتة للمشاركة |
| `.github/workflows/build.yml` | ملف سير عمل GitHub Actions للبناء التلقائي |

## كيف تربعه على GitHub من الجوال

1. أنشئ مستودع جديد على [github.com](https://github.com) وسمّه مثلاً `sticker-viewer-app`.
2. ارفع جميع الملفات أعلاه في المستودع عبر خيار **Upload files**.
3. أنشئ المجلد `.github/workflows/` وارفع فيه ملف `build.yml`.
4. اضغط **Commit changes** لحفظ التغييرات.

## كيف تبني التطبيق وتنزله

1. اذهب إلى تبويب **Actions** في مستودعك.
2. اختر سير العمل `Build APK` من القائمة اليسرى.
3. اضغط **Run workflow** → اختر الفرع `main` → اضغط **Run workflow**.
4. انتظر حتى ينتهي البناء (عادة بضع دقائق).
5. اذهب إلى تبويب **Artifacts** في أسفل الصفحة.
6. حمّل المرفق باسم `app-debug-apk` → ستحصل على ملف `app-debug.apk`.

## 설치 وتثبيت على الجوال

- افتح ملف الـ APK من التنزيلات.
- اسمح بتثبيت التطبيقات من مصادر غير معروفة إذا ظهر طلب.
- قد يظهر تحذير من **Play Protect** لأن التطبيق غير موقع بمتجر جوجل، يمكنك المتابعة إذا كنت تثق بالمصدر.

## ملاحظات

- التطبيق هو **WebView**: يعرض صفحة `index.html` نفسها داخل تطبيق أندرويد مستقل.
- اختيار المجلد أول مرة يتطلب نافذة نظام أندرويد (للإذن)، وبعد ذلك يتم التصفح داخل التطبيق نفسه.
- الملف APK الناتج هو إصدار تجريبي (debug) للاستخدام الشخصي.
