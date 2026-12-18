const {chromium}=require('playwright');
const assert=require('node:assert/strict');
const names=require('../kz-ar-labels.js');const ar=name=>names.team(name,'ar');
const fs=require('node:fs');const path=require('node:path');const http=require('node:http');
const first={id:'ss:l5ergph46567r8k',slug:'fc-koln-vs-fc-bayern-munich',home:'FC Bayern Munich',away:'FC Köln',league:'de',date:'2026-11-20T19:30:00Z',score:'1 - 1',status:'FT',phase:'finished',live:false,source:'SportScore'};
const second={id:'ss:318q66hx6on6qo9',slug:'botafogo-rj-vs-sport-club-corinthians-paulista',home:'Corinthians - SP',away:'Botafogo - RJ',league:'br',date:'2026-11-19T00:30:00Z',score:'4 - 0',status:'FT',phase:'finished',live:false,source:'SportScore'};
const players=Array.from({length:11},(_,i)=>({name:'Verified player '+(i+1),number:i+1,position:i===0?'GK':i<5?'D':i<9?'M':'F',rating:i===4?8.7:6.5}));
const server=http.createServer((req,res)=>{let p=new URL(req.url,'http://localhost').pathname.slice(1)||'index.html';const base=path.resolve(__dirname,'..'),file=path.resolve(base,p);if(!file.startsWith(base+path.sep)||p.includes('..')){res.writeHead(403);return res.end()}let target=fs.existsSync(file)&&fs.statSync(file).isFile()?file:null;if(!target){res.writeHead(404);return res.end()}res.setHeader('Content-Type',p.endsWith('.html')?'text/html; charset=utf-8':p.endsWith('.js')?'application/javascript':p.endsWith('.png')?'image/png':p.endsWith('.css')?'text/css':'application/json');res.end(fs.readFileSync(target));});
(async()=>{await new Promise(r=>server.listen(0,'127.0.0.1',r));const base='http://127.0.0.1:'+server.address().port;const browser=await chromium.launch({...(process.env.CHROMIUM_PATH?{executablePath:process.env.CHROMIUM_PATH}:process.env.CI?{}:{executablePath:'/usr/bin/chromium'}),headless:true,args:['--no-sandbox']});try{
  const context=await browser.newContext({viewport:{width:393,height:852},timezoneId:'Asia/Riyadh',serviceWorkers:'block'});const page=await context.newPage();const errors=[];page.on('pageerror',e=>errors.push(e.message));await page.clock.setFixedTime(new Date('2026-11-21T12:00:00+03:00'));
  await context.route('https://**/*',async route=>{const u=new URL(route.request().url());let data={};if(u.hostname.includes('workers.dev')){if(u.pathname==='/fixtures'){const date=u.searchParams.get('date');data={matches:date==='2026-11-20'?[first]:date==='2026-11-19'?[second]:[],partial:false}}else if(u.pathname==='/match')data={...first,verifiedLineups:[{side:'home',team:first.home,formation:'4-4-2',players,bench:[{name:'Bench player',number:21}]},{side:'away',team:first.away,formation:'4-4-2',players:players.map(p=>({...p,name:p.name+' away'})),bench:[]}],events:[{type:'Goal',player:players[4].name,team:first.home,minute:37}],stats:[{name:'possession',home:'52%',away:'48%'},{name:'shots',home:'12',away:'8'}],updated:'2026-11-21T10:00:00Z'};else if(u.pathname==='/config')data={enabled:false,nativeEnabled:true,liveEnabled:true};else data={photo:null};}else if(u.hostname.includes('espn'))data={events:[]};else return route.fulfill({status:404,body:''});await route.fulfill({status:200,contentType:'application/json',headers:{'access-control-allow-origin':'*'},body:JSON.stringify(data)})});
  await context.route('**/data/*.json*',route=>{const u=new URL(route.request().url());const rows=[{team:'FC Bayern München',rank:1,played:11,won:8,draw:2,lost:1,gd:20,points:26},{team:'FC Köln',rank:2,played:11,won:7,draw:2,lost:2,gd:13,points:23}];return route.fulfill({status:200,contentType:'application/json',body:JSON.stringify({matches:u.pathname.endsWith('/fixtures.json')?[{...first,id:'future',date:'2026-11-28T12:00:00Z',away:'Stuttgart',score:'— : —',status:'NS',phase:'upcoming'},{...first,id:'today',home:'Al Hilal',away:'Al Nassr',league:'sa',date:'2026-11-21T17:00:00Z',score:'— : —',status:'NS',phase:'upcoming'},{...first,id:'tomorrow',home:'Arsenal',away:'Chelsea',league:'en',date:'2026-11-22T17:00:00Z',score:'— : —',status:'NS',phase:'upcoming'},first]:[],leagues:u.pathname.endsWith('standings.json')?{de:rows}:{},updated:'2026-11-21T10:00:00Z'})})});
  async function shortcut(key){
    const button=page.locator('[data-kz-tab="'+key+'"]');
    if(!await button.isVisible())await page.locator('#kzMoreMenu>summary').click();
    await button.click();
  }
  async function entryChoice(key){
    const button=page.locator('[data-tab="'+key+'"]');
    if(!await button.isVisible())await page.locator('#kzMatchTools>summary').click();
    await button.click();
  }
  await page.goto(base+'/index.html');
  await page.locator('#kzHomeMatches [data-day="2026-11-22"]').getByText(ar('Arsenal')).waitFor();
  assert.deepEqual(await page.locator('#kzHomeMatches .kz-date-group').evaluateAll(rows=>rows.map(r=>r.dataset.day)),['2026-11-21','2026-11-22','2026-11-28']);
  assert.equal(await page.locator('#kzHomeMatches .kz-home-card[data-phase="finished"]').count(),0);
  assert.equal(await page.locator('#kzHomeMatches [data-day="2026-11-21"] .kz-date-count').innerText(),'١ مباراة');
  const firstRow=page.locator('#kzHomeMatches [data-day="2026-11-21"] .kz-home-card').first();
  await firstRow.getByText('الهلال',{exact:true}).waitFor();
  await firstRow.getByText('النصر',{exact:true}).waitFor();
  const preview=await firstRow.evaluate(el=>{
    const center=node=>{const r=node.getBoundingClientRect();return (r.left+r.right)/2};
    const home=el.querySelector('[data-team-side=home] .kz-row-crest');
    const away=el.querySelector('[data-team-side=away] .kz-row-crest');
    const score=el.querySelector('.kz-card-score');
    return [el.closest('.kz-home-competition').dataset.league,score.textContent,center(home)>center(score)&&center(away)<center(score)];
  });
  assert.deepEqual(preview,['sa','20:00',true]);
  assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1));
  console.log('PASS: Arabic home club labels, competition grouping, and crest/clock alignment');
  for(const width of [320,393,430]){
    await page.setViewportSize({width,height:852});
    const check=await firstRow.evaluate(el=>{
      const box=n=>n.getBoundingClientRect(),center=r=>(r.left+r.right)/2,midY=r=>(r.top+r.bottom)/2;
      const home=el.querySelector('[data-team-side=home]'),away=el.querySelector('[data-team-side=away]');
      const hName=home.querySelector('.kz-row-label'),aName=away.querySelector('.kz-row-label');
      const original=hName.textContent;hName.textContent='باريس سان جيرمان';
      const h=box(hName),a=box(aName),time=box(el.querySelector('.kz-card-score'));
      const hCrest=box(home.querySelector('.kz-row-crest')),aCrest=box(away.querySelector('.kz-row-crest'));
      const balanced=[Math.abs(h.width-a.width),Math.abs(center(h)+center(a)-2*center(time)),Math.abs(center(hCrest)+center(aCrest)-2*center(time)),Math.abs(midY(h)-midY(a)),Math.abs(midY(hCrest)-midY(aCrest))].every(n=>n<=1);
      const contained=el.scrollWidth<=el.clientWidth+1&&hName.scrollWidth<=hName.clientWidth+1;
      hName.textContent=original;
      return [balanced,contained];
    });
    assert.deepEqual(check,[true,true], 'RTL symmetrical labels/crests at '+width+'px');
  }
  await page.setViewportSize({width:393,height:852});
  console.log('PASS: equally sized name columns with asymmetric Arabic names at three mobile widths');


  await shortcut('matches');
  await page.locator('#liveMatches').getByText(ar('Arsenal'),{exact:true}).waitFor();
  assert.equal(await page.locator('#matchdayWeek').isVisible(),false);
  assert.equal(await page.locator('#liveMatches [data-phase="finished"]').count(),0);
  await page.locator('[data-match-view="results"]').click();await page.locator('#liveMatches').getByText(ar('FC Bayern Munich'),{exact:true}).waitFor();await page.locator('#liveMatches').getByText(ar('Corinthians - SP'),{exact:true}).waitFor();assert.equal(await page.locator('#liveMatches .reference-match').count(),2);assert.equal(await page.locator('.results-date-strip button').count(),3);console.log('PASS: results include both previous days in mobile view');
  assert.equal(await page.locator('#liveMatches [data-phase="upcoming"]').count(),0);
  await page.locator('.match-filters summary').click();
  await page.locator('.results-date-strip button').nth(2).click();await page.locator('#liveMatches').getByText(ar('Corinthians - SP'),{exact:true}).waitFor();assert.equal(await page.locator('#liveMatches').getByText(ar('FC Bayern Munich'),{exact:true}).count(),0);await page.locator('.results-date-strip button').first().click();await page.locator('#liveMatches').getByText(ar('FC Bayern Munich'),{exact:true}).waitFor();
  await page.locator('#liveMatches .reference-match').filter({hasText:ar('FC Bayern Munich')}).locator('.reference-center-open').click();await page.waitForURL('**/match-details.html?**');assert.equal(new URL(page.url()).searchParams.get('tab'),'center');await page.locator('.center-panel').waitFor();await page.waitForFunction(()=>document.querySelectorAll('.center-stat-v2').length===2);await page.locator('.center-poster-create').click();await page.locator('.center-poster img').waitFor({state:'visible',timeout:15000});assert.match(await page.locator('.center-score').innerText(),/1\s*-\s*1/);assert.equal(await page.locator('.center-stat-v2').count(),2);assert.equal(await page.locator('.center-star').count(),3);assert.equal(await page.locator('.center-event').count(),1);const cardInfo=await page.locator('.center-poster img').evaluate(async img=>{await img.decode();const response=await fetch(img.src);const blob=await response.blob();const raw=await blob.arrayBuffer(),view=new DataView(raw);return{size:blob.size,type:blob.type,w:view.getUint32(16),h:view.getUint32(20),signature:[...new Uint8Array(raw.slice(0,8))],naturalWidth:img.naturalWidth,naturalHeight:img.naturalHeight}});assert.ok(cardInfo.size>10000);assert.equal(cardInfo.type,'image/png');assert.equal(cardInfo.w,1080);assert.equal(cardInfo.h,1350);assert.equal(cardInfo.naturalWidth,1080);assert.equal(cardInfo.naturalHeight,1350);assert.deepEqual(cardInfo.signature,[137,80,78,71,13,10,26,10]);console.log('PASS: professional match center, stats, ratings and branded PNG report');await page.locator('[data-tab="stats"]').click();await entryChoice('center');await page.locator('.center-panel').waitFor();assert.equal(await page.locator('[data-tab="center"]').getAttribute('aria-pressed'),'true');await page.locator('.center-poster-create').click();await page.locator('.center-poster img').waitFor({state:'visible',timeout:15000});console.log('PASS: compact match tools retain the full report and share card');const [download]=await Promise.all([page.waitForEvent('download'),page.locator('.center-actions button').filter({hasText:'حفظ الصورة'}).click()]);assert.equal(download.suggestedFilename(),'90plus-score-match-ss-l5ergph46567r8k.png');assert.ok(fs.statSync(await download.path()).size>10000);
  await page.evaluate(()=>{Object.defineProperty(navigator,'canShare',{configurable:true,value:({files})=>Array.isArray(files)&&files.length===1});Object.defineProperty(navigator,'share',{configurable:true,value:async payload=>{window.__koraShare={name:payload.files?.[0]?.name,type:payload.files?.[0]?.type,size:payload.files?.[0]?.size}}})});
  await page.locator('.center-actions button').filter({hasText:'مشاركة الصورة'}).click();const shared=await page.evaluate(()=>window.__koraShare);assert.equal(shared.name,download.suggestedFilename());assert.equal(shared.type,'image/png');assert.ok(shared.size>10000);
  console.log('PASS: card saves as a real PNG and share action provides a PNG file');await entryChoice('pulse');await page.locator('.pulse-chart').waitFor();assert.equal(await page.locator('.pulse-marker').count(),1);await page.locator('.pulse-marker').first().click();await page.locator('#pulseSelected').getByText('Verified player 5').waitFor();await page.locator('[data-tab="details"]').click();await page.locator('.kz-match-timeline').first().waitFor();console.log('PASS: verified pulse markers remain available from match tools');await page.locator('[data-tab="lineup"]').click();await page.locator('.lineup-person').first().waitFor();assert.equal(await page.locator('.lineup-person').count(),11);assert.equal(await page.locator('.lineup-rating').count(),11);assert.equal(await page.locator('.lineup-indicators').count(),1);await page.locator('.lineup-switch button').nth(1).click();assert.equal(await page.locator('.lineup-person').count(),11);console.log('PASS: both official XIs render, ratings and event badges render');
  await page.locator('[data-tab="details"]').click();assert.equal(await page.locator('.quick-stat').count(),2);assert.equal(await page.locator('.best-player').count(),1);console.log('PASS: quick stats and best-rated player');
  await page.locator('.team-profile-link').first().click();await page.waitForURL('**/team-details.html?**');await page.locator('h1').getByText(ar('FC Bayern Munich')).waitFor();assert.match(await page.locator('a.calendar-link').getAttribute('href'),/calendar.google.com\/calendar\/render/);await page.locator('.match').filter({hasText:ar('Stuttgart')}).first().click();await page.waitForURL('**/match-details.html?**');await page.locator('.reference-prediction-choice').first().waitFor();await page.locator('.reference-prediction-choice').first().click();assert.equal(await page.locator('.reference-prediction-choice').first().getAttribute('aria-pressed'),'true');await page.goBack();await page.locator('[data-tab="standings"]').click();await page.locator('tr.current').getByText(ar('FC Bayern München')).waitFor();assert.equal(await page.locator('tr.current').count(),1);await page.locator('[data-tab="matches"]').click();await page.getByText(ar('Stuttgart'),{exact:true}).waitFor();await page.locator('[data-tab="squad"]').click();await page.getByText('Verified player 5',{exact:true}).waitFor();await page.locator('#lang').click();await page.getByText('Latest confirmed match squad').waitFor();await page.locator('#back').click();await page.waitForURL('**/match-details.html?**');console.log('PASS: team links open team profile, standings, fixtures, squad and return to match');
  await page.goto(base+'/index.html');await page.locator('#leagueFilter option[value="afcelite"]').waitFor({state:'attached'});await page.locator('#standingsLeague option[value="afcelite"]').waitFor({state:'attached'});await shortcut('matches');await page.locator('.match-filters summary').click();await page.locator('#leagueFilter').selectOption('afcelite');const openAsian=page.locator('.match-filters a.league-open');assert.match(await openAsian.getAttribute('href'),/league=afcelite/);await page.evaluate(()=>localStorage.setItem('corazol_lang','ar'));await page.goto(base+'/league-details.html?league=afcelite');await page.locator('#hero h1').getByText('دوري أبطال آسيا للنخبة').waitFor();await page.locator('#tabs [data-view="standings"]').click();await page.getByText('الترتيب غير متاح من مزوّد البيانات لهذه البطولة.').waitFor();console.log('PASS: AFC Champions League Elite visible in both filters and dedicated league profile');
  const clRows=Array.from({length:36},(_,i)=>({rank:i+1,team:'CL team '+(i+1),played:4,won:2,draw:1,lost:1,gd:1,points:7}));
  const clPast={...first,id:'cl-past',home:'CL team 1',away:'CL team 2',league:'cl',stage:'LEAGUE_STAGE',matchday:1};
  const clNext={...clPast,id:'cl-next',away:'CL team 3',date:'2027-01-27T20:00:00Z',phase:'upcoming',status:'NS',score:'— : —',matchday:8};
  await context.route('**/data/fixtures.json*',route=>route.fulfill({status:200,contentType:'application/json',body:JSON.stringify({matches:[clPast,clNext],updated:'2026-11-21T10:00:00Z'})}));
  await context.route('**/data/standings.json*',route=>route.fulfill({status:200,contentType:'application/json',body:JSON.stringify({leagues:{cl:clRows},updated:'2026-11-21T10:00:00Z'})}));
  await page.goto(base+'/champions.html');await page.getByText(ar('CL team 3'),{exact:true}).waitFor();await page.locator('[data-view="results"]').click();await page.getByText(ar('CL team 2'),{exact:true}).waitFor();await page.locator('[data-view="table"]').click();await page.locator('tbody tr').first().waitFor();assert.equal(await page.locator('tbody tr').count(),36);assert.equal(await page.locator('tbody tr.direct').count(),8);assert.equal(await page.locator('tbody tr.playoff').count(),16);assert.equal(await page.locator('tbody tr.out').count(),12);console.log('PASS: Champions League season fixtures, results and 36-team qualification zones');
  const enGame={...clNext,id:'en-next',league:'en',home:'English team 1',away:'English team 2'};
  const esGame={...clNext,id:'es-next',league:'es',home:'Spanish team 1',away:'Spanish team 2'};
  const dePast={...first,id:'de-past'};
  const mkRows=m=>[m.home,m.away].map((team,i)=>({team,rank:i+1,played:4,won:2,draw:1,lost:1,gd:1,points:7}));
  await context.route('**/data/fixtures.json*',route=>route.fulfill({status:200,contentType:'application/json',body:JSON.stringify({matches:[clPast,clNext,enGame,esGame,dePast],updated:'2026-11-21T10:00:00Z'})}));
  await context.route('**/data/standings.json*',route=>route.fulfill({status:200,contentType:'application/json',body:JSON.stringify({leagues:{cl:clRows,en:mkRows(enGame),es:mkRows(esGame),de:mkRows(dePast)},groups:{sd:[{group:'Group 1',rows:mkRows({...dePast,home:'Sudan club 1',away:'Sudan club 2'})}]},updated:'2026-11-21T10:00:00Z'})}));
  await page.goto(base+'/index.html');await shortcut('matches');await page.locator('[data-match-view="results"]').click();await page.locator('a.reference-league-title[href="./league-details.html?league=de"]').first().click();await page.waitForURL('**/league-details.html?league=de');
  await page.locator('[data-view="standings"]').click();await page.locator('tbody tr').first().waitFor();assert.equal(await page.locator('tbody tr').count(),2);
  await page.locator('[data-view="teams"]').click();await page.locator('.team-card').first().waitFor();assert.equal(await page.locator('.team-card').count(),2);
  await page.locator('.team-card').first().click();await page.waitForURL('**/team-details.html?**');
  for(const [code,game] of [['en',enGame],['es',esGame]]){await page.evaluate(()=>localStorage.removeItem('korazol_upcoming_v1'));await page.goto(base+'/league-details.html?league='+code);await page.locator('[data-view="fixtures"]').click();await page.getByText(ar(game.home),{exact:true}).waitFor();assert.equal(await page.locator('.fixture').count(),1);await page.locator('[data-view="standings"]').click();await page.locator('tbody tr').first().waitFor();assert.equal(await page.locator('tbody tr').count(),2);assert.equal(await page.locator('table').getByText(ar(code==='en'?esGame.home:enGame.home),{exact:true}).count(),0)}
  await page.goto(base+'/league-details.html?league=sd');await page.locator('[data-view="standings"]').click();await page.getByText('Group 1',{exact:true}).waitFor();assert.equal(await page.locator('tbody tr').count(),2);
  console.log('PASS: clickable competition headings, English and Spanish independent fixtures, grouped standings, linked teams');
  await page.goto(base+'/index.html');await page.locator('.kz-dock button[data-kz-dest=search]').click();await page.locator('#globalSearchInput').fill('Bayern');await page.locator('.global-team-result').filter({hasText:'بايرن'}).first().click();await page.locator('.kz-dock button[data-kz-dest=search]').click();await page.locator('#globalSearchInput').fill('');await page.locator('.recent-team-chip').first().waitFor();assert.match(await page.locator('.recent-team-chip').first().innerText(),/بايرن/);await page.locator('.recent-search-head button').click();assert.equal(await page.locator('.recent-team-chip').count(),0);console.log('PASS: private recent team searches and one-tap clearing');
  await page.goto(base+'/index.html');await shortcut('settings');await page.waitForURL('**/?settings=1&v=43');await page.locator('#settings').waitFor({state:'visible'});assert.equal(await page.locator('#settings .settings-jump button').count(),7);assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1));await page.locator('#notifyLeagueList button[data-league="afcelite"]').click();assert.equal(await page.locator('#notifyLeagueList button[data-league="afcelite"]').getAttribute('aria-pressed'),'true');await page.locator('input[name="notifyRule"][value="both"]').check();const custom=await page.evaluate(()=>window.KoraPush.notifyPreferences());assert.deepEqual(custom.leagues,['afcelite']);assert.equal(custom.selectionRule,'both');assert.equal(custom.allLive,false);await page.locator('#notifyFavoriteMatches').uncheck();assert.equal((await page.evaluate(()=>window.KoraPush.notifyPreferences())).favoriteMatchesEnabled,false);await page.locator('#koraAccountEmail').waitFor();await page.reload();await page.locator('#notifyLeagueList button[data-league="afcelite"]').waitFor();assert.equal(await page.locator('#notifyLeagueList button[data-league="afcelite"]').getAttribute('aria-pressed'),'true');await page.locator('[data-kz-bottom="home"]').click();await page.locator('#kzHome').waitFor({state:'visible'});await shortcut('settings');await page.locator('#settings').waitFor({state:'visible'});console.log('PASS: team and competition notification customization and account registration are accessible');
  await page.goto(base+'/index.html');
  await page.evaluate(()=>{
    localStorage.setItem('korazol_followed_teams_v1',JSON.stringify(['FC Bayern Munich']));
    localStorage.setItem('corazol_favorites',JSON.stringify(['de-past']));
  });
  await page.reload();
  await page.locator('#kzPersonalText').getByText(ar('FC Bayern Munich')).waitFor();
  await page.locator('#kzPersonal button').first().click();
  assert.equal(await page.locator('#tabMine').getAttribute('aria-pressed'),'true');
  await page.locator('#kzFilterReset').click();
  assert.equal(await page.locator('#tabAll').getAttribute('aria-pressed'),'true');
  assert.equal(await page.locator('#kzFilterReset').isHidden(),true);
  await shortcut('settings');
  const summary=page.locator('#kzSettingsSummary');
  await summary.getByText(/الفرق المتابَعة/).waitFor();
  await page.locator('#settings .kz-overview-actions button').first().click();
  assert.equal(await page.evaluate(()=>document.activeElement.id),'notifyCustomCard');
  await page.setViewportSize({width:320,height:720});assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1));
  await page.locator('header .lang').click();
  await summary.getByText(/Teams followed: 1.*Starred matches: 1/).waitFor();
  console.log('PASS: followed-team shortcut, reset filters, localized preferences, narrow settings');
  for(const lang of ['ar','en']){
    const sample={...first,id:'side-test',home:'Real Madrid',away:'Barcelona',date:'2026-11-21T09:00:00Z',score:'2 - 1',phase:'live',status:'2H',live:true};
    await context.route('**/data/*.json*',r=>r.fulfill({contentType:'application/json',body:JSON.stringify({matches:[sample]})}));
    await page.evaluate(lang=>localStorage.setItem('corazol_lang',lang),lang);
    await page.goto(base+'/index.html');
    await shortcut('matches');await page.locator('.match-filters summary').click();await page.locator('[data-match-view="live"]').click();
    const card=page.locator('#liveMatches .reference-match').filter({hasText:names.team('Real Madrid',lang)}).first();
    await card.locator('[data-score-side=home]').waitFor();
    assert.equal(await card.evaluate(el=>{
      const box=n=>n.getBoundingClientRect(),cx=r=>(r.left+r.right)/2;
      const [home,away]=el.querySelectorAll('.reference-team');
      const [h,a,s]=[home.querySelector(':scope > span:not(.kz-row-crest)'),away.querySelector(':scope > span:not(.kz-row-crest)'),el.querySelector('.reference-score')].map(box);
      return Math.abs(h.width-a.width)<=1&&Math.abs(cx(h)+cx(a)-2*cx(s))<=1;
    }),true);

    assert.deepEqual(await card.evaluate(el=>{
      const left=n=>n.getBoundingClientRect().left;
      const h=el.querySelector('[data-score-side=home]'),a=el.querySelector('[data-score-side=away]');
      const [home,away]=el.querySelectorAll('.reference-team');
      return [h.textContent,a.textContent,Math.sign(left(a)-left(h))===Math.sign(left(away)-left(home))];
    }),['2','1',true]);
    await page.goto(base+'/match-details.html?id='+encodeURIComponent(first.id)+'&sport='+encodeURIComponent(first.id)+'&tab=events');
    await page.locator('.scoreboard [data-score-side=home]').waitFor();
    assert.equal(await page.locator('html').getAttribute('lang'),lang);
  }
  console.log('PASS: asymmetric live score matches the correct team in Arabic and English');
  await page.goto(base+'/index.html');
  await shortcut('matches');
  await shortcut('standings');
  assert.equal(new URL(page.url()).searchParams.get('tab'),'standings');
  await page.goBack();await page.locator('#matches').waitFor({state:'visible'});
  await page.goBack();await page.locator('#kzHome').waitFor({state:'visible'});
  await page.goto(base+'/match-details.html?id='+encodeURIComponent(first.id)+'&sport='+encodeURIComponent(first.id));
  await entryChoice('events');
  await page.locator('[data-tab="stats"]').click();
  await page.goBack();await page.locator('[data-tab="events"][aria-pressed="true"]').waitFor({state:'attached'});
  await page.goBack();await page.locator('[data-tab="details"][aria-pressed="true"]').waitFor();
  console.log('PASS: Android WebView back history can step through main tabs and match-detail tabs');
  await page.clock.setFixedTime(new Date('2026-12-11T00:24:00+03:00'));
  await page.setViewportSize({width:393,height:852});
  const ongoing={...first,eventId:'123456',id:'ss:ongoing',slug:'real-madrid-vs-barcelona',home:'Real Madrid',away:'Barcelona',league:'es',date:'2026-12-10T20:29:00Z',score:'2 - 1',phase:'live',status:'2H',live:true,minute:68};
  const sudan={...first,id:'ss:sudannext',home:'Al Hilal Omdurman',away:'Al Merreikh',league:'sd',date:'2026-12-11T17:00:00Z',score:'— : —',phase:'upcoming',status:'NS',live:false};
  const tomorrow={...sudan,id:'ss:tomorrow',home:'Al Hilal',away:'Al Nassr',league:'sa',date:'2026-12-12T18:00:00Z'};
  let ended=false;
  await context.route('**/fixtures?date=*',route=>{
    const day=new URL(route.request().url()).searchParams.get('date');
    const live=ended?{...ongoing,phase:'finished',status:'FT',live:false}:ongoing;
    return route.fulfill({status:200,contentType:'application/json',headers:{'access-control-allow-origin':'*'},body:JSON.stringify({matches:day==='2026-12-10'?[live]:[sudan,tomorrow],partial:false})});
  });
  await context.route('**/data/*.json*',r=>r.fulfill({contentType:'application/json',body:JSON.stringify({matches:[sudan,tomorrow]})}));
  for(const lang of ['ar','en']){
    await page.evaluate((lang)=>{localStorage.setItem('corazol_lang',lang);localStorage.removeItem('korazol_no_spoilers_v1');},lang);
    await page.goto(base+'/index.html');
    const current=page.locator('#kzHomeMatches [data-home-live]');
    await current.getByText(lang==='ar'?'شغالة الآن':'Live now',{exact:true}).waitFor();
    await page.locator('#kzHomeMatches [data-day="2026-12-12"]').waitFor();
    assert.deepEqual(await page.locator('#kzHomeMatches .kz-date-group').evaluateAll(rows=>rows.map(r=>r.hasAttribute('data-home-live')?'live':r.dataset.day)),['live','2026-12-11','2026-12-12']);
    assert.equal(await page.locator('#kzHomeMatches [data-phase="finished"]').count(),0);
    assert.deepEqual(await current.locator('.kz-home-card').evaluate(el=>{
      const left=n=>n.getBoundingClientRect().left;
      const h=el.querySelector('[data-score-side=home]'),a=el.querySelector('[data-score-side=away]');
      const [home,away]=el.querySelectorAll('.kz-card-team');
      return [h.textContent,a.textContent,Math.sign(left(a)-left(h))===Math.sign(left(away)-left(home))];
    }),['2','1',true]);
    assert.equal(await page.locator('nav.kz-dock button').count(),4);
    assert.match(await current.locator('a.kz-home-card').getAttribute('href'),/match-details\.html\?id=ss%3Aongoing/);
  }
  await context.route('https://site.api.espn.com/**/summary?event=123456',route=>route.fulfill({
    status:200,contentType:'application/json',headers:{'access-control-allow-origin':'*'},body:JSON.stringify({
      header:{competitions:[{date:ongoing.date,competitors:[
        {homeAway:'home',team:{id:'1',displayName:ongoing.home}},
        {homeAway:'away',team:{id:'2',displayName:ongoing.away}}
      ]}]},
      keyEvents:[
        {team:{id:'1'},type:{text:'Goal'},clock:{displayValue:"68'"},scoringPlay:true,participants:[{athlete:{displayName:'Test Home Player'}}]},
        {team:{id:'2'},type:{text:'Goal'},clock:{displayValue:"44'"},scoringPlay:true,participants:[{athlete:{displayName:'Unneeded Fallback'}}]}
      ]
    })
  }));
  await context.route('**/match?*',route=>route.fulfill({status:200,contentType:'application/json',headers:{'access-control-allow-origin':'*'},body:JSON.stringify({...ongoing,halfTime:{home:1,away:1},events:[{type:'Goal',player:'',team:'Real Madrid',side:'home',minute:68,score:'2 - 1'},{type:'Goal',player:'Test Away Player',team:'Barcelona',side:'away',minute:44,score:'1 - 1'}],updated:'2026-12-10T21:24:00Z'})}));
  const fromHome=page.url();
  await page.locator('#kzHomeMatches [data-home-live] .kz-home-card').click();
  await page.waitForURL('**/match-details.html?**');
  assert.equal(new URL(page.url()).searchParams.get('tab'),null);
  await page.locator('#content .kz-match-timeline').waitFor();
  assert.equal(await page.locator('header #matchHeaderTitle').count(),1);
  assert.equal(await page.locator('#hero .center-hero-cta').count(),0);
  assert.ok(await page.locator('.kz-match-timeline').first().evaluate(el=>el.getBoundingClientRect().top<320));
  await page.locator('.kz-timeline-event[data-team-side="home"]').getByText('Test Home Player',{exact:true}).waitFor();
  await page.locator('.kz-timeline-event[data-team-side="away"]').getByText('Test Away Player',{exact:true}).waitFor();
  assert.equal(await page.getByText('Unneeded Fallback',{exact:true}).count(),0);
  assert.deepEqual(await page.locator('.kz-timeline-list>li').evaluateAll(rows=>rows.map(x=>x.dataset.teamSide||'half-time')),['home','half-time','away']);
  assert.equal(await page.locator('.kz-period-marker [data-score-side="home"]').textContent(),'1');
  await page.locator('#tabs [data-tab="stats"]').click();
  await page.locator('#matchBack').click();
  await page.waitForURL(fromHome);
  await page.locator('#kzHomeMatches [data-home-live]').waitFor({state:'visible'});
  console.log('PASS: opening from Home shows compact timeline and verified scorer fallback; header back returns to the same source after tab changes');
  await page.locator('.kz-sudan-jump').click();
  await page.locator('#kzSudanMatches').getByText('Al Hilal Omdurman',{exact:true}).waitFor();
  assert.equal(await page.locator('#kzSudanMatches').getByText('Al Nassr',{exact:true}).count(),0);
  await page.locator('[data-kz-bottom="home"]').click();
  await page.evaluate(()=>{localStorage.setItem('korazol_no_spoilers_v1','yes');document.dispatchEvent(new Event('korazol:preferences-changed'))});
  assert.equal(await page.locator('#kzHomeMatches [data-home-live] [data-score-side]').count(),0);
  assert.equal(await page.locator('#kzHomeMatches [data-home-live]').getByText('Hidden',{exact:true}).count(),1);
  await page.evaluate(()=>{localStorage.removeItem('korazol_no_spoilers_v1');document.dispatchEvent(new Event('korazol:preferences-changed'))});
  ended=true;
  await page.evaluate(()=>refreshScores());
  await page.locator('#kzHomeMatches [data-home-live]').waitFor({state:'hidden'});
  await page.locator('#kzHomeMatches [data-day="2026-12-12"]').waitFor();
  assert.equal(await page.locator('#kzHomeMatches [data-phase="finished"]').count(),0);
  console.log('PASS: live Home above local dates after midnight, correct AR/EN sides, Sudan selector, spoiler hiding, terminal transition');
  // Independent cold start: history arrives later, and should not move the viewing position.
  const timelineContext=await browser.newContext({viewport:{width:393,height:852},timezoneId:'Asia/Riyadh',isMobile:true,hasTouch:true,reducedMotion:'reduce',serviceWorkers:'block'});
  const timeline=await timelineContext.newPage();timeline.on('pageerror',e=>errors.push(e.message));
  await timeline.clock.setFixedTime(new Date('2026-12-10T22:00:00+03:00'));
  const fixture=(id,home,away,date,phase,score)=>({id:'ss:'+id,home,away,date,phase,score,league:'en',status:phase==='finished'?'FT':phase==='live'?'2H':'NS',live:phase==='live',slug:home.toLowerCase()+'-vs-'+away.toLowerCase()});
  const live=fixture('primarylive','Liverpool','Everton','2026-12-10T18:00:00Z','live','3 - 1');
  const future=fixture('future','Sunderland','Fulham','2026-12-10T20:30:00Z','upcoming','— : —');
  const next=fixture('next','Leeds','Wolves','2026-12-11T17:00:00Z','upcoming','— : —');
  const final=fixture('dayfinal','Newcastle','Chelsea','2026-12-10T15:00:00Z','finished','1 - 2');
  const yesterday=fixture('yesterday','AstonVilla','Tottenham','2026-12-09T16:00:00Z','finished','0 - 0');
  const older=fixture('older','Brighton','Bournemouth','2026-12-08T16:00:00Z','finished','4 - 2');
  let releaseArchive,endedNow=false;
  const delayOld=new Promise(r=>{releaseArchive=r});
  await timelineContext.route('**/data/*.json*',r=>r.fulfill({contentType:'application/json',body:JSON.stringify({matches:[future,next],leagues:{},updated:'2026-12-10T19:00:00Z'})}));
  await timelineContext.route('https://**/*',async r=>{
    const url=new URL(r.request().url());
    let data={events:[]};
    if(url.hostname.includes('workers.dev')&&url.pathname==='/fixtures'){
      const day=url.searchParams.get('date');
      if(day==='2026-12-08')await delayOld;
      const match=endedNow?{...live,phase:'finished',status:'FT',live:false}:live;
      data={matches:day==='2026-12-10'?[final,match,future]:day==='2026-12-09'?[yesterday]:day==='2026-12-08'?[older]:[],partial:false};
    }else if(url.hostname.includes('workers.dev')&&url.pathname==='/match')data={...final,events:[]};
    await r.fulfill({contentType:'application/json',headers:{'access-control-allow-origin':'*'},body:JSON.stringify(data)});
  });
  await timeline.goto(base+'/index.html');
  await timeline.locator('#kzHomeMatches [data-home-live]').waitFor();
  await timeline.locator('#kzHomePast [data-home-history="2026-12-10"]').waitFor();
  const landing=()=>timeline.evaluate(()=>({y:document.querySelector('#kzHomeStart').getBoundingClientRect().top,top:document.querySelector('body>header').getBoundingClientRect().bottom,scroll:window.scrollY}));
  const start=await landing();assert.ok(start.scroll>0&&Math.abs(start.y-start.top-8)<4,JSON.stringify(start));
  releaseArchive();
  await timeline.locator('#kzHomePast [data-home-history="2026-12-08"]').waitFor();
  const landed=await landing();assert.ok(Math.abs(landed.y-start.y)<4,JSON.stringify({start,landed}));
  assert.deepEqual(await timeline.locator('#kzHomePast [data-home-history]').evaluateAll(rows=>rows.map(x=>x.dataset.homeHistory)),['2026-12-08','2026-12-09','2026-12-10']);
  assert.deepEqual(await timeline.locator('#kzHomeMatches .kz-date-group').evaluateAll(rows=>rows.map(x=>x.hasAttribute('data-home-live')?'live':x.dataset.day)),['live','2026-12-10','2026-12-11']);
  await timeline.mouse.wheel(0,-150);
  await timeline.waitForFunction(()=>document.querySelector('#kzHomePast [data-home-history="2026-12-10"] .kz-home-card').getBoundingClientRect().bottom>document.querySelector('body>header').getBoundingClientRect().bottom);
  const finalCard=timeline.locator('#kzHomePast [data-home-history="2026-12-10"] .kz-home-card');
  assert.equal(await finalCard.locator('[data-score-side="home"]').textContent(),'1');
  assert.equal(await finalCard.locator('[data-score-side="away"]').textContent(),'2');
  assert.match(await finalCard.innerText(),/انتهت/);
  await timeline.evaluate(()=>{localStorage.setItem('korazol_no_spoilers_v1','yes');document.dispatchEvent(new Event('korazol:preferences-changed'))});
  assert.equal(await finalCard.locator('[data-score-side]').count(),0);
  await timeline.evaluate(()=>{localStorage.removeItem('korazol_no_spoilers_v1');document.dispatchEvent(new Event('korazol:preferences-changed'))});
  await finalCard.click();await timeline.waitForURL('**/match-details.html?**');
  await timeline.locator('#matchBack').click();await timeline.waitForURL('**/index.html');
  await finalCard.waitFor();
  assert.ok(await finalCard.evaluate(el=>el.getBoundingClientRect().bottom>document.querySelector('body>header').getBoundingClientRect().bottom),'back returns to earlier matches');
  await timeline.locator('[data-kz-bottom="home"]').click();
  endedNow=true;
  await timeline.evaluate(()=>refreshScores());
  await timeline.locator('#kzHomeMatches [data-home-live]').waitFor({state:'hidden'});
  await timeline.locator('#kzHomePast [data-timeline-key="finished|ss:primarylive"]').waitFor();
  const noLive=await landing();assert.ok(Math.abs(noLive.y-noLive.top-8)<4,JSON.stringify(noLive));
  await timeline.locator('#kzHomeJumpPast').click();
  const jumped=await landing();assert.ok(jumped.scroll<noLive.scroll);
  const disputed={...fixture('sudanexample','Al Ahli El Obeid Club','Al Merreikh B','2026-12-10T12:00:00Z','finished','1 - 4'),league:'sd',slug:'al-ahli-el-obeid-vs-al-merreikh-b',halfTime:{home:0,away:2},events:[
    {type:'Goal',side:'away',minute:76,score:'0 - 1'},
    {type:'Goal',side:'home',minute:76,score:'1 - 1'}
  ]};
  await timelineContext.route('**/match?*',r=>{
    const url=new URL(r.request().url());
    if(url.searchParams.get('id')!==disputed.id)return r.fallback();
    return r.fulfill({contentType:'application/json',headers:{'access-control-allow-origin':'*'},body:JSON.stringify(disputed)});
  });
  await timeline.goto(base+'/match-details.html?id='+encodeURIComponent(disputed.id)+'&date=2026-12-10&sport='+encodeURIComponent(disputed.id)+'&slug='+disputed.slug);
  const coverage=timeline.locator('.kz-timeline-coverage');await coverage.waitFor();
  assert.match(await coverage.textContent(),/تفاصيل [٢2] من [٥5] أهداف/);
  assert.match(await coverage.textContent(),/الأرقام المتعارضة/);
  assert.equal(await timeline.locator('#hero [data-score-side="home"]').textContent(),'1');
  assert.equal(await timeline.locator('#hero [data-score-side="away"]').textContent(),'4');
  assert.match(await timeline.locator('#hero').innerText(),/انتهت المباراة/);
  assert.equal(await timeline.locator('.kz-period-marker, .kz-event-score').count(),0);
  assert.equal(await timeline.getByText('بين الشوطين',{exact:true}).count(),0);
  assert.equal(await timeline.locator('.kz-event-title bdi').filter({hasText:/^هدف$/}).count(),2);
  const type=await timeline.locator('.kz-event-title bdi').first().evaluate(el=>{
    const style=getComputedStyle(el);return [parseFloat(style.fontSize),Number(style.fontWeight),style.fontFamily];
  });
  assert.ok(type[0]<=13&&type[1]<=600&&/Noto Naskh Arabic/.test(type[2]),JSON.stringify(type));
  await timeline.getByRole('button',{name:'التشكيلة غير متاحة'}).waitFor();
  console.log('PASS: screenshot scenario shows FT 4–1, incomplete details, no contradictory halftime/event scores, compact Arabic type');
  await timelineContext.close();
  console.log('PASS: chronological swipe-up results, live-first landing, late data position, hidden score, exact back and no-live fallback');
  const lineupContext=await browser.newContext({viewport:{width:320,height:720},timezoneId:'Asia/Riyadh',serviceWorkers:'block'});
  const lineupPage=await lineupContext.newPage(),lineupErrors=[];
  lineupPage.on('pageerror',e=>lineupErrors.push(e.message));
  const lineupGame={...first,id:'ss:lineupfast',slug:'fast-lineup-home-away',eventId:'42',phase:'live',status:'2H',live:true,score:'2 - 1',updated:'2026-11-20T20:20:00Z'};
  const jersey='https://stitcher.espn.com/sports/soccer/leagues/ger.1/events/42/athletes/1/jersey.png';
  const roles=['GK','RB','RCB','LCB','LB','RM','RCM','LCM','LM','ST','ST'];
  const roster=roles.map((abbreviation,i)=>({starter:true,formationPlace:i+1,position:{abbreviation},athlete:{id:String(i+1),displayName:'Fast Player '+(i+1),jersey:String(i+1),headshot:{href:'https://a.espncdn.com/i/headshots/soccer/players/old.png'},jerseyImages:i===0?[{href:jersey}]:[]}})).reverse();
  let releaseSport,sportPending=false;
  const slow=new Promise(resolve=>{releaseSport=resolve});
  const photoRequests=[];
  await lineupContext.addInitScript(game=>{sessionStorage.setItem('korazol_match_details',JSON.stringify(game));localStorage.setItem('corazol_lang','ar')},lineupGame);
  await lineupContext.route('https://**/*',async r=>{
    const url=new URL(r.request().url()),headers={'access-control-allow-origin':'*'};
    if(url.hostname.includes('workers.dev')&&url.pathname==='/match'){
      sportPending=true;await slow;sportPending=false;
      return r.fulfill({headers,json:{...lineupGame,phase:'upcoming',status:'NS',score:'— : —',live:false,updated:'2026-11-20T19:00:00Z'}});
    }
    if(url.hostname==='site.api.espn.com'&&url.pathname.endsWith('/summary'))return r.fulfill({headers,json:{
      header:{id:'42',competitions:[{date:lineupGame.date,competitors:[{homeAway:'home',score:'2',team:{displayName:lineupGame.home}},{homeAway:'away',score:'1',team:{displayName:lineupGame.away}}]}]},
      rosters:[{team:{displayName:lineupGame.home},formation:'4-4-2',roster},{homeAway:'away',team:{displayName:'Not the opponent'},formation:'4-4-2',roster}],
      boxscore:{teams:[{homeAway:'home',team:{displayName:lineupGame.home},statistics:[{name:'possession',displayValue:'52%'}]},{homeAway:'away',team:{displayName:lineupGame.away},statistics:[{name:'possession',displayValue:'48%'}]}]},
      scoringPlays:[]
    }});
    if(r.request().resourceType()==='image'||/(?:player-photo|wikidata|wikimedia)/.test(url.href))photoRequests.push(url.href);
    if(url.href===jersey)return r.fulfill({status:200,contentType:'image/png',body:fs.readFileSync(path.resolve(__dirname,'../kora-zol-icon-192.png'))});
    return r.fulfill({headers,status:404,body:''});
  });
  try{
    await lineupPage.goto(base+'/match-details.html?id=ss:lineupfast&tab=lineup');
    await lineupPage.locator('.lineup-person').first().waitFor({timeout:5000});
    assert.equal(sportPending,true,'verified ESPN XI must render while SportScore is pending');
    assert.equal(await lineupPage.locator('.lineup-person').count(),11);
    assert.deepEqual(await lineupPage.locator('.lineup-row').evaluateAll(rows=>rows.map(r=>r.children.length)),[2,4,4,1]);
    const defense=await lineupPage.locator('.lineup-row').nth(2).evaluate(row=>[...row.querySelectorAll('button')].map(b=>b.title.split(' · ').at(-1)));
    assert.deepEqual(defense,['Fast Player 5','Fast Player 4','Fast Player 3','Fast Player 2']);
    await lineupPage.locator('.lineup-face[data-image-kind=jersey]').waitFor();
    assert.equal(await lineupPage.locator('.lineup-face:not([data-image-kind])').count(),10);
    assert.equal(await lineupPage.locator('.lineup-number:visible').count(),1,'neutral faces do not show a duplicate number');
    assert.equal(photoRequests.filter(x=>/(?:player-photo|wikidata|wikimedia|headshots)/.test(x)).length,0);
    await lineupPage.locator('.lineup-switch button').nth(1).click();
    assert.equal(await lineupPage.locator('.lineup-person').count(),0,'an opposing roster with a different team may not be used just because the side matches');
    await lineupPage.locator('#tabs [data-tab="stats"]').click();
    await lineupPage.locator('#content').getByText('52%',{exact:true}).waitFor({timeout:5000});
    assert.equal(sportPending,true,'verified statistics should also be visible before slow enrichment');
    releaseSport();
    await lineupPage.locator('#refreshDetail:enabled').waitFor({state:'attached'});
    assert.deepEqual(await lineupPage.locator('.scoreboard [data-score-side]').allTextContents(),['2','1']);
    assert.deepEqual(lineupErrors,[]);
    console.log('PASS: first verified XI and stats before slow source, reject conflicting team, physical flanks in RTL, exact-match jersey, neutral fallback, no portrait searches, newer score untouched');
  }finally{releaseSport();await lineupContext.close()}
  assert.deepEqual(errors,[]);console.log('PASS: no JavaScript page exceptions');
}finally{await browser.close();server.close()}})().catch(e=>{console.error(e);server.close();process.exitCode=1});
