'use strict';

const NAMES = ['C', 'C♯', 'D', 'D♯', 'E', 'F', 'F♯', 'G', 'G♯', 'A', 'A♯', 'B'];





const octaveOf = (midiNote) => {
    return Math.floor(midiNote / 12) - 5 + Number($('middleCLabel').value || 3);
};





const nameOf = (midiNote) => {
    return NAMES[midiNote % 12] + octaveOf(midiNote);
};
const naturalSteps = {
    0: 0,
    2: 1,
    4: 2,
    5: 3,
    7: 4,
    9: 5,
    11: 6
};
const letters = ['C', 'D', 'E', 'F', 'G', 'A', 'B'];





function spelling(midiNote, flat = false) {
    let pitchClass = midiNote % 12;
    let naturalMidiNote = midiNote;
    let accidental = '';
    if (!(pitchClass in naturalSteps)) {
        naturalMidiNote = midiNote + (flat ? 1 : -1);
        accidental = flat ? '♭' : '♯';
    }
    let staffStep = (Math.floor(naturalMidiNote / 12) - 1) * 7 + naturalSteps[naturalMidiNote % 12];
    return {
        step: staffStep,
        acc: accidental,
        label: letters[naturalSteps[naturalMidiNote % 12]] + accidental + octaveOf(naturalMidiNote)
    };
}
const beginnerRoots = {
    treble: 60,
    bass: 48
};





function poolFor(clef, range, accidentalsMode) {
    const rangeBounds =
        range === 'beginner'
            ? [beginnerRoots[clef], beginnerRoots[clef] + 7]
            : {
                  treble: {
                      staff: [64, 77],
                      extended: [57, 84]
                  },
                  bass: {
                      staff: [43, 57],
                      extended: [36, 64]
                  }
              }[clef][range];
    const midiNotes = [];
    for (let midiNote = rangeBounds[0]; midiNote <= rangeBounds[1]; midiNote++) {
        if (accidentalsMode === 'all' || midiNote % 12 in naturalSteps) {
            midiNotes.push(midiNote);
        }
    }
    return midiNotes;
}
