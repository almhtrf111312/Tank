const assert=require('node:assert/strict');
const {page}=require('./game.cjs');
const p=page(844,390),a=p.api;a.config.mode='pvp';p.el('seatCount').value='2';
function flat(){a.startNewGame(431,0);const m=a.terrain(),w=a.WORLD_W;m.fill(0);for(let y=650;y<900;y++)m.fill(1,y*w,(y+1)*w);}
// Both directions around the entire concave cave, including the ceiling and exit.
for(const dir of [-1,1]){
  a.startNewGame(432,0);const m=a.terrain(),w=a.WORLD_W;
  for(let y=0;y<900;y++)for(let x=0;x<w;x++)m[y*w+x]=((x-800)**2+(y-450)**2>=180**2)?1:0;
  const t=a.state.tanks[0];Object.assign(t,{x:800,y:618,vx:0,vy:0,wasGrounded:true,fuel:100});a.state.tanks[1].x=80;
  a.state.keys[dir===1?'right':'left']=true;
  let ceiling=false,leftSide=false,rightSide=false,looped=false;
  for(let i=0;i<710;i++){
    if(t.fuel<1)t.fuel=100; // multiple turns' budget, to isolate contour traversal
    const x=t.x,y=t.y;a.stepPhysics();assert.ok(Math.hypot(t.x-x,t.y-y)<2,'no teleport');
    ceiling ||= t.y<310&&Math.cos(t.slope)<-.7;
    leftSide ||= t.x<655;rightSide ||= t.x>945;
    if(ceiling&&leftSide&&rightSide&&t.y>600)looped=true;
  }
  a.state.keys[dir===1?'right':'left']=false;
  assert.ok(ceiling&&leftSide&&rightSide&&looped,'tracks traverse a complete concave loop in both directions');
  // The ceiling holds at rest but an enemy hit releases the tracks.
  Object.assign(t,{x:800,y:282,vx:0,vy:0,slope:Math.PI,surfaceAngle:Math.PI,surfaceGrip:true,wallGrip:0,wasGrounded:true});
  const hp=t.hp;for(let i=0;i<10;i++)a.stepPhysics();assert.ok(Math.abs(t.y-282)<1);
  a.applyTankDamage(t,5,null,1);assert.equal(t.surfaceGrip,false);for(let i=0;i<100;i++)a.stepPhysics();assert.ok(t.y>500,'hit breaks ceiling grip');assert.ok(t.hp<hp-5,'long fall causes extra damage');
}
// A complete tank of fuel buys about 200px on ground and walls, not 850px.
flat();let t=a.state.tanks[0];Object.assign(t,{x:200,y:638,vx:0,vy:0,wasGrounded:true,fuel:100});a.state.tanks[1].x=1400;a.state.keys.right=true;
for(let i=0;i<180;i++)a.stepPhysics();a.state.keys.right=false;assert.ok(t.x-200>185&&t.x-200<205);assert.equal(t.fuel,0);
flat();{const m=a.terrain(),w=a.WORLD_W;for(let y=200;y<650;y++)m.fill(1,y*w+500,y*w+900);}
t=a.state.tanks[0];Object.assign(t,{x:490,y:600,vx:0,vy:0,surfaceGrip:true,surfaceAngle:-Math.PI/2,wallGrip:1,wasGrounded:true,fuel:100});a.state.keys.right=true;
for(let i=0;i<180;i++)a.stepPhysics();a.state.keys.right=false;assert.ok(600-t.y>185&&600-t.y<205,'wall fuel uses same distance budget');assert.equal(t.fuel,0);
// A steep naturally generated cave spawn can begin slightly overlapping rock;
// tracks must work their way out instead of getting permanently stuck.
a.config.theme='caves';a.startNewGame(44,0);t=a.state.tanks[0];const caveStart=t.x;a.state.keys.right=true;
for(let i=0;i<150;i++)a.stepPhysics();a.state.keys.right=false;assert.ok(t.x-caveStart>100,'steep cave spawn is traversable');
a.config.theme='aurora';
// Opponent has a full two seconds of visible, gradual aiming, then the impact stays in focus.
a.config.mode='pvai';a.config.aiLevel='normal';p.el('seatCount').value='2';a.startNewGame(442,0);a.beginTurn(1,0);t=a.state.tanks[1];
assert.match(p.el('turnStatus').textContent,/الكمبيوتر/);assert.ok(p.el('toastBanner').textContent.includes(t.name));
const initial=t.aimAngle,target=a.state.aiState.targetAngle;for(let i=0;i<60;i++)a.stepPhysics();assert.equal(a.state.phase,'aim');assert.ok(Math.abs(t.aimAngle-initial)>1e-5||Math.abs(target-initial)<1e-5);assert.ok(Math.abs(t.aimAngle-target)>1e-5||Math.abs(target-initial)<1e-5);
for(let i=0;i<59;i++)a.stepPhysics();assert.equal(a.state.phase,'aim');a.stepPhysics();assert.notEqual(a.state.phase,'aim','fires only after 120 physics ticks');
// Use an empty impact to isolate the two-second post-shot hold.
a.state.projectiles=[];a.state.portals=[];a.state.blackHoles=[];a.state.beams=[];a.state.cracklers=[];a.state.pendingBeam=null;
a.onProjectileImpact({weapon:a.getWeapon('shell'),x:800,y:180,vx:0,ownerIdx:1,color:'#fbbf24'});a.state.hitStop=0;a.state.phase='firing';a.stepPhysics();assert.equal(a.state.phase,'settle');assert.ok(a.state.settleTimer>=119);assert.ok(a.state.impactFocus.timer>=120);
for(let i=0;i<118;i++)a.stepPhysics();assert.equal(a.state.activeIdx,1,'AI impact holds for approximately two seconds');
// All ballistic types reflect off the sides, top, and bottom; the normal component
// loses ten percent, while the tangential velocity is preserved.
for(const type of ['shell','itano','drill','ricochet','smoke_screen'])for(const side of ['left','right','top','bottom']){
  flat();a.terrain().fill(0);a.state.tanks.forEach((tank,i)=>{tank.x=500+i*300;tank.y=500;});
  const shot={weapon:a.getWeapon(type),x:side==='left'?1:side==='right'?1599:200,y:side==='top'?1:side==='bottom'?899:200,vx:side==='left'?-8:side==='right'?8:3,vy:side==='top'?-8:side==='bottom'?8:3,ownerIdx:0,age:10,trail:[],bouncesLeft:1,homingDelay:999,color:'#fff'};
  a.state.phase='firing';a.state.turnFired=true;a.state.projectiles=[shot];a.stepPhysics();
  assert.equal(a.state.projectiles.length,1,`${type} ${side} stays alive`);assert.ok(shot.x>=0&&shot.x<1600&&shot.y>=0&&shot.y<900);
  if(side==='left')assert.ok(shot.vx>0);if(side==='right')assert.ok(shot.vx<0);if(side==='top')assert.ok(shot.vy>0);if(side==='bottom')assert.ok(shot.vy<0);
  assert.equal(shot.bouncesLeft,1,'arena bounce does not consume terrain ricochet');
  if(side==='left'||side==='right')assert.ok(Math.abs(Math.abs(shot.vx)-7.2)<1e-8,'normal component loses exactly ten percent');
  else assert.ok(Math.abs(shot.vx-3)<1e-8,'tangential component remains unchanged');
}
a.render();
console.log('PASS two-second AI pacing, full curved/inverted tracks, equal fuel budgets and universal ballistic boundary reflection');
