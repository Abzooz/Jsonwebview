# ملفات JSON المتحركة — Android WebView

يُبنى التطبيق من صفحة HTML الأصلية داخل WebView محلي، مع جسر Android حقيقي لعمليات الملفات.

## الملفات
- `lottie-viewer/index.html`: صفحة الواجهة الأصلية.
- `lottie-app/src/com/lottie/gallery/MainActivity.java`: WebView واختيار الصور من الجهاز.
- `lottie-app/src/com/lottie/gallery/AndroidBridge.java`: اختيار المجلدات، القراءة والكتابة والحذف والنسخ والمشاركة.
- `lottie-app/src/com/lottie/gallery/CacheFileProvider.java`: مشاركة ملفات JSON المعدلة.
- `lottie-app/build.sh`: بناء APK بأدوات Android SDK دون Gradle.
- `.github/workflows/build.yml`: بناء تلقائي عبر GitHub Actions.

## وظائف Android
- فتح مجلدات JSON بما فيها المجلدات الفرعية.
- حفظ آخر مجلد والمجلدات المفضلة.
- فتح وتعديل JSON وحفظه في الملف الأصلي.
- تعيين مجلد حفظ من إعدادات الصفحة وحفظ النسخ المعدلة فيه.
- حذف ونسخ ومشاركة الملفات.
- اختيار صورة من الجهاز في المحرر.

## بناء APK
من تبويب **Actions** شغّل **Build APK** أو ادفع تحديثًا إلى فرع `main`. بعد نجاح التشغيل نزّل artifact باسم `Jsonwebview-debug-apk`.

الحد الأدنى Android 8.0 (API 26)، وهدف البناء API 34.
