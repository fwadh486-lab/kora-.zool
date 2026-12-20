import test from 'node:test';
import assert from 'node:assert/strict';
import {exactEspnFixture,parseEspnSupport} from './var-espn.mjs';
import {parseExpandedIncidents,newExpandedIncidents,makeExpandedEvent} from './expanded-alerts.mjs';
import {notificationFor} from './events.mjs';

const home='Nottingham Forest',away='Everton',date='2026-12-20T14:00:00Z',id='401879198';
const match={id:'ss:l5ergph4j6dor8k',league:'en',home,away,date,status:'1H',minute:19,slug:'everton-vs-nottingham-forest',homeScore:0,awayScore:0};
const c={id,date,competitors:[{id:'393',homeAway:'home',team:{displayName:home}},{id:'368',homeAway:'away',team:{displayName:away}}]};
const row=(type,text)=>({text,play:{type:{type},text,team:{displayName:home},clock:{displayValue:"18'"},wallclock:'2026-12-20T14:17:29Z',
  participants:[{athlete:{displayName:'Dan Ndoye'}}]}});
const over=row('deleted-after-review','GOAL OVERTURNED BY VAR: Dan Ndoye (Nottingham Forest) scores but the goal is ruled out after a VAR review.');
const decision=row('var---referee-decision-cancelled','VAR Decision: No Goal Nottingham Forest 0-0 Everton.');
const review=row('start-delay','Delay in match (Nottingham Forest). VAR checking.');
const wrap=(rows,events=[])=>({header:{id,competitions:[c]},commentary:rows,keyEvents:events});
const now=Date.parse('2026-12-20T14:18:20Z');

test('actual Forest 18 minute pattern is one named cancelled goal, not an extra confirmed goal',()=>{
  const result=parseEspnSupport(wrap([decision,over]),match,id);
  assert.equal(result.incidents.length,1);
  assert.equal(result.incidents[0].type,'var-cancelled');
  assert.equal(result.incidents[0].minute,18);
  assert.equal(result.incidents[0].who,'Dan Ndoye');
  assert.equal(result.goals.length,0);
  assert.deepEqual(parseEspnSupport(wrap([over]),{...match,date:'2026-12-21T14:00:00Z'},id),{incidents:[],goals:[]});
  assert.deepEqual(parseExpandedIncidents({incidents:[{type:'VAR',side:'home',time:18,player:'Dan Ndoye'}]}),[]);
});
test('explicit pending VAR is separate, suppressed if outcome already known and never replayed',async()=>{
  const pending=parseEspnSupport(wrap([review]),match,id).incidents;
  assert.equal(pending[0].type,'var-review');
  const cancellation=parseEspnSupport(wrap([over]),match,id).incidents;
  const allowed=row('var---referee-decision-confirmed','VAR Decision: Goal Nottingham Forest 1-0 Everton.');
  assert.deepEqual(parseEspnSupport(wrap([{...review,sequence:20},{...allowed,sequence:21}]),match,id).incidents,[]);
  assert.equal(parseEspnSupport(wrap([{...allowed,sequence:19},{...review,sequence:20}]),match,id).incidents.length,1);
  assert.deepEqual(newExpandedIncidents({}, {...match,expandedIncidents:pending},now),pending);
  assert.deepEqual(newExpandedIncidents({}, {...match,expandedIncidents:[...pending,...cancellation]},now),cancellation);
  assert.deepEqual(newExpandedIncidents({}, {...match,expandedIncidents:cancellation},now+240000),[]);
  const event=await makeExpandedEvent(match,'var-review',pending[0].key,pending[0]);
  const message=notificationFor(event,'ar','https://example.com/');
  assert.equal(message.type,'var-review');
  assert.match(message.title,/VAR/);
  assert.equal(notificationFor(event,'ar','https://example.com/',true).type,'general');
});
test('secondary lookup requires exact fixture and binds a confirmed scorer to exact score and side',()=>{
  assert.equal(exactEspnFixture({events:[{id,competitions:[c]}]},match),id);
  assert.equal(exactEspnFixture({events:[{id,competitions:[c]},{id,competitions:[c]}]},match),null);
  const goal={team:{id:'368'},scoringPlay:true,type:{type:'goal'},clock:{displayValue:"33'"},
    participants:[{athlete:{displayName:'Player One'}},{athlete:{displayName:'Another Player'}}],
    text:'Goal! Nottingham Forest 0, Everton 1. Player One (Everton) scores. Assisted by Another Player.'};
  const [g]=parseEspnSupport(wrap([], [goal]),match,id).goals;
  assert.equal(g.side,'away');assert.equal(g.awayScore,1);assert.equal(g.assist,'Another Player');
  assert.deepEqual(parseEspnSupport(wrap([], [{...goal,team:{id:'fake'}}]),match,id).goals,[]);
});
