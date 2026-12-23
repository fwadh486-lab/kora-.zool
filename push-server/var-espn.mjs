import {normalizedName} from './events.mjs';

const leagueCodes={en:'eng.1',eng2:'eng.2',es:'esp.1',it:'ita.1',de:'ger.1',fr:'fra.1',sa:'ksa.1',cl:'uefa.champions',pt:'por.1',nl:'ned.1',br:'bra.1'};
const key=x=>normalizedName(x);
const ends=(date,a)=>Number.isFinite(Date.parse(date))&&Number.isFinite(Date.parse(a))&&Math.abs(Date.parse(date)-Date.parse(a))<=120_000;
const aliases=t=>[t?.displayName,t?.shortDisplayName,t?.name,t?.location].filter(Boolean).map(key);
const clock=x=>{
  const m=String(x||'').match(/^(\d{1,3})['′]?(?:\+(\d{1,2}))?['′]?$/);
  return m&&Number(m[1])<=150?{minute:Number(m[1]),extra:m[2]?Number(m[2]):null}:null;
};
const human=x=>String(x||'').replace(/[\u0000-\u001f\u007f\u202a-\u202e\u2066-\u2069]/g,' ').trim().slice(0,100);
function checkedCompetition(c,match) {
  if(!c || !ends(c.date,match.date) || c.competitors?.length!==2)return null;
  const home=c.competitors.find(x=>x.homeAway==='home'),away=c.competitors.find(x=>x.homeAway==='away');
  if(!home?.id||!away?.id||String(home.id)===String(away.id)||!aliases(home.team).includes(key(match.home))||!aliases(away.team).includes(key(match.away)))return null;
  return {home,away};
}
export function exactEspnFixture(board,match) {
  const choices=(Array.isArray(board?.events)?board.events:[]).filter(e=>/^\d{4,16}$/.test(String(e.id))&&
    e.competitions?.length===1&&String(e.competitions[0].id)===String(e.id)&&checkedCompetition(e.competitions[0],match));
  return choices.length===1?String(choices[0].id):null;
}
export function parseEspnSupport(summary,match,id) {
  const c=summary?.header?.competitions?.[0];
  if(String(c?.id)!==String(id)||String(summary?.header?.id)!==String(id))return {incidents:[],goals:[]};
  const teams=checkedCompetition(c,match);
  if(!teams)return {incidents:[],goals:[]};
  const teamFor=e=>{
    const id=String(e?.id||'');
    if(id) return ['home','away'].find(s=>id===String(teams[s].id));
    const name=key(e?.displayName);
    if(!name)return null;
    const sides=['home','away'].filter(s=>aliases(teams[s].team).includes(name));
    return sides.length===1?sides[0]:null;
  };
  const clear=/^GOAL OVERTURNED BY VAR:\s+(.{1,95}?)\s+\((.{1,95}?)\)/i;
  const decision=/^VAR Decision:\s*No Goal\b/i;
  const reviewing=/\bVAR (?:checking|check in progress)\b/i;
  const checkingKinds=new Set(['var-review','var-check','var---review','var---checking','var-checking','start-delay']);
  const verdictKinds=new Set(['deleted-after-review','var---referee-decision-cancelled','goal-disallowed','goal-overturned']);
  const incidents=new Map();
  const completedReviews=[];
  for(const row of (Array.isArray(summary?.commentary)?summary.commentary:[]).slice(0,500)) {
    const e=row?.play,type=e?.type?.type,text=String(e?.text||row?.text||'').slice(0,400);
    const t=clock(e?.clock?.displayValue);
    const overturned=text.match(clear);
    const action=verdictKinds.has(type)&&(overturned||decision.test(text))?'var-cancelled':
      checkingKinds.has(type)&&reviewing.test(text)?'var-review':null;
    if(!t)continue;
    const side=teamFor(e?.team)??(overturned?teamFor({displayName:overturned[2]}):null);
    if(String(type).startsWith('var---')&&/^VAR Decision:/i.test(text)&&!reviewing.test(text)){
      const sequence=Number(row.sequence);
      completedReviews.push({side,...t,sequence:Number.isInteger(sequence)?sequence:0});
    }
    if(!action)continue;
    if(!side&&action!=='var-review')continue;
    if(overturned&&teamFor({displayName:overturned[2]})!==side)continue;
    // The review may be match-level; never invent a team when neither feed names it.
    const who=action==='var-cancelled'?human(overturned?.[1]||e.participants?.[0]?.athlete?.displayName):'';
    const eventKey=JSON.stringify([action,side||'',t.minute,t.extra??0]);
    const previous=incidents.get(eventKey);
    const observedAt=Date.parse(e?.wallclock);
    if(!previous||(!previous.who&&who))incidents.set(eventKey,{key:eventKey,type:action,side:side||'',...t,who,
      playerIn:'',playerOut:'',observedAt:Number.isFinite(observedAt)?observedAt:null,sequence:Number(row.sequence)||0});
  }
  const goals=[];
  for(const e of (Array.isArray(summary?.keyEvents)?summary.keyEvents:[]).slice(0,400)) {
    const type=String(e?.type?.type||''), text=String(e?.text||'').slice(0,600);
    if(e?.scoringPlay!==true||e.shootout||!type.startsWith('goal')||
      /(?:disallow|overturn|owngoal|own-goal|cancel)/i.test(type)||/ruled out|disallowed|overturned/i.test(text))continue;
    const side=teamFor(e.team),t=clock(e.clock?.displayValue);
    const s=text.match(/^Goal!\s+(.+?)\s+(\d{1,2}),\s+(.+?)\s+(\d{1,2})\.\s*(.+)$/i);
    const who=human(e.participants?.[0]?.athlete?.displayName);
    if(!side||!t||!who||!s||!aliases(teams.home.team).includes(key(s[1]))||!aliases(teams.away.team).includes(key(s[3]))||
      !s[5].startsWith(who+' ('))continue;
    const candidate=human(e.participants?.[1]?.athlete?.displayName);
    const assist=candidate&&candidate!==who&&s[5].includes('Assisted by '+candidate)?candidate:'';
    goals.push({side,player:who,homeScore:Number(s[2]),awayScore:Number(s[4]),...t,assist,photo:''});
  }
  const open=[...incidents.values()].filter(e=>e.type!=='var-review'||!completedReviews.some(v=>
    v.sequence>=e.sequence&&v.minute>=e.minute&&v.minute<=e.minute+3&&(!v.side||!e.side||v.side===e.side)));
  return {incidents:open,goals};
}
async function espn(path,query,timeoutMs=4200) {
  const url=new URL('https://site.api.espn.com/apis/site/v2/sports/soccer/'+path);
  for(const [k,v] of Object.entries(query))url.searchParams.set(k,v);
  const r=await fetch(url,{headers:{Accept:'application/json'},redirect:'manual',signal:AbortSignal.timeout(timeoutMs)});
  if(!r.ok)throw Error('espn_unavailable');
  return r.json();
}
export function espnSupportLookup(timeoutMs=4200) {
  const boards=new Map();
  return async match=>{
    const league=leagueCodes[match.league];
    if(!league||!Number.isFinite(Date.parse(match.date)))return null;
    try {
      const date=new Date(match.date).toISOString().slice(0,10).replaceAll('-','');
      const key=league+'|'+date;
      if(!boards.has(key))boards.set(key,espn(league+'/scoreboard',{dates:date},timeoutMs));
      const id=exactEspnFixture(await boards.get(key),match);
      return id?parseEspnSupport(await espn(league+'/summary',{event:id},timeoutMs),match,id):null;
    } catch {return null;}
  };
}
export function combineEspnIncidents(primary,secondary) {
  const combined=new Map((primary||[]).map(e=>[e.key,e]));
  for(const e of secondary||[]){
    const prior=combined.get(e.key);
    if(!prior||(!prior.who&&e.who))combined.set(e.key,e);
  }
  return [...combined.values()];
}
