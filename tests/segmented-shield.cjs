const assert=require('node:assert/strict');const {page,frames}=require('./game.cjs');
(async()=>{
 const p=page(844,390),a=p.api;p.el('seatCount').value='2';a.config.mode='pvp';a.startNewGame(255,0);
 const [owner,t]=a.state.tanks;const land=a.terrain(),width=a.WORLD_W;land.fill(0);for(let y=700;y<900;y++)land.fill(1,y*width,(y+1)*width);Object.assign(owner,{x:150,y:688});Object.assign(t,{x:700,y:688,shield:2,slope:0});let c=a.shieldCenter(t),r=a.SHIELD_RADIUS;
 const point=(deg,d=r*1.5)=>({x:c.x+Math.cos(deg*Math.PI/180)*d,y:c.y+Math.sin(deg*Math.PI/180)*d});
 for(const deg of [-90,-10,-175,-43,-137]){const q=point(deg);assert.ok(a.shieldCrossing(t,q.x,q.y,c.x,c.y),'solid segment '+deg);}
 for(const deg of [-28,-152,90]){const q=point(deg);assert.equal(a.shieldCrossing(t,q.x,q.y,c.x,c.y),null,'opening '+deg);}
 const out=point(-90);assert.equal(a.shieldCrossing(t,c.x,c.y,out.x,out.y),null,'outbound projectile not blocked');
 // Rotation and high-speed crossing use the same shield arcs as rendering.
 t.slope=Math.PI/2;c=a.shieldCenter(t);const rotated=point(0);assert.ok(a.shieldCrossing(t,rotated.x,rotated.y,c.x,c.y));t.slope=0;c=a.shieldCenter(t);
 function fire(x,y,vx,vy,id='shell',extra={}){a.state.phase='firing';a.state.turnFired=true;a.state.shotDamage={};a.state.projectiles=[{weapon:a.getWeapon(id),x,y,vx,vy,ownerIdx:0,age:10,trail:[],color:'#fff',...extra}];}
 const hp=t.hp,mask=a.mask();fire(c.x,c.y-r-20,0,60);a.stepPhysics();assert.equal(a.state.projectiles.length,0);assert.equal(t.hp,hp);assert.equal(a.mask(),mask,'blocked shot does not explode or carve');assert.ok(t.shieldFlash>0);a.render();
 // The gap and attacks originating inside do full damage, not the old flat 40% reduction.
 let q=point(-28,r+12);fire(q.x,q.y,(c.x-q.x)*.42,(c.y-q.y)*.42);for(let i=0;i<10&&a.state.projectiles.length;i++)a.stepPhysics();assert.ok(t.hp<hp,'gap hit damages tank');
 t.hp=100;t.vx=t.vy=0;fire(c.x,c.y-35,0,20);for(let i=0;i<6&&a.state.projectiles.length;i++)a.stepPhysics();assert.equal(t.hp,65,'shot from inside deals full direct damage');
 t.hp=100;t.vx=t.vy=0;a.state.hitStop=0;c=a.shieldCenter(t);fire(c.x,c.y-r-8,0,16,'roller',{rolling:true,rollTimer:100});a.stepPhysics();assert.equal(a.state.projectiles.length,0);assert.equal(t.hp,100,'rolling projectile is blocked without explosion');
 // External explosion and freeze are screened; internal splash is not.
 a.state.shotDamage={};a.onProjectileImpact({weapon:a.getWeapon('freeze'),x:c.x,y:c.y-r-5,ownerIdx:0});assert.equal(t.hp,100);assert.ok(!t.freezePending);
 a.state.shotDamage={};a.onProjectileImpact({weapon:a.getWeapon('freeze'),x:c.x,y:c.y-10,ownerIdx:0});assert.ok(t.hp<100);assert.equal(t.freezePending,true);
 if(!process.env.TANK_TEST_PORT){console.log('PASS shield local geometry, blocked and inside impacts');return;}
 const h=page(844,390),g=page(844,390),peers=[h,g];await h.api.enterRoom('create');g.el('roomCode').value=h.api.session().code;await g.api.enterRoom('join');await h.api.roomCommand('decision',{target:1,accept:true});await g.api.roomCommand('ready');await h.api.roomCommand('start');
 async function drain(){for(const p of peers)await p.api.sent();for(const p of peers)await p.api.pollNow();for(const p of peers)await p.api.sent();}await drain();
 h.api.selectWeapon('shield');h.api.fireWeapon(.5);await drain();await drain();frames([h],240);await drain();assert.equal(g.api.state.tanks[0].shield,2);await g.api.recoverSession(g.api.session());assert.equal(g.api.state.tanks[0].shield,2);
 g.api.selectWeapon('shell');g.api.fireWeapon(.5);await drain();await drain();const target=h.api.state.tanks[0],b=h.api.state.projectiles[0],center=h.api.shieldCenter(target),before=target.hp;const angle=(target.slope||0)-Math.PI/2,dx=Math.cos(angle),dy=Math.sin(angle);Object.assign(b,{x:center.x+dx*(r+9),y:center.y+dy*(r+9),vx:-dx*14,vy:-dy*14,age:10});for(let i=0;i<4&&!h.api.state.netImpacts.some(e=>e.kind==='shieldBlock');i++)frames([h],1);assert.equal(target.hp,before);assert.ok(h.api.state.netImpacts.some(e=>e.kind==='shieldBlock'));await drain();frames([h],10);await drain();assert.equal(g.api.state.tanks[0].hp,before);assert.ok(g.api.state.tanks[0].shieldFlash>0,'guest replays shield impact');
 console.log('PASS segmented shield: geometry, damage, rolling, freeze, LAN effects and recovery');
})().catch(e=>{console.error(e);process.exitCode=1});
