# ملاحظات بحثية أولية — w-fix

## مصادر رسمية

1. Android Developers — Android Debug Bridge (adb): https://developer.android.com/tools/adb
   - يتطلب الاتصال عبر USB تفعيل USB debugging من Developer options على الهاتف المتحكَّم به.
   - صفحة ADB توثق أوامر الاتصال، التثبيت، النسخ، shell، package manager، وإعادة التشغيل.
   - ADB يعمل كعميل/خادم/daemon؛ التطبيق على Android لا يستطيع افتراض وجود CLI adb كامل مثل الكمبيوتر، ولذلك يلزم تضمين طبقة بروتوكول ADB/USB Host أو مسار بديل مدعوم.

2. AOSP — ADB(1) man page: https://android.googlesource.com/platform/packages/modules/adb/+/refs/heads/master/docs/user/adb.1.md
   - `uninstall -k APPLICATION_ID` يزيل التطبيق مع إبقاء مجلدي data وcache.
   - `install PACKAGE` يدعم تثبيت APK واحد.
   - `install-multiple PACKAGE...` يدعم حزم APK متعددة لنفس التطبيق.
   - `install-multi-package PACKAGE...` يدعم تثبيت عدة حزم بشكل ذري.
   - `reboot` يعيد تشغيل الجهاز، مع خيارات bootloader/recovery/sideload.
   - `shell COMMAND` ينفذ أمرًا عن بعد.

## استنتاجات التصميم

- يجب فصل العمليات إلى طبقتين: اتصال USB/ADB، ثم خدمات تشخيص وتثبيت ونسخ احتياطي.
- يجب عدم محاولة تجاوز موافقة USB debugging أو سياسات OEM؛ التطبيق سيكتشف العائق ويوجه المستخدم إلى الإعداد الصحيح أو يعرض بديلًا.
- يجب اعتبار `adb backup/restore` مسارًا اختياريًا غير مضمون على Android الحديث، مع فحص إصدار الجهاز ونتيجة الأمر قبل إعلان النجاح.
- ملفات WhatsApp APK ستبقى خارج GitHub، ويُتحقق من وجودها قبل workflow البناء.

## قيود التثبيت والتحديث

3. Android Developers — Sign your app: https://developer.android.com/studio/publish/app-signing
   - كل APK يجب أن يكون موقّعًا رقميًا قبل تثبيته أو تحديثه.
   - لذلك لا يمكن استبدال نسخة WhatsApp بأخرى فوق نفس package name إذا اختلفت شهادة التوقيع؛ يلزم APK موقّع بالشهادة نفسها، أو إزالة الحزمة بالكامل، أو استخدام package name مختلف وفقًا للغرض.

4. Android Developers — Android 8.0 Behavior Changes: https://developer.android.com/about/versions/oreo/android-8.0-changes
   - منذ Android 8 أصبحت صلاحية تثبيت التطبيقات من مصادر غير معروفة مرتبطة بالتطبيق الذي يبدأ التثبيت، بدل مفتاح عام واحد.
   - w-fix يجب أن يفحص/يفتح إعدادات `REQUEST_INSTALL_PACKAGES` أو المصدر المسموح بدل محاولة تجاوز الحماية.

## قرارات تنفيذية مؤقتة

- عند ظهور `INSTALL_FAILED_VERSION_DOWNGRADE` سيقارن التطبيق versionCode والشهادة قبل التنفيذ؛ لن يستخدم downgrade قسريًا على نسخة إنتاجية إلا إذا كان مدعومًا ومصرحًا به، لأن التوقيع أو سياسة Package Installer قد تمنع ذلك.
- سنضيف فحصًا مسبقًا: package name، versionName/versionCode، minSdk، targetSdk، ABI، الشهادة، نوع APK (single/split)، والمساحة الحرة.
- إذا كانت النسخة Split APK فلن تعامل كملف APK منفرد؛ سيُستخدم مسار install-multiple مع مجموعة split كاملة، وإلا سيطلب التطبيق نسخة universal/standalone.

## USB Host وAndroid الحديث

5. Android Developers — USB host overview: https://developer.android.com/develop/connectivity/usb/host
   - الهاتف المتحكِّم يجب أن يعمل في USB host mode؛ عندها يزوّد الحافلة بالطاقة ويكتشف الجهاز المتصل.
   - ليس كل جهاز Android مضمونًا أن يدعم USB host، لذلك يجب إعلان `android.hardware.usb.host` وفحص الدعم وقت التشغيل.
   - يلزم طلب إذن المستخدم للوصول إلى جهاز USB، وتنفيذ النقل خارج واجهة المستخدم، وإغلاق الاتصال عند الانفصال.

6. AOSP — Configure and handle update ownership for apps: https://source.android.com/docs/setup/create/app-ownership
   - في Android 14 يمكن للـ installer الأول إعلان نفسه update owner؛ عند محاولة installer آخر تحديث الحزمة قد يُطلب إذن المستخدم.
   - هذا يفسر بعض حالات رفض التحديث من مصدر مختلف، ولا يمكن حلها بتجاوز أمني عام. w-fix سيعرض سبب الرفض ويوفر مسار موافقة/إلغاء تثبيت كامل عند الحاجة.

## قرار الاتصال

- المسار الأساسي سيكون Android USB Host + طبقة ADB مدمجة داخل التطبيق، وليس افتراض وجود ملف `adb` قابل للتنفيذ على الهاتف المتحكِّم.
- سنضيف مسارًا احتياطيًا اختياريًا عبر Wireless Debugging بعد تهيئة أولية، مع إبقاء USB‑C هو المسار الرئيسي.
