'use strict';

let hand = 'both';
let currentTempo = Number($('bpm').value) || 75;





const bpm = () => {
    return currentTempo;
};





const step = () => {
    return $('practiceSource').value === 'song' ? 1 : 1 / Number($('density').value);
};





const waitMode = () => {
    return $('mode').value === 'wait';
};





const minimumMicRms = () => {
    return microphoneThreshold($('micSensitivity').value || 'max');
};





function openSettings() {
    ModernPractice.stop();
    SongBook.stop();
    leaveTraditional();
    showScreen('settings');
}
$('settingsBack').onclick = () => {
    return showScreen('home');
};
$('hintToggle').onchange = () => {
    hinting = $('hintToggle').checked;
    updateHint();
    draw();
};





function setMicrophoneSensitivity(level) {
    if (!Object.prototype.hasOwnProperty.call(MIC_SENSITIVITY, level)) {
        return;
    }
    $('micSensitivity').value = level;
}
$('micSensitivity').onchange = () => {
    return setMicrophoneSensitivity($('micSensitivity').value);
};





function setPracticeTempo(value, time = performance.now()) {
    const numeric = Number(value);
    if (!Number.isFinite(numeric)) {
        return;
    }
    const next = Math.max(30, Math.min(180, Math.round(numeric / 5) * 5));
    if (next !== currentTempo && game && !paused) {
        advanceTo(time);
    }
    currentTempo = next;
    $('bpm').value = String(next);
    setTextIfChanged('bpmOut', next + ' BPM');
}
$('bpm').oninput = () => {
    return setPracticeTempo($('bpm').value);
};
$('middleCLabel').onchange = () => {
    for (const note of queue) {
        note.spell = spelling(note.m, note.spell.acc === '♭');
    }
    renderKeys();
    updateHint();
    draw();
    syncStartingCLabels();
    NoteStudy.refreshLabels();
};





function setPracticeHand(value) {
    if (!['treble', 'bass', 'both'].includes(value) || hand === value) {
        return;
    }
    hand = value;
    for (const button of document.querySelectorAll('[data-clef]')) {
        button.setAttribute('aria-pressed', String(button.dataset.clef === hand));
    }
    resetTracking();
    restart(false);
}
for (const button of document.querySelectorAll('[data-clef]')) {
    button.onclick = () => {
        return setPracticeHand(button.dataset.clef);
    };
}
for (const id of ['density', 'range', 'acc', 'mode']) {
    $(id).onchange = () => {
        resetTracking();
        restart(false);
    };
}





function practiceOptions(input = $('practiceInput').value) {
    return {
        tempo: bpm(),
        hand,
        density: Number($('density').value),
        range: $('range').value,
        accidentals: $('acc').value,
        mode: $('mode').value,
        names: $('hintToggle').checked,
        input,
        retry: $('autoRetry').checked,
        song: SongBook.selected()
    };
}





function syncStartingCLabels() {
    for (const id of ['rightStartingC', 'leftStartingC']) {
        for (const option of $(id).options) {
            option.textContent = nameOf(Number(option.value));
        }
    }
}





function setStartingC(clef, value) {
    const root = Number(value);
    if (![36, 48, 60, 72].includes(root)) {
        return;
    }
    beginnerRoots[clef] = root;
    resetTracking();
    restart(false);
    NoteStudy.refreshLabels();
}
$('rightStartingC').onchange = () => {
    return setStartingC('treble', $('rightStartingC').value);
};
$('leftStartingC').onchange = () => {
    return setStartingC('bass', $('leftStartingC').value);
};





function practiceSelectionReady() {
    if ($('practiceSource').value !== 'song' || SongBook.canPractice()) {
        return true;
    }
    SongBook.open();
    return false;
}
$('demo').onclick = () => {
    $('practiceInput').value = 'touch';
    closeMic();
    begin();
    status('Touch keys · tap the keyboard below');
};
