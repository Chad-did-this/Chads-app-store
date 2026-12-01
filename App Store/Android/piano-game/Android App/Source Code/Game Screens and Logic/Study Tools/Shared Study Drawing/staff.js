'use strict';





function studyNoteDrawing(note, x, bottom, gap, ink = '#17202a') {
    const position = studyNoteInfo(note).position;
    const scale = gap / 18;
    const y = bottom - (position * gap) / 2;
    const stroke = Math.max(1, 2 * scale);
    let markup = '';
    for (let step = -2; step >= position; step -= 2) {
        const ledgerY = bottom - (step * gap) / 2;
        markup +=
            `<line data-ledger="below" x1="${x - 18 * scale}" x2="${x + 18 * scale}" y1="${ledgerY}` +
            `" y2="${ledgerY}" stroke="${ink}" stroke-width="${stroke}"/>`;
    }
    for (let step = 10; step <= position; step += 2) {
        const ledgerY = bottom - (step * gap) / 2;
        markup +=
            `<line data-ledger="above" x1="${x - 18 * scale}" x2="${x + 18 * scale}" y1="${ledgerY}` +
            `" y2="${ledgerY}" stroke="${ink}" stroke-width="${stroke}"/>`;
    }
    if (note.spell.acc) {
        markup +=
            `<text x="${x - 38 * scale}" y="${y + 10 * scale}" font-size="${34 * scale}"` +
            ` font-family="serif" fill="${ink}">${note.spell.acc}</text>`;
    }
    const stemPointsUp = position < 4;
    const stemX = x + (stemPointsUp ? 9 : -9) * scale;
    markup +=
        `<ellipse data-midi="${note.m}" cx="${x}" cy="${y}" rx="${11 * scale}" ry="${7.5 * scale}` +
        `" transform="rotate(-20 ${x} ${y})" fill="${ink}"/>`;
    return (
        markup +
        `<line x1="${stemX}" x2="${stemX}" y1="${y}" y2="${y + (stemPointsUp ? -44 : 44) * scale}" stroke="${ink}" stroke-width="${stroke}"/>`
    );
}





function studyStaffScene(notes, labels, answerVisible) {
    const width = notes.length > 1 ? 560 : 320;
    const positions = notes.map((note) => {
        return studyNoteInfo(note).position;
    });
    const bottom = 36 + Math.max(8, ...positions) * 9;
    const lowest = bottom - Math.min(0, ...positions) * 9;
    const labelY = lowest + 30;
    const height = Math.max(bottom + 42, labels ? labelY + 14 : lowest + 35);
    const clef = notes[0].clef;
    const description = answerVisible
        ? notes
              .map((note) => {
                  return note.spell.label;
              })
              .join(', ') + ` in the ${clef} clef.`
        : `One note in the ${clef} clef.`;
    let markup = `<svg viewBox="0 0 ${width} ${height}" role="img" aria-label="${description}" xmlns="http://www.w3.org/2000/svg">`;
    for (let line = 0; line < 5; line++) {
        const lineY = bottom - line * 18;
        markup += `<line x1="16" x2="${width - 16}" y1="${lineY}" y2="${lineY}" stroke="#64707a" stroke-width="1.6"/>`;
    }
    markup += `<path d="${CLEFS[clef]}" transform="translate(25 ${clef === 'treble' ? bottom : bottom - 8}) scale(.072 -.072)" fill="#17202a"/>`;
    notes.forEach((note, index) => {
        const x = notes.length > 1 ? 140 + index * 90 : 185;
        markup += studyNoteDrawing(note, x, bottom, 18);
        if (labels) {
            markup +=
                `<text x="${x}" y="${labelY}" text-anchor="middle" fill="#126240"` +
                ` font-family="system-ui,sans-serif" font-size="25" font-weight="700">${note.spell.label}` +
                '</text>';
        }
    });
    return markup + '</svg>';
}





function studyStaff(note, answerVisible = true) {
    return studyStaffScene([note], false, answerVisible);
}





function studyStaffRow(notes) {
    return studyStaffScene(notes, true, true);
}
