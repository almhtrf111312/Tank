const assert = require('node:assert/strict');
const {page} = require('./game.cjs');
const p = page(844, 390), a = p.api;
a.config.mode = 'pvp'; p.el('seatCount').value = '2';
a.startNewGame(884, 0);
a.prefs.quality = 'high';
a.state.particles = [];
a.spawnMuzzleFlash(100, 150, 0, '#ffaa00');
const highCount = a.state.particles.length;
a.prefs.quality = 'low'; a.state.particles = [];
a.spawnMuzzleFlash(100, 150, 0, '#ffaa00');
assert.ok(a.state.particles.length < highCount / 2, 'economic muzzle flash is bounded');
// Identical cosmetic animation for local and LAN particles, even without velocities.
a.state.particles = [
  {type:'groundRing',x:50,y:50,r:3,maxR:60,life:22,maxLife:22,color:'#f90'},
  {type:'smoke',x:20,y:20,vx:1,vy:-1,r:4,life:20,maxLife:20,color:'#777'},
  {type:'flare',x:30,y:30,r:20,life:9,maxLife:9,color:'#fff'}
];
a.stepVisualParticles();
assert.ok(a.state.particles[0].r > 3);
assert.ok(a.state.particles[1].r > 4);
assert.ok(a.state.particles[2].r < 20);
a.render();
// A remote shot uses the transmitted barrel tip, not the tank centre.
a.net.role='guest'; a.net.matchStarted=true; a.net.lastMatchId='visual';
a.state.particles=[]; const t=a.state.tanks[0];
a.receiveLanAction({type:'FIRE',matchId:'visual',turnSeq:a.state.turnSeq,idx:0,x:120,y:200,aimAngle:0,weaponId:'shell'});
const flash=a.state.particles.find(x=>x.type==='flare');
assert.equal(flash.x,150); assert.equal(flash.y,190);
assert.equal(a.state._v7Vfx.casings.at(-1).maxBounces,1, 'economic casing budget');
// Client visuals are interpolated and impacts are deduplicated, not simulated as damage.
a.state.particles=[]; const world=a.worldState(); world.impacts=[{id:123,x:500,y:400,radius:45,color:'#f90',kind:'shell',weaponId:'shell'}];
world.tanks[0].x=t.x+20; const hp=t.hp, phase=t.wheelPhase;
a.applyWorld(world); const count=a.state.particles.length;
assert.ok(a.state.particles.some(x=>x.type==='groundRing'));
a.applyWorld(world); assert.equal(a.state.particles.length,count,'impact only appears once');
a.guestVisualStep(); assert.ok(t.wheelPhase>phase,'tracks move with interpolated pose'); assert.equal(t.hp,hp);
a.prefs.quality='high'; a.render();
console.log('PASS muzzle quality, shared particle animation, remote firing/impact and interpolated tracks');
