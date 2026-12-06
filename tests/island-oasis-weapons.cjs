const assert=require('node:assert/strict');
const {page,frames}=require('./game.cjs');
(async()=>{
 const p=page(844,390),a=p.api;p.el('seatCount').value='3';a.config.mode='pvp';a.config.format='teams';
 const hashes=[];for(const theme of ['island','oasis']){a.config.theme=theme;a.startNewGame(612,0);const hash=a.mask();a.render();a.startNewGame(612,0);assert.equal(a.mask(),hash);hashes.push(hash);}
 assert.notEqual(hashes[0],hashes[1],'distinct deterministic terrain');
 // Freeze applies to enemies in the blast, not the shooter or an ally; it lasts only their next turn.
 a.startNewGame(613,0);const [shooter,ally,enemy]=a.state.tanks;shooter.team=ally.team=0;enemy.team=1;
 Object.assign(shooter,{x:450,y:400});Object.assign(ally,{x:495,y:400});Object.assign(enemy,{x:510,y:400});
 shooter.selectedWeapon='freeze';a.state.turnFired=true;const hp=enemy.hp,allyHp=ally.hp;
 a.onProjectileImpact({weapon:a.getWeapon('freeze'),x:510,y:392,vx:0,ownerIdx:0},enemy);
 assert.ok(enemy.hp<hp&&hp-enemy.hp<=18);assert.equal(enemy.freezePending,true);assert.ok(!ally.freezePending&&!shooter.freezePending);assert.equal(ally.hp,allyHp);
 a.beginTurn(2,0);assert.equal(enemy.fuel,70);assert.equal(enemy.freezePending,false);assert.equal(enemy.freezeActive,true);assert.match(p.el('turnStatus').textContent,/70/);
 a.beginTurn(0,0);a.beginTurn(2,0);assert.equal(enemy.fuel,100);assert.equal(enemy.freezeActive,false);
 // A shell lands and rolls on a flat surface, then detonates after its fuse.
 a.config.format='free';a.startNewGame(614,0);const terrain=a.terrain(),w=a.WORLD_W;terrain.fill(0);for(let y=500;y<900;y++)terrain.fill(1,y*w,(y+1)*w);
 a.state.tanks[0].x=100;a.state.tanks[1].x=1300;a.state.tanks[2].x=1450;a.state.tanks[0].selectedWeapon='roller';a.state.turnFired=true;a.state.phase='firing';
 let shot={weapon:a.getWeapon('roller'),x:400,y:496,vx:4,vy:4,ownerIdx:0,age:10,trail:[],color:'#fbbf24'};a.state.projectiles=[shot];
 a.stepPhysics();assert.equal(shot.rolling,true);const start=shot.x;for(let i=0;i<50;i++)a.stepPhysics();assert.ok(shot.x>start+50,'rolls across the surface');a.render();assert.ok(a.state.projectiles.length);
 for(let i=0;i<80&&a.state.projectiles.length;i++)a.stepPhysics();assert.equal(a.state.projectiles.length,0,'fuse explodes after two seconds');
 // Rolling into an enemy detonates before the timer and respects damage cap.
 a.startNewGame(615,0);terrain.fill(0);for(let y=500;y<900;y++)terrain.fill(1,y*w,(y+1)*w);
 const foe=a.state.tanks[1];Object.assign(foe,{x:460,y:488,vx:0,vy:0});a.state.tanks[0].x=100;a.state.tanks[2].x=1400;a.state.tanks[0].selectedWeapon='roller';a.state.phase='firing';a.state.turnFired=true;
 shot={weapon:a.getWeapon('roller'),x:410,y:499,vx:4,vy:0,ownerIdx:0,age:10,trail:[],color:'#fbbf24',rolling:true,rollTimer:120};a.state.projectiles=[shot];const before=foe.hp;
 for(let i=0;i<40&&a.state.projectiles.length;i++)a.stepPhysics();assert.equal(a.state.projectiles.length,0);assert.ok(before-foe.hp>0&&before-foe.hp<=28);
 // Real HTTP authority, guest state, expiry and snapshot recovery.
 const h=page(844,390),g=page(844,390),peers=[h,g];h.options.find(o=>o.dataset.theme==='oasis').click();await h.api.enterRoom('create');g.el('roomCode').value=h.api.session().code;await g.api.enterRoom('join');await h.api.roomCommand('decision',{target:1,accept:true});await g.api.roomCommand('ready');await h.api.roomCommand('start');
 async function drain(){for(const q of peers)await q.api.sent();for(const q of peers)await q.api.pollNow();for(const q of peers)await q.api.sent();}
 await drain();assert.equal(h.api.config.theme,'oasis');assert.equal(g.api.config.theme,'oasis');assert.equal(h.api.mask(),g.api.mask());
 h.api.selectWeapon('freeze');h.api.fireWeapon(.5);await drain();await drain();let bullet=h.api.state.projectiles[0],victim=h.api.state.tanks[1];Object.assign(bullet,{x:victim.x-26,y:victim.y-6,vx:8,vy:0,age:10});
 frames([h],2);assert.equal(victim.freezePending,true);await drain();frames([h],8);await drain();await g.api.recoverSession(g.api.session());assert.equal(g.api.state.tanks[1].freezePending,true,'pending freeze survives snapshot');
 for(let i=0;i<360&&h.api.state.turnSeq===0;i++){frames([h],1);if(i%15===0)await drain();}await drain();
 assert.equal(h.api.state.turnSeq,1);assert.equal(victim.fuel,70);assert.equal(g.api.state.tanks[1].fuel,70);assert.equal(g.api.state.tanks[1].freezeActive,true);
 await g.api.recoverSession(g.api.session());assert.equal(g.api.state.tanks[1].fuel,70);assert.equal(g.api.state.tanks[1].freezeActive,true);
 g.api.selectWeapon('shield');g.api.fireWeapon(.5);await drain();await drain();frames([h],240);await drain();assert.equal(h.api.state.activeIdx,0);
 // Launch roller from a controlled point near the existing terrain and recover during rolling.
 h.api.selectWeapon('roller');h.api.fireWeapon(.5);await drain();await drain();bullet=h.api.state.projectiles[0];let x=800,y=0;while(y<850&&!h.api.isSolid(x,y))y++;
 h.api.state.tanks[0].x=150;h.api.state.tanks[1].x=1450;Object.assign(bullet,{x,y:y-3,vx:3,vy:4,age:10});frames([h],1);assert.equal(bullet.rolling,true);
 await drain();frames([h],8);await drain();await g.api.recoverSession(g.api.session());assert.ok(g.api.state.projectiles.some(q=>q.rolling&&q.weapon.id==='roller'),'rolling state survives snapshot');g.api.render();
 console.log('PASS island/oasis, freeze one-turn fuel and team rules, rolling bomb, LAN and recovery');
})().catch(e=>{console.error(e);process.exitCode=1});
