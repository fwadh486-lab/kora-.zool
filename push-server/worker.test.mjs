import test from 'node:test';
import assert from 'node:assert/strict';
import {DatabaseSync} from 'node:sqlite';
import {readFileSync} from 'node:fs';
import {createECDH,randomBytes,randomUUID} from 'node:crypto';
import worker from './worker.mjs';

function makeDb(){
  const db=new DatabaseSync(':memory:');
  db.exec(readFileSync(new URL('./schema.sql',import.meta.url),'utf8'));
  const wrap=(sql,args=[])=>({
    bind:(...values)=>wrap(sql,values),
    first:async()=>db.prepare(sql).get(...args)||null,
    all:async()=>({results:db.prepare(sql).all(...args)}),
    run:async()=>({meta:db.prepare(sql).run(...args)})
  });
  return {prepare:sql=>wrap(sql),batch:async stmts=>{db.exec('BEGIN');try{const results=[];for(const s of stmts)results.push(await s.run());db.exec('COMMIT');return results}catch(e){db.exec('ROLLBACK');throw e}}};
}
test('dashboard-only Worker creates one stable signing key without exposing its private key',async()=>{
  const env={DB:makeDb()};
  const config=()=>worker.fetch(new Request('https://push.example.org/config',{headers:{origin:'https://fwadh486-lab.github.io'}}),env);
  const results=await Promise.all([config(),config()]);
  const [a,b]=await Promise.all(results.map(r=>r.json()));
  assert.equal(a.enabled,true);assert.equal(a.publicKey.length,87);assert.equal(a.publicKey,b.publicKey);
  assert.deepEqual(Object.keys(a).sort(),['enabled','followRulesVersion','liveEnabled','nativeEnabled','publicKey']);
  assert.equal(a.nativeEnabled,false);
  const row=await env.DB.prepare('SELECT public_key,private_key FROM push_keys WHERE id=1').first();
  assert.equal(row.public_key,a.publicKey);assert.equal(row.private_key.length,43);
  assert.notEqual(row.private_key,a.publicKey);
});
test('register, authorized test, delayed encrypted push, live events and opt-out',async()=>{
  const vapid=createECDH('prime256v1');vapid.generateKeys();
  const device=createECDH('prime256v1');device.generateKeys();
  const env={DB:makeDb(),APP_ORIGIN:'https://fwadh486-lab.github.io',APP_URL:'https://fwadh486-lab.github.io/kora-.zool/',VAPID_SUBJECT:'mailto:admin@example.org',VAPID_PUBLIC_KEY:vapid.getPublicKey().toString('base64url'),VAPID_PRIVATE_KEY:vapid.getPrivateKey().toString('base64url')};
  const subscription={endpoint:'https://fcm.googleapis.com/fcm/send/test-device',expirationTime:null,keys:{p256dh:device.getPublicKey().toString('base64url'),auth:randomBytes(16).toString('base64url')}};
  const token=randomUUID()+randomUUID(),payload={token,subscription,preferences:{teams:['Bayern'],matches:[],types:['kickoff','goal','fulltime','yellow','halftime'],language:'ar'}};
  const request=async(path,data,origin=env.APP_ORIGIN)=>worker.fetch(new Request('https://push.example.org'+path,{method:data?'POST':'GET',headers:{origin,'content-type':'application/json'},body:data?JSON.stringify(data):undefined}),env);
  const config=await request('/config');assert.equal(config.status,200);assert.equal((await config.json()).enabled,true);
  assert.equal((await request('/config',null,'https://bad.example')).status,403);
  assert.equal((await request('/subscribe',{...payload,subscription:{...subscription,endpoint:'https://127.0.0.1/'}})).status,400);
  assert.equal((await request('/subscribe',payload)).status,200);
  assert.equal((await request('/subscribe',{...payload,token:randomUUID()+randomUUID()})).status,409);
  assert.equal((await request('/test',payload)).status,202);
  assert.equal((await request('/test',payload)).status,429);
  assert.equal((await (await request('/test-status',payload)).json()).state,'pending');
  assert.equal((await request('/test-status',{...payload,token:randomUUID()+randomUUID()})).status,409);
  const sends=[];let fixtureStatus='NS',score=0,cards=[];
  const realFetch=globalThis.fetch;
  globalThis.fetch=async(url,options)=>{
    if(String(url).startsWith('https://fcm.googleapis.com/')){
      assert.equal(options.redirect,'manual','Cloudflare Workers must not use unsupported redirect error mode or follow redirects');
      sends.push({headers:new Headers(options.headers),length:options.body.byteLength});
      return new Response(null,{status:201});
    }
    if(String(url).startsWith('https://v3.football.api-sports.io/')){
      assert.equal(options.headers['x-apisports-key'],'test-only-key');
      return Response.json({errors:[],response:[{fixture:{id:123,date:new Date().toISOString(),status:{short:fixtureStatus,elapsed:fixtureStatus==='FT'?90:15}},teams:{home:{name:'Bayern Munich'},away:{name:'FC Köln'}},goals:{home:score,away:0},league:{id:78},...(new URL(url).searchParams.has('live')?{events:cards}:{})}]});
    }
    throw Error('Unexpected outbound request');
  };
  async function tick(now){let pending;worker.scheduled({scheduledTime:now},env,{waitUntil:p=>{pending=p}});await pending}
  try{
    const now=Date.now();
    await tick(now+70000);
    assert.equal(sends.length,1);
    assert.equal(sends[0].headers.get('content-encoding'),'aes128gcm');
    assert.equal(sends[0].headers.get('urgency'),'high');
    assert.match(sends[0].headers.get('authorization'),/^vapid /);
    assert.equal(sends[0].length,4096);
    assert.deepEqual((await (await request('/test-status',payload)).json()).state,'accepted');
    await tick(now+130000);assert.equal(sends.length,1);
    env.API_FOOTBALL_KEY='test-only-key';
    await tick(now+190000);assert.equal(sends.length,1);
    fixtureStatus='1H';await tick(now+250000);assert.equal(sends.length,2);
    score=1;await tick(now+310000);assert.equal(sends.length,3);
    await tick(now+370000);assert.equal(sends.length,3);
    cards=[{type:'Card',detail:'Yellow Card',time:{elapsed:22},team:{id:9,name:'Bayern Munich'},player:{id:8,name:'Player One'}}];
    await tick(now+430000);assert.equal(sends.length,4);
    await tick(now+490000);assert.equal(sends.length,4);
    fixtureStatus='HT';await tick(now+550000);assert.equal(sends.length,5);
    fixtureStatus='2H';await tick(now+610000);assert.equal(sends.length,6);
    fixtureStatus='FT';await tick(now+670000);assert.equal(sends.length,7);
    assert.equal((await request('/unsubscribe',payload)).status,200);
    assert.equal((await request('/test',payload)).status,404);
  }finally{globalThis.fetch=realFetch}
});
test('provider rejection is reported without falsely claiming delivery',async()=>{
  const env={DB:makeDb()};
  const device=createECDH('prime256v1');device.generateKeys();
  const sub={endpoint:'https://fcm.googleapis.com/fcm/send/rejected-test',keys:{p256dh:device.getPublicKey().toString('base64url'),auth:randomBytes(16).toString('base64url')}};
  const payload={token:randomUUID()+randomUUID(),subscription:sub,preferences:{types:[]}};
  const request=path=>worker.fetch(new Request('https://push.example.org'+path,{method:'POST',headers:{origin:'https://fwadh486-lab.github.io','content-type':'application/json'},body:JSON.stringify(payload)}),env);
  const realFetch=globalThis.fetch;
  try{
    globalThis.fetch=async()=>new Response(null,{status:403});
    assert.equal((await request('/subscribe')).status,200);
    assert.equal((await request('/test')).status,202);
    let pending;worker.scheduled({scheduledTime:Date.now()+70000},env,{waitUntil:p=>{pending=p}});await pending;
    const status=await (await request('/test-status')).json();
    assert.equal(status.state,'rejected');assert.equal(status.providerStatus,403);
  }finally{globalThis.fetch=realFetch}
});
test('free SportScore worker monitors actual match shape and sends later yellow card only once',async()=>{
  const env={DB:makeDb(),SPORTSCORE_ENABLED:'true'};
  const device=createECDH('prime256v1');device.generateKeys();
  const sub={endpoint:'https://fcm.googleapis.com/fcm/send/free-provider-test',keys:{p256dh:device.getPublicKey().toString('base64url'),auth:randomBytes(16).toString('base64url')}};
  const payload={token:randomUUID()+randomUUID(),subscription:sub,preferences:{teams:[],matches:[],leagues:['sa'],allLive:false,types:['yellow','kickoff','goal','fulltime']}};
  const request=(path,data)=>worker.fetch(new Request('https://push.example.org'+path,{method:data?'POST':'GET',headers:{origin:'https://fwadh486-lab.github.io','content-type':'application/json'},body:data?JSON.stringify(data):undefined}),env);
  assert.equal((await request('/subscribe',payload)).status,200);
  const original=globalThis.fetch;const now=Date.now();let incidents=[],sends=0;
  const match={home:'Al Ahli SC',away:'Al Nassr',home_score:'1',away_score:'1',status:'live',status_text:'2nd half',time:new Date(now-65*60000).toISOString(),competition:'Saudi Professional League',url:'/football/match/al-nassr-fc-vs-al-ahli-sfc/pxwrxlhy4w35ryk/'};
  globalThis.fetch=async url=>{
    const u=new URL(url);
    if(u.hostname==='fcm.googleapis.com'){sends++;return new Response(null,{status:201})}
    if(u.pathname==='/api/v1/fixtures/')return Response.json({sport:'football',matches:u.searchParams.get('status')==='live'?[match]:[]});
    if(u.pathname==='/api/widget/match/')return Response.json({sport:'football',match:{...match,incidents,live_minute:'65'}});
    throw Error('unexpected endpoint');
  };
  async function tick(time){let pending;worker.scheduled({scheduledTime:time},env,{waitUntil:p=>{pending=p}});await pending}
  try{
    await tick(now+60000);assert.equal(sends,0);
    const config=await (await request('/config')).json();assert.equal(config.liveEnabled,true);assert.equal(config.liveCount,1);assert.equal(config.liveDetailCount,1);
    incidents.push({time:66,type:'Yellow card',type_id:3,is_card:true,side:'away',player:'Player One'});
    await tick(now+120000);assert.equal(sends,1);
    await tick(now+180000);assert.equal(sends,1);
    const stored=await env.DB.prepare('SELECT event_json FROM events').first();assert.equal(JSON.parse(stored.event_json).card.player,'Player One');
  }finally{globalThis.fetch=original}
});

test('follow capabilities are explicit and store only scoped, valid per-team overrides',async()=>{
  const env={DB:makeDb()};
  const device=createECDH('prime256v1');device.generateKeys();
  const sub={endpoint:'https://fcm.googleapis.com/fcm/send/scoped-test',keys:{p256dh:device.getPublicKey().toString('base64url'),auth:randomBytes(16).toString('base64url')}};
  const payload={token:randomUUID()+randomUUID(),subscription:sub,preferences:{teams:['Bayern Munich','Arsenal'],matches:[],leagues:['de'],types:['goal','fulltime'],noSpoilers:true,teamAlerts:[{team:'Bayern',types:['goal','red','goal','invalid']},{team:'Bayern Munich',types:['fulltime']},{team:'Arsenal',types:[]},{team:'Barcelona',types:['fulltime']}]}};
  const request=(path,data)=>worker.fetch(new Request('https://push.example.org'+path,{method:data?'POST':'GET',headers:{origin:'https://fwadh486-lab.github.io','content-type':'application/json'},body:data?JSON.stringify(data):undefined}),env);
  assert.equal((await (await request('/config')).json()).followRulesVersion,1);
  assert.equal((await request('/subscribe',payload)).status,200);
  const stored=JSON.parse((await env.DB.prepare('SELECT preferences FROM devices').first()).preferences);
  assert.deepEqual(stored.teamAlerts,[{team:'Bayern',types:['goal']},{team:'Arsenal',types:[]}]);
  assert.equal(stored.noSpoilers,true);
  assert.deepEqual(stored.types,['goal','fulltime']);
  await request('/subscribe',{...payload,preferences:{teams:['Bayern Munich'],types:['goal']}});
  const legacy=JSON.parse((await env.DB.prepare('SELECT preferences FROM devices').first()).preferences);
  assert.deepEqual(legacy.teamAlerts,[{team:'Bayern',types:['goal']}]);
  assert.equal(legacy.noSpoilers,true);
  await request('/subscribe',{...payload,preferences:{teams:['Bayern Munich'],types:['goal'],teamAlerts:[],noSpoilers:false}});
  const cleared=JSON.parse((await env.DB.prepare('SELECT preferences FROM devices').first()).preferences);
  assert.deepEqual(cleared.teamAlerts,[]);
  assert.equal(cleared.noSpoilers,false);
});

test('goal alerts wait briefly for the exact scorer, then deliver once and suppress corrected pending goals',async()=>{
  const env={DB:makeDb(),SPORTSCORE_ENABLED:'true',PUSH_TIMING_ENABLED:'true'};
  const device=createECDH('prime256v1');device.generateKeys();
  const sub={endpoint:'https://fcm.googleapis.com/fcm/send/fast-goal-test',keys:{p256dh:device.getPublicKey().toString('base64url'),auth:randomBytes(16).toString('base64url')}};
  const request=(payload)=>worker.fetch(new Request('https://push.example.org/subscribe',{method:'POST',headers:{origin:'https://fwadh486-lab.github.io','content-type':'application/json'},body:JSON.stringify(payload)}),env);
  assert.equal((await request({token:randomUUID()+randomUUID(),subscription:sub,preferences:{teams:['Bayern Munich'],types:['goal'],language:'ar'}})).status,200);
  const now=Date.now();let sampleTime=now;
  const match={home:'Bayern Munich',away:'Arsenal',home_score:0,away_score:0,status:'live',status_text:'2nd half',time:new Date(now-65*60000).toISOString(),competition:'UEFA Champions League',url:'/football/match/bayern-arsenal/fastgoal1/'};
  let incidents=[],sends=0,lookups=0,failNext=false;
  const original=globalThis.fetch, originalInfo=console.info, traces=[];
  console.info=line=>{if(typeof line==='string'&&line.startsWith('{'))traces.push(JSON.parse(line));};
  globalThis.fetch=async url=>{
    const u=new URL(url);
    if(u.hostname==='fcm.googleapis.com'){
      sends++;if(failNext){failNext=false;return new Response(null,{status:503})}
      return new Response(null,{status:201});
    }
    if(u.pathname==='/api/v1/fixtures/')return Response.json({sport:'football',matches:u.searchParams.get('status')==='live'?[match]:[]});
    if(u.pathname==='/api/widget/match/'){
      return Response.json({sport:'football',match:{...match,incidents,live_minute:70},updated:new Date(sampleTime).toISOString()});
    }
    lookups++;throw Error('unexpected enrichment request');
  };
  function tick(time){sampleTime=time;let pending;worker.scheduled({scheduledTime:time},env,{waitUntil:p=>{pending=p}});return pending}
  try{
    await tick(now+60000);assert.equal(sends,0,'first observation is baseline only');
    match.home_score=1;
    await tick(now+120000);assert.equal(sends,0,'unnamed goal waits one poll');
    incidents=[{time:70,is_goal:true,side:'home',player:'Player One',home_score:1,away_score:0}];
    await tick(now+180000);assert.equal(sends,1,'exact scorer is delivered once');
    match.home_score=2;failNext=true;
    incidents.push({time:70,is_goal:true,side:'home',player:'Player Two',home_score:2,away_score:0});
    await tick(now+240000);assert.equal(sends,2,'transient failure is not retried twice in one poll');
    match.home_score=1;
    await tick(now+300000);assert.equal(sends,2,'dropped score must not be sent as a pending goal');
    match.away_score=1;
    incidents.push({time:70,is_goal:true,side:'away',player:'Player Three',home_score:1,away_score:1});
    await tick(now+360000);assert.equal(sends,3,'other side can still score normally');
    assert.equal(lookups,1,'allow one bounded exact source lookup when scorer is missing');
      assert.ok(traces.some(x=>x.stage==='goal_observed'&&x.fixture==='ss:fastgoal1'));
    assert.ok(traces.some(x=>x.stage==='scorer_wait'));
    assert.ok(traces.some(x=>x.stage==='push_response'&&x.status===201&&x.scorer&&x.queuedMs===60000));
    assert.ok(traces.some(x=>x.stage==='push_response'&&x.status===503));
    assert.ok(!JSON.stringify(traces).includes(sub.endpoint));
  }finally{globalThis.fetch=original;console.info=originalInfo}
});

test('staged expanded reminder and lineup run only for opted-in devices, once, across UTC midnight',async()=>{
  const env={DB:makeDb(),SPORTSCORE_ENABLED:'true'};
  const request=(path,data)=>worker.fetch(new Request('https://push.example.org'+path,{method:data?'POST':'GET',
    headers:{origin:'https://fwadh486-lab.github.io','content-type':'application/json'},body:data?JSON.stringify(data):undefined}),env);
  const sub=async(id,teams,types)=>{
    const device=createECDH('prime256v1');device.generateKeys();
    const data={token:randomUUID()+randomUUID(),subscription:{endpoint:'https://fcm.googleapis.com/fcm/send/'+id,
      keys:{p256dh:device.getPublicKey().toString('base64url'),auth:randomBytes(16).toString('base64url')}},preferences:{teams,types}};
    assert.equal((await request('/subscribe',data)).status,200);
  };
  await sub('expanded-enabled',['Arsenal'],['kickoff-45','lineup']);
  await sub('old-goal-device',['Arsenal'],['goal']);
  await sub('other-team',['Newcastle'],['kickoff-45','lineup']);
  assert.equal((await (await request('/config')).json()).expandedAlertTypesVersion,undefined);
  const midnight=new Date();
  midnight.setUTCDate(midnight.getUTCDate()+1);
  midnight.setUTCHours(0,0,0,0);
  const kickoff=+midnight+5*60000;
  let clock=kickoff-50*60000,confirmed=false;
  const sends=[],lookups=[];
  const raw={home:'Arsenal',away:'Fulham',home_score:null,away_score:null,status:'upcoming',
    status_text:'Not started',time:new Date(kickoff).toISOString(),competition:'English Premier League',
    url:'/football/match/arsenal-fulham/expanded0001/'};
  const xi=side=>Array.from({length:11},(_,i)=>({name:side+' '+(i+1)}));
  const original=globalThis.fetch;
  globalThis.fetch=async url=>{
    const u=new URL(url);
    if(u.hostname==='fcm.googleapis.com'){sends.push(u.pathname);return new Response(null,{status:201})}
    lookups.push(u);
    if(u.pathname==='/api/v1/fixtures/')return Response.json({sport:'football',matches:u.searchParams.get('status')==='upcoming'&&
      u.searchParams.get('date')===midnight.toISOString().slice(0,10)?[raw]:[]});
    if(u.pathname==='/api/widget/match/')return Response.json({updated:new Date(clock).toISOString(),
      match:{...raw,incidents:[],lineups:{confirmed,home_xi:xi('Main'),away_xi:xi('Away')}}});
    throw Error('unexpected endpoint');
  };
  async function tick(at){clock=at;let pending;worker.scheduled({scheduledTime:clock},env,{waitUntil:p=>{pending=p}});await pending;}
  try{
    await tick(kickoff-50*60000);assert.equal(sends.length,0);
    env.EXPANDED_ALERTS_ENABLED='true';
    assert.equal((await (await request('/config')).json()).expandedAlertTypesVersion,1);
    lookups.length=0;
    await tick(kickoff-45*60000);
    assert.ok(lookups.some(u=>u.searchParams.get('status')==='upcoming'&&u.searchParams.get('date')===midnight.toISOString().slice(0,10)));
    assert.ok(lookups.length<=7,'pre-match expansion stays in request budget');
    assert.deepEqual(sends,['/fcm/send/expanded-enabled']);
    confirmed=true;
    await tick(kickoff-40*60000);
    assert.deepEqual(sends,['/fcm/send/expanded-enabled','/fcm/send/expanded-enabled']);
    await tick(kickoff-35*60000);
    assert.equal(sends.length,2);
    const result=await env.DB.prepare('SELECT event_json FROM events ORDER BY created').all();
    assert.deepEqual(result.results.map(r=>JSON.parse(r.event_json).type),['kickoff-45','lineup']);
  }finally{globalThis.fetch=original}
});

test('expanded incidents from verified live detail use matching fixture, dedupe and never infer VAR or a penalty from score changes',async()=>{
  const env={DB:makeDb(),SPORTSCORE_ENABLED:'true',EXPANDED_ALERTS_ENABLED:'true'};
  const device=createECDH('prime256v1');device.generateKeys();
  const sub={token:randomUUID()+randomUUID(),subscription:{endpoint:'https://fcm.googleapis.com/fcm/send/typed-live',
    keys:{p256dh:device.getPublicKey().toString('base64url'),auth:randomBytes(16).toString('base64url')}},
    preferences:{teams:['Arsenal'],types:['var-cancelled','penalty','substitution']}};
  const request=()=>worker.fetch(new Request('https://push.example.org/subscribe',{method:'POST',
    headers:{origin:'https://fwadh486-lab.github.io','content-type':'application/json'},body:JSON.stringify(sub)}),env);
  assert.equal((await request()).status,200);
  let clock=Date.now();
  const start=clock;
  let incidents=[],sends=0;
  const raw={home:'Arsenal',away:'Fulham',home_score:1,away_score:0,status:'live',status_text:'2nd half',
    live_minute:65,time:new Date(clock-65*60000).toISOString(),competition:'English Premier League',
    url:'/football/match/arsenal-fulham/expandedlive/'};
  const original=globalThis.fetch;
  globalThis.fetch=async url=>{
    const u=new URL(url);
    if(u.hostname==='fcm.googleapis.com'){sends++;return new Response(null,{status:201})}
    if(u.pathname==='/api/v1/fixtures/')return Response.json({sport:'football',matches:u.searchParams.get('status')==='live'?[raw]:[]});
    if(u.pathname==='/api/widget/match/')return Response.json({updated:new Date(clock).toISOString(),match:{...raw,incidents}});
    throw Error('unexpected endpoint');
  };
  async function tick(at){clock=at;let pending;worker.scheduled({scheduledTime:clock},env,{waitUntil:p=>{pending=p}});await pending;}
  try{
    incidents=[{type:'Substitution',side:'home',is_sub:true,player_in:'Past Player',player_out:'Other Player',time:50}];
    await tick(start+60000);assert.equal(sends,0);
    raw.home_score=0;
    incidents.push({type:'VAR',side:'home',player:'Player',time:65});
    await tick(start+120000);assert.equal(sends,0);
    raw.live_minute=67;
    incidents.push({type:'Substitution',side:'away',is_sub:true,player_in:'New Player',player_out:'Old Player',time:67},
      {type:'Goal disallowed',side:'home',player:'Player',time:67},
      {type:'Penalty awarded',side:'away',time:67});
    await tick(start+180000);assert.equal(sends,3);
    await tick(start+240000);assert.equal(sends,3);
    const events=(await env.DB.prepare('SELECT event_json FROM events').all()).results.map(r=>JSON.parse(r.event_json));
    assert.deepEqual(events.map(e=>e.type).sort(),['penalty','substitution','var-cancelled']);
    assert.equal(events.find(e=>e.type==='substitution').incident.playerOut,'Old Player');
  }finally{globalThis.fetch=original}
});
