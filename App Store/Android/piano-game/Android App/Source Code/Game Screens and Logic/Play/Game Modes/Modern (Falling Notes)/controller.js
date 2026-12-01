'use strict';

const ModernPractice = (() => {
    const microphone = new NativeMicrophone();
    const pianoInput = new PianoMicrophoneInput();
    let session = null;
    let generation = 0;
    let listening = false;
    let startingInput = false;
    let animation = null;
    let lastAnalysis = 0;





    function text(id, value) {
        const element = $(id);
        if (element.textContent !== String(value)) {
            element.textContent = String(value);
        }
    }





    function feedback(message, kind = '') {
        text('modernFeedback', message);
        $('modernFeedback').className = 'modern-feedback ' + kind;
    }





    function stopInput() {
        generation++;
        if (listening || startingInput) {
            microphone.stop();
        }
        listening = false;
        startingInput = false;
        pianoInput.reset();
        lastAnalysis = 0;
        $('modernLevel').style.width = '0%';
    }





    function sync() {
        if (!session) {
            return;
        }
        $('modernMicControls').style.visibility = session.input === 'touch' ? 'hidden' : 'visible';
        text(
            'modernInstruction',
            session.judge.recovery
                ? 'Retry · play each note at the line.'
                : session.mode === 'wait'
                  ? 'Notes stop at the red line until you play correctly.'
                  : 'Play while the red line touches the matching note.'
        );
        text(
            'modernLegend',
            session.song
                ? session.song.song.title
                : session.hand === 'both'
                  ? 'Yellow: right hand · Blue: left hand'
                  : 'Endless practice'
        );
        for (const [key, value] of Object.entries(session.score)) {
            text('modern' + key[0].toUpperCase() + key.slice(1), value);
        }
    }





    function draw() {
        if (!session) {
            return;
        }
        sync();
        ModernView.draw(session);
    }





    function press(midiNote, time = performance.now(), source = 'touch', options = {}) {
        if (!session) {
            return false;
        }
        session.setViewport($('modernStage').clientHeight || 360);
        const result = session.press(midiNote, time, source, options);
        if (!result) {
            return false;
        }
        if (result.kind === 'rewind') {
            retryFeedback();
            draw();
            return true;
        }
        if (result.kind !== 'correct' && options.scoreErrors === false) {
            return false;
        }
        const message =
            result.kind === 'correct'
                ? 'Correct'
                : result.reason === 'early'
                  ? 'Too early'
                  : result.reason === 'late'
                    ? 'Too late'
                    : result.kind === 'timing'
                      ? 'Too early or late'
                      : 'Wrong key';
        feedback(message + ' · ' + nameOf(midiNote), result.kind === 'correct' ? 'good' : 'bad');
        draw();
        return result.kind === 'correct';
    }





    function analyze(time) {
        if (!listening || !session || session.paused || time - lastAnalysis < 26) {
            return;
        }
        lastAnalysis = time;
        let frame;
        try {
            frame = microphone.read(time);
        } catch (error) {
            goHome('Microphone: ' + error.message);
            return;
        }
        if (!frame) {
            return;
        }
        const minimum = microphoneThreshold($('micSensitivity').value);
        const input = pianoInput.analyze(
            frame.samples,
            frame.sampleRate,
            minimum,
            time,
            (midiNote, analysisTime, heardAt) => {
                return press(midiNote, analysisTime, 'microphone', {
                    scoreErrors: false,
                    heardAt: heardAt
                });
            },
            (midiNote, analysisTime, heardAt) => {
                return press(midiNote, analysisTime, 'microphone', {
                    allowHit: false,
                    heardAt: heardAt
                });
            }
        );
        if (!input) {
            return;
        }
        $('modernLevel').style.width = microphoneLevel(input.pitch.rms, minimum) + '%';
        if (input.midi !== null) {
            text('modernStatus', 'Heard ' + nameOf(input.midi));
        } else if (!input.clear && pianoInput.tracker.quietFrames >= 2) {
            text(
                'modernStatus',
                input.pitch.rms < minimum ? 'Listening · quiet input' : 'Listening for a clear note'
            );
        }
    }





    function tick(time) {
        if (!session) {
            return;
        }
        session.setViewport($('modernStage').clientHeight || 360);
        const missed = session.advance(time);
        if (missed.length) {
            if (session.retry) {
                pianoInput.pending = null;
                retryFeedback();
            } else {
                feedback('Missed · ' + nameOf(missed[missed.length - 1].m), 'bad');
            }
        }
        analyze(time);
        if (!session) {
            return;
        }
        if (session.finished) {
            session.paused = true;
            stopInput();
            feedback('Song complete', 'good');
        }
        draw();
        if (session.finished) {
            animation = null;
            return;
        }
        animation = requestAnimationFrame(tick);
    }





    function retryFeedback() {
        if (!session?.lastRetry) {
            return;
        }
        pianoInput.pending = null;
        feedback(
            'Retry · ' +
                (session.lastRetry.previous
                    ? 'replay ' + session.lastRetry.previous + ' notes'
                    : 'play ' + nameOf(session.lastRetry.m)),
            'bad'
        );
    }





    async function resume() {
        if (!session || startingInput) {
            return;
        }
        stopInput();
        const current = generation;
        session.lastTime = null;
        if (session.input === 'touch') {
            session.paused = false;
            feedback('Get ready…');
            text('modernStatus', 'Touch keys · tap the keyboard below');
            draw();
            return;
        }
        session.paused = true;
        startingInput = true;
        text('modernStatus', 'Requesting microphone permission…');
        draw();
        try {
            const ready = await microphone.start(() => {
                return current === generation && session !== null;
            });
            if (!ready || current !== generation || !session) {
                return;
            }
            listening = true;
            startingInput = false;
            session.paused = false;
            session.lastTime = null;
            feedback('Get ready…');
            text('modernStatus', 'Microphone listening · play your keyboard');
        } catch (error) {
            if (current !== generation || !session) {
                return;
            }
            goHome('Microphone: ' + error.message + ' Change input in Settings to use touch keys.');
        }
        draw();
    }





    function background() {
        if (session) {
            goHome('Practice stopped. Tap Play to start again.');
        }
    }





    function goHome(message = '') {
        stop();
        showScreen('home');
        text('homeStatus', message);
    }





    function stop() {
        stopInput();
        session = null;
        if (animation != null) {
            cancelAnimationFrame(animation);
        }
        animation = null;
        ModernView.reset();
        $('modernScreen').hidden = true;
    }





    async function start(input = $('practiceInput').value) {
        if (!practiceSelectionReady()) {
            return;
        }
        stop();
        closeMic();
        game = false;
        stopTraditionalFrames();
        paused = false;
        session = new ModernSession(practiceOptions(input));
        session.paused = true;
        showScreen('modernScreen');
        $('modernScreen').hidden = false;
        feedback('Get ready…');
        draw();
        animation = requestAnimationFrame(tick);
        await resume();
    }





    function getSettings() {
        if (!session) {
            return null;
        }
        return {
            hand: session.hand,
            range: session.range,
            accidentals: session.accidentals
        };
    }
    $('modernHome').onclick = () => {
        return goHome();
    };





    function touchKey(event) {
        if (!session || session.input !== 'touch') {
            return;
        }
        const key = event.target.closest('[data-modern-key]');
        if (key) {
            press(Number(key.dataset.modernKey));
        }
    }
    $('modernPiano').onpointerdown = touchKey;
    $('modernPiano').onclick = (event) => {
        if (event.detail === 0) {
            touchKey(event);
        }
    };
    $('modernPiano').onkeydown = (event) => {
        if (event.repeat || (event.key !== 'Enter' && event.key !== ' ')) {
            return;
        }
        if (!session || session.input !== 'touch') {
            return;
        }
        const key = event.target.closest('[data-modern-key]');
        if (!key) {
            return;
        }
        event.preventDefault();
        press(Number(key.dataset.modernKey));
    };
    window.addEventListener('resize', () => {
        return draw();
    });
    document.addEventListener('visibilitychange', () => {
        if (document.hidden) {
            background();
        }
    });
    window.addEventListener('pagehide', background);
    return {
        start,
        stop,
        background,
        getSettings
    };
})();
