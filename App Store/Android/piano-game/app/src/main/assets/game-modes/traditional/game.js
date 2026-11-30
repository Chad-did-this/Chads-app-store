'use strict';

function tick(t){if(game&&!paused){advanceTo(t);analyze(t);draw();}requestAnimationFrame(tick);}
function begin(){showScreen('gameScreen');$('keyDetails').hidden=mic;$('micIndicator').hidden=!mic;game=true;paused=false;resetTracking();restart(true);}
$('start').onclick=startMic;
$('demo').onclick=()=>{$('practiceInput').value='touch';closeMic();begin();status('Touch keys · tap the keyboard below');};
function leaveTraditional(){game=false;paused=false;lastTime=null;closeMic();$('homeStatus').textContent='';showScreen('home');}
$('gameHome').onclick=leaveTraditional;
