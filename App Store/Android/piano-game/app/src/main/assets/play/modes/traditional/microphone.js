'use strict';

const nativeMicrophone = new NativeMicrophone();
let mic = false;
let starting = false;
let token = 0;
const pianoInput = new PianoMicrophoneInput();
let lastAnalysis = 0;





function resetTracking() {
    pianoInput.reset();
    lastAnalysis = 0;
}





function analyze(time) {
    if (!mic || !game || paused || time - lastAnalysis < 26) {
        return;
    }
    lastAnalysis = time;
    let frame;
    try {
        frame = nativeMicrophone.read(time);
    } catch (error) {
        audioInterrupted(error.message);
        return;
    }
    if (!frame) {
        return;
    }
    const { samples, sampleRate: rate } = frame;
    const minimumRms = minimumMicRms();
    const input = pianoInput.analyze(
        samples,
        rate,
        minimumRms,
        time,
        (midiNote, analysisTime, heardAt) => {
            return play(midiNote, analysisTime, 'mic', {
                scoreErrors: false,
                heardAt: heardAt
            });
        },
        (midiNote, analysisTime, heardAt) => {
            return play(midiNote, analysisTime, 'mic', {
                allowHit: false,
                heardAt: heardAt
            });
        }
    );
    if (!input) {
        return;
    }
    $('level').style.width = microphoneLevel(input.pitch.rms, minimumRms) + '%';
    if (input.midi !== null) {
        status('Heard ' + nameOf(input.midi));
    } else if (!input.clear && pianoInput.tracker.quietFrames >= 2) {
        status(
            input.pitch.rms < minimumRms
                ? 'Listening · quiet input'
                : 'Listening · waiting for a clear piano note'
        );
    }
}





function closeMic() {
    ++token;
    starting = false;
    mic = false;
    nativeMicrophone.stop();
    $('start').disabled = false;
    $('level').style.width = '0';
    resetTracking();
}





async function startMic() {
    if (!practiceSelectionReady()) {
        return;
    }
    if (starting) {
        return;
    }
    if (mic) {
        begin();
        return;
    }
    starting = true;
    const id = ++token;
    $('start').disabled = true;
    status('Requesting microphone permission…');
    try {
        const ready = await nativeMicrophone.start(() => {
            return id === token;
        });
        if (!ready || id !== token) {
            return;
        }
        mic = true;
        begin();
        status('Microphone listening · play your piano');
    } catch (error) {
        if (id === token) {
            closeMic();
            status('Microphone: ' + error.message);
        }
    } finally {
        if (id === token) {
            starting = false;
            $('start').disabled = false;
        }
    }
}





function audioInterrupted(reason) {
    game = false;
    paused = false;
    lastTime = null;
    stopTraditionalFrames();
    closeMic();
    showScreen('home');
    status('Microphone: ' + reason);
}
