const assert = require('node:assert/strict');
const {page} = require('./game.cjs');
const p=page(844,390), a=p.api;
a.config.mode='pvp'; p.el('seatCount').value='2'; a.startNewGame(993,0);
const touch=(id)=>({pointerType:'touch',pointerId:id,button:0,preventDefault(){}});
const left=p.el('btnLeft');
left.dispatch('pointerdown',touch(1)); left.dispatch('pointerdown',touch(2));
left.dispatch('pointerup',touch(1)); assert.equal(a.state.keys.left,true,'other finger still holds movement');
left.dispatch('lostpointercapture',touch(1)); assert.equal(a.state.keys.left,true,'duplicate release is ignored');
left.dispatch('pointercancel',touch(2)); assert.equal(a.state.keys.left,false,'last finger release stops movement');
left.dispatch('pointerdown',touch(3)); a.openControls(); assert.equal(a.state.keys.left,false,'opening settings clears held inputs');
p.el('closeControls').onclick(); left.dispatch('pointerup',touch(3)); assert.equal(a.state.keys.left,false);
// Only the finger that began charging may release the shot.
const fire=p.el('btnFire'); fire.dispatch('pointerdown',touch(4)); assert.equal(a.state.charging,true);
fire.dispatch('pointerdown',touch(5)); fire.dispatch('pointerup',touch(5)); assert.equal(a.state.charging,true);
fire.dispatch('pointercancel',touch(4)); assert.equal(a.state.charging,false); assert.equal(a.state.turnFired,false);
const testTank=a.state.tanks[0];testTank.aimAngle=1.09;for(let i=0;i<10;i++)a.adjustButtonAim(testTank,{down:true});assert.ok(testTank.aimAngle<=Math.PI*.35);
testTank.aimAngle=-4.2;for(let i=0;i<10;i++)a.adjustButtonAim(testTank,{down:true});assert.ok(testTank.aimAngle>=-Math.PI*1.35);
// Stable quick-weapon buttons keep focus and avoid unnecessary DOM work.
a.updateWeaponHUD(); const first=p.el('quickWeaponsBar').children[0];
a.updateWeaponHUD(); assert.equal(p.el('quickWeaponsBar').children[0],first);
assert.ok(first['aria-label']); assert.equal(first['aria-pressed'],'true');
a.selectWeapon('itano'); assert.notEqual(p.el('quickWeaponsBar').children[0],first);
// Muting while charging immediately silences the sustained tone.
let stopped=0,started=0; a.sfx.stopChargeTone=()=>stopped++;a.sfx.startChargeTone=()=>started++;
a.state.charging=true; p.el('btnMute').dispatch('click',{}); assert.equal(stopped,1);p.el('btnMute').dispatch('click',{});assert.equal(started,1);a.state.charging=false;
// AI only spends the beam if its target lies within the real beam range.
a.config.mode='pvai';a.config.aiLevel='medium';a.startNewGame(994,0);a.state.activeIdx=1;
const ai=a.state.tanks[1], target=a.state.tanks[0];ai.x=1560;target.x=40;ai.y=target.y=300;
assert.equal(a.canBeamReach(ai,target),false);a.terrain().fill(0);
for(const id of Object.keys(ai.ammo))if(id!=='shell'&&id!=='kame')ai.ammo[id]=0;
a.prepareAITurn();assert.notEqual(ai.selectedWeapon,'kame','out-of-range beam is not wasted');
ai.x=1000;ai.usedWeapons=[];assert.equal(a.canBeamReach(ai,target),true);a.prepareAITurn();assert.equal(ai.selectedWeapon,'kame','in-range beam is available');
// Remote utility events must not create a fake cannon blast; rockets use their own sound.
a.config.mode='pvp';a.startNewGame(995,0);a.net.role='guest';a.net.matchStarted=true;a.net.lastMatchId='polish';
let cannon=0,rocket=0,shield=0;a.sfx.playCannon=()=>cannon++;a.sfx.playRocket=()=>rocket++;a.sfx.playShield=()=>shield++;
a.state.particles=[];const base={type:'FIRE',matchId:'polish',turnSeq:a.state.turnSeq,idx:0,x:100,y:200,aimAngle:0};
a.receiveLanAction({...base,weaponId:'heal'});assert.equal(shield,1);assert.equal(cannon,0);assert.equal(a.state.particles.length,0);
a.receiveLanAction({...base,weaponId:'itano'});assert.equal(rocket,1);assert.equal(cannon,0);assert.ok(a.state.particles.some(x=>x.type==='flare'));
// A LAN impact is framed then returns to the active tank; manual panning remains respected.
const world=a.worldState();world.impacts=[{id:19,x:750,y:380,radius:45,color:'#f90',kind:'shell',weaponId:'shell'}];
a.applyWorld(world);assert.equal(a.state.impactFocus.x,750);a.state.camera.manualPan=false;
a.guestVisualStep();assert.ok(a.state.impactFocus.timer>0);assert.notEqual(a.state.camera.targetX,a.state.tanks[a.state.activeIdx].x);
for(let i=0;i<130;i++)a.guestVisualStep();assert.equal(a.state.impactFocus.timer,0);assert.equal(a.state.camera.targetX,a.state.tanks[a.state.activeIdx].x);
a.state.camera.manualPan=true;a.state.camera.targetX=123;a.guestVisualStep();assert.equal(a.state.camera.targetX,123);
a.drawMap();
console.log('PASS multi-touch, cached accessible weapon controls, mute, AI beam range, LAN weapon feedback and camera');
