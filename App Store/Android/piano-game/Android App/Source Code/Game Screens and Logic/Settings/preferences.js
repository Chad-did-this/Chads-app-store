'use strict';

const PracticeSettings = (() => {
    const key = 'piano-settings-v1';
    const choices = {
        density: ['1', '2'],
        mode: ['timed', 'wait'],
        range: ['beginner', 'staff', 'extended'],
        acc: ['natural', 'all'],
        middleCLabel: ['3', '4'],
        micSensitivity: ['low', 'normal', 'high', 'max'],
        practiceInput: ['microphone', 'touch'],
        practiceSource: ['random', 'song'],
        rightStartingC: ['36', '48', '60', '72'],
        leftStartingC: ['36', '48', '60', '72']
    };
    const checks = ['hintToggle', 'autoRetry'];





    function save() {
        const values = {
            hand,
            bpm: String(bpm()),
            guide: NoteStudy.getFilters()
        };
        for (const id of Object.keys(choices)) {
            values[id] = $(id).value;
        }
        for (const id of checks) {
            values[id] = $(id).checked;
        }
        try {
            if (!window.localStorage) {
                throw new Error('Saving is unavailable');
            }
            window.localStorage.setItem(key, JSON.stringify(values));
            setTextIfChanged('settingsSaveStatus', '');
            $('settingsSaveStatus').hidden = true;
            return true;
        } catch {
            setTextIfChanged(
                'settingsSaveStatus',
                'Could not save settings. Your choices apply now, but may reset when the app closes.'
            );
            $('settingsSaveStatus').hidden = false;
            return false;
        }
    }





    function availability() {
        const song = $('practiceSource').value === 'song';
        for (const id of ['density', 'range', 'acc']) {
            $(id).disabled = song;
        }
        $('autoRetry').disabled = waitMode();
        setTextIfChanged(
            'retryExplanation',
            waitMode()
                ? 'Wait mode holds each note until correct. Retry is used only in Timed mode.'
                : $('autoRetry').checked
                  ? 'A miss replays up to two earlier notes. Play through the retry to resume scrolling.'
                  : 'Missed notes are counted and the track keeps moving.'
        );
        setTextIfChanged(
            'trackExplanation',
            song
                ? 'The song TXT supplies its pitches and rhythm. Density, range and sharps/flats change endless random practice.'
                : 'Endless random notes use the density, range and note choices below.'
        );
    }





    function initialize() {
        let saved = {};
        try {
            const value = JSON.parse(window.localStorage?.getItem(key) || '{}');
            if (value && typeof value === 'object' && !Array.isArray(value)) {
                saved = value;
            }
        } catch {}
        for (const [id, allowed] of Object.entries(choices)) {
            const value = saved[id];
            const primitive = typeof value === 'string' || typeof value === 'number';
            if (primitive && allowed.includes(String(value))) {
                $(id).value = String(value);
            } else if (!allowed.includes($(id).value)) {
                $(id).value = allowed[0];
            }
        }
        for (const id of checks) {
            if (typeof saved[id] === 'boolean') {
                $(id).checked = saved[id];
            }
        }
        const savedTempo = typeof saved.bpm === 'string' || typeof saved.bpm === 'number';
        const speed = Number(savedTempo ? saved.bpm : $('bpm').value);
        currentTempo =
            Number.isFinite(speed) && speed >= 30 && speed <= 180 ? Math.round(speed / 5) * 5 : 75;
        $('bpm').value = String(currentTempo);
        setTextIfChanged('bpmOut', currentTempo + ' BPM');
        hand = ['treble', 'bass', 'both'].includes(saved.hand) ? saved.hand : 'both';
        for (const button of document.querySelectorAll('[data-clef]')) {
            button.setAttribute('aria-pressed', String(button.dataset.clef === hand));
        }
        beginnerRoots.treble = Number($('rightStartingC').value);
        beginnerRoots.bass = Number($('leftStartingC').value);
        syncStartingCLabels();
        if (saved.guide) {
            NoteStudy.restoreFilters(saved.guide);
        }





        function wrap(element, name) {
            const action = element[name];
            element[name] = (...args) => {
                const result = action?.(...args);
                availability();
                save();
                return result;
            };
        }
        for (const id of [...Object.keys(choices), ...checks]) {
            wrap($(id), 'onchange');
        }
        wrap($('bpm'), 'oninput');
        wrap($('demo'), 'onclick');
        for (const button of document.querySelectorAll('[data-clef]')) {
            wrap(button, 'onclick');
        }
        for (const button of document.querySelectorAll('[data-study-hand]')) {
            wrap(button, 'onclick');
        }
        for (const element of document.querySelectorAll('[data-study-range]')) {
            wrap(element, 'onchange');
        }
        for (const element of document.querySelectorAll('[data-study-acc]')) {
            wrap(element, 'onchange');
        }
        availability();
    }
    return {
        initialize,
        save,
        availability
    };
})();
