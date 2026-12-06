const assert=require('node:assert/strict');const {page,frames}=require('./game.cjs');
(async()=>{
 const h=page(844,390),g=page(844,390),peers=[h,g];h.el('slots').value='3';
 await h.api.enterRoom('create');g.el('roomCode').value=h.api.session().code;await g.api.enterRoom('join');
 await h.api.roomCommand('decision',{target:1,accept:true});await g.api.roomCommand('ready');await h.api.roomCommand('bot',{target:2,team:2,aiLevel:'normal'});await h.api.roomCommand('start');
 async function drain(){for(const p of peers)await p.api.sent();for(const p of peers)await p.api.pollNow();for(const p of peers)await p.api.sent();}
 await drain();
 async function useShield(p){p.api.selectWeapon('shield');p.api.fireWeapon(.5);await drain();await drain();for(let i=0;i<140&&h.api.state.phase!=='aim';i++){frames([h],1);if(i%10===0)await drain();}await drain();}
 await useShield(h);assert.equal(h.api.state.activeIdx,1);await useShield(g);assert.equal(h.api.state.activeIdx,2);await drain();
 assert.equal(h.api.state.tanks[2].isAI,true);assert.equal(g.api.state.tanks[2].isAI,true,'guest learns AI identity');assert.match(g.el('turnStatus').textContent,/الكمبيوتر/);assert.ok(g.el('toastBanner').textContent.includes(g.api.state.tanks[2].name));
 for(let i=0;i<100;i++){frames([h],1);if(i%10===0)await drain();}assert.equal(h.api.state.phase,'aim');assert.equal(g.api.state.phase,'aim');
 for(let i=0;i<20;i++)frames([h],1);await drain();await drain();assert.notEqual(h.api.state.phase,'aim','host performs the bot shot');
 // Round-trip a boundary bounce through authoritative HOST_STATE and snapshot.
 h.api.state.projectiles=[{weapon:h.api.getWeapon('shell'),x:-79,y:200,vx:-8,vy:2,ownerIdx:2,age:10,trail:[],color:'#fbbf24'}];
 frames([h],1);await drain();assert.ok(h.api.state.projectiles[0].vx>0);assert.ok(h.api.state.netImpacts.some(e=>e.kind==='ricochetBounce'));
 frames([h],8);await drain();await g.api.recoverSession(g.api.session());assert.ok(g.api.state.projectiles.length,'snapshot contains the reflected projectile');
 assert.ok(g.api.state.projectiles[0].vx>0);assert.equal(g.api.state.tanks[2].isAI,true);
 const impacts=h.api.state.netImpacts.length;
 h.api.state.projectiles=[{weapon:h.api.getWeapon('shell'),x:-79,y:120,vx:-8,vy:0,ownerIdx:2,age:10,trail:[],color:'#fbbf24'}];
 frames([h],1);assert.equal(h.api.state.projectiles[0].escapedArena,true,'projectile passes through gap');assert.ok(h.api.state.projectiles[0].vx<0);assert.equal(h.api.state.netImpacts.length,impacts);
 frames([h],20);assert.equal(h.api.state.projectiles.length,0);await drain();frames([h],8);await drain();await g.api.recoverSession(g.api.session());assert.equal(g.api.state.projectiles.length,0,'gap escape survives resynchronization');
 console.log('PASS LAN AI name and pacing plus authoritative boundary reflection and snapshot recovery');
})().catch(e=>{console.error(e);process.exitCode=1});
