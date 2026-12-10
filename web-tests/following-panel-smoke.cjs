const { chromium } = require('playwright');
const assert = require('node:assert/strict');
const path=require('node:path');
const root=path.join(__dirname,'..');
(async()=>{
 const browser=await chromium.launch({...(process.env.CHROMIUM_PATH?{executablePath:process.env.CHROMIUM_PATH}:process.env.CI?{}:{executablePath:'/usr/bin/chromium'}),headless:true,args:['--no-sandbox']});
 try{
  const page=await browser.newPage({viewport:{width:320,height:720}});let capabilities=0;
  const errors=[];page.on('pageerror',e=>errors.push(e.message));
  await page.route('https://kz-follow-test.invalid/**',async route=>{
   const name=new URL(route.request().url()).pathname;
   if(name==='/push-config.json')return route.fulfill({json:{endpoint:'https://kz-follow-test.invalid'}});
   if(name==='/config')return route.fulfill({json:{enabled:false,followRulesVersion:capabilities}});
   return route.fulfill({contentType:'text/html; charset=utf-8',body:'<html lang="ar" dir="rtl"><meta name="viewport" content="width=device-width"><body><select id="leagueFilter" hidden><option value="all">All</option><option value="sd" data-ar="الدوري السوداني" data-en="Sudan Premier League">sd</option></select><div id="kzFollowPanel"></div></body></html>'});
  });
  async function init(){
   await page.goto('https://kz-follow-test.invalid');
   await page.evaluate(()=>{
    const get=key=>JSON.parse(localStorage.getItem(key)||'[]');
    window.getFollowedTeams=()=>get('korazol_followed_teams_v1');
    window.KoraNotifications={teams:()=>get('korazol_notify_teams_v1'),leagues:()=>get('korazol_notify_leagues_v1')};
    window.KoraArabicLabels={team:(name,lang)=>lang==='en'?name:({'Al Hilal Omdurman':'الهلال السوداني','Real Madrid':'ريال مدريد'}[name]||name)};
   });
   await page.addStyleTag({path:path.join(root,'kz-follow-panel.css')});
   await page.addScriptTag({path:path.join(root,'kz-follow-panel.js')});
   const response=page.waitForResponse(r=>r.url().endsWith('/config'));
   await page.addScriptTag({path:path.join(root,'push-client-v5.js')});
   await response;
   if(capabilities)await page.waitForFunction(()=>KoraPush.supportsFollowRules());
   await page.evaluate(()=>KoraFollowPanel.render());
  }
  await page.goto('https://kz-follow-test.invalid');
  await page.evaluate(()=>{
   localStorage.setItem('korazol_followed_teams_v1','["Al Hilal Omdurman","Real Madrid"]');
   localStorage.setItem('korazol_notify_teams_v1','["Real Madrid"]');
   localStorage.setItem('korazol_notify_leagues_v1','["sd"]');
   localStorage.setItem('korazol_push_types_v2','["goal","kickoff","fulltime"]');
  });
  await init();
  await page.getByRole('button',{name:/الهلال السوداني/}).click();
  assert.equal(await page.getByRole('switch',{name:'الأهداف'}).isDisabled(),true);
  assert.equal(await page.evaluate(()=>localStorage.getItem('korazol_notify_teams_v1')),'["Real Madrid"]');
  await page.getByRole('switch',{name:'بدون حرق النتيجة'}).check();
  assert.equal(await page.evaluate(()=>KoraFollowPanel.spoilersHidden()),true);
  assert.match(await page.locator('#kzFollowPanel').innerText(),/إشعارات الخلفية ممكن تذكرها/);
  await page.getByRole('button',{name:'أظهر النتائج مؤقتاً'}).click();
  assert.equal(await page.evaluate(()=>KoraFollowPanel.spoilersHidden()),false);
  assert.equal(await page.evaluate(()=>KoraFollowPanel.noSpoilers()),true);
  assert.equal(await page.evaluate(()=>KoraPush.notifyPreferences().noSpoilers),undefined);
  capabilities=1;
  await init();
  assert.equal(await page.evaluate(()=>KoraFollowPanel.spoilersHidden()),true);
  await page.getByRole('button',{name:/الهلال السوداني/}).click();
  const kickoff=page.getByRole('switch',{name:'بداية المباراة'});
  await kickoff.uncheck();
  assert.equal(await kickoff.isChecked(),false);
  assert.deepEqual(await page.evaluate(()=>KoraPush.notifyPreferences().teamAlerts),[{team:'Al Hilal Omdurman',types:['goal','fulltime']}]);
  assert.deepEqual(await page.evaluate(()=>KoraPush.notifyPreferences().teams),['Al Hilal Omdurman','Real Madrid']);
  assert.equal(await page.evaluate(()=>KoraPush.notifyPreferences().noSpoilers),true);
  await init();
  assert.equal(await kickoff.isChecked(),false);
  await page.getByRole('button',{name:'استخدم الإعدادات العامة'}).click();
  assert.equal(await kickoff.isChecked(),true);
  assert.deepEqual(await page.evaluate(()=>KoraPush.notifyPreferences().teamAlerts),[]);
  await page.getByRole('button',{name:'بطولاتي'}).click();
  assert.equal(await page.getByRole('switch',{name:'الدوري السوداني'}).isChecked(),true);
  await page.getByRole('switch',{name:'الدوري السوداني'}).uncheck();
  assert.deepEqual(await page.evaluate(()=>KoraPush.notifyPreferences().leagues),[]);
  for(const width of [320,360,393]){
    await page.setViewportSize({width,height:720});
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);
  }
  await page.evaluate(()=>{document.documentElement.lang='en';document.documentElement.dir='ltr';document.dispatchEvent(new Event('korazol:language-changed'))});
  assert.equal(await page.getByRole('button',{name:'My teams'}).isVisible(),true);
  assert.deepEqual(errors,[]);
  console.log('PASS: R/L locale, narrow layout, legacy rules, unsupported-server warning, temporary reveal, durable settings and payload.');
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
