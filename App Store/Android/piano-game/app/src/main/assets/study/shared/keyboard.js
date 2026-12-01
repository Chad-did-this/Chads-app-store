'use strict';





function studyKeyNotation(midiNote, clef, x, y, width, height, ink, flat = false) {
    const note = {
        m: midiNote,
        clef,
        spell: spelling(midiNote, flat)
    };
    const position = studyNoteInfo(note).position;
    const gap = 6;
    const bottom = 12 + (Math.max(8, position) * gap) / 2;
    const lowest = bottom - (Math.min(0, position) * gap) / 2;
    const drawingHeight = Math.max(bottom + 10, lowest + 10);
    const scale = Math.min(width / 32, height / drawingHeight);
    const offsetX = x + (width - 32 * scale) / 2;
    const offsetY = y + (height - drawingHeight * scale) / 2;
    let markup = `<g data-key-note="${midiNote}" data-clef="${clef}" transform="translate(${offsetX} ${offsetY}) scale(${scale})">`;
    for (let line = 0; line < 5; line++) {
        const lineY = bottom - line * gap;
        markup += `<line x1="2" x2="30" y1="${lineY}" y2="${lineY}" stroke="${ink}" opacity=".35" stroke-width=".9"/>`;
    }
    return markup + studyNoteDrawing(note, 16, bottom, gap, ink) + '</g>';
}





function studyKeyboard(midiNote, label = nameOf(midiNote), selected = [midiNote], clef = 'treble') {
    const start = Math.floor(midiNote / 12) * 12;
    const whites = [0, 2, 4, 5, 7, 9, 11, 12];
    const blacks = [
        [1, 0],
        [3, 1],
        [6, 3],
        [8, 4],
        [10, 5]
    ];
    let markup =
        '<svg viewBox="0 0 344 228" role="group"' +
        ` aria-label="Piano keys with their written notes. ${label}` +
        ' highlighted in green. Tap a key to enlarge its note."' +
        ' xmlns="http://www.w3.org/2000/svg">';
    for (const [index, pitch] of whites.entries()) {
        const key = start + pitch;
        const active = selected.includes(key);
        const x = index * 43;
        markup += `<g class="study-piano-key" data-key-midi="${key}" role="button" tabindex="0" aria-label="${nameOf(key)}: enlarge this note">`;
        markup +=
            `<rect data-midi="${key}" data-active="${active}" x="${x + 1}" y="1" width="41"` +
            ` height="224" rx="4" fill="${active ? '#9aebc8' : '#fffdf5'}" stroke="#283642"` +
            ' stroke-width="1.5"/>';
        markup += studyKeyNotation(key, clef, x + 4, 113, 35, 82, '#17202a');
        markup +=
            `<text x="${x + 21.5}" y="213" text-anchor="middle" fill="#17202a"` +
            ` font-family="system-ui,sans-serif" font-size="17" font-weight="700">${nameOf(key)}` +
            '</text></g>';
    }
    for (const [pitch, leftWhite] of blacks) {
        const key = start + pitch;
        const active = selected.includes(key);
        const x = (leftWhite + 1) * 43 - 13;
        const ink = active ? '#17202a' : '#fffdf5';
        const flat = key === midiNote && label.includes('♭');
        const keyLabel = key === midiNote ? label : nameOf(key);
        markup += `<g class="study-piano-key" data-key-midi="${key}" role="button" tabindex="0" aria-label="${keyLabel}: enlarge this note">`;
        markup +=
            `<rect data-midi="${key}" data-active="${active}" x="${x}" y="1" width="26"` +
            ` height="102" rx="3" fill="${active ? '#9aebc8' : '#283642'}" stroke="#17202a"/>`;
        markup += studyKeyNotation(key, clef, x + 2.5, 8, 21, 66, ink, flat);
        markup +=
            `<text x="${x + 13}" y="92" text-anchor="middle" fill="${ink}"` +
            ` font-family="system-ui,sans-serif" font-size="10" font-weight="700">${keyLabel}` +
            '</text></g>';
    }
    return markup + '</svg>';
}
