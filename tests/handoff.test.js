// Run with Node 18+. All inputs are local fixtures, no websites contacted.
const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const src = require('fs').readFileSync(__dirname + '/../app/src/main/assets/handoff.js','utf8');
function setup(url='https://web.sanguosha.com/10/pc/index.php?channel_id=320061',frame=false,WebSocket) {
  let now=1000, interval, unload;
  const messages=[], calls=[], entries=[];
  const w={
    WebSocket,
    location:new URL(url),
    Jiangdu:{postMessage: m=>messages.push(m)},
    setInterval:f=>(interval=f,1),clearInterval:()=>{interval=null;},
    addEventListener:(e,f)=>{if(e==='pagehide')unload=f;},
    Date:{now:()=>now},Laya:{Browser:{window:{fontLoaded:true}}}
  };
  w.top=frame?{}:w;w.window=w;
  vm.runInNewContext(src,w);
  const game={
    parseConfiged:true,preloaded:true,CheckLoaded(){return true;},
    EnterLoginScene(flag){/* fontLoaded */entries.push(flag);},
    platformLoginBack(result){calls.push(result);this.EnterLoginScene(true);}
  };
  return {w,messages,calls,entries,game,leave:()=>unload(),
    tick:(dt=125)=>{now+=dt;interval?.();},
    send:(channel_id="320061")=> w.Jiangdu.onmessage?.({data:JSON.stringify({
      account:'demo',token:'fake',sign:'sample',timestamp:10,channel_id
    })})};
}
class Socket extends EventTarget {
  opened(){this.dispatchEvent(new Event('open'));}
  closed(clean){this.dispatchEvent(Object.assign(new Event('close'),{code:clean?1000:1006,wasClean:clean}));}
}
test('Only loss of the last established socket triggers a disruption signal',()=>{
  const a=setup(undefined,false,Socket);
  a.w.Sgs=a.game; a.send();assert.equal(a.messages.at(-1),'delivered');
  const s1=new a.w.WebSocket(),s2=new a.w.WebSocket();
  s1.opened();s2.opened();a.tick(4000);
  s1.closed(false);assert.equal(a.messages.at(-1),'delivered');
  s2.closed(false);assert.equal(a.messages.at(-1),'socket-down');
  new a.w.WebSocket().opened();assert.equal(a.messages.at(-1),'socket-up');
  assert.equal(a.calls.length,1);
});
test('Short connections and normal closes leave the game running',()=>{
  const a=setup(undefined,false,Socket);
  const s1=new a.w.WebSocket();s1.opened();a.tick(250);s1.closed(false);
  const s2=new a.w.WebSocket();s2.opened();a.tick(5000);s2.closed(true);
  assert.deepEqual(a.messages,['ready:320061']);
});
test('Only the exact main game page may request data',()=>{
  const u='https://web.sanguosha.com/10/pc/index.php?channel_id=320061';
  for(const bad of [u+'#x',u+'&channel_id=320061',u.replace('320061','320023'),u.replace('https','http'),
    u.replace('web.','test.'),u.replace('/10/','/login/')])assert.deepEqual(setup(bad).messages,[]);
  assert.deepEqual(setup(u,true).messages,[]);
});
test('Waits for the game and font, handoff exactly once, channel preserved',()=>{
  const a=setup();
  assert.deepEqual(a.messages,['ready:320061']);
  a.send();a.tick();a.tick();a.w.channel_id='chat';a.w.ReqObj={channel_id:'chat',lang:1};
  a.game.preloaded=false;a.w.Sgs=a.game;a.game.EnterLoginScene(false);a.tick();
  assert.equal(a.entries.length,0);
  a.game.preloaded=true;a.w.Laya.Browser.window.fontLoaded=false;a.tick();a.tick();
  assert.equal(a.calls.length,0);
  a.w.Laya.Browser.window.fontLoaded=true;a.tick();
  a.send();a.tick();
  assert.equal(a.calls.length,1);assert.equal(a.calls[0].data.channel_id,'320061');
  assert.equal(a.calls[0].data.lang,1);assert.deepEqual(a.entries,[true]);
  assert.deepEqual(a.messages,['ready:320061','engine','resources','font','entering','delivered']);
});
test('Game loaded before grant; late entry fallback',()=>{
  const a=setup();
  a.game.platformLoginBack=r=>a.calls.push(r);
  a.w.Sgs=a.game;a.game.EnterLoginScene(false);a.tick();
  assert.equal(a.entries.length,0);a.send();a.tick(400);
  assert.deepEqual(a.entries,[true]);assert.equal(a.calls.length,1);
});
test('Rejects cross-channel response',()=>{
  const a=setup();a.w.Sgs=a.game;a.send('120061');a.tick();
  assert.equal(a.calls.length,0);assert.equal(a.messages.at(-1),'failed');
});
test('Older Steam channel',()=>{
  const a=setup('https://web.sanguosha.com/10/pc/index.php?channel_id=120061');
  a.w.Sgs=a.game;a.send('120061');assert.equal(a.calls[0].data.channel_id,'120061');
});
test('Page exit or load timeout cannot reuse a grant',()=>{
  const a=setup();a.leave();a.send();a.w.Sgs=a.game;a.tick();assert.equal(a.calls.length,0);
  const b=setup();b.send();b.tick(241000);b.w.Sgs=b.game;b.tick();
  assert.equal(b.messages.at(-1),'timeout');assert.equal(b.calls.length,0);
});
test('Missing game credentials wait until the game is ready',()=>{
  const a=setup();a.w.AccountInfo={Self:{}};a.w.Sgs=a.game;a.send();a.tick(420);
  assert.equal(a.entries.length,0);a.w.AccountInfo.Self.Ticket='dummy';a.tick();
  assert.deepEqual(a.entries,[true]);assert.equal(a.calls.length,1);
});
test('A platform exception after entering cannot report delivery',()=>{
  const a=setup();
  a.game.platformLoginBack=function(){this.EnterLoginScene(true);throw Error('private details');};
  a.w.Sgs=a.game;a.send();a.tick(500);
  assert.deepEqual(a.entries,[true]);
  assert.deepEqual(a.messages,['ready:320061','entering','failed']);
});
test('An asynchronous platform failure wins over an early entry',async()=>{
  const a=setup();
  a.game.platformLoginBack=async function(){this.EnterLoginScene(true);throw Error('private details');};
  a.w.Sgs=a.game;a.send();a.tick(500);
  await new Promise(resolve=>setImmediate(resolve));
  assert.deepEqual(a.messages,['ready:320061','entering','failed']);
});
test('No entry on stale game after a grant was submitted, no replay',()=>{
  for(const change of [
    a=>{a.w.Sgs=undefined;},
    a=>{a.w.Sgs={...a.game,EnterLoginScene(){a.entries.push('new');}};},
    a=>{a.game.EnterLoginScene=()=>a.entries.push('changed');},
    a=>{vm.runInContext('delete window.Sgs', a.w);}
  ]){
    const a=setup();
    a.game.platformLoginBack=r=>a.calls.push(r);
    a.w.Sgs=a.game;a.send();
    const stale=a.game.EnterLoginScene.bind(a.game);
    change(a);a.tick(500);stale(true);a.send();a.tick();
    assert.deepEqual(a.messages,['ready:320061','entering','replaced']);
    assert.equal(a.calls.length,1);assert.deepEqual(a.entries,[]);
  }
});
test('A replacement inside platformLoginBack cannot confirm the old entry',()=>{
  const a=setup();
  a.game.platformLoginBack=function(){this.EnterLoginScene(true);this.EnterLoginScene=()=>{};};
  a.w.Sgs=a.game;a.send();a.tick();
  assert.deepEqual(a.messages,['ready:320061','entering','replaced']);
});
test('Before submission a new game can still replace a loading export',()=>{
  const a=setup();
  const b=setup();
  a.game.preloaded=false;a.w.Sgs=a.game;a.send();a.w.Sgs=null;a.tick();
  a.w.Sgs=b.game;a.tick();
  assert.deepEqual(a.messages,['ready:320061','resources','engine','entering','delivered']);
  assert.equal(a.calls.length,0);assert.equal(b.calls.length,1);
});
test('An unsolicited false entry cannot skip the wait for a platform callback',()=>{
  const a=setup();
  a.game.platformLoginBack=r=>a.calls.push(r);
  a.w.Sgs=a.game;a.send();a.game.EnterLoginScene(false);a.tick(349);
  assert.deepEqual(a.messages,['ready:320061','entering']);
  assert.deepEqual(a.entries,[]);
  a.game.EnterLoginScene(true);a.tick(500);
  assert.deepEqual(a.entries,[true]);assert.equal(a.calls.length,1);
  assert.deepEqual(a.messages,['ready:320061','entering','delivered']);
});
test('Repeated loading polls never disclose login data or repeat the current phase',()=>{
  const a=setup();
  a.game.parseConfiged=false;a.game.preloaded=false;
  a.w.Sgs=a.game;a.send();a.tick();a.game.parseConfiged=true;a.tick();
  a.game.preloaded=true;a.game.CheckLoaded=()=>false;a.tick();
  a.tick(241000);a.tick();
  assert.deepEqual(a.messages,['ready:320061','resources','timeout']);
});
