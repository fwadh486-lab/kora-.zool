'use strict';
const test=require('node:test'),assert=require('node:assert/strict');
require('../match-feed-v2.js');
const F=global.KoraMatchFeed;
const now=new Date('2026-12-10T21:24:00Z'), seen=+now-15000;
const live={id:'cl:1',home:'Real Madrid',away:'Barcelona',league:'es',date:'2026-12-10T20:30:00Z',score:'2 - 1',status:'2H',phase:'live',live:true};
const upcoming={...live,id:'cl:2',home:'Athletic',away:'Osasuna',date:'2026-12-11T18:00:00Z',phase:'upcoming',live:false};
const finish={...live,phase:'finished',live:false,status:'FT'};
test('live home feed uses fresh status and excludes stale, future, and invalid kickoff data',()=>{
  const stale={...live,id:'cl:stale',home:'Test stale',liveSeenAt:+now-9*60000};
  const old={...live,id:'cl:old',home:'Test old',date:'2026-12-10T08:00:00Z',liveSeenAt:seen};
  const future={...live,id:'cl:future',home:'Test future',date:'2026-12-11T12:00:00Z',liveSeenAt:seen};
  const invalid={...live,id:'cl:invalid',home:'Test invalid',date:'unknown',liveSeenAt:seen};
  const unconfirmed={...live,id:'cl:unconfirmed',home:'Unconfirmed'};
  assert.deepEqual(F.liveNow([stale,old,future,invalid,unconfirmed,...F.noteLiveObservation([live,upcoming],seen)],now).map(x=>x.id),['cl:1']);
  assert.equal(live.liveSeenAt,undefined);
});
test('merge deduplicates cross-provider matches and retains the freshest observation',()=>{
  const base=F.noteLiveObservation([live],seen);
  const other=F.noteLiveObservation([{...live,id:'ss:alternate'}],seen-1000);
  const combined=F.mergeMatches(base,other);
  assert.equal(F.liveNow(combined,now).length,1);
  assert.equal(combined[0].liveSeenAt,seen);
  assert.deepEqual(F.scorePair(combined[0].score),{home:2,away:1});
});
test('finished selection supersedes live and does not enter upcoming groups',()=>{
  const all=F.mergeMatches(F.noteLiveObservation([live,upcoming],seen),[finish]);
  assert.equal(F.liveNow(all,now).length,0);
  assert.deepEqual(F.upcomingByDay(all,now).flatMap(([,fixtures])=>fixtures.map(m=>m.id)),[upcoming.id]);
});
test('Sudan section includes verified club and national names, not Saudi namesakes',()=>{
  assert.ok(F.isSudanMatch({league:'sd',home:'Al Hilal',away:'Other'}));
  assert.ok(F.isSudanMatch({league:'cafcl',home:'Al Hilal Omdurman',away:'Other'}));
  assert.ok(F.isSudanMatch({league:'friendly',home:'مصر',awayArabic:'منتخب السودان'}));
  assert.equal(F.isSudanMatch({league:'sa',home:'Al Hilal',away:'Al Nasr'}),false);
  assert.equal(F.isSudanMatch({league:'friendly',home:'South Sudan'}),false);
});

test('vertical home archive keeps only scored finals in old-to-new local dates',()=>{
  const prior=global.KoraMatchFeed.priorResultsByDay;
  const now=new Date(2026,11,10,21,0);
  const stamp=d=>new Date(2026,11,d,16,0).toISOString();
  const m=(id,day,phase,score)=>({id,date:stamp(day),phase,score,league:'cl',home:'Home '+id,away:'Away '+id});
  const latest=m('today',10,'finished','2 - 1'),yesterday=m('yesterday',9,'finished','3 - 2'),older=m('older',7,'finished','0 - 0');
  const noise=[m('live',10,'live','2 - 1'),m('future',11,'upcoming','—'),m('missing',8,'finished','—'),m('too-old',3,'finished','1 - 0')];
  assert.deepEqual(prior([latest,...noise,yesterday,older,latest],now).map(([day,items])=>[day,items.map(m=>m.id)]),[['2026-12-07',['older']],['2026-12-09',['yesterday']],['2026-12-10',['today']]]);
});
