/* 90+ SCORE Following: keeps existing general subscriptions and adds opt-in overrides. */
(()=>{
'use strict';
const TEAM='korazol_notify_teams_v1';
const LEAGUE='korazol_notify_leagues_v1';
const EVENTS='korazol_team_alert_events_v1';
const SPOILERS='korazol_no_spoilers_v1';
const kinds=['goal','kickoff','fulltime'];
const labels={goal:['الأهداف','Goals'],kickoff:['بداية المباراة','Kickoff'],fulltime:['نهاية المباراة','Full time']};
let tab='teams',selected='',revealAll=false,storageError=false;
const tr=(ar,en)=>document.documentElement.lang==='en'?en:ar;
const contents=key=>{try{return localStorage.getItem(key)}catch{return null}};
function parse(key){
 try{return JSON.parse(contents(key))}catch{return null}
}
function filtered(value){return Array.isArray(value)?[...new Set(value.filter(v=>typeof v==='string'&&v.trim()&&v.length<=100))].slice(0,100):[]}
function unique(value){const m=new Map();for(const n of value){const k=key(n);if(k&&!m.has(k))m.set(k,n)}return [...m.values()].slice(0,100)}
function key(v){return String(v||'').toLowerCase().normalize('NFKD').replace(/[\u0300-\u036fً-ٰٟ]/g,'').replace(/[أإآ]/g,'ا').replace(/\b(?:fc|cf|afc|sc|ac)\b/g,'').replace(/[^\p{L}\p{N}]/gu,'')}
function teamList(){
 const notified=window.KoraNotifications?.teams?.()||filtered(parse(TEAM));
 const following=typeof getFollowedTeams==='function'?getFollowedTeams():filtered(parse('korazol_followed_teams_v1'));
 return unique([...filtered(following),...filtered(notified)]);
}
function teamSettings(){
 const raw=parse(EVENTS);
 if(!Array.isArray(raw))return [];
 const names=new Set(teamList().map(key)),seen=new Set(),out=[];
 for(const r of raw){
  if(out.length>=60)break;
  if(!r||typeof r.team!=='string'||r.team.length>100||!Array.isArray(r.types))continue;
  const id=key(r.team);
  if(!names.has(id)||seen.has(id))continue;
  seen.add(id);out.push({team:r.team,types:kinds.filter(t=>r.types.includes(t))});
 }
 return out;
}
function noSpoilers(){return contents(SPOILERS)==='yes'}
function spoilersHidden(){return noSpoilers()&&!revealAll}
function advanced(){return window.KoraPush?.supportsFollowRules?.()===true}
function changed(){
 document.dispatchEvent(new Event('korazol:preferences-changed'));
 window.KoraNotifications?.render?.();
 window.KoraPush?.sync?.();
}
function write(k,value){try{localStorage.setItem(k,value);storageError=false;return true}catch{storageError=true;return false}}
function setNoSpoilers(value){revealAll=false;if(write(SPOILERS,value?'yes':'no'))changed();else render()}
function revealScores(value){revealAll=Boolean(value);document.dispatchEvent(new Event('korazol:spoiler-display-changed'));render()}
function setKinds(team,types){
 if(!advanced()||!teamList().some(n=>key(n)===key(team)))return;
 const current=window.KoraNotifications?.teams?.()||filtered(parse(TEAM));
 if(!current.some(n=>key(n)===key(team))&&!write(TEAM,JSON.stringify(unique([...current,team])))){render();return}
 const overrides=teamSettings().filter(r=>key(r.team)!==key(team));
 overrides.push({team,types:kinds.filter(k=>types.includes(k))});
 if(write(EVENTS,JSON.stringify(overrides.slice(-60))))changed();else render();
}
function resetTeam(team){
 if(!advanced())return;
 if(write(EVENTS,JSON.stringify(teamSettings().filter(r=>key(r.team)!==key(team)))))changed();else render();
}
function selectedLeague(code){
 const current=window.KoraNotifications?.leagues?.()||filtered(parse(LEAGUE));
 if(write(LEAGUE,JSON.stringify(current.includes(code)?current.filter(v=>v!==code):[...current,code])))changed();else render();
}
function name(team){return window.KoraArabicLabels?.team(team,tr('ar','en'))||team}
function el(tag,cls,text){const n=document.createElement(tag);if(cls)n.className=cls;if(text!=null)n.textContent=text;return n}
function button(label,cls,fn){const b=el('button',cls,label);b.type='button';b.addEventListener('click',fn);return b}
function toggle(label,checked,handler,disabled=false){
 const item=el('label','kz-follow-option'),input=el('input','kz-follow-switch');
 input.type='checkbox';input.checked=checked;input.disabled=disabled;
 input.setAttribute('role','switch');
 input.addEventListener('change',()=>handler(input.checked));
 item.append(el('span','',label),input);return item;
}
function leagueRows(){
 const picker=document.getElementById('leagueFilter');
 if(!picker)return [];
 return [...picker.options].filter(o=>o.value&&o.value!=='all').map(o=>[o.value,tr(o.dataset.ar||o.textContent,o.dataset.en||o.textContent)]);
}
function crest(team){
 let url='';
 try{const id=key(team);for(const match of (typeof allCachedMatches==='function'?allCachedMatches():[])){if(key(match.home)===id&&match.homeLogo){url=match.homeLogo;break}if(key(match.away)===id&&match.awayLogo){url=match.awayLogo;break}}}catch{}
 if(typeof kzCrest==='function')return kzCrest(url);
 const fallback=el('span','kz-follow-fallback','⚽');fallback.setAttribute('aria-hidden','true');return fallback;
}
function render(){
 const host=document.getElementById('kzFollowPanel');
 if(!host)return;
 const currentFocus=host.contains(document.activeElement)?document.activeElement.dataset.followFocus:null;
 host.replaceChildren();
 if(storageError){const alert=el('p','kz-follow-note',tr('تعذّر حفظ الخيار على الجهاز.','Could not save this setting on the device.'));alert.setAttribute('role','alert');host.append(alert)}
 host.append(el('p','kz-follow-description',tr('اختار الإشعارات البتهمك.','Choose the alerts that matter to you.')));
 const tabs=el('div','kz-follow-tabs');tabs.setAttribute('role','group');tabs.setAttribute('aria-label',tr('نوع المتابعة','Following category'));
 for(const [id,label] of [['teams',tr('فرقي','My teams')],['leagues',tr('بطولاتي','My competitions')]]){
  const b=button(label,'kz-follow-tab',()=>{tab=id;render()});b.dataset.followFocus='tab-'+id;b.setAttribute('aria-pressed',String(tab===id));tabs.append(b);
 }
 host.append(tabs);
 if(tab==='teams'){
  const teams=teamList(),overrides=teamSettings();
  if(!teams.some(n=>key(n)===key(selected)))selected=teams[0]||'';
  if(!teams.length)host.append(el('p','kz-follow-note',tr('تابع فريق من البحث أو من صفحة الفريق عشان يظهر هنا.','Follow a team from search or its team page to see it here.')));
  const list=el('div','kz-follow-teams');
  for(const team of teams){
   const active=key(team)===key(selected),b=button('','kz-follow-team',()=>{selected=team;render()});
   b.dataset.followFocus='team-'+key(team);b.setAttribute('aria-pressed',String(active));
   const bell=el('span','kz-follow-bell','🔔');bell.setAttribute('aria-hidden','true');
   b.append(crest(team),el('span','kz-follow-team-name',name(team)),bell);list.append(b);
  }
  host.append(list);
  if(selected){
   const custom=overrides.find(r=>key(r.team)===key(selected));
   const defaults=window.KoraPush?.globalEventTypes?.()||kinds;
   const actual=custom?.types||defaults;
   const options=el('div','kz-follow-card');
   options.append(el('h3','',tr('تنبيهات ','Alerts for ')+name(selected)));
   for(const t of kinds){
    const team=selected,row=toggle(tr(...labels[t]),actual.includes(t),v=>{
     const next=new Set(actual);if(v)next.add(t);else next.delete(t);setKinds(team,[...next]);
    },!advanced());
    row.lastChild.dataset.followFocus='kind-'+t;options.append(row);
   }
   if(custom&&advanced()){
    const team=selected,b=button(tr('استخدم الإعدادات العامة','Use general settings'),'kz-follow-link',()=>resetTeam(team));
    b.dataset.followFocus='reset';options.append(b);
   }
   if(!advanced())options.append(el('p','kz-follow-note',tr('تخصيص التنبيهات لكل فريق ينتظر دعم سيرفر الإشعارات. إعداداتك العامة الحالية شغالة زي ما هي.','Per-team push controls require a notification server update. Your current general rules still apply.')));
   host.append(options);
  }
 }else{
  const list=el('div','kz-follow-card'),rows=leagueRows(),current=window.KoraNotifications?.leagues?.()||filtered(parse(LEAGUE));
  list.append(el('h3','',tr('تنبيهات البطولات','Competition alerts')));
  for(const [code,label] of rows){
   const row=toggle(label,current.includes(code),()=>selectedLeague(code));
   row.lastChild.dataset.followFocus='league-'+code;list.append(row);
  }
  if(!rows.length)list.append(el('p','kz-follow-note',tr('ما في بطولات متاحة هنا هسّي.','No competitions are available here yet.')));
  host.append(list);
 }
 const spoiler=el('div','kz-follow-card'),row=toggle(tr('بدون حرق النتيجة','Hide scores'),noSpoilers(),setNoSpoilers);
 row.lastChild.dataset.followFocus='spoiler';spoiler.append(row);
 if(noSpoilers()){
  spoiler.append(el('p','kz-follow-note',advanced()&&window.KoraPush?.followRulesSync?.().enabled&&!window.KoraPush.followRulesSync().synced?tr('النتائج مخفية هنا. إشعارات الخلفية ما بتتغيّر لحد ما تتم المزامنة.','Scores are hidden here. Background alerts change only after syncing.'):advanced()?tr('إظهار النتائج هنا مؤقت وما يغيّر محتوى إشعارات جهازك.','Revealing scores here is temporary and does not change your device alerts.'):tr('النتائج بتختفي في التطبيق. إشعارات الخلفية ممكن تذكرها لحد ما يتحدّث السيرفر.','Scores are hidden in the app. Background alerts may still show them until the server is updated.')));
  const reveal=button(revealAll?tr('اخفِ النتائج تاني','Hide scores again'):tr('أظهر النتائج مؤقتاً','Show scores temporarily'),'kz-follow-link',()=>revealScores(!revealAll));
  reveal.dataset.followFocus='reveal';spoiler.append(reveal);
 }
 host.append(spoiler);
 if(currentFocus)Array.from(host.querySelectorAll('[data-follow-focus]')).find(n=>n.dataset.followFocus===currentFocus)?.focus({preventScroll:true});
}
document.addEventListener('korazol:preferences-changed',render);
document.addEventListener('korazol:follow-capabilities-changed',render);
document.addEventListener('korazol:account-restored',render);
document.addEventListener('korazol:language-changed',render);
window.KoraFollowPanel={render,teamSettings,noSpoilers,spoilersHidden,revealScores};
})();
