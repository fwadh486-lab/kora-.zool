const {test}=require('node:test'),assert=require('node:assert/strict');
require('../match-feed-v2.js');require('../match-pulse-v1.js');require('../match-detail-feed-v2.js');
const {mergeGoalScorers,eventPlayer}=global.KoraDetailFeed;
const match={home:'Real Madrid',away:'Barcelona'};
const goal=(minute,side='home',player='',extra={})=>({type:'Goal',minute,side,player,...extra});
test('fills an unnamed goal for the same team and minute, including stoppage time',()=>{
  const raw=goal(90,'home','Unknown',{extra:3,score:'2 - 1',id:'keep-id'});
  const named={type:'Goal',team:'Real Madrid CF',minute:"90+3'",playerName:'Confirmed Scorer'};
  assert.deepEqual(mergeGoalScorers([raw],[named],match),[{...raw,player:'Confirmed Scorer'}]);
  assert.equal(raw.player,'Unknown');
});
test('preserves already verified names and never creates a goal when timeline is present',()=>{
  const raw=[goal(68,'home','First Source'),{type:'Yellow Card',side:'away',minute:73}];
  assert.deepEqual(mergeGoalScorers(raw,[goal(68,'home','Second Source'),goal(76,'away','Separate Scorer')],match),raw);
});
test('never fills the other side, a different minute, or unknown teams',()=>{
  const raw=[goal(68)];
  const wrong=[goal(68,'away','Wrong Team'),goal(69,'home','Wrong Minute'),goal(68,null,'Wrong Team',{team:'Other'})];
  assert.deepEqual(mergeGoalScorers(raw,wrong,match),raw);
});
test('never fills disallowed goals, conflicting types/scores, or ambiguous same-minute events',()=>{
  for(const props of [{type:'Disallowed Goal'},{description:'Goal ruled out by VAR'},{type:'Own Goal'},{type:'Penalty goal'},{shootout:true},{score:'3 - 0'}]){
    const raw=[goal(68,'home','',{score:'2 - 0'})];
    assert.deepEqual(mergeGoalScorers(raw,[goal(68,'home','Wrong',props)],match),raw);
  }
  const raw=[goal(68)];
  assert.deepEqual(mergeGoalScorers(raw,[goal(68,'home','A'),goal(68,'home','B')],match),raw);
  const duplicate=[goal(68),goal(68,'home','Already Named')];
  assert.deepEqual(mergeGoalScorers(duplicate,[goal(68,'home','A')],match),duplicate);
});
test('when the primary timeline is absent the verified fallback is still used',()=>{
  const fallback=[goal(68,'home','Fallback Player')];
  assert.deepEqual(mergeGoalScorers([],fallback,match),fallback);
  assert.equal(eventPlayer(' — ','Unknown player','  Confirmed  '),'Confirmed');
});

const {reviewTimeline,mergeMatchEvents}=global.KoraDetailFeed;
test('screenshot scenario: two partial goals conflict with halftime but cannot change 1–4 final',()=>{
 const partial={...match,phase:'finished',status:'FT',score:'1 - 4',halfTime:{home:0,away:2},events:[
   goal(76,'away','',{score:'0 - 1'}),goal(76,'home','',{score:'1 - 1'})
 ]};
 const out=reviewTimeline(partial);
 assert.equal(out.total,5);assert.equal(out.reported,2);assert.equal(out.half,null);assert.equal(out.conflict,true);
 assert.equal(partial.score,'1 - 4');assert.equal(out.rows.length,2);
});
test('consistent first-half score remains available as a past milestone, even with partial timeline',()=>{
 const m={...match,phase:'finished',status:'FT',score:'3 - 1',halfTime:{home:1,away:1},events:[
   goal(40,'away','First',{score:'1 - 1'}),goal(90,'home','Last',{score:'3 - 1',extra:5}),
   goal(65,'home','Uncounted',{type:'Disallowed Goal'})
 ]};
 const out=reviewTimeline(m);
 assert.deepEqual(out.half,{home:1,away:1});assert.equal(out.conflict,false);assert.equal(out.complete,false);assert.equal(out.reported,2);
});
test('contradictory halftime is excluded when full timed goals prove a different halftime score',()=>{
 const goals=[goal(30,'home','First'),goal(65,'home','Second')];
 const m={...match,phase:'finished',status:'FT',score:'2 - 0',halfTime:{home:2,away:0},events:goals};
 assert.equal(reviewTimeline(m).half,null);
 for(const status of ['PEN','PENALTY_SHOOTOUT','Shootout','Awarded'])assert.equal(reviewTimeline({...m,status,score:'4 - 3'}).total,null);
});
test('complete alternative replaces only incomplete goal rows when verified scores and sides agree',()=>{
 const card={type:'Yellow Card',side:'away',minute:20,player:'Card'};
 const old=[goal(40,'home',''),card],fresh=[goal(40,'home','First'),goal(58,'away','Second'),goal(80,'home','Third')];
 const m={...match,phase:'finished',status:'FT',score:'2 - 1'};
 assert.deepEqual(mergeMatchEvents(old,fresh,m,'2 - 1'),[card,...fresh]);
 assert.deepEqual(mergeMatchEvents(old,fresh,m,'2 - 2'),[fresh[0],card]);
 const wrong=[fresh[0],{...fresh[1],side:'home'},fresh[2]];
 assert.equal(mergeMatchEvents(old,wrong,m,'2 - 1').length,2);
 assert.equal(mergeMatchEvents(old,[...fresh.slice(0,2),goal(null,'home','Unknown time')],m,'2 - 1').length,2);
});
