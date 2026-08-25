# w-fix

**w-fix** هو تطبيق Android لإدارة هاتف Android ثانٍ عبر USB‑C وADB بعد موافقة المستخدم، مع واجهة عربية حديثة لتنفيذ الفحص، تثبيت WhatsApp، إزالة التطبيق مع أو بدون بيانات، إعادة التشغيل، والنسخ والاستعادة بصيغة `.ab` عندما يسمح إصدار Android والجهاز بذلك.

## النطاق المدعوم

يستخدم التطبيق `minSdk 24`، أي Android 7.0، ويُبنى حاليًا ضد API 35 مع هدف تشغيل عملي حتى Android 16. دعم USB Host واختلافات الشركات المصنعة لا يمكن ضمانه على كل هاتف؛ لذلك يفحص التطبيق الدعم وقت التشغيل بدل افتراضه.

| المجال | السلوك في w-fix |
|---|---|
| الاتصال | USB Host على الهاتف المتحكِّم + بروتوكول ADB داخل التطبيق |
| الأمان | يلزم تفعيل USB Debugging وموافقة RSA على الهاتف المتحكَّم به |
| إزالة مع البيانات | `pm uninstall -k com.whatsapp` عندما يسمح النظام |
| إزالة كاملة | `pm uninstall com.whatsapp` بعد تأكيد صريح |
| التثبيت | رفع APK إلى `/data/local/tmp` ثم استخدام Package Manager |
| خفض الإصدار | فحص النتيجة ثم محاولة `-d` فقط عند ظهور فشل مرتبط بالإصدار، مع عرض النتيجة |
| النسخة `.ab` | محاولة خدمة `backup:`/`restore:` مع تنبيه أن Android الحديث قد لا يدعمها |
| الملفات | APKs خارج Git، والنسخ في مجلد يختاره المستخدم أو مجلد التطبيق |

## ملفات WhatsApp قبل البناء

لا تضع ملفات WhatsApp في GitHub. ضعها محليًا في المسارات التالية قبل تشغيل البناء:

```text
artifacts/whatsapp/WhatsApp.apk
artifacts/whatsapp/old-WhatsApp.apk
```

يجهز السكربت هذه الملفات تلقائيًا داخل أصول التطبيق في:

```text
app/src/main/assets/payload/WhatsApp.apk
app/src/main/assets/payload/old-WhatsApp.apk
```

ملفات APK مستثناة من Git بواسطة `.gitignore`. لذلك يستطيع المستودع أن يُبنى دونها، لكن أزرار التثبيت ستوضح للمستخدم أن الملف غير موجود. وفي التشغيل اليدوي يمكن فرض وجود الملفين عبر:

```bash
REQUIRE_WHATSAPP_APKS=true ./scripts/prepare_whatsapp_assets.sh
./gradlew assembleRelease
```

في GitHub Actions يوجد خيار `require_whatsapp_apks` عند التشغيل اليدوي. إذا كانت ملفات APK في مستودع خاص، فمن الأفضل استخدام Artifact أو آلية تخزين خاصة بدل إضافتها إلى Git، لأن ملف APK قد يكون مملوكًا لجهة أخرى ولا ينبغي إعادة توزيعه بلا إذن.

## لماذا قد يرفض الهاتف التثبيت؟

لا يوجد تجاوز عام وآمن لمنع التثبيت عبر USB، لأن المنع قد يأتي من USB Debugging غير المفعّل، أو عدم منح RSA، أو عدم دعم USB Host، أو سياسات الشركة المصنعة، أو Device Policy، أو حماية المصدر غير الموثوق، أو اختلاف توقيع الحزمة، أو خفض `versionCode`، أو اختلاف ABI و`minSdk`، أو كون الملف Split APK ناقصًا.

يهدف w-fix إلى معالجة السبب بدل تعطيل حماية الهاتف. فهو يبدأ بفحص الاتصال والحزمة، ويفضّل التثبيت التحديثي، ويعرض رسالة Package Manager، ثم يشرح الإجراء الصحيح. إذا كان السبب اختلاف التوقيع أو خفض الإصدار، فالحل المدعوم هو استخدام APK موقّع بالشهادة نفسها، أو أخذ نسخة احتياطية ثم إزالة الحزمة بالكامل، أو استخدام APK أحدث متوافق. لا يمكن للتطبيق إعادة توقيع WhatsApp أو تحويل شهادة إصدار إلى شهادة أخرى.

في Android 8 وما بعده قد يحتاج المستخدم إلى السماح للتطبيق الذي يبدأ تثبيت APK من مصادر غير معروفة. وفي Android الحديث قد توجد سياسات إضافية مثل ملكية التحديثات أو إدارة المؤسسة. هذه الحالات تتطلب موافقة المستخدم أو إزالة السياسة من مدير الجهاز، ولا يحاول w-fix تجاوزها خفية.

## التشغيل

وصّل الهاتفين بكابل USB‑C يدعم OTG ونقل البيانات، واجعل الهاتف المتحكِّم في وضع USB Host. على الهاتف المتحكَّم به فعّل Developer options وUSB debugging، ثم افتح قفل الشاشة ووافق على نافذة RSA. افتح w-fix واضغط **فحص الهاتف**. بعد نجاح الفحص استخدم العملية المطلوبة، وراجع سجل العملية بعد كل خطوة.

أثناء استعادة النسخة الاحتياطية قد تظهر نافذة تأكيد على الهاتف المتحكَّم به. يجب تأكيدها يدويًا. كما أن نجاح إنشاء ملف `.ab` لا يضمن أن WhatsApp سيستعيد بياناته على كل إصدار؛ النسخ الرسمية داخل WhatsApp تظل المسار الأكثر موثوقية عندما تكون متاحة.

## بناء GitHub Actions

يدعم الملف `.github/workflows/android.yml` البناء عند push وPull Request والتشغيل اليدوي. ينتج workflow ملفي `w-fix-debug` و`w-fix-release` كـ Artifacts. لا يرفع workflow ملفات APK الخاصة بواتساب تلقائيًا إلى المستودع؛ إن احتاج المستخدم تضمينها في نسخة خاصة، عليه توفيرها في `artifacts/whatsapp` قبل البناء والتحقق من حقوق استخدامها.

## المراجع

[1]: https://developer.android.com/tools/adb "Android Debug Bridge (adb) — Android Developers"
[2]: https://android.googlesource.com/platform/packages/modules/adb/+/refs/heads/master/docs/user/adb.1.md "ADB(1) man page — AOSP"
[3]: https://developer.android.com/develop/connectivity/usb/host "USB host overview — Android Developers"
[4]: https://developer.android.com/about/versions/oreo/android-8.0-changes "Android 8.0 Behavior Changes — Android Developers"
[5]: https://developer.android.com/studio/publish/app-signing "Sign your app — Android Developers"
[6]: https://source.android.com/docs/setup/create/app-ownership "Configure and handle update ownership for apps — AOSP"
