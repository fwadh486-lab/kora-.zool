import test from 'node:test';
import assert from 'node:assert/strict';
import {parseExpandedIncidents,fullConfirmedXIs,inReminderWindow,scanUpcomingDates,newExpandedIncidents,makeExpandedEvent,expandedPendingCurrent} from './expanded-alerts.mjs';
import {preferenceAllows,notificationFor} from './events.mjs';
import {nativeMessage} from './fcm.mjs';

const now=Date.parse('2026-12-19T23:19:00Z');
const base={id:'ss:valid123',slug:'bayern-arsenal',date:'2026-12-20T00:04:00Z',confirmedScheduled:true,
  home:'Bayern Munich',away:'Arsenal',source:'SportScore',status:'NS',league:'cl'};
const sub={type:'Substitution',time:66,side:'away',is_sub:true,player_in:'Incoming One',player_out:'Outgoing Two'};
const cancel={type:'Goal disallowed',time:67,side:'home',player:'Scorer Six'};
const penalty={type:'Penalty awarded',time:68,side:'home'};
const app='https://fwadh486-lab.github.io/kora-.zool/';
const preferences={allLive:false,teams:['Arsenal'],matches:[],types:['goal']};

test('source events require explicit decision/award and a complete valid pair of substitute players',()=>{
  const match={incidents:[sub,sub,cancel,penalty,{type:'VAR',side:'home',time:34,player:'A'},
    {type:'Penalty',side:'home',time:25},{type:'Penalty goal',side:'home',time:40,is_goal:true},
    {...cancel,is_goal:true},{...sub,player_out:''},{...sub,player_out:sub.player_in},
    {...sub,is_sub:false},{...sub,side:'other'},{...sub,time:'abc'}]};
  const rows=parseExpandedIncidents(match);
  assert.deepEqual(rows.map(e=>e.type),['substitution','var-cancelled','penalty']);
  assert.equal(rows[0].playerIn,'Incoming One');
  assert.equal(rows[0].playerOut,'Outgoing Two');
  assert.equal(rows[0].side,'away');
  assert.equal(rows[1].who,'Scorer Six');
  assert.equal(rows[2].who,'');
  assert.equal(parseExpandedIncidents({}),null);
});
test('verified pre-match lineups require 11 unique starters on each side',()=>{
  const XI=prefix=>Array.from({length:11},(_,i)=>({name:prefix+' '+i}));
  const confirmed={confirmed:true,home_xi:XI('Home'),away_xi:XI('Away')};
  assert.equal(fullConfirmedXIs({lineups:confirmed}),true);
  assert.equal(fullConfirmedXIs({lineups:{...confirmed,confirmed:false}}),false);
  assert.equal(fullConfirmedXIs({lineups:{...confirmed,home_xi:XI('Home').slice(1)}}),false);
  assert.equal(fullConfirmedXIs({lineups:{...confirmed,away_xi:Array(11).fill({name:'Player'})}}),false);
});
test('reminder includes 45 minutes, handles UTC midnight, and rejects late, delayed, live or old kickoff',async()=>{
  assert.deepEqual(scanUpcomingDates(now,45),['2026-12-19','2026-12-20']);
  assert.deepEqual(scanUpcomingDates(now,0),['2026-12-19']);
  assert.equal(inReminderWindow(base,now),true);
  assert.equal(inReminderWindow(base,now-1),false);
  assert.equal(inReminderWindow(base,now+5*60000),true);
  assert.equal(inReminderWindow(base,now+6*60000),false);
  assert.equal(inReminderWindow({...base,confirmedScheduled:false},now),false);
  assert.equal(inReminderWindow({...base,status:'1H'},now),false);
  const e=await makeExpandedEvent(base,'kickoff-45',String(Date.parse(base.date)));
  assert.equal(expandedPendingCurrent(e,base,now+6*60000),false);
  assert.equal(expandedPendingCurrent(e,{...base,date:'2026-12-20T00:05:00Z'},now+60000),false);
});
test('initial/stale baseline never replays historical incidents and next fresh snapshot only publishes new near-clock events',()=>{
  const items=parseExpandedIncidents({incidents:[sub,cancel]});
  const current={...base,status:'2H',minute:68,expandedIncidents:items};
  assert.deepEqual(newExpandedIncidents(null,current,now),[]);
  assert.deepEqual(newExpandedIncidents({expandedIncidents:[items[0]],expandedDetailUpdated:now-11*60000},current,now),[]);
  const previous={expandedIncidents:[items[0]],expandedDetailUpdated:now-60000};
  assert.deepEqual(newExpandedIncidents(previous,current,now),[items[1]]);
  assert.deepEqual(newExpandedIncidents(previous,{...current,minute:75},now),[]);
  assert.deepEqual(newExpandedIncidents(previous,{...current,minute:null},now),[]);
});
test('explicit opt-ins, stable exact fixture tags, bilingual details, Firebase contract, no-spoiler payloads',async()=>{
  const types=['var-cancelled','penalty','substitution','kickoff-45','lineup'];
  const incidents=parseExpandedIncidents({incidents:[sub,cancel,penalty]});
  const tokens=new Set();
  for(const t of types) {
    const inc=incidents.find(e=>e.type===t),key=inc?.key||'same';
    const event=await makeExpandedEvent(base,t,key,inc);
    const same=await makeExpandedEvent(base,t,key,inc);
    assert.equal(event.id,same.id);
    assert.equal(preferenceAllows(preferences,event),false);
    assert.equal(preferenceAllows({...preferences,types:[t]},event),true);
    assert.equal(preferenceAllows({...preferences,teams:['Newcastle'],types:[t]},event),false);
    const visible=notificationFor(event,'en',app);
    assert.match(visible.tag,new RegExp('^korazol-ss:valid123:'+t+':[a-f0-9]{24}$'));
    assert.equal(new URL(visible.url).searchParams.get('id'),base.id);
    assert.equal(new URL(visible.url).searchParams.get('date'),'2026-12-20');
    assert.equal(visible.type,t);
    assert.equal(nativeMessage('fixture-token',visible,true).message.data.type,t);
    assert.equal(nativeMessage('fixture-token',visible,true).message.data.tag,visible.tag);
    if(t==='substitution') {
      assert.match(visible.body,/Arsenal · In: Incoming One · Out: Outgoing Two/);
      const ar=notificationFor(event,'ar',app);
      assert.match(ar.title,/^تبديل/);assert.match(ar.body,/داخل: .*خارج: /);
    }
    const hidden=notificationFor(event,'ar',app,true);
    assert.equal(hidden.type,'general');
    assert.equal(hidden.tag,'korazol-hidden-'+base.id);
    assert.equal(hidden.image,'');
    assert.doesNotMatch(hidden.title+' '+hidden.body,/45|٤٥|تبديل|التشكيلة|جزاء|ملغى|Scorer|Incoming/);
    tokens.add(visible.tag);
  }
  assert.equal(tokens.size,types.length);
});
