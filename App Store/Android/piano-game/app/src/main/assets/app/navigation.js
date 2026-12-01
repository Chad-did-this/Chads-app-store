'use strict';

function showScreen(id){for(const s of ['home','settings','gameScreen','flashcardScreen','noteCardScreen','noteGuideScreen','modeChooser','modernScreen','songsScreen'])$(s).hidden=s!==id;if(id==='gameScreen'){fill();draw();}}
window.addEventListener('resize',()=>{fill();draw();});document.addEventListener('visibilitychange',()=>{
 if(!document.hidden)return;
 if(mic||starting)audioInterrupted('Recording stopped. Tap Play to restart.');
 else if(game)leaveTraditional();
});
window.addEventListener('pagehide',()=>{
 if(mic||starting)audioInterrupted('Recording stopped. Tap Play to restart.');
 else if(game)leaveTraditional();
});
