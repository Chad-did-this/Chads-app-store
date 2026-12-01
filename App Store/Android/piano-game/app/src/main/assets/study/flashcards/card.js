'use strict';





function renderNoteCard(current, bindKeyboard) {
    if (!current) {
        return;
    }
    const info = studyNoteInfo(current);
    const name = current.clef === 'treble' ? 'Right hand' : 'Left hand';
    $('noteCardTitle').textContent = `${name} · ${info.label}`;
    $('flashClef').textContent = name;
    $('flashStaff').innerHTML = studyStaff(current, true);
    $('flashAnswer').hidden = false;
    $('flashName').textContent = info.label;
    $('flashWords').textContent = info.spoken;
    $('flashPosition').textContent = info.location;
    $('flashKeyboard').innerHTML = studyKeyboard(current.m, info.label, [current.m], current.clef);
    bindKeyboard($('flashKeyboard'), current.clef, 'noteCardScreen');
    $('flashKeyHint').textContent = info.keyHint;
}
