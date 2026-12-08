/* Arabic display labels only. Do not use these labels as provider IDs or in URLs. */
(function (factory) {
  const api = factory();
  if (typeof module === 'object' && module.exports) module.exports = api;
  else globalThis.KoraArabicLabels = api;
})(function () {
  'use strict';
  const arabic = /\p{Script=Arabic}/u;
  const latin = /\p{Script=Latin}/u;
  const isArabic = lang => typeof lang === 'string' && /^ar(?:[-_]|$)/i.test(lang);
  const text = value => typeof value === 'string' ? value.trim() : '';
  const key = value => text(value).toLowerCase()
    .replace(/ı/g, 'i').replace(/ø/g, 'o').replace(/ł/g, 'l').replace(/ß/g, 'ss')
    .replace(/æ/g, 'ae').replace(/œ/g, 'oe').replace(/đ/g, 'd')
    .normalize('NFKD').replace(/\p{M}/gu, '').replace(/['’]/g, '')
    .replace(/[^\p{L}\p{N}]+/gu, ' ').trim();
  const teams = new Map();
  const shortKey = value => value
    .replace(/^1 (?=fc |fsv )/, '').replace(/^(?:(?:afc|fc|sc|sk|fk|cf|cfc|rc|us|bc|ss|as|ac|ca|aj|rcd|cd|cr|ec|se|ud|sv|vfb|ogc|tsg|acF|ssc|pae|sl|sbv|pec|gd|cs) )+/gi, '')
    .replace(/(?: (?:afc|fc|sc|sk|fk|cf|cfc|us|bc|af|osc|fr|frpa|fbc|ec|kv|jk|tc|ac|ud|clube|sport|sports|club)){1,4}$/i, '').trim();
  function aliases(label, source) {
    for (const alias of source.split('|')) {
      const normalized = key(alias);
      if (normalized) teams.set(normalized, label);
    }
  }
  // Maintain provider short names and common official variants together.
  const clubs = `
ريال مدريد=Real Madrid|Real Madrid CF
برشلونة=Barcelona|Barça|FC Barcelona
أتلتيكو مدريد=Atleti|Atlético Madrid|Atletico Madrid|Club Atlético de Madrid|Atlético de Madrid
أتلتيك بلباو=Athletic|Athletic Club|Athletic Bilbao
ريال بيتيس=Real Betis|Real Betis Balompié
ريال سوسيداد=Real Sociedad|Real Sociedad de Fútbol
سيلتا فيغو=Celta|RC Celta|RC Celta de Vigo|Celta Vigo
إشبيلية=Sevilla|Sevilla FC
فالنسيا=Valencia|Valencia CF
فياريال=Villarreal|Villarreal CF
إسبانيول=Espanyol|RCD Espanyol de Barcelona
خيتافي=Getafe|Getafe CF
ليفانتي=Levante|Levante UD
إلتشي=Elche|Elche CF
مالقا=Málaga|Málaga CF
أوساسونا=Osasuna|CA Osasuna
رايو فاييكانو=Rayo Vallecano|Rayo Vallecano de Madrid
ألافيس=Alavés|Deportivo Alavés
ديبورتيفو لا كورونيا=Deportivo|RC Deportivo La Coruña|Deportivo La Coruña
راسينغ سانتاندير=Santander|Real Racing Club de Santander|Racing Santander
أرسنال=Arsenal|Arsenal FC
أستون فيلا=Aston Villa|Aston Villa FC
بورنموث=Bournemouth|AFC Bournemouth|Bournemouth AFC
برينتفورد=Brentford|Brentford FC
برايتون=Brighton|Brighton Hove|Brighton & Hove Albion FC|Brighton & Hove Albion
تشيلسي=Chelsea|Chelsea FC
كوفنتري سيتي=Coventry City|Coventry City FC
كريستال بالاس=Crystal Palace|Crystal Palace FC
إيفرتون=Everton|Everton FC
فولهام=Fulham|Fulham FC
هال سيتي=Hull City|Hull City AFC
إيبسويتش تاون=Ipswich Town|Ipswich Town FC
ليدز يونايتد=Leeds United|Leeds United FC
ليفربول=Liverpool|Liverpool FC
مانشستر سيتي=Manchester City|Man City|Man. City|Manchester City FC
مانشستر يونايتد=Manchester United|Man United|Man Utd|Man. United|Manchester United FC
نيوكاسل يونايتد=Newcastle|Newcastle United|Newcastle United FC
نوتنغهام فورست=Nottingham|Nottingham Forest|Nottingham Forest FC
سندرلاند=Sunderland|Sunderland AFC
توتنهام=Tottenham|Tottenham Hotspur|Tottenham Hotspur FC|Spurs
ليستر سيتي=Leicester|Leicester City|Leicester City FC
وولفرهامبتون=Wolverhampton|Wolverhampton Wanderers|Wolverhampton Wanderers FC|Wolves
كوينز بارك رينجرز=QPR|Queens Park Rangers|Queens Park Rangers FC
شيفيلد يونايتد=Sheffield Utd|Sheffield United|Sheffield United FC
شيفيلد وينزداي=Sheffield Wednesday|Sheffield Wed
ميلوال=Millwall|Millwall FC
برمنغهام سيتي=Birmingham|Birmingham City|Birmingham City FC
بلاكبيرن روفرز=Blackburn|Blackburn Rovers|Blackburn Rovers FC
بولتون واندررز=Bolton|Bolton Wanderers|Bolton Wanderers FC
بريستول سيتي=Bristol City|Bristol City FC
بيرنلي=Burnley|Burnley FC
كارديف سيتي=Cardiff|Cardiff City|Cardiff City FC
تشارلتون أثلتيك=Charlton|Charlton Athletic|Charlton Athletic FC
ديربي كاونتي=Derby County|Derby County FC
لينكولن سيتي=Lincoln City|Lincoln City FC
ميدلزبره=Middlesbrough|Middlesbrough FC
نورويتش سيتي=Norwich|Norwich City|Norwich City FC
بورتسموث=Portsmouth|Portsmouth FC
بريستون نورث إند=Preston NE|Preston North End|Preston North End FC
ساوثهامبتون=Southampton|Southampton FC
ستوك سيتي=Stoke|Stoke City|Stoke City FC
سوانزي سيتي=Swansea|Swansea City|Swansea City AFC
واتفورد=Watford|Watford FC
وست بروميتش ألبيون=West Brom|West Bromwich Albion|West Bromwich Albion FC
وست هام يونايتد=West Ham|West Ham United|West Ham United FC
ريكسهام=Wrexham|Wrexham AFC
بايرن ميونخ=Bayern|Bayern Munich|Bayern München|FC Bayern München|FC Bayern Munich
بوروسيا دورتموند=Dortmund|Borussia Dortmund|BVB
باير ليفركوزن=Leverkusen|Bayer Leverkusen|Bayer 04 Leverkusen
لايبزيغ=RB Leipzig|Leipzig
فرايبورغ=Freiburg|SC Freiburg
فيردر بريمن=Bremen|Werder Bremen|SV Werder Bremen
آينتراخت فرانكفورت=Frankfurt|Eintracht Frankfurt
أوغسبورغ=Augsburg|FC Augsburg
ماينتس=Mainz|Mainz 05|1. FSV Mainz 05
إلفيرسبيرغ=Elversberg|SV 07 Elversberg
هامبورغ=HSV|Hamburger SV|Hamburg
شتوتغارت=Stuttgart|VfB Stuttgart
كولن=1. FC Köln|FC Köln|Köln|Cologne
بادربورن=SC Paderborn|SC Paderborn 07|Paderborn
هوفنهايم=Hoffenheim|TSG Hoffenheim|TSG 1899 Hoffenheim
شالكه=Schalke|FC Schalke 04
يونيون برلين=Union Berlin|1. FC Union Berlin
بوروسيا مونشنغلادباخ=M'gladbach|Borussia Mönchengladbach|Monchengladbach
إنتر ميلان=Inter|Inter Milan|Internazionale|FC Internazionale Milano
ميلان=Milan|AC Milan
يوفنتوس=Juventus|Juventus FC
نابولي=Napoli|SSC Napoli
روما=Roma|AS Roma
لاتسيو=Lazio|SS Lazio
أتالانتا=Atalanta|Atalanta BC
كومو=Como|Como 1907
فروسينوني=Frosinone|Frosinone Calcio
بولونيا=Bologna|Bologna FC 1909
جنوى=Genoa|Genoa CFC
كالياري=Cagliari|Cagliari Calcio
تورينو=Torino|Torino FC
مونزا=Monza|AC Monza
ليتشي=Lecce|US Lecce
فيورنتينا=Fiorentina|ACF Fiorentina
فينيزيا=Venezia|Venezia FC
ساسولو=Sassuolo|US Sassuolo Calcio
أودينيزي=Udinese|Udinese Calcio
بارما=Parma|Parma Calcio 1913
باريس سان جيرمان=PSG|Paris SG|Paris Saint-Germain|Paris Saint-Germain FC|Paris Saint Germain
باريس إف سي=Paris FC
مارسيليا=Marseille|Olympique de Marseille
ليون=Lyon|Olympique Lyon|Olympique Lyonnais
موناكو=Monaco|AS Monaco FC
ليل=Lille|Lille OSC
بريست=Brest|Stade Brestois 29
نيس=Nice|OGC Nice
رين=Rennes|Stade Rennais|Stade Rennais FC|Stade Rennais FC 1901
لوريان=Lorient|FC Lorient
لانس=Lens|RC Lens|Racing Club de Lens
تولوز=Toulouse|Toulouse FC
لومان=Le Mans|Le Mans FC
ستراسبورغ=Strasbourg|RC Strasbourg Alsace
أوكسير=Auxerre|AJ Auxerre
تروا=Troyes|ES Troyes AC
أنجيه=Angers|Angers SCO
لوهافر=Le Havre|Le Havre AC
كلوب بروج=Club Brugge|Club Brugge KV
غلطة سراي=Galatasaray|Galatasaray SK
فنربخشة=Fenerbahçe|Fenerbahçe SK
بشكتاش=Besiktas|Besiktas JK
أيك أثينا=PAE AEK|AEK Athens
بودو غليمت=Bodø/Glimt|FK Bodø/Glimt
لاسك لينتس=LASK|LASK Linz
بورتو=Porto|FC Porto
شاختار دونيتسك=Shaktar|Shakhtar Donetsk|FK Shakhtar Donetsk
فايكينغ=Viking|Viking FK
آيندهوفن=PSV|PSV Eindhoven
فاينورد=Feyenoord|Feyenoord Rotterdam
صباح=Sabah FK
سلافيا براغ=Slavia Praha|SK Slavia Praha|Slavia Prague
سلوفان براتيسلافا=Sl. Bratislava|ŠK Slovan Bratislava|Slovan Bratislava
سبورتينغ لشبونة=Sporting CP|Sporting Clube de Portugal|Sporting Lisbon
بنفيكا=Benfica|SL Benfica|Sport Lisboa e Benfica
سبورتينغ براغا=Braga|Sporting Clube de Braga
سانتا كلارا=Santa Clara|CD Santa Clara
أروكا=Arouca|FC Arouca
جيل فيسنتي=Gil Vicente|Gil Vicente FC
أكاديميكو فيزيو=Acad. Viseu|Académico de Viseu FC
ألفيركا=Alverca|FC Alverca
فاماليكاو=Famalicão|FC Famalicão
إستريلا أمادورا=Amadora|CF Estrela da Amadora
موريرينسي=Moreirense|Moreirense FC
ناسيونال ماديرا=CD Nacional
فيتوريا غيماريش=Vitória SC|Vitória Guimarães
كازا بيا=Casa Pia|Casa Pia AC
ريو آفي=Rio Ave|Rio Ave FC
ماريتيمو=Marítimo|CS Marítimo
إستوريل برايا=Estoril Praia|GD Estoril Praia
أياكس=Ajax|AFC Ajax
ألكمار=AZ|AZ Alkmaar
كامبور=Cambuur|SC Cambuur-Leeuwarden
آدو دن هاغ=Den Haag|ADO Den Haag
إكسلسيور=Excelsior|SBV Excelsior
غو أهيد إيغلز=Go Ahead|Go Ahead Eagles
غرونينغن=Groningen|FC Groningen
هيرنفين=Heerenveen|SC Heerenveen
نيميخن=NEC|NEC Nijmegen
فورتونا سيتارد=Sittard|Fortuna Sittard
سبارتا روتردام=Sparta|Sparta Rotterdam
تلستار=Telstar|Telstar 1963
تفينتي=Twente|FC Twente '65
أوتريخت=Utrecht|FC Utrecht
فيلم تو=Willem II|Willem II Tilburg
زفوله=Zwolle|PEC Zwolle
فلامنغو=Flamengo|CR Flamengo
بالميراس=Palmeiras|SE Palmeiras
كروزيرو=Cruzeiro|Cruzeiro EC
فلومينينسي=Fluminense|Fluminense FC
باهيا=Bahia|EC Bahia
أتلتيكو باراناينسي=Paranaense|CA Paranaense
سانتوس=Santos|Santos FC
براغانتينو=Bragantino|RB Bragantino
فاسكو دا غاما=Vasco da Gama|CR Vasco da Gama
أتلتيكو مينيرو=Mineiro|CA Mineiro
ساو باولو=São Paulo|São Paulo FC
كورينثيانز=Corinthians|Corinthians - SP|SC Corinthians Paulista
كوريتيبا=Coritiba|Coritiba FBC
فيتوريا=Vitória|EC Vitória
ميراسول=Mirassol|Mirassol FC
غريميو=Grêmio|Grêmio FBPA
بوتافوغو=Botafogo|Botafogo - RJ|Botafogo FR
إنترناسيونال=Internacional|SC Internacional
ريمو=Clube do Remo
شابيكوينسي=Chapecoense|Chapecoense AF
فيرينتسفاروش=Ferencvarosi TC|Ferencváros
يونيون سانت جيلواز=Union Saint-Gilloise
أولمبياكوس=Olympiacos|Olympiacos Piraeus
أندرلخت=Anderlecht
ليفسكي صوفيا=Levski Sofia
دينامو زغرب=Dinamo Zagreb
ريد بول سالزبورغ=Red Bull Salzburg
فيكتوريا بلزن=FC Viktoria Plzeň
أوفي كريت=OFI Crete FC
تورينسي=SCU Torreense
سيلتيك=Celtic|Celtic FC
أومونيا نيقوسيا=Omonia Nicosia FC
تسيليه=NK Publikum Celje|Celje
سبارتا براغ=AC Sparta Praha|Sparta Prague
ياغيلونيا بياليستوك=Jagiellonia Bialystok
شتورم غراتس=Sturm Graz
ليلستروم=Lillestrom
ليخ بوزنان=Lech Poznan
هابوعيل بئر السبع=Hapoel Beer Sheva
أرارات أرمينيا=Ararat-Armenia FC
أبها=Abha
الأهلي=Al Ahli|Al Ahly|Al Ahli SC|Al Ahli Jeddah|Al-Ahli Saudi|Al Ahli Saudi
الاتفاق=Al Ettifaq|Al Ittifaq
الفيصلي=Al Faisaly
الفتح=Al Fateh
الفيحاء=Al Fayha
الحزم=Al Hazem|Al Hazm
الهلال=Al Hilal|Al Hilal Saudi|Al Hilal Riyadh
الاتحاد=Al Ittihad|Al Ittihad Jeddah
الخليج=Al Khaleej
الخلود=Al Kholood
النصر=Al Nassr|Al Nasr|Al-Nassr FC|Al Nasr Riyadh
القادسية=Al Qadsiah|Al Qadisiya
الرياض=Al Riyadh
الشباب=Al Shabab
التعاون=Al Taawoun
الدرعية=Diraiyah
نيوم=NEOM|NEOM Sports Club
العين=Al-Ain|Al-Ain FC
القوة الجوية=Al Quwa Al Jawiya
الغرافة=Al-Gharafa|Al-Gharafa Sports Club
السد=Al-Sadd|Al-Sadd Sports Club
الشمال=Al-Shamal|Al-Shamal Sports Club
الوصل=Al-Wasl|Al-Wasl SC
شباب الأهلي=Shabab Al Ahli|Shabab Al-Ahli Dubai|Shabab Al Ahli Dubai
استقلال طهران=Esteghlal Tehran
نفطشي فرغانة=Neftchi Fergana
باختاكور=Pakhtakor
تراكتور=Tractor S.C.|Tractor SC
الريان=Al-Rayyan|Al-Rayyan Sports Club
الوكرة=Al-Wakrah|Al-Wakrah Sports Club
لوسيل=Lusail|Lusail City FC
قطر=Qatar Sports Club|Qatar SC
الدحيل=Al Duhail Sports Club|Al Duhail
العربي=Al-Arabi Sports Club
الأهلي القطري=Al-Ahli Sports Club(Qatar)|Al Ahli Doha
الشحانية=Al-Shahaniya Sports Club
السيلية=Al-Sailiya Sports Club
الهلال أم درمان=Al-Hilal Omdurman|Al Hilal Sudan
المريخ=Al Merreikh|Al Merrikh|Al Merreikh Omdurman
الأهلي الأبيض=Al Ahli El Obeid Club
الأهلي مروي=Al Ahli Merowe
الأهلي ود مدني=Al Ahli SC Wad Madani
الأمل عطبرة=Al Amal SC Atbarah
الأمير دنقلا=Al Amir Dongola
الفجر=Al Fajr
الفلاح عطبرة=Al Falah SC Atbara
القاش كسلا=Al Gash SC Kassala
الهلال الفاشر=Al Hilal ESC El Fasher|Hilal El Fasher
الهلال كريمة=Al Hilal Karima
الهلال المناقل=Al Hilal SC Al Managil
كوبر الخرطوم بحري=Al Kober SC Khartoum Bahri
المريخ الرديف=Al Merreikh B
المريخ خشم القربة=Al Merrikh Kh. El Girba
الميرغني كسلا=Al Mirghani Club Kassala
النصر أم درمان=Al Nasir Omdurman
الرابطة السليم=Al Rabita Al Silaim
السهم=Al Saham SC
الشرطة القضارف=Al Shorta Club Al Qadarif
التقدم=Al Taqadom
الزمالة أم روابة=Al Zamala SC Umm Ruwaba
الأهلي الخرطوم=Al-Ahli Khartoum
الهلال أم درمان الرديف=Al-Hilal Omdurman B
دبروسة حلفا الجديدة=Dabarosa SC New Halfa
المريخ الأبيض=El Merreikh SC El Obied
حيدوب=Haidoub FC
حي الوادي=Hay Al Wadi SC
المريخ كوستي=Merikh Kosti
المريخ الثغر=Merreikh Al Thagher
الرابطة كوستي=Rabita Kosti
الشباب المناقل=Shabab Al Managil
أم مغد=Umm Maghd CSSC
رايون سبورتس=Rayon Sports FC
جيكومبي=Gicumbi FC
مارينز=Marines FC
موكورا فيكتوري سبورتس=Mukura Victory Sports
غوريلا=Gorilla FC
الجيش الرواندي=APR FC|APR
كييوفو=Kiyovu FC
موسانزي=Musanze FC
بوغيسيرا=Bugesera
أماغاجو=Amagaju
صن رايز=Sunrise FC
كيغالي=AS Kigali
إتينسيل=Etincelles
إتوال دو ليست=Etoile de LEst|Étoile de l'Est
الشرطة الرواندي=Police(RWA)
غاسوغي يونايتد=Gasogi Utd
النادي الإفريقي=Club Africain
كولومب دجا ولوبو=Colombe du Dja et Lobo
الترجي التونسي=Esperance Sportive de Tunis
نواذيبو=F.C. Nouadhibou|FC Nouadhibou
حوريا كوناكري=Horoya AC
المغرب الفاسي=Maghreb Fez
أورلاندو بايرتس=Orlando Pirates
بيترو أتلتيكو لواندا=Petro Atletico de Luanda
بيراميدز=Pyramids|Pyramids FC
الأهلي المصري=Al Ahly Cairo|Al Ahly Egypt|Al Ahly SC
الزمالك=Zamalek|Zamalek SC
الوداد الرياضي=Wydad Casablanca|Wydad AC
الرجاء الرياضي=Raja Casablanca|Raja CA
النجم الساحلي=Etoile du Sahel
ماميلودي صنداونز=Mamelodi Sundowns
نهضة بركان=Renaissance de Berkane
سيمبا=Simba Sports Club
ويليتي=Wiliete
يانغ أفريكانز=Young Africans
مصر=Egypt
السودان=Sudan
السعودية=Saudi Arabia
الإمارات=United Arab Emirates|UAE
قطر=Qatar
المغرب=Morocco
الجزائر=Algeria
تونس=Tunisia
العراق=Iraq
الأردن=Jordan
عُمان=Oman
الكويت=Kuwait
البحرين=Bahrain
سوريا=Syria
اليمن=Yemen
فلسطين=Palestine
لبنان=Lebanon
ليبيا=Libya
موريتانيا=Mauritania
جنوب السودان=South Sudan
إنجلترا=England
كرواتيا=Croatia
صربيا=Serbia
سويسرا=Switzerland
رومانيا=Romania
النمسا=Austria
الدنمارك=Denmark
النرويج=Norway
السويد=Sweden
فنلندا=Finland
أوكرانيا=Ukraine
روسيا=Russia
التشيك=Czechia|Czech Republic
سلوفاكيا=Slovakia
سلوفينيا=Slovenia
بولندا=Poland
المجر=Hungary
اليونان=Greece
تركيا=Turkey|Türkiye
إيران=Iran
الصين=China
إندونيسيا=Indonesia
فيتنام=Vietnam
أوزبكستان=Uzbekistan
إكوادور=Ecuador
تشيلي=Chile
بيرو=Peru
باراغواي=Paraguay
فنزويلا=Venezuela
المكسيك=Mexico
كندا=Canada
كوستاريكا=Costa Rica
بنما=Panama
جامايكا=Jamaica
أنغولا=Angola
رواندا=Rwanda
أوغندا=Uganda
تنزانيا=Tanzania
كينيا=Kenya
مالي=Mali
غينيا=Guinea
الرأس الأخضر=Cape Verde|Cabo Verde
إسبانيا=Spain
فرنسا=France
ألمانيا=Germany
إيطاليا=Italy
البرتغال=Portugal
هولندا=Netherlands
بلجيكا=Belgium
البرازيل=Brazil
الأرجنتين=Argentina
كولومبيا=Colombia
أوروغواي=Uruguay
أستراليا=Australia
اليابان=Japan
كوريا الجنوبية=South Korea
الولايات المتحدة=United States|USA
السنغال=Senegal
نيجيريا=Nigeria
كوت ديفوار=Ivory Coast|Côte d'Ivoire
زامبيا=Zambia
جنوب أفريقيا=South Africa
غانا=Ghana
الكاميرون=Cameroon
الكونغو الديمقراطية=DR Congo
`;
  for (const row of clubs.trim().split('\n')) {
    const [label, names] = row.split('=');
    aliases(label, names);
  }
  const competitions = new Map();
  const leagues = `
الدوري الإنجليزي الممتاز=en|Premier League|English Premier League|England Premier League|EPL|PL
دوري البطولة الإنجليزية=eng2|Championship|EFL Championship|English Championship
الدوري الإسباني=es|La Liga|LALIGA|Primera División|PD|Spanish La Liga
الدوري الإسباني الدرجة الثانية=La Liga 2|Segunda División
الدوري السعودي للمحترفين=sa|Saudi Pro League|Saudi Professional League|Saudi Arabia Pro League|Roshn Saudi League
الدوري السعودي الدرجة الأولى=Saudi First Division|Saudi Arabia Division 1|Yelo League
الدوري السوداني الممتاز=sd|Sudan Premier League|Sudanese Premier League
دوري أبطال أوروبا=cl|UEFA Champions League|Champions League|UCL
الدوري الأوروبي=el|UEFA Europa League|Europa League|UEL
دوري المؤتمر الأوروبي=UEFA Conference League|Europa Conference League|Conference League
الدوري الألماني=de|Bundesliga|German Bundesliga|Germany Bundesliga|BL1
الدوري الألماني الدرجة الثانية=2. Bundesliga|Bundesliga 2
الدوري الإيطالي=it|Serie A|Italian Serie A|Italy Serie A|SA
الدوري الإيطالي الدرجة الثانية=Serie B|Italian Serie B
الدوري الفرنسي=fr|Ligue 1|French Ligue 1|France Ligue 1|FL1
الدوري الفرنسي الدرجة الثانية=Ligue 2
الدوري الهولندي=nl|Eredivisie|Dutch Eredivisie|ED
الدوري البرتغالي=pt|Primeira Liga|Liga Portugal|Portuguese Primeira Liga|PPL
الدوري البرازيلي=br|Brazilian Serie A|Brasileirão|Brazil Série A|BSA|Campeonato Brasileiro Série A
دوري أبطال آسيا للنخبة=afcelite|AFC Champions League Elite|AFC CL Elite
دوري أبطال آسيا 2=AFC Champions League Two|AFC Champions League 2
دوري أبطال أفريقيا=cafcl|CAF Champions League
كأس الكونفدرالية الأفريقية=CAF Confederation Cup
الدوري الرواندي=rw|Rwanda Premier League|Rwandan Premier League
الدوري القطري=qa|Qatar Stars League|Qatari Stars League|Stars League
الدوري الإماراتي للمحترفين=UAE Pro League|ADNOC Pro League
الدوري المصري الممتاز=Egyptian Premier League|Egypt Premier League
الدوري التركي=Super Lig|Süper Lig|Turkish Super Lig
الدوري البلجيكي=Belgian Pro League|Jupiler Pro League
الدوري الاسكتلندي=Scottish Premiership
الدوري الأمريكي=Major League Soccer|MLS
الدوري الأرجنتيني=Argentine Primera División|Liga Profesional
كأس أمم أفريقيا=AFCON|Africa Cup of Nations
كأس آسيا=AFC Asian Cup|Asian Cup
كأس العالم=World Cup|FIFA World Cup
كأس العالم للأندية=Club World Cup|FIFA Club World Cup
كأس أمم أوروبا=euro|UEFA Euro|European Championship
دوري الأمم الأوروبية=nations|UEFA Nations League|Nations League
مباريات دولية ودية=friendly|International Friendly|International Friendlies|FIFA Friendlies|Friendlies
مباريات أندية ودية=clubfriendly|Club Friendly|Club Friendlies
مباريات غير رسمية=nonfifa|Non FIFA
كأس الاتحاد الإنجليزي=FA Cup|English FA Cup
كأس رابطة الأندية الإنجليزية=EFL Cup|Carabao Cup
كأس ملك إسبانيا=Copa del Rey
كأس إيطاليا=Coppa Italia
كأس ألمانيا=DFB Pokal
كأس فرنسا=Coupe de France
كأس الملك السعودي=Saudi King Cup|King Cup
بطولة غير معروفة=Unknown|Unclassified
`;
  // "sa" is our Saudi code; don't let the Italian provider abbreviation replace it.
  for (const row of leagues.trim().split('\n')) {
    const [label, names] = row.split('=');
    for (const n of names.split('|')) if (!competitions.has(key(n))) competitions.set(key(n), label);
  }
  const words = Object.freeze(Object.assign(Object.create(null), {
    united:'يونايتد', utd:'يونايتد', city:'سيتي', county:'كاونتي', town:'تاون',
    rovers:'روفرز', wanderers:'واندررز', rangers:'رينجرز', athletic:'أثلتيك',
    atletico:'أتلتيكو', olympic:'أولمبيك', olympique:'أولمبيك', sporting:'سبورتينغ',
    sport:'سبورت', sports:'سبورتس', racing:'راسينغ', star:'ستار', stars:'ستارز',
    club:'كلوب', clube:'كلوب', real:'ريال', royal:'رويال', new:'نيو', old:'أولد',
    north:'نورث', south:'ساوث', east:'إيست', west:'وست', women:'سيدات', ladies:'سيدات',
    al:'آل', el:'إل', de:'دي', del:'ديل', do:'دو', da:'دا', san:'سان',
    di:'دي', la:'لا', le:'لو', du:'دو', ii:'الرديف', iii:'الفريق الثالث',
    youth:'للشباب', development:'للتطوير', reserves:'الرديف',
    league:'دوري', championship:'بطولة', cup:'كأس', division:'الدرجة',
    national:'الوطني', premier:'الممتاز', super:'السوبر', international:'دولي',
    regional:'إقليمي', football:'كرة القدم', qualifying:'تصفيات', playoffs:'الأدوار الإقصائية'
  }));
  const pair = Object.freeze(Object.assign(Object.create(null), {
    sch:'ش', tch:'تش', sh:'ش', ch:'تش', th:'ث', kh:'خ', gh:'غ', ph:'ف', ck:'ك',
    qu:'كو', ng:'نغ', ee:'ي', oo:'و', ou:'و', ai:'اي', ay:'اي', ea:'ي', ie:'ي',
    au:'او', ei:'اي', zh:'ج', ts:'تس', dz:'دز', dj:'ج', cz:'تش', sz:'ش',
    ya:'يا', yo:'يو', yu:'يو', ye:'يي', wa:'وا', wo:'وو'
  }));
  const letters = Object.freeze(Object.assign(Object.create(null), {
    a:'ا', b:'ب', c:'ك', d:'د', e:'ي', f:'ف', g:'غ', h:'ه', i:'ي', j:'ج',
    k:'ك', l:'ل', m:'م', n:'ن', o:'و', p:'ب', q:'ق', r:'ر', s:'س',
    t:'ت', u:'و', v:'ف', w:'و', x:'كس', y:'ي', z:'ز'
  }));
  const initials = Object.freeze(Object.assign(Object.create(null), {
    a:'إيه', b:'بي', c:'سي', d:'دي', e:'إي', f:'إف', g:'جي', h:'إتش',
    i:'آي', j:'جاي', k:'كيه', l:'إل', m:'إم', n:'إن', o:'أو', p:'بي',
    q:'كيو', r:'آر', s:'إس', t:'تي', u:'يو', v:'في', w:'دبليو',
    x:'إكس', y:'واي', z:'زد'
  }));
  function sound(word) {
    const normalized = key(word);
    if (!normalized || !/^[a-z]+$/.test(normalized)) return normalized || word;
    if (words[normalized]) return words[normalized];
    if (/^[A-Z]{1,4}$/.test(word) && !/[AEIOU]/.test(word))
      return Array.from(normalized, c => initials[c]).join(' ');
    let result = '';
    for (let i = 0; i < normalized.length;) {
      const tri = normalized.slice(i, i + 3), bi = normalized.slice(i, i + 2);
      if (pair[tri]) {result += pair[tri]; i += 3; continue;}
      if (pair[bi]) {result += pair[bi]; i += 2; continue;}
      const c = normalized[i], next = normalized[i+1] || '';
      if (i === 0 && /[aeiou]/.test(c)) result += ('aei'.includes(c) ? 'إ' : 'أ') + ('ou'.includes(c) ? 'و' : '');
      else if (c === 'e' && i === normalized.length - 1 && normalized.length > 3) { /* silent ending */ }
      else if (c === 'c' && /[eiy]/.test(next)) result += 'س';
      else if (c === 'g' && /[eiy]/.test(next)) result += 'ج';
      else if (c !== normalized[i-1]) result += letters[c] || c;
      i++;
    }
    return result;
  }
  function fallback(raw) {
    // Preserve native Arabic and numbers; transliterate Latin words, not identifiers.
    const stripped = arabic.test(raw) ? raw.replace(/(?:^|\s)(?:FC|SC|AFC|CF|SK|FK|AC)(?=\s|$)/gi, ' ')
      : raw.replace(/^(?:(?:AFC|FC|SC|SK|FK|CF|CD)\s+)+/i, '').replace(/(?:\s+(?:AFC|FC|SC|SK|FK|CF|CD))+(?=\s*\)?$)/i, '').trim();
    return (stripped || raw).replace(/[\p{Script=Latin}\p{M}]+(?:['’][\p{Script=Latin}\p{M}]+)*/gu, sound)
      .replace(/\s+/g, ' ').trim();
  }
  function contextualAlias(name, context) {
    const league = key(context && context.league);
    if (league === 'qa' && /^(?:al ahl[iy]|al ahl[iy] sc|al ahl[iy] sports club)$/.test(name)) return 'الأهلي القطري';
    if (league === 'sd' && /^al hilal(?: sc)?$/.test(name)) return 'الهلال أم درمان';
    if (league === 'sa' && /^al nasr(?: sc)?$/.test(name)) return 'النصر';
    return '';
  }
  function team(value, lang, context) {
    const raw = text(value);
    if (!isArabic(lang)) return raw;
    const supplied = text(context && context.arabicName);
    if (arabic.test(supplied) && !latin.test(supplied)) return supplied;
    if (!raw || !latin.test(raw)) return raw;
    const id = key(raw);
    const exact = contextualAlias(id, context) || teams.get(id) || teams.get(shortKey(id));
    if (exact) return exact;
    // Age, women's and reserve suffixes must not silently vanish from the label.
    const youth = /(?:[\s-]+|\()(?:(?:u\s*|under[\s-]*)([12]\d))(?:\))?$/i.exec(raw);
    if (youth) return (team(raw.slice(0, youth.index), lang, context) + ' تحت ' + youth[1]).trim();
    const extra = /\s+(?:\(?(women|w|ladies|reserves|b|ii|iii)\)?)$/i.exec(raw);
    if (extra) {
      const suffix = /^(?:w|women|ladies)$/i.test(extra[1]) ? ' للسيدات' : /^iii$/i.test(extra[1]) ? ' الفريق الثالث' : ' الرديف';
      return (team(raw.slice(0, extra.index), lang, context) + suffix).trim();
    }
    if (arabic.test(raw)) return fallback(raw);
    const gulf = /^al[ -](.+)$/i.exec(raw);
    if (gulf) return 'ال' + fallback(gulf[1]);
    return fallback(raw);
  }
  // A competition code and its original fallback name can be supplied together.
  function competition(value, lang, fallbackName) {
    const raw = text(value), detail = text(fallbackName) || raw;
    if (!isArabic(lang)) return detail;
    if (!detail || !latin.test(detail)) return detail;
    return competitions.get(key(detail)) || competitions.get(key(raw)) || fallback(detail);
  }
  function searchKeys(name, lang, context) {
    return Array.from(new Set([text(name), team(name, lang, context), team(name, 'ar', context)].filter(Boolean)));
  }
  return Object.freeze({team, competition, searchKeys});
});
