const {test}=require('node:test'),assert=require('node:assert/strict');
require('../match-pulse-v1.js');require('../match-detail-feed-v2.js');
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
