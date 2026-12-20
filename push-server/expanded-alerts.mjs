// Extra categories are gated off until fixture coverage and native reception
// are verified. Do not interpret a score correction or generic VAR as a verdict.
export const EXPANDED_TYPES = ['var-cancelled','var-review','penalty','substitution','kickoff-45','lineup'];
const CANCELLATIONS=new Set(['goal disallowed','disallowed goal','goal cancelled','goal canceled','goal ruled out','var goal disallowed','var goal cancelled','var goal canceled','var - goal cancelled','var - goal canceled','var - goal disallowed']);
const REVIEWS=new Set(['var review','var check','var checking','var - review','var - check','var - checking','var checking goal','goal under review','var pending','var check in progress']);
const PENALTY_AWARDS=new Set(['penalty awarded','penalty given','var penalty awarded','var - penalty awarded']);
const LIVE=new Set(['1H','2H','HT','ET','BT','LIVE']);
const MINUTE=60_000;
const encoder=new TextEncoder();
function player(value) {
  if(typeof value!=='string')return '';
  return value.normalize('NFKC').replace(/[\u0000-\u001f\u007f\u202a-\u202e\u2066-\u2069]/g,' ').replace(/\s+/g,' ').trim().slice(0,100);
}
const personKey=value=>player(value).toLowerCase();
function minuteValue(value){
  if(Number.isInteger(value)&&value>=0&&value<=150)return value;
  return typeof value==='string'&&/^\d{1,3}$/.test(value)&&Number(value)<=150?Number(value):null;
}
export function parseExpandedIncidents(raw){
  if(!Array.isArray(raw.incidents))return null;
  const rows=new Map();
  for(const event of raw.incidents) {
    const side=event?.side, minute=minuteValue(event?.time);
    if((side!=='home'&&side!=='away')||minute===null)continue;
    const label=String(event.type||'').trim().toLowerCase().replace(/\s+/g,' ');
    let type,playerIn='',playerOut='',who='';
    if(label==='substitution' && event.is_sub===true){
      type='substitution';
      playerIn=player(event.player_in);playerOut=player(event.player_out);
      if(!playerIn || !playerOut || personKey(playerIn)===personKey(playerOut))continue;
    }else if(CANCELLATIONS.has(label)&&event.is_goal!==true) {
      type='var-cancelled';who=player(event.player);
    }else if(REVIEWS.has(label)&&event.is_goal!==true) {
      type='var-review';
    }else if(PENALTY_AWARDS.has(label)&&event.is_goal!==true) {
      type='penalty';who=player(event.player);
    }else continue;
    const key=type.startsWith('var-')?JSON.stringify([type,side,minute,0]):
      JSON.stringify([type,side,minute,personKey(playerIn),personKey(playerOut),personKey(who)]);
    rows.set(key,{key,type,side,minute,who,playerIn,playerOut});
  }
  return [...rows.values()];
}
export function fullConfirmedXIs(raw){
  const l=raw?.lineups;
  return l?.confirmed===true && ['home_xi','away_xi'].every(side=>{
    const xi=l[side];
    return Array.isArray(xi)&&xi.length===11&&xi.every(p=>personKey(p?.name))&&new Set(xi.map(p=>personKey(p.name))).size===11;
  });
}
export function expandedScheduleOpen(match,now){
  const kickoff=Date.parse(match?.date);
  return match?.source==='SportScore'&&match.status==='NS'&&match.confirmedScheduled===true&&Number.isFinite(kickoff)&&kickoff>now;
}
export function inReminderWindow(match,now) {
  if(!expandedScheduleOpen(match,now))return false;
  const remaining=Date.parse(match.date)-now;
  // A bounded window covers five-minute provider polling without replaying
  // stale reminders after a long outage or sending before the requested time.
  return remaining>39*MINUTE&&remaining<=45*MINUTE;
}
export function scanUpcomingDates(now, minutesAhead){
  const days=[new Date(now).toISOString().slice(0,10)];
  const next=new Date(now+minutesAhead*MINUTE).toISOString().slice(0,10);
  if(minutesAhead>0&&next!==days[0])days.push(next);
  return days;
}
export function newExpandedIncidents(prior,match,now) {
  if(!prior||!LIVE.has(match.status)||!Array.isArray(match.expandedIncidents))return [];
  const matchMinute=minuteValue(match.minute);
  if(matchMinute===null)return []; // no reliable freshness clock
  const earlier=Array.isArray(prior.expandedIncidents)?prior.expandedIncidents:[];
  const recent=Array.isArray(prior.expandedIncidents)&&Number.isFinite(prior.expandedDetailUpdated)&&now-prior.expandedDetailUpdated<=10*MINUTE;
  const equivalent=(a,b)=>a.type===b.type&&a.side===b.side&&a.minute===b.minute&&(a.extra||0)===(b.extra||0);
  return match.expandedIncidents.filter(e=>{
    const timed=e.type.startsWith('var-')&&Number.isFinite(e.observedAt)&&now-e.observedAt>=-30_000&&now-e.observedAt<=150_000;
    if(!recent&&!timed)return false;
    if(earlier.some(p=>p.key===e.key||e.type.startsWith('var-')&&equivalent(p,e)))return false;
    if(e.type==='var-review'&&match.expandedIncidents.some(v=>v.type==='var-cancelled'&&v.minute>=e.minute&&
      v.minute<=e.minute+2&&(!e.side||!v.side||v.side===e.side)))return false;
    return e.minute>=matchMinute-(e.type==='var-cancelled'&&timed?8:4)&&e.minute<=matchMinute+1;
  });
}
export async function makeExpandedEvent(match,type,key,incident=null){
  const fixture=String(match.id);
  if(!EXPANDED_TYPES.includes(type)||!/^ss:[a-z0-9]{1,64}$/i.test(fixture))throw Error('invalid_expanded_event');
  const hash=[...new Uint8Array(await crypto.subtle.digest('SHA-256',encoder.encode(fixture+'\0'+type+'\0'+key)))]
    .slice(0,12).map(v=>v.toString(16).padStart(2,'0')).join('');
  const id=fixture+':'+type+':'+hash;
  // Event rows don't need full lineups or history; keep only the fields the
  // route, preference checks and text require.
  const {home,away,league,date,source,status,slug,homeScore,awayScore}=match;
  return {id,type,match:{id:fixture,home,away,league,date,source,status,slug,homeScore,awayScore},incident};
}
export function expandedPendingCurrent(event,latest,now){
  if(event.type==='var-review') {
    if(!LIVE.has(latest?.status)||!Array.isArray(latest.expandedIncidents))return false;
    const original=event.incident;
    if(Number.isFinite(original?.observedAt)&&now-original.observedAt>90_000)return false;
    return latest.expandedIncidents.some(e=>e.key===original?.key) &&
      !latest.expandedIncidents.some(e=>e.type==='var-cancelled'&&e.minute>=original?.minute&&
        e.minute<=original.minute+2&&(!original.side||e.side===original.side));
  }
  if(event.type!=='kickoff-45'&&event.type!=='lineup')return true;
  if(!expandedScheduleOpen(latest,now)||Date.parse(latest.date)!==Date.parse(event.match.date))return false;
  return event.type==='kickoff-45'?inReminderWindow(latest,now):latest.fullConfirmedXIs===true;
}
export function expandedMessageCopy(event,ar,displayTeam,arabicScript){
  const labels={
    'var-cancelled':['هدف ملغى','Goal disallowed'],
    'var-review':['مراجعة VAR','VAR review'],
    'penalty':['احتساب ركلة جزاء','Penalty awarded'],
    'substitution':['تبديل','Substitution'],
    'kickoff-45':['المباراة بعد نحو ٤٥ دقيقة','Kickoff in about 45 minutes'],
    'lineup':['نزلت التشكيلة الرسمية','Official lineups are out']
  };
  if(!Object.hasOwn(labels,event.type))return null;
  const i=event.incident, {home,away}=event.match;
  const name=word=>ar?arabicScript(word):word;
  const matchup=displayTeam(home,ar)+' × '+displayTeam(away,ar);
  const team=i?.side==='home'?displayTeam(home,ar):i?.side==='away'?displayTeam(away,ar):'';
  const details=event.type==='substitution'&&i?
    [(ar?'داخل: ':'In: ')+name(i.playerIn),(ar?'خارج: ':'Out: ')+name(i.playerOut)].join(' · '):
    i?.who?name(i.who):event.type==='var-review'?(ar?'الحكم يراجع الحالة':'The referee is reviewing the incident'):'';
  const title=labels[event.type][ar?0:1]+(Number.isInteger(i?.minute)?' | '+i.minute+(i.extra?'+'+i.extra:'')+'′':'');
  return {title,body:[matchup,[team,details].filter(Boolean).join(' · ')].filter(Boolean).join('\n')};
}
