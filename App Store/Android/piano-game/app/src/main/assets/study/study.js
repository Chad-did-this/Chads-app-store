'use strict';

const NoteStudy = (() => {
    let studyHand = 'both';
    let studyRange = 'beginner';
    let accidentals = 'natural';
    let current = null;
    let history = [];





    function deck() {
        const clefs = studyHand === 'both' ? ['treble', 'bass'] : [studyHand];
        return clefs.flatMap((clef) => {
            return poolFor(clef, studyRange, accidentals).flatMap((midiNote) => {
                const notes = [
                    {
                        m: midiNote,
                        clef,
                        spell: spelling(midiNote)
                    }
                ];
                if (!(midiNote % 12 in naturalSteps)) {
                    notes.push({
                        m: midiNote,
                        clef,
                        spell: spelling(midiNote, true)
                    });
                }
                return notes;
            });
        });
    }





    function syncFilters() {
        for (const button of document.querySelectorAll('[data-study-hand]')) {
            button.setAttribute('aria-pressed', String(button.dataset.studyHand === studyHand));
        }
        for (const select of document.querySelectorAll('[data-study-range]')) {
            select.value = studyRange;
        }
        for (const input of document.querySelectorAll('[data-study-acc]')) {
            input.checked = accidentals === 'all';
        }
    }





    function enter(screen, from) {
        if (from === 'modernScreen') {
            const settings = ModernPractice.getSettings();
            if (settings) {
                studyHand = settings.hand;
                studyRange = settings.range;
                accidentals = settings.accidentals;
            }
            ModernPractice.stop();
            from = 'home';
        }
        if (from === 'home') {
            history = [];
            game = false;
            paused = false;
            closeMic();
        }
        history.push({
            screen: from,
            paused,
            current,
            studyHand,
            studyRange,
            accidentals
        });
        if (game) {
            paused = true;
            stopTraditionalFrames();
            lastTime = null;
            resetTracking();
        }
        syncFilters();
        showScreen(screen);
    }





    function back() {
        const previous = history.pop() || {
            screen: 'home',
            paused: false
        };
        paused = previous.paused;
        if (previous.current) {
            current = previous.current;
        }
        if (previous.studyHand) {
            studyHand = previous.studyHand;
        }
        if (previous.studyRange) {
            studyRange = previous.studyRange;
        }
        if (previous.accidentals) {
            accidentals = previous.accidentals;
        }
        lastTime = null;
        resetTracking();
        syncFilters();
        showScreen(previous.screen);
        if (previous.screen === 'gameScreen') {
            resumeTraditionalFrames();
        }
        if (previous.screen === 'flashcardScreen') {
            renderOverview();
        }
        if (previous.screen === 'noteCardScreen') {
            renderCard();
        }
        if (previous.screen === 'noteGuideScreen') {
            renderGuide();
        }
    }





    function openCard(note, from) {
        enter('noteCardScreen', from);
        current = note;
        renderCard();
    }





    function bindKeyboard(container, clef, from) {
        function activate(event) {
            if (event.type === 'keydown' && !['Enter', ' '].includes(event.key)) {
                return;
            }
            const key = event.target.closest('[data-key-midi]');
            if (!key) {
                return;
            }
            const midiNote = Number(key.dataset.keyMidi);
            if (!Number.isInteger(midiNote) || midiNote < 21 || midiNote > 108) {
                return;
            }
            if (event.preventDefault) {
                event.preventDefault();
            }
            const note = {
                m: midiNote,
                clef,
                spell: spelling(midiNote)
            };
            if (from === 'noteCardScreen') {
                current = note;
                renderCard();
            } else {
                openCard(note, from);
            }
        }
        container.onclick = activate;
        container.onkeydown = activate;
    }





    function refreshLabels() {
        if (current) {
            current.spell = spelling(current.m, current.spell.acc === '♭');
        }
        if (!$('flashcardScreen').hidden) {
            renderOverview();
        }
        if (!$('noteCardScreen').hidden) {
            renderCard();
        }
        if (!$('noteGuideScreen').hidden) {
            renderGuide();
        }
    }





    function renderCard() {
        renderNoteCard(current, bindKeyboard);
    }





    function renderOverview() {
        renderFlashcards(openCard, bindKeyboard);
    }





    function renderGuide() {
        renderNoteGuide(deck(), openCard, bindKeyboard);
    }





    function openFlashcards() {
        enter('flashcardScreen', 'home');
        renderOverview();
    }





    function openGuide(from) {
        enter('noteGuideScreen', from);
        renderGuide();
    }





    function filtersChanged() {
        syncFilters();
        if (!$('noteGuideScreen').hidden) {
            renderGuide();
        }
    }
    for (const button of document.querySelectorAll('[data-study-hand]')) {
        button.onclick = () => {
            studyHand = button.dataset.studyHand;
            filtersChanged();
        };
    }
    for (const select of document.querySelectorAll('[data-study-range]')) {
        select.onchange = () => {
            studyRange = select.value;
            filtersChanged();
        };
    }
    for (const input of document.querySelectorAll('[data-study-acc]')) {
        input.onchange = () => {
            accidentals = input.checked ? 'all' : 'natural';
            filtersChanged();
        };
    }
    $('flashOverviewBack').onclick = back;
    $('flashBack').onclick = back;
    $('guideBack').onclick = back;
    syncFilters();





    function getFilters() {
        return {
            hand: studyHand,
            range: studyRange,
            accidentals
        };
    }





    function restoreFilters(value) {
        if (['treble', 'bass', 'both'].includes(value.hand)) {
            studyHand = value.hand;
        }
        if (['beginner', 'staff', 'extended'].includes(value.range)) {
            studyRange = value.range;
        }
        if (['natural', 'all'].includes(value.accidentals)) {
            accidentals = value.accidentals;
        }
        syncFilters();
    }
    return {
        openFlashcards,
        openGuide,
        back,
        refreshLabels,
        getFilters,
        restoreFilters
    };
})();
