# WhatsApp payloads

ضع الملفين محليًا هنا قبل تشغيل البناء:

```text
WhatsApp.apk
old-WhatsApp.apk
```

الملفات ذات الامتداد `.apk` مستثناة من Git بواسطة `.gitignore`. لا ترفعها إلى مستودع أو Workflow إلا إذا كنت تملك حق توزيعها. سكربت `scripts/prepare_whatsapp_assets.sh` ينسخها إلى `app/src/main/assets/payload/` أثناء البناء.
