'use strict';

const MicrophoneTest = (() => {
    const microphone = new NativeMicrophone();
    const input = new PianoMicrophoneInput();
    const history = new MicrophoneTestHistory();
    const view = MicrophoneTestView;
    let starting = false;
    let running = false;
    let generation = 0;
    let animation = null;
    let lastAnalysis = 0;

    function busy() {
        return starting || running;
    }

    function stop(message = 'Test stopped. Your note history is below.') {
        const wasBusy = busy();
        generation++;
        starting = false;
        running = false;
        if (animation !== null) {
            cancelAnimationFrame(animation);
            animation = null;
        }
        if (wasBusy) {
            microphone.stop();
        }
        input.reset();
        view.clearMeter();
        view.controls(false, history.total);
        view.status(message);
    }

    function clear() {
        if (busy()) return;
        history.clear(0);
        view.resetReading();
        view.history(history);
        view.controls(false, 0);
        view.status('Tap Start test.');
    }

    function open() {
        if (busy()) stop();
        ModernPractice.stop();
        SongBook.stop();
        leaveTraditional();
        showScreen('microphoneTestScreen');
        view.history(history);
        view.controls(false, history.total);
    }

    function tick(time) {
        animation = null;
        if (!running) return;
        if (time - lastAnalysis >= 26) {
            lastAnalysis = time;
            try {
                const frame = microphone.read(time);
                if (frame) {
                    const threshold = minimumMicRms();
                    const result = input.analyze(
                        frame.samples, frame.sampleRate, threshold, time,
                        () => true, () => {}
                    );
                    if (result) {
                        view.signal(result.pitch, frame.sampleRate, threshold);
                        if (result.midi !== null) {
                            history.add(result.midi, input.tracker.eventTime);
                            view.history(history);
                            view.status('Heard ' + nameOf(result.midi));
                        } else if (!result.clear && input.tracker.quietFrames >= 2) {
                            view.status(result.pitch.rms < threshold
                                ? 'Listening · quiet input'
                                : 'Listening · waiting for a clear piano note');
                        }
                    }
                }
            } catch (error) {
                stop('Microphone test stopped: ' + error.message);
                return;
            }
        }
        animation = requestAnimationFrame(tick);
    }

    async function start() {
        if (busy() || $('microphoneTestScreen').hidden) return;
        const current = ++generation;
        starting = true;
        view.controls(true, history.total);
        view.status('Opening microphone…');
        try {
            const ready = await microphone.start(() => current === generation);
            if (!ready || current !== generation) return;
            input.reset();
            lastAnalysis = 0;
            history.clear(performance.now());
            view.resetReading();
            view.history(history);
            starting = false;
            running = true;
            view.status('Listening · play one piano key at a time.');
            animation = requestAnimationFrame(tick);
        } catch (error) {
            if (current === generation) stop('Microphone: ' + error.message);
        }
    }

    function background() {
        if (busy()) stop('Test stopped when the app left the screen.');
    }

    $('microphoneTestStart').onclick = start;
    $('microphoneTestStop').onclick = () => stop();
    $('microphoneTestClear').onclick = clear;
    $('microphoneTestHome').onclick = () => {
        if (busy()) stop();
        showScreen('home');
    };
    document.addEventListener('visibilitychange', () => {
        if (document.hidden) background();
    });
    window.addEventListener('pagehide', background);

    return { open, background };
})();
