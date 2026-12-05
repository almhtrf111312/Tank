const assert=require('node:assert/strict');
const {page,frames,setNow}=require('./game.cjs');
(async()=>{
 const host=page(844,390),guest=page(844,390),peers=[host,guest];host.el('slots').value='2';
 await host.api.enterRoom('create');guest.el('roomCode').value=host.api.session().code;await guest.api.enterRoom('join');
 await host.api.roomCommand('decision',{target:1,accept:true});await guest.api.roomCommand('ready');await host.api.roomCommand('start');
 async function drain(){for(const p of peers)await p.api.sent();for(const p of peers)await p.api.pollNow();for(const p of peers)await p.api.sent();}
 await drain();host.api.selectWeapon('shield');host.api.fireWeapon(.5);await drain();
 for(let i=0;i<80&&host.api.state.turnSeq===0;i++){frames([host],5);await drain();}
 assert.equal(host.api.state.activeIdx,1);assert.equal(guest.api.state.activeIdx,1);
 for(const p of peers){const mask=p.api.terrain(),w=p.api.WORLD_W;mask.fill(0);for(let y=500;y<900;y++)mask.fill(1,y*w,(y+1)*w);for(let y=340;y<500;y++)mask.fill(1,y*w+300,y*w+800);}
 const t=host.api.state.tanks[1];t.x=250;t.y=488;t.vx=t.vy=0;t.wasGrounded=true;t.fuel=100;
 host.api.state.tanks[0].x=1300;setNow(2000);host.api.publishHostState();await drain();frames([guest],20);
 guest.el('btnRight').dispatch('pointerdown',{pointerType:'touch',pointerId:1,button:0,preventDefault(){}});
 let climbing=false;
 for(let i=0;i<150;i+=5){frames([guest],5);await drain();frames([host],5);if(t.wallGrip)climbing=true;await drain();}
 guest.el('btnRight').dispatch('pointerup',{pointerId:1});await drain();frames([guest],10);await drain();frames([host],10);await drain();frames([guest],20);
 assert.ok(climbing,'host executes guest wall climbing');assert.ok(t.x>300&&t.y<340,'host reaches wall top');
 assert.ok(Math.abs(guest.api.state.tanks[1].x-t.x)<3,'guest receives authoritative position');
 assert.ok(Math.abs(guest.api.state.tanks[1].y-t.y)<3,'guest receives authoritative height');
 console.log('PASS LAN guest input, host-authoritative wall climb and synchronized pose');
})().catch(e=>{console.error(e);process.exitCode=1});
