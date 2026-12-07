import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import vm from 'node:vm';
test('push event runs without a window and restricts notification links to the app',async()=>{
  const handlers={},shown=[];
  const self={addEventListener:(type,handler)=>handlers[type]=handler,registration:{scope:'https://fwadh486-lab.github.io/kora-.zool/',showNotification:async(title,options)=>shown.push({title,options})},location:{origin:'https://fwadh486-lab.github.io'}};
  vm.runInNewContext(readFileSync(new URL('../sw.js',import.meta.url),'utf8'),{self,URL,Date});
  let pending;
  handlers.push({data:{json:()=>({title:'هدف!',body:'2 - 1',tag:'goal-1',url:'https://evil.example/'})},waitUntil:p=>pending=p});
  await pending;
  assert.equal(shown.length,1);
  assert.equal(shown[0].title,'هدف!');
  assert.equal(shown[0].options.data.url,self.registration.scope);
  assert.match(shown[0].options.icon,/kora-zol-icon-192.png$/);
  handlers.push({data:{json:()=>({title:'نهاية المباراة',url:self.registration.scope+'?team=Arsenal'})},waitUntil:p=>pending=p});
  await pending;
  assert.equal(shown[1].options.data.url,self.registration.scope+'?team=Arsenal');
});

test('snapshot fetch serves its saved copy on upstream error without masking a 404',async()=>{
  const handlers={},writes=[];
  const url='https://example.com/kora/data/fixtures.json';
  const saved=new Response('{"matches":[]}');
  const cache={match:async request=>request.url===url?saved:undefined,put:async(...args)=>writes.push(args)};
  let upstream=new Response('temporary failure',{status:503});
  const self={addEventListener:(name,handler)=>handlers[name]=handler,registration:{scope:'https://example.com/kora/'},location:{origin:'https://example.com'}};
  vm.runInNewContext(readFileSync(new URL('../sw.js',import.meta.url),'utf8'),{self,URL,Request,Response,caches:{open:async()=>cache},fetch:async()=>upstream});
  const checked=()=>new Promise(response=>handlers.fetch({request:new Request(url+'?v=45'),respondWith:response,waitUntil:()=>{}}));
  assert.equal(await checked(),saved);
  upstream=new Response(null,{status:404});assert.equal((await checked()).status,404);
  assert.equal(writes.length,0);
  let handled=false;
  handlers.fetch({request:{url:'https://example.com/kora/mistyped.html',method:'GET',mode:'navigate'},respondWith:()=>handled=true});
  assert.equal(handled,false);
});
