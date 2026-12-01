'use strict';





function renderFlashcards(openCard, bindKeyboard) {
    $('flashIntro').textContent =
        `Each piano key shows its written note. Middle C is labeled ${nameOf(60)}. Tap a key to enlarge it.`;
    const sections = ['treble', 'bass'].map((clef) => {
        const name = clef === 'treble' ? 'Right hand' : 'Left hand';
        const root = beginnerRoots[clef];
        const notes = [0, 2, 4, 5, 7].map((offset) => {
            return {
                m: root + offset,
                clef,
                spell: spelling(root + offset)
            };
        });
        const section = document.createElement('section');
        section.className = `hand-board ${clef === 'treble' ? 'right-hand' : 'left-hand'}`;
        section.dataset.hand = clef;
        const header = document.createElement('div');
        header.className = 'hand-board-header';
        const heading = document.createElement('h3');
        heading.textContent = name;
        header.replaceChildren(heading);
        const names = document.createElement('div');
        names.className = 'hand-note-buttons';
        names.replaceChildren(
            ...notes.map((note) => {
                const button = document.createElement('button');
                button.type = 'button';
                button.setAttribute('aria-label', `${name}: ${note.spell.label}`);
                button.dataset.midi = String(note.m);
                button.innerHTML = `<strong>${note.spell.label[0]}</strong><span>${note.spell.label}</span>`;
                button.onclick = () => {
                    return openCard(note, 'flashcardScreen');
                };
                return button;
            })
        );
        const staff = document.createElement('div');
        staff.className = 'hand-note-row';
        staff.innerHTML = studyStaffRow(notes);
        const keyboard = document.createElement('div');
        keyboard.className = 'hand-lesson-keys';
        keyboard.innerHTML = studyKeyboard(
            root,
            nameOf(root),
            notes.map((note) => {
                return note.m;
            }),
            clef
        );
        bindKeyboard(keyboard, clef, 'flashcardScreen');
        section.replaceChildren(header, names, staff, keyboard);
        return section;
    });
    $('handCards').replaceChildren(...sections);
}
