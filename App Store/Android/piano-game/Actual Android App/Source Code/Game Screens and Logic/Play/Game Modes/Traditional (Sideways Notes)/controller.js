'use strict';

let traditionalAnimation = null;





function stopTraditionalFrames() {
    if (traditionalAnimation !== null) {
        cancelAnimationFrame(traditionalAnimation);
    }
    traditionalAnimation = null;
}





function resumeTraditionalFrames() {
    if (game && !paused && traditionalAnimation === null) {
        traditionalAnimation = requestAnimationFrame(tick);
    }
}





function tick(time) {
    traditionalAnimation = null;
    if (!game || paused) {
        return;
    }
    advanceTo(time);
    analyze(time);
    draw();
    resumeTraditionalFrames();
}





function begin() {
    if (!practiceSelectionReady()) {
        return;
    }
    stopTraditionalFrames();
    showScreen('gameScreen');
    $('keyDetails').hidden = mic;
    $('micIndicator').hidden = !mic;
    game = true;
    paused = false;
    resetTracking();
    restart(true);
    resumeTraditionalFrames();
}





function leaveTraditional() {
    game = false;
    paused = false;
    lastTime = null;
    stopTraditionalFrames();
    closeMic();
    $('homeStatus').textContent = '';
    showScreen('home');
}
$('gameHome').onclick = leaveTraditional;
