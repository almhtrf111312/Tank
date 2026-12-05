const assert=require('node:assert/strict');
const {page}=require('./game.cjs');
const p=page(844,390),a=p.api;a.config.mode='pvp';p.el('seatCount').value='2';
function setup(mirror=false){
  a.startNewGame(411,0);const mask=a.terrain(),w=a.WORLD_W;mask.fill(0);
  for(let y=500;y<900;y++)mask.fill(1,y*w,(y+1)*w);
  for(let y=340;y<500;y++)mask.fill(1,y*w+(mirror?800:300),y*w+(mirror?1300:800));
  const t=a.state.tanks[0];t.x=mirror?1350:250;t.y=488;t.vx=t.vy=0;t.wasGrounded=true;t.fuel=100;
  a.state.tanks[1].x=mirror?100:1500;return t;
}
for(const mirror of [false,true]){
  const t=setup(mirror),hp=t.hp,key=mirror?'left':'right';a.state.keys[key]=true;
  let sawWall=false,maxWallSlope=0;for(let i=0;i<150;i++){if(t.fuel<1)t.fuel=100;a.stepPhysics();if(t.wallGrip){sawWall=true;maxWallSlope=Math.max(maxWallSlope,Math.abs(t.slope));}}
  assert.ok(maxWallSlope>1.25,'tank rotates to follow the vertical wall');
  a.state.keys[key]=false;
  assert.ok(sawWall,'vertical face climbed');assert.ok(mirror?t.x<1300:t.x>300,'tracks reach the top');assert.ok(t.y<335,'top reached without teleporting');assert.equal(t.hp,hp);assert.ok(t.fuel>=0,'fuel never becomes negative while climbing');
  t.fuel=100; // A fresh turn for the return trip.
  const down=mirror?'right':'left';a.state.keys[down]=true;let held=false;
  for(let i=0;i<200;i++){if(t.fuel<1)t.fuel=100;a.stepPhysics();held ||= !!t.wallGrip;}
  a.state.keys[down]=false;assert.ok(held,'tracks grip the edge during descent');assert.ok(t.y>480,'tracks return to lower ground');assert.equal(t.hp,hp,'controlled travel does not cause fall damage');
}
// A long 45-degree ramp must not stall at its foot, and the hull follows its angle.
a.startNewGame(410,0);{const mask=a.terrain(),w=a.WORLD_W;mask.fill(0);for(let x=0;x<w;x++){const top=x<300?550:x<500?550-(x-300):350;for(let y=top;y<900;y++)mask[y*w+x]=1;}}
let ramp=a.state.tanks[0];ramp.x=270;ramp.y=538;ramp.vx=ramp.vy=0;ramp.wasGrounded=true;a.state.tanks[1].x=1350;a.state.keys.right=true;
let rampAngle=0;for(let i=0;i<280;i++){if(ramp.fuel<1)ramp.fuel=100;a.stepPhysics();if(ramp.x>330&&ramp.x<450)rampAngle=Math.max(rampAngle,Math.abs(ramp.slope));}
a.state.keys.right=false;assert.ok(ramp.x>500,'45-degree ramp is traversable');assert.ok(rampAngle>.5&&rampAngle<1.2,'hull follows ramp rather than standing upright');
// A stationary tank grips a wall, then loses that grip and takes fall damage when hit.
let t=setup();a.state.keys.right=true;for(let i=0;i<103;i++){if(t.fuel<1)t.fuel=100;a.stepPhysics();}a.state.keys.right=false;
assert.ok(t.wallGrip);let y=t.y;for(let i=0;i<20;i++)a.stepPhysics();assert.ok(Math.abs(t.y-y)<.01,'wall holds without input');
const hp=t.hp;a.applyTankDamage(t,5,null,1);assert.equal(t.wallGrip,0);for(let i=0;i<100;i++)a.stepPhysics();assert.ok(t.y>480,'hit causes gravity-driven fall');assert.ok(t.hp<hp-5,'long landing adds fall damage');
// Thin supports stay usable during a peaceful turn, but can crumble after a hit.
t=setup();const mask=a.terrain(),w=a.WORLD_W;mask.fill(0);for(let y=880;y<900;y++)mask.fill(1,y*w,(y+1)*w);for(let y=350;y<880;y++)mask.fill(1,y*w+397,y*w+404);
t.x=400;t.y=338;t.vx=t.vy=0;t.wasGrounded=true;const narrowHp=t.hp;
for(let i=0;i<40;i++)a.stepPhysics();assert.ok(a.isSolid(400,350),'support remains intact during normal driving');assert.equal(t.hp,narrowHp);
a.applyTankDamage(t,5,null,1);a.stepPhysics();assert.equal(a.isSolid(400,350),false,'a hit can still break a narrow support');
// Easy is deliberately basic; medium has a limited arsenal; hard may use all.
a.config.mode='pvai';a.config.aiLevel='normal';a.startNewGame(412,0);a.state.activeIdx=1;t=a.state.tanks[1];
for(let i=0;i<10;i++){a.prepareAITurn();assert.equal(t.selectedWeapon,'shell','easy only uses the basic cannon');}
t.aiLevel='medium';const medium=new Set();for(let i=0;i<18;i++){a.prepareAITurn();medium.add(t.selectedWeapon);}
assert.ok(medium.size>=3,'medium uses varied weapons');for(const id of medium)assert.ok(['shell','triple','sticky','mirv','drill','plasma','pulse','kame','shield','heal'].includes(id),id);
// A fixed random offset on open ground demonstrates a real aiming gap between tiers.
a.terrain().fill(0);t.x=300;t.y=400;const target=a.state.tanks[0];target.x=900;target.y=400;
p.sandbox.Math=Object.create(Math);p.sandbox.Math.random=()=>.95;
const misses=['normal','medium','hard'].map(level=>{const shot=a.chooseComputerShot(t,target,level);const hit=a.traceShot(t,a.getWeapon('shell'),shot.targetAngle,shot.power,target);return Math.hypot(hit.x-target.x,hit.y-target.y);});
assert.ok(misses[0]>misses[1]&&misses[0]>misses[2]&&misses[1]<55&&misses[2]<55,`difficulty aim spread ${misses}`);
// Movement and weapon tiers are authoritative and do not change protocol or damage.
console.log('PASS vertical climbs, slopes, wall grip, controlled descent, hit-induced fall, and distinct AI arsenals');
