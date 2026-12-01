const assert = require('node:assert/strict');
const test = require('node:test');
const { loadGame } = require('../Test Helpers/browser-harness.cjs');
const {
    fakeBridge,
    packet,
    quietPianoPacket,
    noiseGenerator,
    keyboardRecording,
    heldPartials
} = require('../Test Helpers/audio-fixtures.cjs');

test('rejected frequencies and invalid confidence cannot preserve an old note candidate', () => {
    const app = loadGame();
    const clear = { frequency: 261.625565, confidence: 0.99, rms: 0.01 };
    for (const rejected of [
        { frequency: 5000, confidence: 0.99, rms: 0.01 },
        { frequency: 10, confidence: 0.99, rms: 0.01 },
        { frequency: Infinity, confidence: 0.99, rms: 0.01 },
        { frequency: 261.625565, confidence: NaN, rms: 0.01 }
    ]) {
        const tracker = app.run('new PianoNoteTracker()');
        assert.equal(tracker.accept(clear, 0.00002, 100), null);
        for (let time = 140; time <= 500; time += 40) {
            assert.equal(tracker.accept(rejected, 0.00002, time), null);
        }
        assert.equal(tracker.accept(clear, 0.00002, 540), null);
        assert.equal(tracker.accept(clear, 0.00002, 580), 60);
    }
});

test('a sound above the piano range is not clear input and cannot lengthen a recorded note', () => {
    const app = loadGame();
    app.context.samples = Float32Array.from(
        { length: 4096 },
        (_, index) => 0.01 * Math.sin((2 * Math.PI * 5000 * index) / 48000)
    );
    const result = app.run(
        'new PianoMicrophoneInput().analyze(samples,48000,.00002,300,()=>false,()=>{})'
    );
    assert.ok(result.pitch.frequency > 4500);
    assert.equal(result.midi, null);
    assert.equal(result.clear, false);
    const recorder = app.run('new SongRecorder()');
    recorder.observe({ midi: 60, clear: true }, 100, 50);
    recorder.observe(result, 300, 0);
    assert.equal(recorder.stop(400).notes[0].duration, 0.05);
});

test('pitch detection covers both hands at every fallback sample rate', () => {
    const app = loadGame();
    for (const sampleRate of [16000, 22050, 32000, 44100, 48000]) {
        for (const midi of [36, 48, 60, 69, 84]) {
            const frequency = 440 * 2 ** ((midi - 69) / 12);
            app.context.input = Float32Array.from(
                { length: 4096 },
                (_, i) => 0.2 * Math.sin((2 * Math.PI * frequency * i) / sampleRate)
            );
            const result = app.run(`detectPitch(input, ${sampleRate})`);
            assert.ok(
                Math.abs(1200 * Math.log2(result.frequency / frequency)) < 8,
                `MIDI ${midi} at ${sampleRate} Hz`
            );
        }
    }
    app.context.input = new Float32Array(4096).fill(0.1);
    assert.equal(app.run('detectPitch(input, 48000).frequency'), null);
});

test('quantized audio for all 88 piano keys keeps its pitch at every fallback sample rate', () => {
    const app = loadGame();
    for (const sampleRate of [16000, 22050, 32000, 44100, 48000]) {
        for (let midi = 21; midi <= 108; midi++) {
            const frequency = 440 * 2 ** ((midi - 69) / 12);
            app.context.input = Float32Array.from({ length: 4096 }, (_, sampleIndex) => {
                const sample =
                    0.01 * Math.sin((2 * Math.PI * frequency * sampleIndex) / sampleRate);
                return Math.round(sample * 32767) / 32768;
            });
            const result = app.run(`detectPitch(input, ${sampleRate}, microphoneThreshold('max'))`);
            const heard = result.frequency
                ? Math.round(69 + 12 * Math.log2(result.frequency / 440))
                : null;
            assert.equal(heard, midi, `MIDI ${midi} at ${sampleRate} Hz`);
            assert.ok(result.confidence >= 0.85, `Clear MIDI ${midi} at ${sampleRate} Hz`);
        }
    }
});

test('low and high piano attacks keep one exact note per strike through their releases', () => {
    const notes = [21, 24, 28, 97, 105, 108].map((midi, index) => ({
        m: midi,
        time: 0.25 + index * 0.7,
        duration: 0.3,
        partials: [{ multiple: 1, level: 1, decay: 1.1 }]
    }));
    for (const sampleRate of [16000, 22050, 32000, 44100, 48000]) {
        const app = loadGame();
        const tracker = app.run('new PianoNoteTracker()');
        const audio = keyboardRecording(notes, {
            rate: sampleRate,
            amplitude: 0.01,
            hiss: 0.000001,
            length: 4.8
        });
        const heard = [];
        for (let time = 0; time <= 4.8; time += 0.04) {
            app.context.input = audio.samples(time);
            const pitch = app.run(`detectPitch(input, ${sampleRate}, microphoneThreshold('max'))`);
            const midi = tracker.accept(pitch, 0.00002, time * 1000 + 100);
            if (midi !== null) {
                heard.push(midi);
            }
        }
        assert.deepEqual(
            heard,
            notes.map((note) => note.m),
            `${sampleRate} Hz`
        );
    }
});

test('native frames decode signed PCM and ignore duplicate or out-of-order packets', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    bridge.packet = packet();
    const frame = app.run('nativeMicrophone.read(110)');
    assert.equal(frame.sampleRate, 48000);
    assert.equal(frame.samples[0], -1);
    assert.equal(frame.samples[1], 32767 / 32768);
    assert.equal(app.run('nativeMicrophone.read(120)'), null);
    bridge.packet = packet(2);
    assert.ok(app.run('nativeMicrophone.read(10000)'));
    bridge.packet = packet(1);
    assert.equal(app.run('nativeMicrophone.read(10020)'), null);
    assert.throws(() => app.run('nativeMicrophone.read(14001)'), /stopped sending audio/);
    app.run('closeMic()');
});

test('invalid native packets fail with a retry message', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    for (const invalid of ['bad', '1:0:AAAA', '1:48000:!invalid', '1:48000:AAAA']) {
        bridge.packet = invalid;
        assert.throws(() => app.run('nativeMicrophone.read(110)'), /audio data/);
    }
    app.run('closeMic()');
});

test('missing native bridge returns to Play and test keys still work', async () => {
    const app = loadGame();
    await app.run('startMic()');
    assert.equal(app.run('mic'), false);
    assert.equal(app.element('start').disabled, false);
    assert.match(app.element('homeStatus').textContent, /Android app/);
    app.element('demo').onclick();
    assert.equal(app.run('game && !mic && !paused'), true);
    assert.equal(app.element('keyDetails').hidden, false);
});

test('permission denial and interrupted capture release the microphone', async () => {
    const bridge = fakeBridge();
    bridge.start = function () {
        this.state = 'Permission denied';
    };
    const app = loadGame(bridge);
    await app.run('startMic()');
    assert.equal(app.element('start').disabled, false);
    assert.match(app.element('homeStatus').textContent, /Permission denied/);
    bridge.start = function () {
        this.state = 'ready';
    };
    await app.run('startMic()');
    bridge.state = 'Android silenced the microphone';
    app.run('analyze(200)');
    assert.equal(app.run('game || mic || starting'), false);
    assert.equal(app.element('home').hidden, false);
    assert.match(app.element('homeStatus').textContent, /silenced/);
    assert.equal(bridge.state, 'stopped');
});

test('backgrounding cancels microphone startup and stops active recording', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    app.document.hidden = true;
    app.events.visibilitychange();
    assert.equal(bridge.state, 'stopped');
    assert.equal(app.run('game || mic || starting'), false);
    assert.equal(app.element('home').hidden, false);
});

test('microphone timing compensation is applied before marking missed notes', () => {
    const app = loadGame();
    app.run(`
        game=true; mic=true; beat=1.4; lastTime=100;
        queue=[{m:60, clef:'treble', spell:spelling(60), at:1, result:null}];
        advanceTo(136);
    `);
    assert.equal(app.run('missed'), 0);
    app.run("play(60,136,'mic')");
    assert.equal(app.run('correct'), 1);
    assert.equal(app.run('wrong + missed'), 0);
});

test('microphone middle C frequency identifies the same C3 used on the staff and keyboard', () => {
    const app = loadGame();
    app.context.input = Float32Array.from(
        { length: 4096 },
        (_, i) => 0.2 * Math.sin((2 * Math.PI * 261.625565 * i) / 48000)
    );
    const detected = app.run('Math.round(69+12*Math.log2(detectPitch(input,48000).frequency/440))');
    assert.equal(detected, 60);
    assert.equal(app.run(`nameOf(${detected})`), 'C3');
    assert.equal(app.run("poolFor('treble','beginner','natural')[0]"), detected);
});

test('high sensitivity recognizes quiet piano tones rejected by the previous loudness cutoff', () => {
    const app = loadGame();
    for (const rate of [16000, 22050, 32000, 44100, 48000]) {
        for (const midi of [48, 60, 67, 72]) {
            const frequency = 440 * 2 ** ((midi - 69) / 12);
            const noise = noiseGenerator(midi + rate);
            app.context.input = Float32Array.from({ length: 4096 }, (_, i) => {
                const phase = (2 * Math.PI * frequency * i) / rate;
                return (
                    0.02 +
                    0.00065 * Math.sin(phase) +
                    0.0004 * Math.sin(2 * phase) +
                    0.0002 * Math.sin(3 * phase) +
                    0.0001 * noise()
                );
            });
            const result = app.run(`detectPitch(input,${rate},microphoneThreshold('high'))`);
            assert.ok(result.rms < 0.004, 'Signal is quieter than the old cutoff');
            assert.ok(result.frequency, `Quiet MIDI ${midi} at ${rate} Hz is recognized`);
            assert.ok(Math.abs(1200 * Math.log2(result.frequency / frequency)) < 12);
        }
    }
});

test('quiet signed PCM from the native bridge registers a correct piano note', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    app.element('mode').value = 'wait';
    app.run(
        "queue=[{m:60,clef:'treble',spell:spelling(60),at:1,result:null}];beat=1;lastTime=100;"
    );
    bridge.packet = quietPianoPacket(1);
    app.run('analyze(200)');
    bridge.packet = quietPianoPacket(2);
    app.run('analyze(240)');
    assert.equal(app.run('correct'), 1);
    assert.equal(app.run('wrong + missed'), 0);
    assert.equal(app.element('status').textContent, 'Heard C3');
    assert.ok(Number.parseFloat(app.element('level').style.width) > 10);
    app.run('closeMic()');
});

test('default sensitivity scores faint 16-bit keyboard notes at every supported sample rate', async () => {
    for (const rate of [16000, 22050, 32000, 44100, 48000]) {
        for (const midi of [48, 60, 67]) {
            const bridge = fakeBridge();
            const app = loadGame(bridge);
            await app.run('startMic()');
            app.element('mode').value = 'wait';
            app.run(
                `queue=[{m:${midi},clef:'${midi < 60 ? 'bass' : 'treble'}',spell:spelling(${midi}),at:1,result:null}];beat=1;lastTime=100;`
            );
            bridge.packet = quietPianoPacket(1, 0.00012, midi, rate);
            app.run('analyze(200)');
            bridge.packet = quietPianoPacket(2, 0.00012, midi, rate);
            app.run('analyze(240)');
            assert.equal(app.run('correct'), 1, `Faint MIDI ${midi} at ${rate} Hz`);
            assert.equal(app.run('wrong+missed'), 0);
            app.run('closeMic()');
        }
    }
});

test('near-silent quantized hiss does not become a note at the highest sensitivity', () => {
    const app = loadGame();
    for (const rate of [16000, 48000]) {
        for (const amplitude of [0.001, 0.0001, 0.00003]) {
            for (const seed of [1, 17, 137, 997]) {
                const noise = noiseGenerator(seed);
                app.context.input = Float32Array.from(
                    { length: 4096 },
                    () => Math.round(noise() * amplitude * 32767) / 32768
                );
                assert.equal(
                    app.run(`detectPitch(input,${rate},microphoneThreshold('max')).frequency`),
                    null
                );
            }
        }
    }
});

test('faint quantized keyboard overtones and light hiss retain the fundamental pitch', () => {
    const app = loadGame();
    for (const rate of [16000, 22050, 32000, 44100, 48000]) {
        for (const midi of [48, 60, 67]) {
            const frequency = 440 * 2 ** ((midi - 69) / 12);
            const noise = noiseGenerator(rate + midi);
            app.context.input = Float32Array.from({ length: 4096 }, (_, i) => {
                const phase = (2 * Math.PI * frequency * i) / rate;
                const sample =
                    0.00009 * Math.sin(phase) +
                    0.00005 * Math.sin(2 * phase) +
                    0.00002 * Math.sin(3 * phase) +
                    0.00002 * noise();
                return Math.round(sample * 32767) / 32768;
            });
            const detected = app.run(`detectPitch(input,${rate},microphoneThreshold('high'))`);
            assert.ok(detected.rms < 0.0002, 'The signal is below the former hard cutoff');
            assert.ok(detected.frequency, `Faint keyboard MIDI ${midi} at ${rate} Hz`);
            assert.ok(Math.abs(1200 * Math.log2(detected.frequency / frequency)) < 20);
        }
    }
});

test('a quiet repeated note can register a fresh attack without reaching the former loud attack floor', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    app.element('mode').value = 'wait';
    app.run(
        "queue=[{m:60,clef:'treble',spell:spelling(60),at:1,result:null}];beat=1;lastTime=100;"
    );
    bridge.packet = quietPianoPacket(1);
    app.run('analyze(200)');
    bridge.packet = quietPianoPacket(2);
    app.run('analyze(240)');
    assert.equal(app.run('correct'), 1);
    app.run("queue=[{m:60,clef:'treble',spell:spelling(60),at:1,result:null}];beat=1;");
    bridge.packet = quietPianoPacket(3, 0.00035);
    app.run('analyze(300)');
    assert.equal(app.run('correct'), 1);
    bridge.packet = quietPianoPacket(4, 0.001);
    app.run('analyze(420)');
    assert.equal(app.run('correct'), 2);
    app.run('closeMic()');
});

test('both hand rows score their microphone notes in order without restarting audio', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    const stops = bridge.stops;
    app.run("setPracticeHand('both')");
    app.element('mode').value = 'wait';
    app.run(
        "queue=[{m:60,clef:'treble',spell:spelling(60),at:1,result:null},{m:48,clef:'bass',spell:spelling(48),at:2,result:null}];beat=1;lastTime=100;"
    );
    bridge.packet = quietPianoPacket(1, 0.001, 60);
    app.run('analyze(200)');
    bridge.packet = quietPianoPacket(2, 0.001, 60);
    app.run('analyze(240)');
    assert.equal(app.run('correct'), 1);
    assert.match(app.element('hintText').textContent, /Left: C2/);
    app.run('beat=2;');
    bridge.packet = quietPianoPacket(3, 0.001, 48);
    app.run('analyze(1100)');
    bridge.packet = quietPianoPacket(4, 0.001, 48);
    app.run('analyze(1140)');
    assert.equal(app.run('correct'), 2);
    assert.equal(app.run('wrong + missed'), 0);
    assert.equal(bridge.stops, stops);
    assert.equal(app.run('mic'), true);
    app.run('closeMic()');
});

test('a held microphone C growing louder is not another press on an upcoming D', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    app.run(`beat=4;lastTime=200;nextBeat=100;
        queue=[{m:60,clef:'treble',spell:spelling(60),at:4,result:null},
               {m:62,clef:'treble',spell:spelling(62),at:4.5,result:null}];`);
    for (const [sequence, time, amplitude] of [
        [1, 200, 0.001],
        [2, 240, 0.001],
        [3, 360, 0.002],
        [4, 400, 0.002]
    ]) {
        bridge.packet = quietPianoPacket(sequence, amplitude);
        app.run(`advanceTo(${time});analyze(${time});`);
    }
    assert.equal(app.run('correct'), 1);
    assert.equal(app.run('wrong+missed'), 0);
    assert.equal(app.run('queue[1].result'), null);
    bridge.packet = quietPianoPacket(5, 0.002, 62);
    app.run('advanceTo(440);analyze(440);');
    bridge.packet = quietPianoPacket(6, 0.002, 62);
    app.run('advanceTo(480);analyze(480);');
    assert.equal(app.run('correct'), 2);
    assert.equal(app.run('wrong+missed'), 0);
    app.run('closeMic()');
});

test('expired early input and wrong pitches are rejected once and cannot turn into later green notes', () => {
    const app = loadGame();
    const input = app.run('new PianoMicrophoneInput()');
    const tone = Float32Array.from(
        { length: 4096 },
        (_, i) => 0.001 * Math.sin((2 * Math.PI * 261.625565 * i) / 48000)
    );
    let correct = 0,
        wrong = 0;
    for (let time = 100; time <= 900; time += 40) {
        input.analyze(
            tone,
            48000,
            0.00006,
            time,
            () => {
                if (time < 500) return false;
                correct++;
                return true;
            },
            () => wrong++
        );
    }
    assert.equal(correct, 0, 'A held early note cannot wait indefinitely for a future target');
    assert.equal(wrong, 1);
    input.reset();
    correct = wrong = 0;
    const wrongTone = Float32Array.from(
        { length: 4096 },
        (_, i) => 0.001 * Math.sin((2 * Math.PI * 293.664768 * i) / 48000)
    );
    for (let time = 100; time <= 900; time += 40) {
        input.analyze(
            wrongTone,
            48000,
            0.00006,
            time,
            (midi) => {
                if (midi !== 60) return false;
                correct++;
                return true;
            },
            (midi) => {
                assert.equal(midi, 62);
                wrong++;
            }
        );
    }
    assert.equal(correct, 0);
    assert.equal(wrong, 1);
});

test('two-frame microphone confirmation preserves a correct first detection at the late edge', () => {
    const app = loadGame();
    for (const modern of [false, true]) {
        if (modern) {
            const model = app.run("new ModernSession({input:'microphone'})");
            model.queue = [{ m: 60, clef: 'treble', at: 4, result: null }];
            model.nextBeat = 100;
            model.lastTime = 100;
            model.beat = 4 + model.lateWindow + model.delay + (model.tempo / 60000) * 15;
            assert.equal(
                model.press(60, 100, 'microphone', { scoreErrors: false, heardAt: 60 }).kind,
                'correct'
            );
            assert.equal(model.score.missed + model.score.wrong, 0);
        } else {
            app.run(`game=true;mic=true;lastTime=100;nextBeat=100;
                queue=[{m:60,clef:'treble',spell:spelling(60),at:4,result:null}];
                beat=4+windowBeats()+inputDelayBeats()+bpm()/60000*15;
                play(60,100,'mic',{scoreErrors:false,heardAt:60});`);
            assert.equal(app.run('correct'), 1);
            assert.equal(app.run('wrong+missed'), 0);
        }
    }
});

test('quiet short notes with real attacks, releases, overlapping tails and PCM quantization score in both modes at every recording rate', async () => {
    for (const modern of [false, true]) {
        for (const rate of [16000, 22050, 32000, 44100, 48000]) {
            const bridge = fakeBridge();
            const app = loadGame(bridge);
            app.run(
                "setPracticeTempo(125);$('density').value='2';let randomIndex=0;Math.random=()=>[0,.3,.6,.9,.2,.8,.4,.7,.1,.99][randomIndex++%10];"
            );
            let notes;
            if (modern) {
                notes = app.run(
                    'new ModernSession({tempo:125,density:2}).queue.slice(0,10).map(n=>({m:n.m,time:n.at*60/125}))'
                );
                app.run('randomIndex=0;');
                app.element('bpm').value = '125';
                app.element('density').value = '2';
                await app.run('ModernPractice.start()');
            } else {
                notes = [60, 62, 64, 65, 67, 60, 62, 64, 65, 67].map((m, i) => ({
                    m,
                    time: 0.72 + i * 0.24
                }));
                await app.run('startMic()');
                app.context.streamNotes = notes;
                app.run(
                    "queue=streamNotes.map(n=>({m:n.m,clef:'treble',spell:spelling(n.m),at:n.time*125/60,result:null}));nextBeat=100;"
                );
            }
            assert.ok(new Set(notes.map((n) => n.m)).size >= 4);
            const recording = keyboardRecording(notes, { rate });
            for (let time = 100; time <= 3380; time += 20) {
                bridge.packet = recording.packet(time, (time - 100) / 1000);
                app.frame(time);
            }
            const score = modern
                ? ['modernCorrect', 'modernWrong', 'modernMissed'].map((id) =>
                      Number(app.element(id).textContent)
                  )
                : app.run('[correct,wrong,missed]');
            assert.deepEqual(
                Array.from(score),
                [10, 0, 0],
                `${modern ? 'Modern' : 'Traditional'} at ${rate} Hz`
            );
            app.run(modern ? 'ModernPractice.stop()' : 'closeMic()');
        }
    }
});

test('quiet repeated attacks and strong keyboard overtones retain the exact fundamental in streaming audio', () => {
    const app = loadGame();
    for (const rate of [16000, 22050, 32000, 44100, 48000]) {
        for (const harmonic of [0.35, 3]) {
            const notes = [60, 60, 62, 62, 64, 64, 65, 65, 67, 67].map((m, i) => ({
                m,
                time: 0.3 + i * 0.4
            }));
            const recording = keyboardRecording(notes, {
                rate,
                amplitude: 0.0001,
                harmonic,
                length: 4.5
            });
            const tracker = app.run('new PianoNoteTracker()');
            const events = [];
            for (let time = 100; time <= 4500; time += 40) {
                app.context.streamFrame = recording.samples(time / 1000);
                const pitch = app.run(
                    `detectPitch(streamFrame,${rate},microphoneThreshold('high'))`
                );
                const midi = tracker.accept(pitch, 0.00006, time);
                if (midi !== null) events.push(midi);
            }
            assert.deepEqual(
                events,
                notes.map((n) => n.m),
                `${rate} Hz, second harmonic ${harmonic}`
            );
        }
    }
});

test('sustained notes keep their identity as different overtones outlast the fundamental', () => {
    const app = loadGame();
    for (const rate of [16000, 22050, 32000, 44100, 48000]) {
        for (const midi of [48, 60, 67]) {
            for (const partial of [2, 3, 4]) {
                const recording = keyboardRecording(
                    [{ m: midi, time: 0.3, duration: 3.2, partials: heldPartials(partial) }],
                    { rate, amplitude: 0.006, length: 3.8 }
                );
                const tracker = app.run('new PianoNoteTracker()');
                const events = [];
                for (let time = 100; time <= 3780; time += 40) {
                    app.context.streamFrame = recording.samples(time / 1000);
                    const pitch = app.run(
                        `detectPitch(streamFrame,${rate},microphoneThreshold('high'))`
                    );
                    const detected = tracker.accept(pitch, 0.00006, time);
                    if (detected !== null) events.push(detected);
                }
                assert.deepEqual(
                    events,
                    [midi],
                    `${rate} Hz, MIDI ${midi}, sustained partial ${partial}`
                );
            }
        }
    }
});

test('brief uncertain pitch does not release a held key, while actual silence permits a new octave', () => {
    const app = loadGame();
    const tracker = app.run('new PianoNoteTracker()');
    const result = (m, rms = 0.003) => ({
        frequency: m === null ? null : 440 * 2 ** ((m - 69) / 12),
        rms,
        confidence: m === null ? 0 : 0.99
    });
    assert.equal(tracker.accept(result(60), 0.00006, 100), null);
    assert.equal(tracker.accept(result(60), 0.00006, 140), 60);
    for (const time of [200, 240, 280]) tracker.accept(result(null, 0.001), 0.00006, time);
    for (const time of [320, 360, 400])
        assert.equal(tracker.accept(result(72, 0.0007), 0.00006, time), null);
    for (const time of [440, 480]) tracker.accept(result(null, 0), 0.00006, time);
    assert.equal(tracker.accept(result(72), 0.00006, 520), null);
    assert.equal(tracker.accept(result(72), 0.00006, 560), 72);
});

test('a quieter new key is recognized after a louder key, including genuine harmonic intervals', () => {
    const app = loadGame();
    for (const rate of [16000, 22050, 32000, 44100, 48000]) {
        for (const [first, second] of [
            [48, 60],
            [48, 55],
            [60, 65],
            [60, 64],
            [67, 72]
        ]) {
            const recording = keyboardRecording(
                [
                    { m: first, time: 0.3, duration: 0.8, amplitude: 0.006 },
                    { m: second, time: 1.1, duration: 0.5, amplitude: 0.0018 }
                ],
                { rate, length: 1.9 }
            );
            const tracker = app.run('new PianoNoteTracker()'),
                events = [];
            for (let time = 100; time <= 1860; time += 40) {
                app.context.streamFrame = recording.samples(time / 1000);
                const pitch = app.run(
                    `detectPitch(streamFrame,${rate},microphoneThreshold('high'))`
                );
                const midi = tracker.accept(pitch, 0.00006, time);
                if (midi !== null) events.push(midi);
            }
            assert.deepEqual(events, [first, second], `${rate} Hz, ${first} to quieter ${second}`);
        }
    }
});

test('very high sensitivity supports weaker notes while retaining a silence floor', () => {
    const app = loadGame();
    app.context.input = Float32Array.from(
        { length: 4096 },
        (_, i) => 0.000018 * Math.sin((2 * Math.PI * 261.625565 * i) / 48000)
    );
    assert.equal(app.run("detectPitch(input,48000,microphoneThreshold('high')).frequency"), null);
    const result = app.run("detectPitch(input,48000,microphoneThreshold('max'))");
    assert.ok(Math.abs(result.frequency - 261.625565) < 1);
    app.context.input = new Float32Array(4096);
    assert.equal(app.run("detectPitch(input,48000,microphoneThreshold('max')).frequency"), null);
    app.context.input.fill(0.2);
    assert.equal(app.run("detectPitch(input,48000,microphoneThreshold('max')).frequency"), null);
});

test('sensitivity does not treat random background hiss as a piano note', () => {
    const app = loadGame();
    for (const rate of [16000, 44100, 48000]) {
        for (const seed of [1, 17, 137, 997]) {
            const noise = noiseGenerator(seed);
            app.context.input = Float32Array.from({ length: 4096 }, () => noise() * 0.001);
            assert.equal(
                app.run(`detectPitch(input,${rate},microphoneThreshold('max')).frequency`),
                null
            );
        }
    }
});

test('very high sensitivity recognizes keyboard tones close to the 16-bit input resolution', async () => {
    for (const rate of [16000, 48000]) {
        for (const midi of [48, 60, 67]) {
            const bridge = fakeBridge();
            const app = loadGame(bridge);
            await app.run('startMic()');
            app.element('mode').value = 'wait';
            app.run(`setMicrophoneSensitivity('max');
                queue=[{m:${midi},clef:'${midi < 60 ? 'bass' : 'treble'}',spell:spelling(${midi}),at:1,result:null}];beat=1;lastTime=100;`);
            bridge.packet = quietPianoPacket(1, 0.000045, midi, rate);
            app.run('analyze(200)');
            bridge.packet = quietPianoPacket(2, 0.000045, midi, rate);
            app.run('analyze(240)');
            assert.equal(app.run('correct'), 1, `Very faint MIDI ${midi} at ${rate} Hz`);
            assert.equal(app.run('wrong+missed'), 0);
            app.run('closeMic()');
        }
    }
});

test('raising sensitivity while holding a note does not create another key press', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    app.element('mode').value = 'wait';
    app.run(
        "queue=[{m:60,clef:'treble',spell:spelling(60),at:1,result:null}];beat=1;lastTime=100;"
    );
    bridge.packet = quietPianoPacket(1);
    app.run('analyze(200)');
    bridge.packet = quietPianoPacket(2);
    app.run('analyze(240)');
    assert.equal(app.run('correct'), 1);
    app.run(
        "queue=[{m:60,clef:'treble',spell:spelling(60),at:1,result:null}];beat=1;setMicrophoneSensitivity('max');"
    );
    bridge.packet = quietPianoPacket(3);
    app.run('analyze(400)');
    bridge.packet = quietPianoPacket(4);
    app.run('analyze(440)');
    assert.equal(app.run('correct'), 1);
    assert.equal(app.run('wrong'), 0);
    app.run('closeMic()');
});

test('a stable note first heard just early is retried once it becomes eligible in either game', async () => {
    for (const modern of [false, true]) {
        const bridge = fakeBridge();
        const app = loadGame(bridge);
        if (modern) {
            app.run('Math.random=()=>0;');
            await app.run('ModernPractice.start()');
            for (let time = 100; time <= 1820; time += 40) app.frame(time);
        } else {
            await app.run('startMic()');
            app.run(`queue=[{m:60,clef:'treble',spell:spelling(60),at:4,result:null},
                {m:60,clef:'treble',spell:spelling(60),at:5,result:null}];
                nextBeat=100;beat=4-windowBeats()+inputDelayBeats()-.125;`);
            app.frame(100);
        }
        const begin = modern ? 1860 : 140;
        for (const [index, time] of [begin, begin + 40].entries()) {
            bridge.packet = quietPianoPacket(index + 1, 0.00012);
            app.frame(time);
        }
        const score = () =>
            modern ? Number(app.element('modernCorrect').textContent) : app.run('correct');
        const wrong = () =>
            modern ? Number(app.element('modernWrong').textContent) : app.run('wrong');
        assert.equal(score(), 0, 'The first confirmed event is outside the early edge');
        assert.equal(wrong(), 0, 'A brief pending onset is not an immediate error');
        const retryEnd = begin + (modern ? 120 : 80);
        for (let time = begin + 80; time <= retryEnd; time += 40) {
            bridge.packet = quietPianoPacket(time, 0.00012);
            app.frame(time);
        }
        assert.equal(
            score(),
            1,
            `${modern ? 'Modern' : 'Traditional'} must retry when the window opens`
        );
        for (let time = retryEnd + 40; time <= begin + 2200; time += 40) {
            bridge.packet = quietPianoPacket(time, 0.00012);
            app.frame(time);
        }
        assert.equal(score(), 1, 'Holding the key cannot play the next copy of it');
        assert.equal(wrong(), 0);
        app.run(modern ? 'ModernPractice.stop()' : 'closeMic()');
    }
});

test('a held C cannot auto-play an upcoming overtone target, and a real later strike scores in both modes', async () => {
    for (const modern of [false, true]) {
        const bridge = fakeBridge(),
            app = loadGame(bridge);
        app.element('mode').value = 'wait';
        app.element('range').value = 'extended';
        app.run('let plannedNote=0;Math.random=()=>plannedNote++%2===0 ? .13 : .78;');
        if (modern) await app.run('ModernPractice.start()');
        else {
            await app.run('startMic()');
            app.run(
                "queue=[{m:60,at:3,clef:'treble',spell:spelling(60),result:null},{m:79,at:4,clef:'treble',spell:spelling(79),result:null}];nextBeat=100;"
            );
        }
        const recording = keyboardRecording(
            [
                { m: 60, time: 2.4, duration: 3.2, partials: heldPartials(3) },
                { m: 79, time: 6.6, duration: 0.25 }
            ],
            { amplitude: 0.006, length: 7.2 }
        );
        const score = () =>
            modern
                ? ['modernCorrect', 'modernWrong', 'modernMissed'].map((id) =>
                      Number(app.element(id).textContent)
                  )
                : Array.from(app.run('[correct,wrong,missed]'));
        for (let time = 100; time <= 7300; time += 20) {
            bridge.packet = recording.packet(time, (time - 100) / 1000);
            app.frame(time);
            if (time === 6400)
                assert.deepEqual(
                    score(),
                    [1, 0, 0],
                    'A held key must not play the next note through an overtone'
                );
        }
        assert.deepEqual(
            score(),
            [2, 0, 0],
            `${modern ? 'Modern' : 'Traditional'} must accept the later actual strike`
        );
        app.run(modern ? 'ModernPractice.stop()' : 'closeMic()');
    }
});

test('changing sensitivity allows the same weak native audio to be recognized', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    app.element('mode').value = 'wait';
    app.run(
        "queue=[{m:60,clef:'treble',spell:spelling(60),at:1,result:null}];beat=1;lastTime=100;"
    );
    app.run("setMicrophoneSensitivity('low')");
    bridge.packet = quietPianoPacket(1);
    app.run('analyze(200)');
    bridge.packet = quietPianoPacket(2);
    app.run('analyze(240)');
    assert.equal(app.run('correct'), 0);
    app.run("setMicrophoneSensitivity('high')");
    bridge.packet = quietPianoPacket(3);
    app.run('analyze(280)');
    bridge.packet = quietPianoPacket(4);
    app.run('analyze(320)');
    assert.equal(app.run('correct'), 1);
    app.run('closeMic()');
});
