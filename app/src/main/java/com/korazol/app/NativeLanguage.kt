package com.korazol.app

import java.util.Locale

internal enum class NativeLanguage(val tag: String) {
    AR("ar"), EN("en");
    val rtl get() = this == AR
    val locale: Locale get() = Locale.forLanguageTag(tag)
    fun text(arabic: String): String = if (rtl) arabic else nativeEnglish[arabic] ?: arabic
    fun team(sourceName: String): String = if (rtl) arTeam(sourceName) else savedTeamEnglish[sourceName] ?: sourceName
    fun player(sourceName:String):String = if (rtl) arabicPlayerName(sourceName) else sourceName
    fun favorite(saved: String): String = if (rtl) saved else savedTeamEnglish[saved] ?: englishAlias[saved] ?: saved
    fun matchCount(count: Int): String =
        if (rtl) "$count مباراة" else if (count == 1) "1 match" else "$count matches"

    companion object {
        fun fromStored(value: String?): NativeLanguage = if (value=="en") EN else AR
    }
}

private val savedTeamEnglish = mapOf(

    "الهلال السوداني" to "Al Hilal Omdurman","المريخ" to "Al Merrikh","الهلال السعودي" to "Al Hilal",
    "النصر" to "Al Nassr", "الوصل" to "Al Wasl", "الأهلي" to "Al Ahly", "الزمالك" to "Zamalek",
    "ريال مدريد" to "Real Madrid","برشلونة" to "Barcelona","مانشستر سيتي" to "Manchester City",
    "ليفربول" to "Liverpool","أرسنال" to "Arsenal","بايرن ميونخ" to "Bayern Munich"
)

private val englishAlias by lazy {
    val out=linkedMapOf<String,String>()
    ArTeams.forEach { (alias, arabic) ->
        if(alias.any { it in 'a'..'z' }) out.putIfAbsent(arabic, alias.split(" ").joinToString(" ") { word ->
            if(word in setOf("fc","cf","sc","afc","ac","b")) word.uppercase(Locale.ROOT)
            else word.replaceFirstChar{it.uppercase(Locale.ROOT)}
        })
    }
    out
}

 private val nativeEnglish=mapOf(
    "افتح صفحة الفريق" to "Open team page",
    "حقوق صورة المدرب" to "Coach portrait credits",
    "قصّ وتغيير حجم للصورة." to "Image cropped and resized.",
    "مصدر الصورة" to "Image source",
    "رخصة الصورة" to "Image license",
    "من سيفوز؟" to "Who will win?",
    "توقع شخصي محفوظ على جهازك." to "Your prediction stays on this device.",
    "تنبيهات الفريق" to "Team alerts",
    "تابع الفريق واختَر أنواع الإشعارات البتوصلك من الإعدادات." to "Follow this team and choose alert types in Settings.",
    "تابع الفريق" to "Follow team",
    "تنبيهات" to "Alerts",
    "تأسس في" to "Founded in",
    "أخبار الفريق" to "Team news",
    "الانتقالات" to "Transfers",
    "ما في أخبار متاحة للفريق هسّي." to "No team news is available right now.",
    "تفاصيل الفريق" to "Team details",
    "البطولة الرئيسية" to "Primary competition",
    "المدرب" to "Coach",
    "معدل الأعمار" to "Average age",
    "البلد" to "Country",
    "المباراة الأخيرة" to "Last match",
    "المباراة القادمة" to "Next match",
    "بطولة الصفحة" to "Current competition",
    "له : عليه" to "GF : GA",
    "اعرض الترتيب كاملاً" to "Full standings",
    "أفضل اللاعبين" to "Top players",
    "الصناعة" to "Assists",
    "كل الإحصائيات" to "All statistics",
    "أفضل الفرق" to "Top teams",
    "أهداف مستقبلة" to "Goals conceded",
    "فارق الأهداف" to "Goal difference",
    "الإجمالي" to "Total",
    "المعدل لكل مباراة" to "Per-match average",
    "آخر الانتقالات" to "Latest transfers",
    "القادمون" to "Arrivals",
    "المغادرون" to "Departures",
    "ما في انتقالات مؤكدة ظاهرة من المصدر." to "No verified transfers available from this source.",
    "كل الانتقالات" to "All transfers",
    "فتح سجل الانتقالات الرسمي" to "Official transfer register",
    "رجوع للبطولة" to "Back to competition",
    "الفرق" to "Teams",
    "الفرق غير متاحة من المصدر حالياً." to "Teams aren’t available from the provider right now.",
    "الفرق الظاهرة في المباريات المتاحة" to "Teams in the available fixtures",
    "عرض المباريات" to "Show matches",
    "الكل" to "All",
    "اختار المباريات الداير تشوفها" to "Choose the matches you want to see",
    "تابع بطولاتك وفرقك، ومبارياتها بتظهر هنا." to "Follow your competitions and teams to see their matches here.",
    "اختار البطولات" to "Choose competitions",
    "كل بطولات متابعتك" to "All competitions in your feed",
    "ما في مباريات مباشرة أو جاية لمتابعتك حالياً." to "No live or upcoming matches in your feed right now.",
    "ما في مباريات لمتابعتك هنا حالياً." to "No matches in your feed here right now.",
    "تابع" to "Follow",
    "المباريات تظهر في متابعتك؛ التنبيهات غير متاحة للبطولة دي." to "Matches appear in your feed; alerts are unavailable for this competition.",
    "البطولات المتابَعة" to "Followed competitions",
    "متابَعة" to "Following",
    "مباريات متابعتك" to "Matches you follow",
    "تابع فريق أو بطولة عشان تظهر مبارياتها هنا." to "Follow a team or competition to see its matches here.",
    "تنبيهات الفرق والبطولات المتابَعة شغّالة." to "Alerts for followed teams and competitions are on.",
    "مفعّلة للفرق والبطولات المتابَعة" to "Enabled for followed teams and competitions",
    "تابع فريق أو بطولة أول عشان تفعّل التنبيهات." to "Follow a team or competition to enable alerts.",
    "تابع البطولة" to "Follow competition",
    "إعدادات التنبيهات" to "Alert settings",
    "التنبيهات حسب اختيارك في الإعدادات." to "You’ll get the alert types you choose in Settings.",
    "تنبيهات البطولة دي غير متاحة من المصدر حالياً." to "Competition alerts aren’t available from the provider yet.",
    "جرّب أشكال باقي التنبيهات" to "Preview other alert designs",
    "بداية المباراة" to "Kickoff",
    "نهاية الشوط الأول" to "Half time",
    "بداية الشوط الثاني" to "Second half",
    "نهاية المباراة" to "Full time",
    "تأكيد الخروج" to "Confirm exit", "واصل المتابعة" to "Keep watching",
    "الأخبار" to "News", "مظهر التطبيق" to "Appearance", "حجم الخط" to "Text size", "عادي" to "Standard", "كبير" to "Large", "أكبر" to "Extra large", "المزيد" to "More", "أدوات المتابعة" to "Match tools", "الشكل والإعدادات" to "Display and settings", "أسود وكحلي" to "Black and navy", "فحمي متوازن" to "Balanced charcoal", "فاتح نهاري" to "Daylight",
    "التنبيه الحي غير مفعّل • معاينة فقط" to "Live alert inactive • preview only",
    "اسمع" to "Play", "دي معاينة للصوت؛ التنبيه الحي لسه ما اتفعّل." to "Sound preview only. The live alert is not active.",
    "بانتظار البداية" to "Waiting for kickoff", "الموعد غير متاح" to "Kickoff time unavailable",
    "استراحة الوقت الإضافي" to "Extra-time break", "ركلات الترجيح" to "Penalty shootout",
    "تأجلت" to "Postponed", "أُلغيت" to "Cancelled", "توقفت مؤقتاً" to "Suspended",
    "أصوات الأحداث" to "Event sounds", "معاينة من غير إرسال إشعار" to "Preview without sending an alert",
    "ما قدرنا نشغّل صوت التنبيه." to "Could not play the alert sound.",
    "إشعارات المباريات" to "Match notifications", "أنواع التنبيهات" to "Alert categories",
    "اختر نوع تنبيه واحد على الأقل" to "Select at least one alert category",
    "بانتظار تفعيل المصدر" to "Waiting for provider support",
    "الأهداف" to "Goals", "هدف ملغي" to "Disallowed goal", "ركلة جزاء" to "Penalty awarded",
    "تبديل لاعب" to "Substitution", "بداية المباراة بعد 45 دقيقة" to "Kickoff in 45 minutes",
    "التشكيلة الرسمية" to "Confirmed lineup",
    "اسمع صوت الهدف" to "Play goal sound", "نفس صوت تنبيه نسخة الويب" to "Same goal alert sound as the web version",
    "جاري تشغيل صوت الهدف." to "Playing the goal sound.", "ما قدرنا نشغّل صوت الهدف." to "Could not play the goal sound.",

    "خصّص تجربتك في 90+ SCORE" to "Make 90+ SCORE yours",
    "العرض" to "Display", "أظهر النتائج عند الطلب فقط" to "Reveal scores only when you choose",
    "المتابعة والتنبيهات" to "Following & alerts",
    "مفعّلة للفرق المتابَعة" to "On for followed teams",
    "متوقفة على هذا الجهاز" to "Off on this device",
    "اختبار الإشعارات" to "Notification tests", "معاينة على جهازك" to "Preview on this device",
    "المفضّلات محفوظة على الجهاز. مزامنة الحساب غير متاحة حالياً." to "Favorites are saved on this device. Account sync is not available yet.",
    "المؤسس والمالك: حاتم فؤاد" to "Founder and owner: Hatem Fouad",
    "ادمج مفضّلاتك بدون حذف الموجود" to "Merge your favorites without removing existing ones",
    "ابحث عن فريق" to "Find a team","مباريات الفرق المتابَعة" to "Followed team matches",
    "إدارة المتابعة" to "Manage following",

    "اختبر إشعار من السيرفر" to "Test a server notification",
    "اتأكد استلام إشعار السيرفر على جهازك." to "Your device received the server notification.",
    "لسه ما اتأكد وصول إشعار السيرفر. راجع إذن التنبيهات أو جرّب بعد دقيقة." to "Server notification receipt isn't confirmed yet. Check your notification permission or try again in a minute.",
    "طلبنا اختبار من السيرفر؛ بننتظر وصوله لجهازك." to "Server test requested. Waiting for your device to receive it.",
    "انتظر دقيقة قبل ما تعيد اختبار السيرفر." to "Wait a minute before requesting another server test.",

    "إشعارات الأهداف" to "Goal notifications","جرّب إشعار هدف" to "Try a goal notification",
    "جرّب شكل الهدف والمسجّل والصانع من مباراة برينتفورد ونيوكاسل." to "Preview the goal, scorer and assist from Brentford vs Newcastle.",
    "تنبيهات المباريات الحية لسه ما اتربطت بالنسخة التجريبية." to "Live notifications are not connected to this preview yet.",
    "تابع فريق أول عشان تفعّل تنبيه أهدافه." to "Follow a team to enable its goal alerts.",
    "تنبيهات الأهداف للفرق المتابَعة بس." to "Goal alerts for followed teams only.",
    "أوقف التنبيهات الحية" to "Turn off live alerts","فعّل تنبيهات الأهداف" to "Enable goal alerts",
    "ما اتأكد اتصال التنبيهات بالسيرفر." to "Could not verify the notification connection.",
    "تنبيهات أهداف الفرق المتابَعة شغّالة." to "Goal alerts are on for followed teams.",
    "وقفت تنبيهات المباريات على الجهاز." to "Live alerts are off on this device.",

    "الخروج من 90+ SCORE؟" to "Exit 90+ SCORE?", "تقدر ترجع تتابع المباريات في أي وقت." to "You can come back to your matches anytime.",
    "خروج" to "Exit","متابعة المباريات" to "Keep watching","الأقسام" to "Menu","أهم الصفحات في قائمة واحدة" to "The main pages, in one menu",
    "المباريات والترتيب في مكان واحد" to "Fixtures and standings in one place",
    "مباريات ونتائج الدوري السوداني" to "Sudanese league fixtures and scores",
    "جداول الدوريات والبطولات" to "League and cup tables",
    "آخر الأخبار وأبرز اللقطات" to "News and match highlights",
    "التطبيق" to "App","اللغة والمفضلة والتنبيهات" to "Language, favorites and alerts",
    "رجوع للآن" to "Back to now","النتائج السابقة فوق" to "Past results above",
    "جاري التحديث" to "Refreshing","تحديث الآن" to "Updated just now","تحديث قبل دقيقة" to "Updated 1m ago",
    "حدّث البيانات" to "Refresh scores","فتح الأقسام" to "Open sections",
    "أخبار وملخصات" to "News & highlights","الترتيب" to "Standings","الإعدادات" to "Settings",
    "اليوم" to "Today","بكرة" to "Tomorrow","مباشر" to "Live","متابعتي" to "Following","البحث" to "Search",
    "المباريات" to "Matches","الآن والقادمة" to "Live & upcoming",
    "النتائج السابقة" to "Past results","أمس" to "Yesterday","مرّر للأعلى للنتائج السابقة" to "Scroll up for past results",
    "ما في مباريات مباشرة أو جاية من المصادر المتاحة." to "No live or upcoming matches from the available sources.","اختر فرقك المفضلة" to "Choose your favorite teams","ابدأ المتابعة" to "Get started",
    "تحديث" to "Refresh","المباريات القادمة" to "Upcoming","جميع النتائج" to "All results",
    "إخفاء البحث" to "Hide search","البطولة والبحث" to "League and search","ابحث عن فريق أو بطولة" to "Search teams or leagues",
    "المباشر ما اتحدّث؛ النتائج والمواعيد من آخر بيانات متاحة" to "Live scores didn’t refresh. Showing the latest available fixtures and results.",
    "بعض البطولات ما اتحدّثت" to "Some leagues didn’t refresh.",
    "إلغاء المتابعة" to "Unfollow","جاري تحميل المباريات…" to "Loading matches…",
    "اكتب اسم الفريق أو البطولة" to "Enter a team or league name","لسه ما اخترت فرق مفضلة" to "You haven’t followed any teams yet.",
    "ما في مباريات مباشرة من المصادر المتاحة" to "No live matches from the available sources.",
    "ما في مباريات مطابقة من المصادر المتاحة" to "No matching fixtures from the available sources.",
    "شغّالة الآن" to "Live now", "انتهت" to "Full time","لم تبدأ" to "Not started","بين الشوطين" to "Half-time",
    "رجوع للمباريات" to "Back to matches","متابَع" to "Following","متابعة" to "Follow",
    "الأحداث" to "Events","التشكيلة" to "Lineup","الإحصائيات" to "Stats","الملعب" to "Venue",
    "هدف" to "Goal","هدف ملغى" to "Goal disallowed","مراجعة VAR" to "VAR review","بطاقة صفراء" to "Yellow card","بطاقة حمراء" to "Red card","تبديل" to "Substitution",
    "اسم المسجّل غير متاح" to "Scorer unavailable","جاري تحميل الأحداث…" to "Loading events…",
    "الأحداث بتظهر بعد بداية المباراة" to "Events will appear after kickoff.",
    "المصدر ما نشر تفاصيل كل الأهداف." to "The source hasn’t reported every goal.",
    "تفاصيل الأحداث غير متاحة من المصدر." to "Event details are unavailable from the source.",
    "الخطة" to "Formation","جاري تحميل التشكيلة…" to "Loading lineup…",
    "التشكيلة المؤكدة لسه ما متاحة." to "The confirmed lineup isn’t available yet.",
    "جاري تحميل الإحصائيات…" to "Loading stats…","الإحصائيات غير متاحة من المصدر." to "Stats are unavailable from the source.",
    "الاستحواذ" to "Possession","التسديدات" to "Shots","على المرمى" to "Shots on target",
    "الركنيات" to "Corners","الأخطاء" to "Fouls","البطاقات الصفراء" to "Yellow cards",
    "التشكيلة الرسمية لم تنزل بعد" to "Lineup not announced yet","فرقك المفضلة" to "Favorite teams",
    "اختار متابعة من أي مباراة عشان تضيف فريق." to "Tap Follow on a match page to add a team.",
    "عن التطبيق" to "About","90+ SCORE · نسخة أندرويد تجريبية\nالمؤسس والمالك: حاتم فؤاد" to
        "90+ SCORE · Android preview\nFounder and owner: Hatem Fouad",
    "سياسة الخصوصية" to "Privacy policy","المفضلة محفوظة على الجهاز. مزامنة الحساب والإشعارات لسه ما متاحة في النسخة التجريبية." to
        "Favorites are saved on this device. Account sync and notifications aren’t available in this preview.",
    "جدول الترتيب" to "League standings","البطولات" to "Competitions","كورة السودان" to "Sudan football",
    "الترتيب غير متاح من المصدر حالياً." to "The source hasn’t published standings.",
    "إعادة المحاولة" to "Try again","الفريق" to "Team","لعب" to "P","الفارق" to "GD","النقاط" to "Pts",
    "رجوع للمباراة" to "Back to match","رجوع للفريق" to "Back to team","آخر النتائج المتاحة" to "Recent available results",
    "فوز" to "Wins","تعادل" to "Draws","خسارة" to "Losses",
    "إلغاء التثبيت" to "Unpin","تثبيت" to "Pin","كل البطولات" to "All competitions","قائمة اللاعبين" to "Player list",
    "المراكز تقريبية بحسب بيانات المصدر" to "Positions are approximate, based on the feed.",
    "اختبار فتح المباراة من التنبيه" to "Test opening a match from a notification",
    "تنبيه تجريبي" to "Test notification","إرسال تنبيه تجريبي" to "Send test notification",
    "اضغط تفتح مركز المباراة داخل التطبيق." to "Tap to open the native match center.",
    "تنبيه على جهازك بس. ما بيشغّل إشعارات المباريات الحقيقية." to "Only on this phone. This does not enable real match alerts.",
    "حدّث المباريات أول عشان تختبر التنبيه." to "Refresh the match list before testing.",
    "التنبيه التجريبي وصل للوحة الإشعارات." to "The test notification was posted.",
    "ما قدرنا نعرض التنبيه. تأكد من إذن الإشعارات." to "Could not show the alert. Check your notification permission.",
    "آخر بيانات محفوظة" to "Last saved update",
    "لغة التطبيق" to "App language",
    "رجوع" to "Back","نظرة عامة" to "Overview","اللاعبون" to "Players","المركز" to "Position",
    "قائمة اللاعبين غير متاحة من المصدر." to "The squad is unavailable from the source.",
    "الحراس" to "Goalkeepers","المدافعون" to "Defenders","الوسط" to "Midfielders","المهاجمون" to "Forwards",
    "حارس مرمى" to "Goalkeeper","مدافع" to "Defender","قلب دفاع" to "Centre-back","ظهير أيسر" to "Left-back",
    "ظهير أيمن" to "Right-back","وسط" to "Midfielder","وسط مركزي" to "Central midfielder","وسط دفاعي" to "Defensive midfielder",
    "وسط هجومي" to "Attacking midfielder","مهاجم" to "Forward","مهاجم صريح" to "Striker","جناح أيسر" to "Left winger","جناح أيمن" to "Right winger",
    "بطاقة اللاعب" to "Player details","العمر" to "Age","تاريخ الميلاد" to "Birth date","رقم القميص" to "Shirt number",
    "الجنسية" to "Nationality","المنتخبات التي مثّلها" to "National teams represented","مكان الميلاد" to "Birthplace",
    "الطول" to "Height","الوزن" to "Weight","سم" to "cm","كجم" to "kg",
    "ما قدرنا نتحقق من باقي بيانات اللاعب. الظاهر فوق من القائمة الأصلية." to "More details couldn’t be verified. The information above is from the original lineup.",
    "غير متوفر من المصدر" to "Unavailable from source","إحصائيات الموسم" to "Season statistics",
    "أساسي (بديل)" to "Starts (substitute)","الأهداف" to "Goals","التمريرات الحاسمة" to "Assists","التصديات" to "Saves",
    "آخر انتقال مؤكد" to "Latest verified transfer","من" to "From","إلى" to "To","التاريخ" to "Date",
    "القيمة غير معلنة" to "Fee undisclosed","انتقال مجاني" to "Free transfer","إعارة" to "Loan","نهاية الإعارة" to "Loan ended",
    "انتقال" to "Transfer","القيمة" to "Fee","المسيرة مع الأندية" to "Club history",
    "نسخة احتياطية محلية" to "Local backup","احفظ مفضلتك وإعداداتك في ملف، من غير حساب." to "Save favorites and settings to a file, without an account.",
    "حفظ ملف" to "Save file","استيراد ملف" to "Import file","حُفظ ملف المفضلة والإعدادات." to "Favorites and settings saved.",
    "ما قدرنا نحفظ الملف." to "Could not save the file.","الملف ما صالح. ما اتغيّر أي شي." to "Invalid file. Nothing changed.",
    "دمج المفضلة؟" to "Merge favorites?","حتنضاف المفضلة الجديدة من غير حذف الحاجات الموجودة." to "New favorites are added without deleting existing ones.",
    "استرجع لغة التطبيق وإخفاء النتائج كمان" to "Also restore language and spoiler preferences",
    "دمج" to "Merge","إلغاء" to "Cancel","اتدمجت المفضلة من غير حذف الموجود." to "Favorites merged without deleting existing ones.",
    "إخفاء النتائج" to "Hide results",
    "ما بظهر السكور أو الأحداث إلا لما تختار تفتحها." to "Scores and events stay hidden until you reveal them.",
    "إظهار النتيجة والأحداث" to "Reveal score and events", "المحتوى من المصدر باللغة العربية." to "News articles are provided in Arabic.",
    "الدوري الإنجليزي" to "Premier League","الدوري الإسباني" to "La Liga","الدوري السعودي" to "Saudi Pro League","كأس السوبر السعودي" to "Saudi Super Cup",
    "الدوري السوداني" to "Sudan Premier League","دوري أبطال أوروبا" to "UEFA Champions League","الدوري القطري" to "Qatar Stars League",
    "التشامبيونشيب الإنجليزي" to "EFL Championship","الدوري الرواندي" to "Rwanda Premier League",
    "الدوري الألماني" to "Bundesliga","الدوري الإيطالي" to "Serie A","الدوري الفرنسي" to "Ligue 1",
    "دوري أبطال أفريقيا" to "CAF Champions League","دوري أبطال آسيا" to "AFC Champions League",
    "الدوري الأوروبي" to "UEFA Europa League","دوري المؤتمر الأوروبي" to "UEFA Conference League",
    "كأس إنجلترا" to "FA Cup","كأس إسبانيا" to "Copa del Rey","الدوري الهولندي" to "Eredivisie",
    "الدوري البرتغالي" to "Primeira Liga","الدوري البرازيلي" to "Brasileirão","الدوري الأمريكي" to "MLS","كأس أمم أفريقيا" to "Africa Cup of Nations",
    "كأس العالم" to "World Cup","وديات المنتخبات" to "International friendlies",
    "إنجليزي" to "England","إسباني" to "Spain","سعودي" to "Saudi Arabia","سوداني" to "Sudan",
    "البيانات محدّثة" to "Data up to date", "تحديث جزئي" to "Partial update",
    "المصدر غير متاح" to "Source unavailable", "بيانات غير محدثة" to "Data not up to date",
    "بعض المصادر ما اتحدّثت؛ ممكن في مباريات ما ظهرت." to "Some sources haven’t updated; matches may be missing.",
    "ما قدرنا نحدّث البيانات. جرّب تحديث القائمة." to "Couldn’t refresh the data. Try refreshing the list.",
    "ما في مباريات مباشرة لمتابعتك حالياً." to "None of your followed matches are live.",
    "ما في مباريات مباشرة أو جاية لمتابعتك حالياً." to "No live or upcoming matches in your follows.",
    "ما في مباريات مباشرة أو جاية من المصادر المتاحة." to "No live or upcoming matches from the available sources.",
    "لوحة المتابعة" to "Watchboard","تابع أربع مباريات في شاشة واحدة" to "Watch four matches on one screen",
    "مقارنة اللاعبين" to "Compare players","إحصائيات الموسم من المصادر المتاحة" to "Season statistics from available sources",
    "ثبّت المباراة" to "Pin match", "إيقاف التثبيت" to "Unpin match",
    "المباراة مثبّتة في الإشعارات" to "Match pinned in notifications",
    "أيقونة 90+" to "90+ icon", "البار المباشر" to "Live bar",
    "إعدادات الأيقونة" to "Icon settings", "فحص الأيقونة" to "Check icon",
    "إعدادات البار المباشر" to "Live update settings",
    "فحص البار المباشر" to "Check live bar",
    "المباراة مثبّتة؛ البار حسب دعم الجهاز" to "Pinned; live bar depends on device support",
    "ما قدرنا نثبّت المباراة. تأكد من إذن الإشعارات." to "Couldn’t pin the match. Check notification permission.",
    "ما لقينا المباراة في القائمة الحالية." to "This match isn’t in the current match list.",
    "فتح المباراة" to "Open match","فتح من المتصفح" to "Open in browser","إغلاق" to "Close",
    "جاري فتح المباراة…" to "Opening match…"
)

internal data class ScoreSides(val home: String, val away: String) {
    // Reading order never depends on language. Compose mirrors the complete row (teams and slots).
    fun readingOrder() = listOf(home,away)
}

internal fun scoreSides(raw: String): ScoreSides {
    val pair=Regex("^\\s*([0-9]+)\\s*[-:]\\s*([0-9]+)\\s*$").matchEntire(raw)
    return ScoreSides(pair?.groupValues?.get(1) ?: "—",pair?.groupValues?.get(2) ?: "—")
}
