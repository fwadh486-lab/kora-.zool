import test from 'node:test';
import assert from 'node:assert/strict';
import {fromFixture,transitions,newCards,selectedBy,preferenceAllows,notificationFor,displayTeam,arabicScript,verifiedGoalScorer,attachVerifiedScorer} from './events.mjs';
const match = {id:'123',home:'Bayern Munich',away:'FC Köln',date:'2026-11-20T19:30:00Z',status:'1H',homeScore:0,awayScore:0,minute:18};
test('no initial or repeated alert; detect kickoff, goal and final',()=>{
  assert.deepEqual(transitions(null,match),[]);
  assert.deepEqual(transitions({...match,status:'NS',homeScore:null,awayScore:null},match),['kickoff']);
  assert.deepEqual(transitions(match,{...match,homeScore:1}),['goal-home']);
  assert.deepEqual(transitions({...match,homeScore:1},{...match,homeScore:1}),[]);
  assert.deepEqual(transitions({...match,homeScore:1},match),[]);
  assert.deepEqual(transitions(match,{...match,status:'FT',awayScore:1}),['goal-away','fulltime']);
});
test('team aliases, exact fixture and conservative favorite matching',()=>{
  assert.equal(selectedBy({teams:['Bayern'],matches:[]},match),true);
  assert.equal(selectedBy({teams:['Arsenal'],matches:[]},match),false);
  assert.equal(selectedBy({teams:[],matches:[{id:'af:123'}]},match),true);
  assert.equal(selectedBy({teams:[],matches:[{id:'de:987',home:'Bayern',away:'Cologne',date:match.date}]},match),true);
  assert.equal(selectedBy({teams:[],matches:[{home:'Bayern',away:'Cologne',date:'2026-11-23T19:30:00Z'}]},match),false);
});
test('preferences and Arabic / English payload',()=>{
  const event={id:'123:2:goal-home',type:'goal-home',match:{...match,homeScore:1}};
  assert.equal(preferenceAllows({teams:['Bayern'],matches:[],types:['goal']},event),true);
  assert.equal(preferenceAllows({teams:['Bayern'],matches:[],types:['fulltime']},event),false);
  const message=notificationFor(event,'ar','https://fwadh486-lab.github.io/kora-.zool/');
  assert.equal(message.title,'⚽ هدف | 18′');
  assert.match(message.body,/بايرن ميونخ/);
  assert.match(message.body,/بايرن ميونخ: 1.*كولن: 0/);
  assert.match(message.url,/team=Bayern\+Munich/);
});
test('real API fixture shape',()=>{
  const fixture=fromFixture({fixture:{id:42,date:match.date,status:{short:'2H',elapsed:77}},teams:{home:{name:'Arsenal'},away:{name:'Chelsea'}},goals:{home:2,away:1},league:{id:39}});
  assert.deepEqual([fixture.id,fixture.league,fixture.homeScore,fixture.awayScore,fixture.minute],['42','en',2,1,77]);
});
test('halftime and second-half kickoff, with existing kickoff preference',()=>{
  const halftime={...match,status:'HT'}, second={...match,status:'2H'};
  assert.deepEqual(transitions(match,halftime),['halftime']);
  assert.deepEqual(transitions(halftime,second),['secondhalf']);
  assert.equal(preferenceAllows({teams:['Bayern'],matches:[],types:['kickoff']},{type:'secondhalf',match:second}),true);
  assert.equal(preferenceAllows({teams:[],matches:[],types:['kickoff'],allLive:true},{type:'secondhalf',match:{...second,league:'de'}}),true);
});
test('new card identity ignores time corrections and distinguishes cards for different players',()=>{
  const raw={fixture:{id:42,date:match.date,status:{short:'1H',elapsed:25}},teams:{home:{name:match.home},away:{name:match.away}},goals:{home:0,away:0}};
  const event={type:'Card',detail:'Yellow Card',time:{elapsed:24},team:{id:9,name:match.home},player:{id:8,name:'Player One'}};
  const before=fromFixture({...raw,events:[]}), first=fromFixture({...raw,events:[event]});
  assert.equal(newCards(before,first).length,1);
  assert.deepEqual(newCards(null,first),[]);
  assert.deepEqual(newCards(first,fromFixture({...raw,events:[{...event,time:{elapsed:25}}]})),[]);
  const next=fromFixture({...raw,events:[event,{...event,player:{id:10,name:'Player Two'}}]});
  assert.equal(newCards(first,next).length,1);
  const card=newCards(first,next)[0];
  const notification=notificationFor({id:'card',type:card.type,card,match:next},'ar','https://example.com/');
  assert.match(notification.title,/بطاقة صفراء/);assert.match(notification.body,/لاعب الثاني/);
});
test('rich match notifications select only the exact scorer, score and safe image',()=>{
  const logo='https://img.thesports.com/football/team/club.png',photo='https://img.thesports.com/football/player/player.png';
  const event={id:'goal',type:'goal-home',match:{...match,homeScore:1,awayScore:0,homeLogo:logo,goals:[{side:'home',homeScore:1,awayScore:0,player:'Nathaniel Brown',minute:37,photo}]}};
  const message=notificationFor(event,'ar','https://example.com/');
  assert.equal(message.title,'⚽ هدف | 37′');assert.match(message.body,/^ناثانييل براون · بايرن ميونخ\n.*بايرن ميونخ.*: .*1.*كولن.*: .*0.*\nصناعة: غير متاحة حالياً$/);assert.equal(message.image,photo);
  event.match.goals[0].assist='Player Two';assert.match(notificationFor(event,'ar','https://example.com/').body,/صناعة: لاعب الثاني/);
  assert.match(notificationFor(event,'en','https://example.com/').body,/^Nathaniel Brown · Bayern Munich\n.*Bayern Munich.*: .*1.*FC Köln.*: .*0.*\nAssist: Player Two$/);
  event.match.goals[0].homeScore=2;
  const fallback=notificationFor(event,'ar','https://example.com/');assert.doesNotMatch(fallback.body,/Nathaniel/);assert.equal(fallback.image,logo);
  assert.match(notificationFor(event,'en','https://example.com/').title,/GOAL/);assert.match(fallback.body,/بايرن ميونخ/);
  event.match.id='ss:abc123';event.match.slug='bayern-vs-koln';const link=new URL(notificationFor(event,'ar','https://example.com/app/').url);assert.equal(link.pathname,'/app/match-details.html');assert.equal(link.searchParams.get('slug'),'bayern-vs-koln');assert.equal(link.searchParams.get('sport'),'ss:abc123');
});


test('Arabic match notification localizes well-known teams from top leagues and Sudan',()=>{
  const pairs=[
   ['Real Madrid','ريال مدريد'],['FC Barcelona','برشلونة'],['Man City','مانشستر سيتي'],
   ['Bayern München','بايرن ميونخ'],['Borussia Mönchengladbach','بوروسيا مونشنغلادباخ'],
   ['Al Hilal Omdurman','الهلال السوداني'],['Al-Nassr','النصر'],['AFC Bournemouth','بورنموث'],
   ['Botafogo','بوتافوغو'],['FC Köln','كولن'],['Sudan','السودان'],
   ['Al Ahli Shendi','الأهلي شندي'],['PSV Eindhoven','آيندهوفن'],['Japan','اليابان']
  ];
  for(const [source,expected] of pairs)assert.equal(displayTeam(source,true),expected,source);
  for(const [source] of pairs)assert.equal(displayTeam(source,false),source);
  assert.equal(displayTeam('Real Madrid U21',true),'ريال مدريد تحت 21');
  assert.equal(displayTeam('FC Barcelona Women',true),'برشلونة للسيدات');
});
test('Unknown club names are legibly Arabic-script without changing exact identity in links',()=>{
  const unknown='Southwood Rangers FC';
  const ar=displayTeam(unknown,true);
  assert.match(ar,/[ء-ي]/u);assert.doesNotMatch(ar,/[a-z]/i);
  assert.equal(displayTeam('Al Najma',true),'النجمة');
  assert.equal(arabicScript('Nathaniel Brown'),'ناثانييل براون');
  const alert=notificationFor({id:'next',type:'goal-home',match:{...match,home:unknown,away:'Real Madrid',homeScore:2,awayScore:0}},'ar','https://example.com/app/');
  assert.match(alert.body,/ريال مدريد/);assert.doesNotMatch(alert.title,/[a-z]/i);
  assert.doesNotMatch(alert.body,/[a-z]/i);
  assert.equal(new URL(alert.url).searchParams.get('team'),unknown);
});
test('FCM and browser payload share the same Arabic team and scorer names; English remains unchanged',()=>{
 const event={id:'fixture',type:'goal-away',match:{...match,home:'Real Madrid',away:'FC Barcelona',homeScore:0,awayScore:1,goals:[{side:'away',homeScore:0,awayScore:1,player:'Harry Kane',assist:'Mohamed Salah',minute:56}]}};
 const ar=notificationFor(event,'ar','https://example.com/app/'),en=notificationFor(event,'en','https://example.com/app/');
 assert.equal(ar.title,'⚽ هدف | 56′');assert.match(ar.body,/ريال مدريد.*: .*0.*برشلونة.*: .*1/);
 assert.match(ar.body,/^هاري كين · برشلونة\n/);
 assert.match(ar.body,/صناعة: محمد صلاح/);
 assert.equal(en.title,'⚽ GOAL | 56′');assert.match(en.body,/Real Madrid.*: .*0.*FC Barcelona.*: .*1/);
 assert.match(en.body,/^Harry Kane · FC Barcelona\n/);
 assert.match(en.body,/Assist: Mohamed Salah/);
});

test('delayed verified scorer enriches the original 0-1 alert after score reaches 0-2',()=>{
 const oldMatch={...match,id:'ss:fixture',home:'Bugesera',away:'Rayon Sports FC',homeScore:0,awayScore:1,goals:null};
 const event={id:'ss:fixture:score:0:1:goal-away',type:'goal-away',match:oldMatch};
 const newer={...oldMatch,awayScore:2,goals:[
  {side:'away',player:'Scorer One',minute:35,homeScore:0,awayScore:1},
  {side:'away',player:'Scorer Two',minute:42,homeScore:0,awayScore:2}
 ]};
 assert.equal(verifiedGoalScorer(event),null);
 const merged=attachVerifiedScorer(event,newer);
 assert.equal(verifiedGoalScorer(merged).player,'Scorer One');
 const body=notificationFor(merged,'ar','https://example.com/').body;
 assert.match(body,/^.*الأول · رايون سبورتس\n/);
 assert.doesNotMatch(body,/^.*الثاني · رايون سبورتس\n/);
 assert.equal(merged.match.awayScore,1);
 assert.equal(event.match.goals,null);
 const next={id:'ss:fixture:score:0:2:goal-away',type:'goal-away',match:{...oldMatch,awayScore:2}};
 assert.equal(verifiedGoalScorer(attachVerifiedScorer(next,newer)).player,'Scorer Two');
});
test('reject cross-match goals, mismatched teams, incomplete score and ambiguous identity',()=>{
 const ev={id:'goal',type:'goal-home',match:{...match,homeScore:1,awayScore:0,goals:null}};
 const base={...match,homeScore:1,awayScore:0,goals:[{side:'home',player:'Player One',homeScore:1,awayScore:0}]};
 for(const fake of [{...base,id:'wrong'},{...base,home:'Another Club'},{...base,homeScore:0},{...base,date:'2026-12-20T10:00:00Z'}])assert.equal(attachVerifiedScorer(ev,fake),ev);
 assert.equal(verifiedGoalScorer(attachVerifiedScorer(ev,{...base,goals:[...base.goals,{...base.goals[0],player:'Player Two'}]})),null);
 assert.equal(verifiedGoalScorer({type:'goal-home',match:{...match,goals:[]}}),null);
});

test('goals without verified scorers state the limitation instead of displaying a guessed name',()=>{const alert=notificationFor({id:'unknown',type:'goal-away',match:{...match,homeScore:0,awayScore:1,goals:null,source:'SportScore'}},'ar','https://example.com/');assert.match(alert.body,/اسم المسجل لم يتأكد من المصدر بعد/);assert.doesNotMatch(alert.body,/المسجل: لاعب/);});

test('score notifications from Bugesera against Rayon Sports use Arabic club names',()=>{const goal={id:'rw-goal',type:'goal-away',match:{id:'ss:rwanda',home:'Bugesera',away:'Rayon Sports FC',status:'1H',homeScore:0,awayScore:2,minute:42,date:'2026-11-24T13:00:00Z',source:'SportScore'}};const message=notificationFor(goal,'ar','https://example.org/');assert.match(message.body,/بوغيسيرا.*: .*0.*رايون سبورتس.*: .*2/);assert.match(message.body,/اسم المسجل لم يتأكد/);const en=notificationFor(goal,'en','https://example.org/');assert.match(en.body,/Bugesera.*: .*0.*Rayon Sports FC.*: .*2/);});

test('competition-only, team-only, combined and intersection notification filtering',()=>{
 const m={id:'321',home:'Al Hilal',away:'Al Ain',league:'afcelite',date:'2026-11-24T20:00:00Z'};
 const base={types:['goal'],teams:[],matches:[],leagues:[],allLive:false,selectionRule:'any'};
 assert.equal(selectedBy({...base,leagues:['afcelite']},m),true);
 assert.equal(selectedBy({...base,leagues:['cl']},m),false);
 assert.equal(selectedBy({...base,teams:['Al Hilal']},m),true);
 assert.equal(selectedBy({...base,teams:['Al Ahli']},m),false);
 assert.equal(selectedBy({...base,teams:['Al Hilal'],leagues:['cl']},m),true);
 assert.equal(selectedBy({...base,teams:['Al Hilal'],leagues:['cl'],selectionRule:'both'},m),false);
 assert.equal(selectedBy({...base,teams:['Al Hilal'],leagues:['afcelite'],selectionRule:'both'},m),true);
 assert.equal(selectedBy(base,m),false);
 assert.equal(selectedBy({...base,matches:[{id:'321',home:m.home,away:m.away,date:m.date}]},m),true);
 assert.equal(selectedBy({...base,allLive:true},m),true);
});

test('favorite match notifications can be disabled independently of saved favorites',()=>{const m={id:'42',home:'Al Hilal',away:'Al Ain',date:'2026-11-24T20:00:00Z',league:'afcelite'};const p={teams:[],leagues:[],matches:[{id:'42',home:m.home,away:m.away,date:m.date}],allLive:false,types:['goal']};assert.equal(selectedBy(p,m),true);assert.equal(selectedBy({...p,favoriteMatchesEnabled:false},m),false);assert.equal(selectedBy({...p,favoriteMatchesEnabled:false,leagues:['afcelite']},m),true);});

test('event-first notification layout for kickoff, halftime, final and cards',()=>{
 const m={...match,home:'Real Madrid',away:'FC Barcelona',homeScore:2,awayScore:1};
 for(const [type,label] of [['kickoff','بداية المباراة'],['secondhalf','بداية الشوط الثاني'],['halftime','نهاية الشوط الأول'],['fulltime','نهاية المباراة'],['yellow','بطاقة صفراء'],['red','بطاقة حمراء']]){
  const msg=notificationFor({id:type,type,match:m},'ar','https://example.com/');
  assert.ok(msg.title.includes(label));assert.match(msg.body,/ريال مدريد: 2.*برشلونة: 1/);assert.equal(msg.type,type);
 }
});

test('real Madrid home goal and Barcelona away goal retain scorer side with both phone languages',()=>{
 const f={...match,home:'Real Madrid',away:'FC Barcelona',homeScore:2,awayScore:1,goals:[
  {side:'home',homeScore:2,awayScore:1,minute:62,player:'Kylian Mbappe'},
  {side:'away',homeScore:2,awayScore:1,minute:63,player:'Lamine Yamal'}
 ]};
 for(const [lang,home,away] of [['en','Real Madrid','FC Barcelona'],['ar','ريال مدريد','برشلونة']]){
   const plain=value=>value.replace(/[\u2066-\u2069]/g,'');
   for(const [type,winner] of [['goal-home',home],['goal-away',away]]){
     const lines=plain(notificationFor({id:'test',type,match:f},lang,'https://example.com/').body).split('\n');
     assert.ok(lines[0].endsWith(winner));
     assert.equal(lines[1],home+': 2  ·  '+away+': 1');
   }
   const fulltime=plain(notificationFor({id:'test',type:'fulltime',match:f},lang,'https://example.com/').body);
   assert.equal(fulltime,home+': 2  ·  '+away+': 1');
 }
});

test('selected team overrides three alerts without changing unrelated, favorite or global filters',()=>{
  const prefs={teams:['Real Madrid','Barcelona'],matches:[],types:['goal','kickoff','yellow'],teamAlerts:[{team:'Real Madrid',types:['fulltime']},{team:'Barcelona',types:[]}],leagues:['es'],selectionRule:'any'};
  const match={home:'Real Madrid CF',away:'Barcelona',league:'es'};
  const check=(type,m=match,p=prefs)=>preferenceAllows(p,{type,match:m});
  assert.equal(check('goal-home'),false);
  assert.equal(check('kickoff'),false);
  assert.equal(check('yellow'),true);
  assert.equal(check('fulltime'),true);
  assert.equal(check('goal-away',{home:'Girona',away:'Mallorca',league:'es'}),true);
  assert.equal(check('fulltime',{...match,league:'cl'},{...prefs,selectionRule:'both'}),false);
  assert.equal(check('goal-home',match,{...prefs,teamAlerts:[]}),true);
});

test('no spoilers strips event type, score, scorer, title, image and score-bearing tag but retains link',()=>{
  const event={type:'goal-home',id:'ss:123:score:2:1:goal-home',
    match:{id:'ss:123',slug:'real-madrid-vs-barcelona',home:'Real Madrid',away:'Barcelona',homeScore:2,awayScore:1,minute:67,date:'2026-12-10T18:00:00Z'}};
  for(const language of ['ar','en']){
    const link='https://fwadh486-lab.github.io/kora-.zool/';
    const p=notificationFor(event,language,link,true),old=notificationFor(event,language,link);
    assert.equal(p.type,'general');assert.equal(p.image,'');assert.equal(p.url,old.url);
    assert.match(p.url,/match-details\.html/);assert.match(p.body,/×/);
    assert.doesNotMatch(p.title+p.body+p.tag,/goal|هدف|score|2\s*[:\-]\s*1|67/i);
    assert.match(old.title,/هدف|GOAL/);
  }
});
