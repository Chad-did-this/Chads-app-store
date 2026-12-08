'use strict';

const MicrophoneTestView = {
    controls(busy, count) {
        $('microphoneTestStart').disabled = busy;
        $('microphoneTestStop').disabled = !busy;
        $('microphoneTestClear').disabled = busy || count === 0;
    },

    status(message) {
        setTextIfChanged('microphoneTestStatus', message);
    },

    resetReading() {
        setTextIfChanged('microphoneTestNote', '—');
        setTextIfChanged('microphoneTestRaw', 'No audio received');
        setTextIfChanged('microphoneTestSignal', 'Microphone level: —');
        this.clearMeter();
    },

    clearMeter() {
        $('microphoneTestLevel').style.width = '0%';
    },

    signal(pitch, rate, threshold) {
        const midi = pianoMidiFromFrequency(pitch.frequency);
        const frequency = Number.isFinite(pitch.frequency) && pitch.frequency > 0
            ? pitch.frequency.toFixed(1) + ' Hz'
            : 'No pitch';
        const confidence = Number.isFinite(pitch.confidence)
            ? Math.round(pitch.confidence * 100) + '% pitch confidence'
            : 'No confidence';
        const candidate = midi === null ? '' : ' · candidate ' + nameOf(midi);
        setTextIfChanged('microphoneTestRaw', frequency + candidate + ' · ' + confidence);
        const level = pitch.rms > 0 && Number.isFinite(pitch.rms)
            ? (20 * Math.log10(pitch.rms)).toFixed(1) + ' dBFS'
            : 'Silence';
        setTextIfChanged('microphoneTestSignal', level + ' · ' + rate + ' Hz sample rate');
        $('microphoneTestLevel').style.width = microphoneLevel(pitch.rms, threshold) + '%';
    },

    history(history) {
        setTextIfChanged('microphoneTestCount', history.total + ' confirmed notes');
        setTextIfChanged('microphoneTestHistory', history.lines() || 'No notes recorded.');
        const last = history.events[history.events.length - 1];
        setTextIfChanged('microphoneTestNote', last ? nameOf(last.midi) : '—');
    }
};
