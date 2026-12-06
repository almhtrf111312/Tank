const assert=require('node:assert/strict');const {page,frames}=require('./game.cjs');
(async()=>{
 const p=page(844,390),a=p.api;a.config.mode='pvp';p.el('seatCount').value='2';
 function setup(){a.startNewGame(992,0);a.state.wind=0;const terrain=a.terrain(),w=a.WORLD_W;terrain.fill(0);for(let y=700;y<900;y++)terrain.fill(1,y*w,(y+1)*w);const [shooter,t]=a.state.tanks;Object.assign(shooter,{x:120,y:688,slope:0,vx:0,vy:0});Object.assign(t,{x:800,y:688,slope:0,shield:2,vx:0,vy:0,hp:100,maxHp:100});a.state.phase='firing';a.state.turnFired=true;a.state.shotDamage={};return {shooter,t,c:a.shieldCenter(t)};}
 let {shooter,t,c}=setup(),r=a.SHIELD_RADIUS;const toPoint=(angle,d)=>({x:c.x+Math.cos(angle*Math.PI/180)*d,y:c.y+Math.sin(angle*Math.PI/180)*d});
 for(const angle of [-139,-121,-90,-59,-41,-15,0,17,163,180,-165]){let q=toPoint(angle,r+40);assert.ok(a.shieldCrossing(t,q.x,q.y,c.x,c.y),'covered '+angle);}
 for(const angle of [-39,-28,-17,-163,-152,-141,90]){let q=toPoint(angle,r+40);assert.equal(a.shieldCrossing(t,q.x,q.y,c.x,c.y),null,'gap '+angle);}
 for(const angle of [-90,-43,-137,0,180]){
  ({shooter,t,c}=setup());let q=toPoint(angle,r+20),dx=(c.x-q.x)/Math.hypot(c.x-q.x,c.y-q.y),dy=(c.y-q.y)/Math.hypot(c.x-q.x,c.y-q.y);
  let shot={weapon:a.getWeapon('blackhole'),x:q.x,y:q.y,vx:dx*28,vy:dy*28,ownerIdx:0,age:10,trail:[],color:'#a855f7'};a.state.projectiles=[shot];const before=a.mask();frames([p],2);
  assert.equal(a.state.projectiles.length,0,'blackhole projectile stopped '+angle);assert.equal(a.state.blackHoles.length,0,'no black hole spawns '+angle);assert.equal(t.hp,100,'blackhole hp angle '+angle);assert.equal(a.mask(),before);assert.ok(t.shieldFlash>0);
 }
 // An incoming laser pointed at each lit arc stops at the arc, without damage or knockback.
 for(const angle of [-90,-43,-137,0,180]){
  ({shooter,t,c}=setup());const q=toPoint(angle,240),ang=Math.atan2(c.y-q.y,c.x-q.x);Object.assign(shooter,{x:q.x,y:q.y+10,slope:0});const hp=t.hp;
  a.fireBeam({tank:shooter,angle:ang,weapon:a.getWeapon('kame')});const beam=a.state.beams.at(-1);
  assert.equal(t.hp,hp,'laser blocked '+angle);assert.equal(t.vx,0);assert.equal(t.vy,0);assert.ok(t.shieldFlash>0);assert.ok(Math.abs(Math.hypot(beam.x2-c.x,beam.y2-c.y)-r)<.01,'beam ends on shield');
 }
 // A grazing beam core that overlaps an arc is blocked, but a centred beam can pass the opening.
 for(const [angle,blocked] of [[-39,true],[-28,false]]){
  ({shooter,t,c}=setup());const q=toPoint(angle,240),ang=Math.atan2(c.y-q.y,c.x-q.x);Object.assign(shooter,{x:q.x,y:q.y+10,slope:0});a.fireBeam({tank:shooter,angle:ang,weapon:a.getWeapon('kame')});
  assert.equal(t.hp===100,blocked,'laser gap edge '+angle);
 }
 // A shot from the gap and a black hole created inside still work.
 ({shooter,t,c}=setup());let q=toPoint(-28,r+20);a.state.projectiles=[{weapon:a.getWeapon('blackhole'),x:q.x,y:q.y,vx:(c.x-q.x)*.45,vy:(c.y-q.y)*.45,ownerIdx:0,age:10,trail:[],color:'#a855f7'}];for(let i=0;i<10&&!a.state.blackHoles.length;i++)frames([p],1);assert.equal(a.state.blackHoles.length,1,'blackhole can enter gap');
 ({shooter,t,c}=setup());a.onProjectileImpact({weapon:a.getWeapon('blackhole'),x:c.x,y:c.y-20,vx:1,ownerIdx:0,color:'#a855f7'});assert.equal(a.state.blackHoles.length,1,'blackhole inside activates');frames([p],1);assert.notEqual(t.vy,0,'internal gravity affects tank');
 // Existing outside black hole cannot pull or blast through a shield segment.
 ({shooter,t,c}=setup());let external=toPoint(-90,r+35);a.state.blackHoles=[{x:external.x,y:external.y,angle:0,life:2,weapon:a.getWeapon('blackhole'),ownerIdx:0}];frames([p],1);assert.ok(Math.abs(t.vx)<1e-8,'external pull blocked');const oldHp=t.hp;frames([p],1);assert.equal(t.hp,oldHp,'external blast blocked');
 // Outgoing laser remains able to leave its owner's shield.
 ({shooter,t,c}=setup());Object.assign(shooter,{x:c.x,y:c.y-20,shield:0});a.state.turnFired=true;const initial=t.hp;a.fireBeam({tank:shooter,angle:Math.PI/2,weapon:a.getWeapon('kame')});assert.ok(t.hp<initial,'laser originating inside remains effective');
 if(process.env.TANK_TEST_PORT){
  const h=page(844,390),g=page(844,390),peers=[h,g];await h.api.enterRoom('create');g.el('roomCode').value=h.api.session().code;await g.api.enterRoom('join');await h.api.roomCommand('decision',{target:1,accept:true});await g.api.roomCommand('ready');await h.api.roomCommand('start');
  async function drain(){for(const p of peers)await p.api.sent();for(const p of peers)await p.api.pollNow();for(const p of peers)await p.api.sent();}
  async function advance(){for(let i=0;i<350&&h.api.state.phase!=='aim';i++){frames([h],1);if(i%15===0)await drain();}await drain();assert.equal(h.api.state.phase,'aim');}
  await drain();h.api.selectWeapon('shield');h.api.fireWeapon(.5);await drain();await drain();await advance();assert.equal(h.api.state.activeIdx,1);
  const victim=h.api.state.tanks[0],before=victim.hp;g.api.selectWeapon('blackhole');g.api.fireWeapon(.5);await drain();await drain();let b=h.api.state.projectiles[0];assert.ok(b,'host launches black hole');let center=h.api.shieldCenter(victim),ang=(victim.slope||0)-Math.PI/2,dx=Math.cos(ang),dy=Math.sin(ang);
  Object.assign(b,{x:center.x+dx*(r+10),y:center.y+dy*(r+10),vx:-dx*16,vy:-dy*16,age:10});for(let i=0;i<5&&!h.api.state.netImpacts.some(e=>e.kind==='shieldBlock');i++)frames([h],1);
  assert.ok(h.api.state.netImpacts.some(e=>e.kind==='shieldBlock'),'network blackhole blocked');assert.equal(victim.hp,before);assert.equal(h.api.state.blackHoles.length,0);await drain();frames([h],8);await drain();assert.equal(g.api.state.tanks[0].hp,before);assert.ok(g.api.state.tanks[0].shieldFlash>0,'guest sees blackhole block');await g.api.recoverSession(g.api.session());assert.equal(g.api.state.tanks[0].shield,2);
  await advance();assert.equal(h.api.state.activeIdx,0);h.api.selectWeapon('heal');h.api.fireWeapon(.5);await drain();await drain();await advance();assert.equal(h.api.state.activeIdx,1);assert.equal(victim.shield,1);
  g.api.selectWeapon('kame');g.api.fireWeapon(.5);await drain();await drain();const pb=h.api.state.pendingBeam;assert.ok(pb,'host prepares laser');center=h.api.shieldCenter(victim);ang=(victim.slope||0)-Math.PI/2;dx=Math.cos(ang);dy=Math.sin(ang);pb.tank.slope=0;pb.tank.x=center.x+dx*240;pb.tank.y=center.y+dy*240+10;pb.angle=Math.atan2(-dy,-dx);pb.timer=1;
  const priorImpact=h.api.state.impactSerial,laserHp=victim.hp;frames([h],1);assert.equal(victim.hp,laserHp);assert.ok(h.api.state.netImpacts.some(e=>e.id>priorImpact&&e.kind==='shieldBlock'),'network laser blocked');await drain();frames([h],8);await drain();assert.equal(g.api.state.tanks[0].hp,laserHp);assert.ok(g.api.state.tanks[0].shieldFlash>0,'guest sees laser block');await g.api.recoverSession(g.api.session());assert.equal(g.api.state.tanks[0].hp,laserHp);
 }
 console.log('PASS wider upper shield, shorter side arcs, shifted gaps, blackhole and beam behavior');
})().catch(e=>{console.error(e);process.exitCode=1});
