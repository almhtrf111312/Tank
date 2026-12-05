const assert=require('node:assert/strict');
const {page,frames}=require('./game.cjs');
(async()=>{
  const p=page(844,390),a=p.api;a.config.mode='pvp';p.el('seatCount').value='2';
  const hashes=[];
  for(const theme of ['city','winter']){
    a.config.theme=theme;a.startNewGame(928,0);const first=a.mask();a.render();
    a.startNewGame(928,0);assert.equal(a.mask(),first,theme+' is deterministic');hashes.push(first);
    assert.equal(a.state.tanks.length,2);for(const tank of a.state.tanks)assert.ok(Number.isFinite(tank.y));
  }
  assert.notEqual(hashes[0],hashes[1],'different terrain profiles');
  let enemy=a.state.tanks[1],hp=enemy.hp,mask=a.mask();
  a.onProjectileImpact({weapon:a.getWeapon('smoke_screen'),x:enemy.x,y:enemy.y,ownerIdx:0});
  assert.equal(a.state.smokeClouds.length,1);assert.equal(enemy.hp,hp);assert.equal(a.mask(),mask,'smoke does not deform terrain');a.render();
  a.beginTurn(1);assert.equal(a.state.smokeClouds.length,1,'smoke persists through opponent turn');
  a.beginTurn(0);assert.equal(a.state.smokeClouds.length,0,'smoke expires before next owner turn');
  a.onProjectileImpact({weapon:a.getWeapon('smoke_screen'),x:500,y:500,ownerIdx:0});a.startNewGame(929,0);assert.equal(a.state.smokeClouds.length,0,'new game clears smoke');
  // A shell hits a vertical wall, bounces without damage or deformation, then explodes on the next collision.
  const terrain=a.terrain(),w=a.WORLD_W;terrain.fill(0);for(let y=0;y<900;y++)terrain.fill(1,y*w+800,y*w+820);
  const shot={weapon:a.getWeapon('ricochet'),x:795,y:300,vx:9,vy:0,ownerIdx:0,age:10,trail:[],bouncesLeft:1,color:'#fbbf24'};
  a.state.tanks.forEach((t,i)=>{t.x=100+i*200;t.y=700;});a.state.phase='firing';a.state.turnFired=true;a.state.projectiles=[shot];mask=a.mask();a.stepPhysics();
  assert.equal(shot.bouncesLeft,0);assert.ok(shot.vx<0,'reflects from wall');assert.equal(a.mask(),mask,'bounce does not create a crater');
  assert.ok(a.state.netImpacts.some(e=>e.kind==='ricochetBounce'));a.render();
  // Force a second collision against another wall.
  for(let y=0;y<900;y++)terrain.fill(1,y*w+760,y*w+770);
  for(let i=0;i<20&&a.state.projectiles.length;i++)a.stepPhysics();
  assert.equal(a.state.projectiles.length,0);assert.ok(a.state.netImpacts.some(e=>e.weaponId==='ricochet'&&e.kind==='ricochet'));
  a.startNewGame(930,0);enemy=a.state.tanks[1];hp=enemy.hp;a.state.turnFired=true;
  a.onProjectileImpact({weapon:a.getWeapon('ricochet'),x:enemy.x,y:enemy.y,vx:5,ownerIdx:0},enemy);
  assert.ok(hp-enemy.hp>0&&hp-enemy.hp<=28,'direct hit respects attack cap');
  // Actual Java HTTP room, host-state and snapshot recovery.
  const h=page(844,390),g=page(844,390),players=[h,g];
  h.options.find(o=>o.dataset.theme==='city').click();
  await h.api.enterRoom('create');g.el('roomCode').value=h.api.session().code;await g.api.enterRoom('join');
  await h.api.roomCommand('decision',{target:1,accept:true});await g.api.roomCommand('ready');await h.api.roomCommand('start');
  async function drain(){for(const q of players)await q.api.sent();for(const q of players)await q.api.pollNow();for(const q of players)await q.api.sent();}
  await drain();assert.equal(h.api.config.theme,'city');assert.equal(g.api.config.theme,'city');assert.equal(h.api.mask(),g.api.mask());
  h.api.selectWeapon('smoke_screen');h.api.fireWeapon(.5);await drain();frames([h],350);await drain();
  assert.equal(h.api.state.smokeClouds.length,1);assert.deepEqual(JSON.parse(JSON.stringify(g.api.state.smokeClouds)),JSON.parse(JSON.stringify(h.api.state.smokeClouds)),'result synchronizes cloud');
  await g.api.recoverSession(g.api.session());assert.equal(g.api.state.smokeClouds.length,1,'snapshot restores smoke');g.api.render();
  g.api.selectWeapon('shell');g.api.fireWeapon(.5);await drain();await drain();frames([h],350);await drain();
  assert.equal(h.api.state.smokeClouds.length,0);assert.equal(g.api.state.smokeClouds.length,0,'expiry synchronized');
  console.log('PASS deterministic new maps, smoke lifetime and snapshot sync, ricochet reflection, damage and render');
})().catch(e=>{console.error(e);process.exitCode=1});
