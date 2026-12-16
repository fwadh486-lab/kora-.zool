# كورة زول | Kora Zol

تطبيق كرة قدم عربي للمباريات والنتائج والترتيب لحظة بلحظة، مع متابعة الفرق
وتنبيهات الأهداف. الواجهة ويب (HTML/CSS/JS) تُستضاف على GitHub Pages،
وغلاف أندرويد أصلي يعرضها داخل WebView مع إشعارات Firebase.

- الحزمة: `com.korazol.app`
- الإصدار المرشح: `0.12.1` (versionCode 15)، minSdk 24، target/compile SDK 36
- الموقع: https://fwadh486-lab.github.io/kora-.zool/

## بنية المشروع

| المسار | الوصف |
| --- | --- |
| `index.html` وبقية صفحات `*.html` | واجهة الويب (الرئيسية، المباريات، تفاصيل المباراة/الفريق/البطولة) |
| `match-feed-v2.js`، `league-feed-v1.js`، `team-feed-v1.js` | منطق دمج بيانات المباريات والبطولات والفرق |
| `push-client-v5.js` | عميل الإشعارات: FCM داخل الأندرويد وWeb Push في المتصفح |
| `account-v1.js` | الحساب الاختياري ومزامنة التفضيلات |
| `sw.js` | Service Worker: كاش الواجهة والبيانات وإشعارات الويب |
| `data/*.json` | لقطات المباريات والترتيب، تُحدَّث تلقائياً عبر GitHub Actions |
| `scripts/` | سكربتات Python لتحديث البيانات من المصادر |
| `push-server/` | Worker الإشعارات (Cloudflare) واختباراته |
| `app/` | غلاف الأندرويد (Java + WebView + Firebase Messaging) |
| `web-tests/` | اختبارات منطق الويب |

## التشغيل والاختبار محلياً

الواجهة ملفات ثابتة؛ أي خادم ملفات بسيط يكفي، مثلاً:

```sh
python3 -m http.server 8000
```

الاختبارات:

```sh
node --test web-tests/*.test.cjs
npm --prefix push-server ci
node --test push-server/*.test.mjs
python3 -m unittest discover -s scripts -p test_friendlies_fallback.py
```

## بناء الأندرويد

يحتاج Java 17 وAndroid SDK 36 وGradle 8.11.1 (مثبّت في CI عبر setup-gradle):

```sh
gradle :app:assembleDebug        # نسخة تطوير فقط
gradle :app:lintRelease :app:assembleRelease
gradle :app:bundleRelease        # حزمة Google Play
```

ملحوظة: سكربتات Gradle Wrapper موجودة لكن ملف `gradle-wrapper.jar` لم يُرفع
بعد؛ شغّل `gradle wrapper --gradle-version 8.11.1` مرة واحدة لتوليده محلياً.

نسخة Release موقّعة تتطلب متغيرات البيئة `KORAZOL_KEYSTORE_PATH` و
`KORAZOL_STORE_PASSWORD` و`KORAZOL_KEY_ALIAS` و`KORAZOL_KEY_PASSWORD`.
مواد التوقيع لا تُحفظ في المستودع أبداً.

قبل أي نشر، اقرأ [GOOGLE_PLAY_RELEASE.md](GOOGLE_PLAY_RELEASE.md): بوابات
التوقيع واختبار الترقية فوق النسخة المنشورة وحذف الحساب والخصوصية وحقوق
البيانات والشعارات والصوتيات (انظر أيضاً [SOUND_CREDITS.md](SOUND_CREDITS.md)).
