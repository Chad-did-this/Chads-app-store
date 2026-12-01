'use strict';





function renderNoteGuide(cards, openCard, bindKeyboard) {
    $('guideKeyboard').innerHTML = studyKeyboard(beginnerRoots.treble);
    bindKeyboard($('guideKeyboard'), 'treble', 'noteGuideScreen');
    $('guideMiddleC').textContent =
        `Middle C is called ${nameOf(60)} here. Its note sits on a short line below the right-hand staff. You can change the C3/C4 naming in Settings.`;
    const sections = [];
    for (const clef of ['treble', 'bass']) {
        const notes = cards.filter((note) => {
            return note.clef === clef;
        });
        if (!notes.length) {
            continue;
        }
        const section = document.createElement('section');
        section.className = 'guide-clef';
        const heading = document.createElement('h3');
        heading.textContent =
            clef === 'treble' ? 'Right hand · Treble clef' : 'Left hand · Bass clef';
        const grid = document.createElement('div');
        grid.className = 'note-grid';
        grid.replaceChildren(
            ...notes.map((note) => {
                const button = document.createElement('button');
                button.className = 'note-tile';
                button.type = 'button';
                button.setAttribute('aria-label', `${note.spell.label}: see this piano key`);
                button.innerHTML =
                    studyStaff(note, true) +
                    `<strong>${note.spell.label}</strong><span>See piano key</span>`;
                button.onclick = () => {
                    return openCard(note, 'noteGuideScreen');
                };
                return button;
            })
        );
        section.replaceChildren(heading, grid);
        sections.push(section);
    }
    $('guideNotes').replaceChildren(...sections);
}
