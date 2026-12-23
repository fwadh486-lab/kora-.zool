import {normalizedName, selectedBy} from './events.mjs';
import {parseExpandedIncidents,fullConfirmedXIs,expandedScheduleOpen,scanUpcomingDates} from "./expanded-alerts.mjs";

import {espnSupportLookup,combineEspnIncidents} from './var-espn.mjs';
const ambiguousVar=raw=>Array.isArray(raw?.incidents)&&raw.incidents.some(e=>String(e.type||'').trim().toLowerCase()==='var');
const MINUTE=60000;
const leagueCodes=new Map([
  ['englishpremierleague','en'],['premierleague','en'],['englishfootballleaguechampionship','eng2'],['englishchampionship','eng2'],['eflchampionship','eng2'],
  ['spanishlaliga','es'],['laliga','es'],['bundesliga','de'],['germanbundesliga','de'],['italianseriea','it'],['seriea','it'],['frenchligue1','fr'],['ligue1','fr'],
  ['saudiprofessionalleague','sa'],['saudiproleague','sa'],['roshnsaudileague','sa'],['saudiarabiasupercup','sasc'],['saudisupercup','sasc'],['uefachampionsleague','cl'],['brazilianseriea','br'],
  ['dutcheredivisie','nl'],['eredivisie','nl'],['portugueseprimeraliga','pt'],['portugueseliga','pt'],['ligaportugal','pt'],['sudanpremierleague','sd'],['sudanesepremierleague','sd'],['sudaneseleague','sd'],['internationalfriendly','friendly'],['internationalfriendlies','friendly'],
  ['rwandannationalleague','rw'],['rwandapremierleague','rw'],['qatarstarsleague','qa'],['qataristarsleague','qa'],['cafchampionsleague','cafcl'],['championsleagueelite','afcelite'],['afcchampionsleagueelite','afcelite'],['uefaeuropaleague','el'],['uefanationsleague','nations'],['uefaeuropeanchampionship','euro']
]);
const statusCodes=new Map([['not started','NS'],['delayed','NS'],['1st half','1H'],['half time','HT'],['2nd half','2H'],['extra time','ET'],['extra time half time','BT'],['penalties','P'],['finished','FT'],['after extra time','AET'],['after penalties','PEN'],['postponed','PST'],['cancelled','CANC'],['abandoned','ABD'],['interrupted','INT']]);
const finals=new Set(['FT','AET','PEN','AWD','WO','CANC','ABD','PST']);
const live=new Set(['1H','HT','2H','ET','BT','P','LIVE','INT']);
const publicLeagues=['english-premier-league','spanish-la-liga','bundesliga','italian-serie-a','french-ligue-1','saudi-professional-league','saudi-arabia-super-cup','afc-champions-league-elite','uefa-champions-league','brazilian-serie-a','dutch-eredivisie','portuguese-primeira-liga','english-football-league-championship','sudanese-premier-league','rwandan-national-league','qatar-stars-league','caf-champions-league','uefa-europa-league','uefa-nations-league','uefa-european-championship'];
function integer(value){return typeof value==='number'&&Number.isInteger(value)&&value>=0?value:typeof value==='string'&&/^\d+$/.test(value)?Number(value):null}
// The documented lineup feed may use logo rather than photo. Only use a player
// image URL carried on that exact provider record; never infer a filename or club badge.
function playerPortrait(p){
  const good=value=>typeof value==='string'&&value.length<=400&&/^https:\/\/img\.thesports\.com\/football\/player\/[a-z0-9_-]+\.(?:png|jpe?g|webp)$/i.test(value)?value:'';
  return good(p?.photo)||good(p?.logo);
}
function providerAssist(e){
  if(e?.is_goal!==true||/penalty|own goal|disallow|overturn/i.test(String(e.type||'')))return '';
  const assist=typeof e.assist==='string'?e.assist.trim():'';
  return assist.length<=100&&assist&&normalizedName(assist)!==normalizedName(e.player)?assist:'';
}
export function mergeVerifiedGoalAssists(primary,secondary){
  return (primary||[]).map(g=>{
    if(g.assist||g.assistEligible===false||!g.player||!Number.isInteger(g.minute))return g;
    const matches=(secondary||[]).filter(x=>x.side===g.side&&x.homeScore===g.homeScore&&x.awayScore===g.awayScore&&
      x.minute===g.minute&&normalizedName(x.player)===normalizedName(g.player)&&x.assist&&normalizedName(x.assist)!==normalizedName(g.player));
    const assists=new Set(matches.map(x=>x.assist));
    return assists.size===1?{...g,assist:[...assists][0]}:g;
  });
}
function incidentPhoto(raw,event){
  if(!['home','away'].includes(event.side)||!event.player)return '';
  const lineup=raw.lineups;
  const candidates=[...(Array.isArray(lineup?.[event.side+'_xi'])?lineup[event.side+'_xi']:[]),...(Array.isArray(lineup?.[event.side+'_subs'])?lineup[event.side+'_subs']:[])].filter(p=>normalizedName(p.name)===normalizedName(event.player));
  return candidates.length===1?playerPortrait(candidates[0]):'';
}
function goals(raw){
  if(!Array.isArray(raw.incidents))return null;
  return raw.incidents.flatMap(e=>{
    const homeScore=integer(e.home_score),awayScore=integer(e.away_score);
    if(e.is_goal!==true||!['home','away'].includes(e.side)||!e.player||homeScore===null||awayScore===null)return [];
    return [{side:e.side,player:e.player,homeScore,awayScore,minute:integer(e.time),photo:incidentPhoto(raw,e),assist:providerAssist(e),assistEligible:String(e.type||'').trim().toLowerCase()==='goal'}];
  });
}
function incidents(raw){
  if(!Array.isArray(raw.incidents))return null;
  const counts=new Map();
  return raw.incidents.flatMap(event=>{
    const type=event.is_card===true&&({'yellow card':'yellow','red card':'red','second yellow card':'red','yellow-red card':'red'})[String(event.type).toLowerCase()];
    const team=event.side==='home'?raw.home:event.side==='away'?raw.away:null;
    if(!type||!team||!event.player)return [];
    const key=JSON.stringify([type,event.side,normalizedName(event.player)]),count=(counts.get(key)||0)+1;counts.set(key,count);
    return [{id:key+':'+count,type,team,player:event.player,minute:integer(event.time),extra:null,photo:incidentPhoto(raw,event)}];
  });
}
export function fromSportScore(raw){
  const path=typeof raw?.url==='string'&&raw.url.match(/^\/football\/match\/([a-z0-9-]+)\/([a-z0-9]+)\/$/i);
  if(!path||!raw.home||!raw.away||!Number.isFinite(Date.parse(raw.time)))return null;
  const status=statusCodes.get(String(raw.status_text).toLowerCase())||({live:'LIVE',finished:'FT',upcoming:'NS'})[raw.status];
  if(!status)return null;
  return {id:'ss:'+path[2],slug:path[1],source:'SportScore',home:raw.home,away:raw.away,
    league:leagueCodes.get(normalizedName(raw.competition))||'',homeScore:integer(raw.home_score),awayScore:integer(raw.away_score),
    status,minute:integer(raw.live_minute),date:raw.time,confirmedScheduled:raw.status==='upcoming'&&String(raw.status_text).trim().toLowerCase()==='not started',
    cards:incidents(raw),goals:goals(raw),competition:raw.competition||'',
    homeLogo:typeof raw.home_logo==='string'&&raw.home_logo.startsWith('https://')?raw.home_logo:'',awayLogo:typeof raw.away_logo==='string'&&raw.away_logo.startsWith('https://')?raw.away_logo:'',sourceUrl:'https://sportscore.com'+raw.url};
}
async function request(path,params){
  const url=new URL(path,'https://sportscore.com');
  for(const [key,value] of Object.entries({sport:'football',src:'korazol',...params}))url.searchParams.set(key,String(value));
  const response=await fetch(url,{headers:{Accept:'application/json'},redirect:'manual',signal:AbortSignal.timeout(12000)});
  if(!response.ok)throw Error('sportscore_http_'+response.status);
  return response.json();
}
async function list(date,status,competition){
  const data=await request('/api/v1/fixtures/',{date,...(status?{status}:{}),...(competition?{competition}:{}),limit:200});
  if(!Array.isArray(data.matches)||data.sport!=='football')throw Error('sportscore_invalid_list');
  return data.matches.map(fromSportScore).filter(Boolean);
}
function toPublicMatch(match){
  const phase=live.has(match.status)?'live':['FT','AET','PEN','AWD','WO'].includes(match.status)?'finished':match.status==='NS'?'upcoming':'other';
  const score=phase==='upcoming'||match.homeScore===null||match.awayScore===null?'— : —':`${match.homeScore} - ${match.awayScore}`;
  return {...match,phase,live:phase==='live',score,cards:undefined,goals:undefined};
}
async function fixtureCache(date,ttl,loader,now){
  const cache=globalThis.caches?.default;
  const key=new Request('https://korazol-push.fwadh486.workers.dev/__sports-cache/fixture-snapshot-v4-'+date);
  let saved=null;
  if(cache){try{const r=await cache.match(key);if(r){const c=await r.json();if(Array.isArray(c.matches)&&Number.isFinite(c.cachedAt)&&now>=c.cachedAt&&now-c.cachedAt<=86400000)saved=c}}catch{}}
  if(saved&&now-saved.cachedAt<ttl*1000)return saved;
  try{
    const fresh=await loader();
    if(fresh.partial&&saved){
      const failed=new Set(fresh.failedLeagues||[]);
      return {...fresh,matches:[...fresh.matches,...saved.matches.filter(m=>failed.has(m.providerSlug))],stale:true,updated:saved.updated};
    }
    if(cache&&!fresh.partial){try{await cache.put(key,Response.json({...fresh,cachedAt:now},{headers:{'Cache-Control':'public, max-age=86400'}}))}catch{}}
    return fresh;
  }catch(error){
    if(saved)return {...saved,partial:true,stale:true};
    throw error;
  }
}
async function cacheRead(key,ttl,loader){
  const cache=globalThis.caches?.default;
  const cacheKey=new Request('https://korazol-push.fwadh486.workers.dev/__sports-cache/'+key);
  if(cache){try{const saved=await cache.match(cacheKey);if(saved)return await saved.json()}catch{}}
  const value=await loader();
  if(cache&&!value.partial){try{await cache.put(cacheKey,Response.json(value,{headers:{'Cache-Control':`public, max-age=${ttl}`}}))}catch{}}
  return value;
}
export async function publicFixtures(date,now=Date.now()){
  const today=new Date(now).toISOString().slice(0,10),yesterday=new Date(now-86400000).toISOString().slice(0,10);
  const recent=date===today||date===yesterday;
  const snapshots=await fixtureCache(date,recent?300:3600,async()=>{
    // The global day response is capped at 200. A fixed competition allowlist
    // prevents late matches being truncated and bounds requests and quota.
    const responses=[];
    for(let i=0;i<publicLeagues.length;i+=6)responses.push(...await Promise.allSettled(publicLeagues.slice(i,i+6).map(league=>list(date,null,league))));
    if(responses.every(r=>r.status==='rejected'))throw Error('sportscore_fixtures_unavailable');
    return {matches:responses.flatMap((r,i)=>r.status==='fulfilled'?r.value.map(m=>({...m,providerSlug:publicLeagues[i]})):[]),partial:responses.some(r=>r.status==='rejected'),failedLeagues:publicLeagues.filter((_,i)=>responses[i].status==='rejected'),updated:new Date(now).toISOString()};
  },now);
  let liveResult={matches:[],partial:false};
  if(recent)try{liveResult=await cacheRead('live-v2-'+date,60,async()=>({matches:await list(date,'live'),partial:false}))}catch{liveResult.partial=true}
  const byId=new Map([...snapshots.matches,...liveResult.matches].filter(m=>m.league).map(m=>[m.id,m]));
  return {source:'SportScore',date,updated:snapshots.updated,partial:snapshots.partial||liveResult.partial,stale:Boolean(snapshots.stale),matches:[...byId.values()].map(toPublicMatch)};
}
export function normalizeMatchDetails(raw,updated){
  const parsed=fromSportScore(raw);
  if(!parsed)throw Error('invalid_match');
  const match=toPublicMatch(parsed);
  const events=Array.isArray(raw.incidents)?raw.incidents.flatMap(e=>{
    const team=e.side==='home'?match.home:e.side==='away'?match.away:null;
    if(!team||typeof e.type!=='string')return [];
    return [{type:e.type,team,side:e.side,minute:integer(e.time),player:e.player||e.player_in||'',playerIn:e.player_in||'',playerOut:e.player_out||'',assist:providerAssist(e),score:e.is_goal===true&&integer(e.home_score)!==null&&integer(e.away_score)!==null?e.home_score+' - '+e.away_score:null}];
  }):[];
  const stats=Array.isArray(raw.stats)?raw.stats.flatMap(s=>{
    if(typeof s.label!=='string'||s.home==null||s.away==null||!Number.isFinite(Number(s.home))||!Number.isFinite(Number(s.away)))return [];
    const suffix=s.suffix==='%'?'%':'';
    return [{name:s.label,home:String(s.home)+suffix,away:String(s.away)+suffix}];
  }):[];
  const l=raw.lineups;
  const players=list=>Array.isArray(list)?list.flatMap(p=>typeof p?.name==='string'&&p.name.trim()?[{name:p.name,number:integer(p.number),position:p.position||'',captain:p.captain===true,rating:Number(p.rating)>0&&Number(p.rating)<=10?Number(p.rating):null,photo:playerPortrait(p)}]:[]):[];
  const verifiedLineups=l?.confirmed===true?['home','away'].flatMap(side=>{
    const xi=players(l[side+'_xi']);
    return xi.length?[{side,team:match[side],formation:l[side+'_formation']||'',coach:typeof l[side+'_coach']==='string'?l[side+'_coach']:'',players:xi,bench:players(l[side+'_subs'])}]:[];
  }):[];
  const htHome=integer(raw.home_ht_score),htAway=integer(raw.away_ht_score);
  return {...match,events,stats,verifiedLineups,halfTime:htHome!==null&&htAway!==null?{home:htHome,away:htAway}:null,updated:typeof updated==='string'?updated:null};
}
export async function publicMatchDetails(id,slug){
  if(!/^ss:[a-z0-9]{1,64}$/i.test(id)||!/^[a-z0-9-]{1,200}$/i.test(slug))throw Error('invalid_match');
  return cacheRead('match-v4-'+id.slice(3)+'-'+slug,60,async()=>{
    const data=await request('/api/widget/match/',{slug});
    const result=normalizeMatchDetails(data.match,data.updated);
    if(result.id!==id)throw Error('sportscore_fixture_mismatch');
    const needsVar=ambiguousVar(data.match);
    const primary=goals(data.match)||[];
    // Enrich historical details without increasing the push polling budget. The
    // optional secondary request is strictly bounded; the primary result wins.
    const mayAssist=primary.some(g=>g.assistEligible===true&&!g.assist);
    const extra=needsVar||mayAssist?await espnSupportLookup(needsVar?4200:850)(result):null;
    if(extra?.goals?.length){
      const enriched=mergeVerifiedGoalAssists(primary,extra.goals);
      for(const event of result.events){
        if(event.assist||!event.score)continue;
        const exact=enriched.filter(g=>g.assist&&g.side===event.side&&g.minute===event.minute&&
          normalizedName(g.player)===normalizedName(event.player)&&event.score===`${g.homeScore} - ${g.awayScore}`);
        if(exact.length===1)event.assist=exact[0].assist;
      }
    }
    if(needsVar){
      for(const e of extra?.incidents||[]){
        const team=result[e.side];
        if(!team)continue;
        const type=e.type==='var-cancelled'?'goal disallowed':'var review';
        if(result.events.some(x=>x.type.toLowerCase()===type&&x.side===e.side&&x.minute===e.minute))continue;
        result.events.push({type,team,side:e.side,minute:e.minute,player:e.who,score:null});
      }
    }
    return result;
  });
}
export async function publicPlayerPhoto(name,team){
  if(typeof name!=='string'||name.length<2||name.length>100||typeof team!=='string'||team.length<2||team.length>100)throw Error('invalid_player');
  const key=encodeURIComponent(normalizedName(name))+'-'+encodeURIComponent(normalizedName(team));
  return cacheRead('player-photo-v2-'+key,86400*7,async()=>{
    const data=await request('/api/v1/search/',{q:name,limit:8});
    const candidates=(data.players||[]).filter(p=>normalizedName(p.name)===normalizedName(name)&&/^[a-z0-9-]{1,200}$/i.test(p.slug||''));
    // The provider may return the same profile twice (one row without a logo).
    // Unique slugs are identities; never merge two different player profiles.
    const unique=new Map();for(const p of candidates)if(!unique.has(p.slug)||!unique.get(p.slug).logo&&p.logo)unique.set(p.slug,p);
    const exact=[...unique.values()];
    if(exact.length!==1)return {name,photo:null};
    const candidate=exact[0];
    const profile=await request('/api/widget/player/',{slug:candidate.slug});
    const actualTeam=profile.stats?.team;
    // Do not attach an unrelated player's image when a name is ambiguous.
    if(normalizedName(profile.player?.name)!==normalizedName(name)||!actualTeam||normalizedName(actualTeam)!==normalizedName(team))return {name,photo:null};
    const logo=profile.player?.logo||candidate.logo;
    return {name,photo:typeof logo==='string'&&/^https:\/\/img\.thesports\.com\/football\/player\//.test(logo)?logo:null,source:'SportScore'};
  });
}
async function detail(match,now,expanded,lookup,scoreChanged){
  const data=await request('/api/widget/match/',{slug:match.slug});
  const parsed=fromSportScore(data.match);
  // A slug can refer to a different meeting of the same teams. Never mix fixtures.
  if(!parsed||parsed.id!==match.id)throw Error('sportscore_fixture_mismatch');
  if(data.updated&&Date.now()-Date.parse(data.updated)>10*MINUTE)throw Error('sportscore_stale_detail');
  if(normalizedName(parsed.home)!==normalizedName(match.home)||normalizedName(parsed.away)!==normalizedName(match.away)||
    Date.parse(parsed.date)!==Date.parse(match.date)||parsed.league!==match.league)return parsed;
  const updated=Date.parse(data.updated);
  if(!Number.isFinite(updated)||updated>now+2*MINUTE||now-updated>2*MINUTE)return parsed;
  const missingName=(match.homeScore||match.awayScore)&&!parsed.goals?.some(g=>g.homeScore===match.homeScore&&g.awayScore===match.awayScore&&g.player);
  const nearGoal=data.match.incidents?.some?.(e=>e?.is_goal===true&&Number.isInteger(parsed.minute)&&
    integer(e.time)!==null&&integer(e.time)>=parsed.minute-3);
  const needScorerOrVar=(expanded&&ambiguousVar(data.match))||(missingName&&(scoreChanged||nearGoal));
  const needAssist=scoreChanged&&parsed.goals?.some(g=>g.homeScore===match.homeScore&&g.awayScore===match.awayScore&&g.assistEligible===true&&!g.assist);
  // An optional assist is never grounds for delaying a known scorer to the next poll.
  // For an explicitly scored ordinary goal, allow one short secondary lookup.
  const support=needScorerOrVar?await lookup(match):needAssist?await espnSupportLookup(850)(match):null;
  if(support?.goals?.length) {
    const known=[...(parsed.goals||[])];
    for(const g of support.goals) {
      if(g.homeScore>match.homeScore||g.awayScore>match.awayScore)continue;
      if(!known.some(p=>p.side===g.side&&p.homeScore===g.homeScore&&p.awayScore===g.awayScore))known.push(g);
    }
    parsed.goals=mergeVerifiedGoalAssists(known,support.goals);
  }
  if(!expanded)return parsed;
  return {...parsed,expandedIncidents:combineEspnIncidents(parseExpandedIncidents(data.match),support?.incidents),
    fullConfirmedXIs:fullConfirmedXIs(data.match)};
}
function espnTeamMatches(team,name){return [team?.displayName,team?.shortDisplayName,team?.name,team?.location].some(value=>value&&normalizedName(value)===normalizedName(name))}
export function verifiedAssist(summary,match,scorer){
  const competition=summary?.header?.competitions?.[0],team=competition?.competitors?.find(c=>c.homeAway===scorer.side);
  if(!team||!espnTeamMatches(team.team,match[scorer.side]))return '';
  const candidates=(Array.isArray(summary.keyEvents)?summary.keyEvents:[]).filter(e=>e.scoringPlay===true&&!e.shootout&&String(e.team?.id)===String(team.id)&&!/(disallowed|overturned|ruled out|own goal|penalty)/i.test(String(e.type?.text)+' '+String(e.text))&&(/^\d+/.exec(e.clock?.displayValue||'')?.[0]===String(scorer.minute))&&normalizedName(e.participants?.[0]?.athlete?.displayName)===normalizedName(scorer.player));
  const assists=new Set();
  for(const e of candidates){
    const score=String(e.text||'').match(/^Goal!\s+(.+?)\s+(\d+),\s+(.+?)\s+(\d+)\./i);
    if(!score||normalizedName(score[1])!==normalizedName(match.home)||normalizedName(score[3])!==normalizedName(match.away)||Number(score[2])!==match.homeScore||Number(score[4])!==match.awayScore)continue;
    const assist=String(e.text||'').match(/\bAssisted by (.+?)\.(?:\s|$)/i)?.[1]?.trim();
    const known=e.participants?.slice(1).find(p=>normalizedName(p.athlete?.displayName)===normalizedName(assist));
    if(assist&&known)assists.add(known.athlete.displayName);
  }
  return assists.size===1?[...assists][0]:'';
}
export async function collectSportScore(now,old,active,onVisible,expanded=null){
  const date=new Date(now),days=[date.toISOString().slice(0,10)];
  if(date.getUTCHours()<4)days.push(new Date(now-86400000).toISOString().slice(0,10));
  // A global live response is capped at 200. Scan the Premier League on
  // every poll and rotate two other supported leagues in the same budget.
  // Full-date snapshots capture upcoming, half-time and finished fixtures.
  const rotating=publicLeagues.slice(1);
  const offset=Math.floor(now/MINUTE)*2%rotating.length;
  const leagues=[publicLeagues[0],rotating[offset],rotating[(offset+1)%rotating.length]];
  const expandedDays=scanUpcomingDates(now,expanded?.lineupSearch?75:expanded?.reminder?45:0);
  const scanUpcoming=date.getUTCMinutes()%5===0&&active.length;
  const upcomingRequest=scanUpcoming?Promise.all(expandedDays.map(day=>list(day,'upcoming').catch(()=>[]))).then(rows=>rows.flat()):Promise.resolve([]);
  const lookAhead=expanded?.lineupSearch?75:expanded?.reminder?50:30;
  const lists=await Promise.allSettled([...days.map(day=>list(day,'live')),...leagues.map(league=>list(days[0],null,league))]);
  if(lists.every(result=>result.status==='rejected'))throw Error('sportscore_live_unavailable');
  const globalLive=lists.slice(0,days.length).flatMap(result=>result.status==='fulfilled'?result.value:[]);
  const snapshots=lists.slice(days.length).flatMap(result=>result.status==='fulfilled'?result.value:[]);
  const observed=new Map(globalLive.map(match=>[match.id,match]));
  for(const match of snapshots){
    const existing=observed.get(match.id),row=old.get(match.id);
    const prior=row?JSON.parse(row.match_json):null;
    if(match.status==='NS'&&(live.has(existing?.status)||live.has(prior?.status)||finals.has(prior?.status)))continue;
    if(live.has(match.status)||(match.status==='NS'&&Date.parse(match.date)>=now-10*MINUTE&&Date.parse(match.date)<=now+lookAhead*MINUTE)||(finals.has(match.status)&&old.has(match.id)))observed.set(match.id,match);
  }
  const allLive=[...observed.values()].filter(match=>live.has(match.status));
  const selected=match=>active.some(device=>selectedBy(device.preferences,match));
  const visible=new Map([...observed.values()].filter(selected).map(match=>[match.id,match]));
  // Score transitions only need the live summary. Do not gate them on the
  // optional upcoming list, incident detail, assist or portrait enrichment.
  if(onVisible)await onVisible(visible);
  const upcoming=await upcomingRequest;
  for(const match of upcoming)if(match.status==='NS'&&Date.parse(match.date)>=now-10*MINUTE&&Date.parse(match.date)<=now+lookAhead*MINUTE&&selected(match)&&!visible.has(match.id))visible.set(match.id,match);
  const candidates=new Map([...visible].filter(([,match])=>live.has(match.status)));
  for(const [id,row] of old){
    if(visible.has(id)||now-row.updated>10*MINUTE)continue;
    const match=JSON.parse(row.match_json);
    if(match.source==='SportScore'&&live.has(match.status)&&selected(match))candidates.set(id,match);
  }
  // Share a fixed request budget between league coverage and match details.
  // Rotate through older details first, prioritizing games that disappeared from live.
  const age=match=>{const row=old.get(match.id);return row?JSON.parse(row.match_json).cardUpdated||0:0};
  const changed=match=>{const row=old.get(match.id);if(!row)return false;const prior=JSON.parse(row.match_json);return Number.isInteger(prior.homeScore)&&Number.isInteger(prior.awayScore)&&(match.homeScore!==prior.homeScore||match.awayScore!==prior.awayScore)};
  const ordered=[...candidates.values()].sort((a,b)=>(Number(!visible.has(b.id))-Number(!visible.has(a.id)))||Number(changed(b))-Number(changed(a))||age(a)-age(b));
  // One extra next-day lookup near UTC midnight shares the existing detail
  // quota. Otherwise at most one existing slot can look for a pre-match XI.
  const detailBudget=Math.max(0,6-days.length-leagues.length-(scanUpcoming?expandedDays.length-1:0));
  const target=ordered.slice(0,detailBudget);
  if(expanded?.lineupSearch&&detailBudget>0) {
    const checked=match=>old.get(match.id)?JSON.parse(old.get(match.id).match_json).lineupDetailChecked||0:0;
    const head=[...visible.values()].filter(match=>expandedScheduleOpen(match,now)&&Date.parse(match.date)-now<=75*MINUTE&&
      now-checked(match)>=3*MINUTE&&expanded.lineup(match)).sort((a,b)=>checked(a)-checked(b)||Date.parse(a.date)-Date.parse(b.date))[0];
    // A single rotating pre-match slot, except when every slot is needed to
    // maintain live monitoring. Do not increase the detail request budget.
    if(head&&(target.length<detailBudget||detailBudget>1)){
      if(target.length===detailBudget)target.pop();
      target.push(head);
    }
  }
  if(!target.length&&detailBudget>0){const sample=allLive.find(match=>match.league);if(sample)target.push(sample)}
  const auxLookup=espnSupportLookup();
  const results=await Promise.allSettled(target.map(match=>detail(match,now,Boolean(expanded),auxLookup,changed(match))));
  let detailCount=0;
  for(const result of results){
    if(result.status!=='fulfilled')continue;
    const match=result.value;detailCount++;
    if(!selected(match))continue;
    const summary=visible.get(match.id);
    if(summary){
      // Summary and details are cached independently. Use the summary's score/status
      // when they disagree rather than creating a false reversal or a second goal.
      const sameStatus=summary.status===match.status;
      const extended=expanded?{
        expandedIncidents:sameStatus&&Array.isArray(match.expandedIncidents)?match.expandedIncidents:null,
        fullConfirmedXIs:sameStatus&&match.fullConfirmedXIs===true,
        lineupDetailChecked:summary.status==='NS'?now:undefined
      }:{};
      visible.set(match.id,{...summary,...extended,cards:match.cards,goals:summary.homeScore===match.homeScore&&summary.awayScore===match.awayScore?match.goals:null,minute:sameStatus?(match.minute??summary.minute):summary.minute});
    }else if(finals.has(match.status)||live.has(match.status))visible.set(match.id,match);
  }
  return {matches:visible,liveCount:allLive.length,detailCount};
}

