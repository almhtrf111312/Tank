const assert=require('node:assert/strict');
const {page}=require('./game.cjs');
(async()=>{
 const p=page(844,390),a=p.api;a.config.mode='pvp';p.el('seatCount').value='2';a.startNewGame(678,.42);
 const notice=p.el('windNotice');assert.equal(notice.classList.contains('visible'),true);
 assert.equal(p.el('windNoticeArrow').textContent,'→');assert.match(p.el('windNoticeValue').textContent,/42/);
 await new Promise(r=>setTimeout(r,2100));assert.equal(notice.classList.contains('visible'),false,'wind notice fades after two seconds');
 a.beginTurn(1,-.76);assert.equal(p.el('windNoticeArrow').textContent,'←');assert.match(p.el('windNoticeValue').textContent,/76/);
 a.beginTurn(0,0);assert.equal(p.el('windNoticeArrow').textContent,'•');assert.match(p.el('windNoticeValue').textContent,/هادئة/);
 a.state.charging=true;a.state.chargePower=.2;a.state.chargeDir=1;
 for(let i=0;i<10;i++)a.stepPhysics();assert.ok(Math.abs(a.state.chargePower-.328)<1e-8,'local charge is 20% slower');
 // Guest charge uses the same fixed-step increment, without affecting host authority.
 a.config.mode='p2p';a.net.role='guest';a.net.connected=true;a.net.localTankIdx=0;
 a.state.activeIdx=0;a.state.phase='aim';a.state.turnFired=false;a.state.awaitingShot=false;a.state.tanks[0].ownerIdx=0;
 a.state.chargePower=.2;a.state.chargeDir=1;a.state.charging=true;
 for(let i=0;i<10;i++)a.guestVisualStep();assert.ok(Math.abs(a.state.chargePower-.328)<1e-8,'guest charge matches local rate');
 a.state.charging=false;notice.classList.remove('visible');const world=a.worldState();world.phase='aim';world.wind=-.31;world.turnSeq=a.state.turnSeq+1;
 a.applyWorld(world);assert.equal(p.el('windNoticeArrow').textContent,'←');assert.match(p.el('windNoticeValue').textContent,/31/);
 notice.classList.remove('visible');a.applyWorld(world);assert.equal(notice.classList.contains('visible'),false,'repeated network state does not replay notice');
 console.log('PASS 20% slower local and guest charge, wind directions, timing and LAN deduplication');
})().catch(e=>{console.error(e);process.exitCode=1});
