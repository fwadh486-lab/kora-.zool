const test=require('node:test');
const assert=require('node:assert/strict');
const vm=require('node:vm');
const fs=require('node:fs');
const path=require('node:path');
const code=name=>fs.readFileSync(path.join(__dirname,'..',name),'utf8');

function harness(storage=new Map(),advanced=false){
 const events=new EventTarget();
 const host=new Element('div');
 const league={options:[{value:'all',dataset:{},textContent:'All'},{value:'sd',dataset:{ar:'الدوري السوداني',en:'Sudan Premier League'},textContent:'Sudan Premier League'}]};
 function Element(tag){
  this.tagName=tag;this.children=[];this.dataset={};this.attrs={};this.events={};
  this.append=(...nodes)=>this.children.push(...nodes);
  this.replaceChildren=()=>{this.children=[]};
  this.setAttribute=(k,v)=>{this.attrs[k]=v};
  this.addEventListener=(k,fn)=>{this.events[k]=fn};
  this.contains=()=>false;
  this.querySelectorAll=()=>[];
  this.focus=()=>{};
 }
 Object.defineProperty(Element.prototype,'lastChild',{get(){return this.children.at(-1)}});
 const find=(predicate,el=host)=>[...(predicate(el)?[el]:[]),...el.children.flatMap(e=>find(predicate,e))];
 const id=x=>find(n=>n.dataset.followFocus===x)[0];
 const doc={documentElement:{lang:'ar'},getElementById:id=>id==='kzFollowPanel'?host:id==='leagueFilter'?league:null,querySelectorAll:()=>[],createElement:t=>new Element(t),addEventListener:events.addEventListener.bind(events),dispatchEvent:events.dispatchEvent.bind(events)};
 const window={addEventListener(){},KoraNotifications:{teams:()=>JSON.parse(storage.get('korazol_notify_teams_v1')||'[]'),leagues:()=>JSON.parse(storage.get('korazol_notify_leagues_v1')||'[]')},KoraArabicLabels:{team:(name,lang)=>lang==='ar'&&name==='Al Hilal Omdurman'?'الهلال السوداني':name}};
 const context={window,document:doc,Event,navigator:{},localStorage:{getItem:k=>storage.get(k)||null,setItem:(k,v)=>storage.set(k,v)},fetch:async url=>({ok:true,json:async()=>String(url).endsWith('/config')?{enabled:false,followRulesVersion:advanced?1:0}:{endpoint:'https://mock.test'}}),URL,setTimeout,clearTimeout,setInterval() {},AbortSignal,
 getFollowedTeams:()=>JSON.parse(storage.get('korazol_followed_teams_v1')||'[]')};
 vm.createContext(context);
 vm.runInContext(code('kz-follow-panel.js'),context);
 vm.runInContext(code('push-client-v5.js'),context);
 const flush=()=>new Promise(resolve=>setImmediate(()=>{window.KoraFollowPanel.render();resolve()}));
 const change=(item,checked)=>{item.checked=checked;item.events.change()};
 const click=item=>item.events.click();
 return {storage,host,id,doc,window,find,flush,change,click};
}
const stable=v=>JSON.parse(JSON.stringify(v));
function storage(){
 return new Map([['korazol_followed_teams_v1','["Al Hilal Omdurman","Real Madrid"]'],['korazol_notify_teams_v1','["Real Madrid"]'],['korazol_notify_leagues_v1','["sd"]'],['korazol_push_types_v2','["goal","kickoff","fulltime"]']]);
}
test('legacy Worker: preferences remain unchanged; in-app spoiler switch is durable and restores only temporary reveal',async()=>{
 const env=harness(storage());await env.flush();
 const {window,id,change,click,storage:s}=env;
 assert.equal(id('kind-goal').disabled,true);
 assert.equal(s.get('korazol_notify_teams_v1'),'["Real Madrid"]');
 change(id('spoiler'),true);
 assert.equal(window.KoraFollowPanel.spoilersHidden(),true);
 assert.equal(window.KoraPush.notifyPreferences().noSpoilers,undefined);
 click(id('reveal'));
 assert.equal(window.KoraFollowPanel.spoilersHidden(),false);
 assert.equal(window.KoraFollowPanel.noSpoilers(),true);
 const second=harness(s);await second.flush();
 assert.equal(second.window.KoraFollowPanel.spoilersHidden(),true);
});
test('supported Worker: team rules follow Arabic team row but store the canonical raw identity, and toggled leagues persist',async()=>{
 const env=harness(storage(),true);await env.flush();
 const {window,id,change,click,storage:s}=env;
 assert.equal(id('team-alhilalomdurman').children[1].textContent,'الهلال السوداني');
 click(id('team-alhilalomdurman'));
 change(id('kind-kickoff'),false);
 change(id('spoiler'),true);
 const prefs=stable(window.KoraPush.notifyPreferences());
 assert.deepEqual(prefs.teams,['Al Hilal Omdurman','Real Madrid']);
 assert.deepEqual(prefs.teamAlerts,[{team:'Al Hilal Omdurman',types:['goal','fulltime']}]);
 assert.equal(prefs.noSpoilers,true);
 assert.deepEqual(prefs.types,['goal','kickoff','fulltime']);
 const second=harness(s,true);await second.flush();
 assert.equal(second.id('kind-kickoff').checked,false);
 second.click(second.id('reset'));
 assert.equal(second.id('kind-kickoff').checked,true);
 second.click(second.id('tab-leagues'));
 assert.equal(second.id('league-sd').checked,true);
 second.change(second.id('league-sd'),false);
 assert.deepEqual(stable(second.window.KoraPush.notifyPreferences().leagues),[]);
 second.doc.documentElement.lang='en';
 second.doc.dispatchEvent(new Event('korazol:language-changed'));
 assert.equal(second.id('tab-leagues').textContent,'My competitions');
});
