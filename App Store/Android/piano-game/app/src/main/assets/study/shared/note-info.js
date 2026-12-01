'use strict';





function studyNoteInfo(note) {
    const position = note.spell.step - spelling(note.clef === 'treble' ? 64 : 43).step;
    const letter = note.spell.label[0];
    const accidental = note.spell.acc === '♯' ? ' sharp' : note.spell.acc === '♭' ? ' flat' : '';
    const octave = octaveOf(note.m);
    let location;
    if (position < 0 || position > 8) {
        const side = position < 0 ? 'below' : 'above';
        location =
            position % 2 === 0
                ? `On a ledger line ${side} the staff.`
                : `In a space ${side} the staff.`;
    } else if (position % 2 === 0) {
        location = `On the ${['bottom', 'second', 'middle', 'fourth', 'top'][position / 2]} line.`;
    } else {
        location = `In the ${['bottom', 'second', 'third', 'top'][(position - 1) / 2]} space.`;
    }
    const naturalHints = {
        C: 'C is the white key just to the left of two black keys.',
        D: 'D is the white key between the two black keys.',
        E: 'E is the white key just to the right of two black keys.',
        F: 'F is the white key just to the left of three black keys.',
        G: 'G is the white key between the first and second of three black keys.',
        A: 'A is the white key between the second and third of three black keys.',
        B: 'B is the white key just to the right of three black keys.'
    };
    let keyHint = naturalHints[letter];
    if (accidental) {
        const left = NAMES[(note.m - 1) % 12];
        const right = NAMES[(note.m + 1) % 12];
        keyHint = `The black key between ${left} and ${right}. ${left} sharp and ${right} flat are the same piano key.`;
    }
    return {
        position,
        label: note.spell.label,
        spoken:
            note.m === 60
                ? `Middle C · octave ${octave}`
                : `${letter}${accidental} · octave ${octave}`,
        location,
        keyHint
    };
}
