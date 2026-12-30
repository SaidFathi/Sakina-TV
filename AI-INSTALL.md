# تثبيت سكينة TV بمساعد ذكاء اصطناعي

انسخ النص داخل الإطار لمساعد يستطيع تشغيل أوامر على الكمبيوتر. لو المساعد لا يملك طرفية محلية، اطلب منه إرشادك خطوة بخطوة. لا ترسل إليه كلمات مرور أو رموز اقتران.

```text
ثبّت سكينة TV على تلفزيون Android TV أو Google TV أملكه. استخدم النسخة العامة المستقرة من https://github.com/SaidFathi/Sakina-TV فقط.

١. اقرأ README.md وinstall.cmd من وسم الإصدار نفسه. اكتشف أحدث إصدار منشور غير تجريبي من https://api.github.com/repos/SaidFathi/Sakina-TV/releases/latest واستخرج tag_name. نزّل من أصول الإصدار Sakina-TV-<tag_name>.zip وSHA256SUMS.txt في مجلد جديد. لا تستخدم ZIP كود المصدر للتثبيت.
٢. تحقق من SHA-256 للأرشيف قبل فكّه، ثم لبصمات ملفات APK. قارن install.cmd بنسخة الوسم واقرأه قبل تشغيله. إذا توفر apksigner فتحقق أن SHA-256 لشهادة التوقيع هو 7f7aefe3b2334308011f3890bc017acd723a05f1eb1173d1764eb6f69e77bb46. توقف عند عدم التطابق.
٣. تحقق من adb version. استخدم Android SDK Platform Tools من Google. اطلب مني عنوان IPv4 للتلفزيون ومنفذ الاتصال إن لم أحددهما. لا تفحص الشبكة. أرشدني لتمكين التصحيح وقبول الطلب على التلفزيون. عند الحاجة شغّل adb pair IP:PAIR_PORT واترك لي إدخال الرمز محليًا. استخدم منفذ الاتصال في بقية الخطوات. استبدل TV أدناه بالقيمة الفعلية IP:PORT.
٤. نفذ adb connect TV ثم adb -s TV get-state وتحقق من الطراز وخصائص ro.build.version.sdk وro.product.cpu.abilist عبر shell getprop. يلزم SDK 26 فأحدث ودعم armeabi-v7a أو arm64-v8a. تحقق من النسخة الحالية عبر dumpsys package io.github.saidfathi.sakina. إذا وجدت نسخة مخصصة مثل com.gathin.tvhome فلا تستبدلها ولا تثبّت مشغّلًا ثانيًا دون موافقتي. تجنّب قطع المشاهدة دون إذن.
٥. على Windows افتح CMD في المجلد المفكوك ونفذ install.cmd verify ثم install.cmd TV. أضف lock كمعامل أخير فقط بطلب صريح مني. على macOS أو Linux استخدم adb -s TV install -r sakina-launcher.apk ثم adb -s TV shell am start -W -n io.github.saidfathi.sakina/com.gathin.tvhome.MainActivity. عند طلب القفل فقط ثبّت sakina-pin-lock.apk اختياريًا.
٦. لا تحذف أي تطبيق أو بيانات ولا تتجاوز تعارض التوقيع ولا تخفّض الإصدار. اترك واجهة المصنع والأذونات والشبكة كما هي. ربط سينمانا اختياري ويتطلب خادم المستخدم. لا تطلب عنوان خادم خاص في مستودع عام ولا تطلب مفاتيح أو رمز PIN.
٧. تحقّق من versionName عبر adb -s TV shell dumpsys package io.github.saidfathi.sakina ومن فتح الواجهة والتنقل بالريموت. أبلغني بالنتيجة وما تعذّر اختباره. نفذ adb disconnect TV عند الانتهاء حتى عند حدوث خطأ، وذكّرني بإيقاف التصحيح من خيارات المطور. للعودة اختر واجهة المصنع من إعدادات الشاشة الرئيسية.
```
