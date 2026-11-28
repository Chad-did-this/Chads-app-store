'use strict';

const ModernPractice = (() => {
    const microphone = new NativeMicrophone();
    const pianoInput = new PianoMicrophoneInput();
    let session = null;
    let options = null;
    let generation = 0;
    let listening = false;
    let startingInput = false;
    let animation = null;
    let lastAnalysis = 0;
    let flash = null;
    let layoutKey = '';
    let layoutHeight = 0;

    function text(id, value) {
        const element = $(id);
        if (element.textContent !== String(value)) element.textContent = String(value);
    }

    function feedback(message, kind = '') {
        text('modernFeedback', message);
        $('modernFeedback').className = 'modern-feedback '+kind;
    }

    function stopInput() {
        generation++;
        if (listening || startingInput) microphone.stop();
        listening = false;
        startingInput = false;
        pianoInput.reset();
        lastAnalysis = 0;
        $('modernLevel').style.width = '0%';
    }

    function sync() {
        if (!session) return;
        $('modernBpm').value = String(session.tempo);
        text('modernBpmOut', session.tempo+' BPM');
        $('modernHands').value = session.hand;
        $('modernDensity').value = String(session.density);
        $('modernInput').value = session.input;
        $('modernPausePanel').hidden = !session.paused;
        $('modernResume').hidden = startingInput;
        $('modernPause').disabled = startingInput;
        text('modernPause', session.paused ? 'Resume' : 'Pause');
        text('modernPauseTitle', startingInput ? 'Starting microphone…' : 'Paused');
        $('modernMicControls').style.visibility = session.input === 'touch' ? 'hidden' : 'visible';
        text('modernInstruction', session.mode === 'wait' ? 'Notes stop at the red line until you play correctly.' : 'Play while the red line touches the matching note.');
        text('modernToggleNames', session.names ? 'Names: On' : 'Show names');
        $('modernToggleNames').setAttribute('aria-pressed', String(session.names));
        text('modernLegend', session.hand === 'both' ? 'Yellow: right hand · Blue: left hand' : 'Endless practice');
        for (const [key,value] of Object.entries(session.score)) {
            text('modern'+key[0].toUpperCase()+key.slice(1), value);
        }
    }

    function draw(time = performance.now()) {
        if (!session || $('modernScreen').hidden) return;
        sync();
        const stage = $('modernStage');
        session.setViewport(stage.clientHeight || 360);
        const {height,keyboardHeight,hit} = session.fallLayout;
        const layout = modernKeyboardLayout(session.pitches(), Math.max(280, stage.clientWidth || 360));
        const {width, keys} = layout;
        const keyMap = new Map(keys.map(key => [key.m,key]));
        const svg = $('modernPiano');
        svg.setAttribute('viewBox', `0 0 ${width} ${height}`);
        svg.style.width = width+'px';
        svg.style.height = height+'px';
        const nextLayout = [width,session.input,session.names,$('middleCLabel').value,...session.pitches()].join(':');
        if (nextLayout !== layoutKey) {
            let markup = `<defs><clipPath id="modernFallingClip"><rect id="modernClipRect" width="${width}" height="${height}"/></clipPath></defs>`;
            markup += `<rect id="modernBackground" width="${width}" height="${height}" fill="#15171d"/>`;
            for (const key of keys) {
                if (!key.black) markup += `<line id="modernLane${key.m}" x1="${key.x}" x2="${key.x}" y1="0" y2="${hit}" stroke="#ffffff" stroke-opacity=".065"/>`;
            }
            markup += `<rect id="modernLandingArea" x="0" y="${hit-24}" width="${width}" height="24" fill="#ffdd4a" opacity=".055"/>`;
            markup += '<g id="modernFallingBars" clip-path="url(#modernFallingClip)" pointer-events="none"></g>';
            markup += `<rect id="modernKeyboardBed" x="0" y="${hit}" width="${width}" height="${keyboardHeight}" fill="#15181e"/>`;
            for (const key of keys) {
                const keyHeight = key.black ? keyboardHeight*.63 : keyboardHeight;
                markup += `<g data-modern-key="${key.m}" role="button" tabindex="${session.input === 'touch' ? 0 : -1}" aria-label="Play ${nameOf(key.m)}">`;
                markup += `<rect id="modernKeyFace${key.m}" data-key-midi="${key.m}" x="${key.x+.6}" y="${hit+1}" width="${key.width-1.2}" height="${keyHeight-2}" rx="2" stroke="#30343b"/>`;
                markup += `<text id="modernKeyLabel${key.m}" x="${key.x+key.width/2}" y="${hit+keyHeight-9}" text-anchor="middle" font-family="system-ui,sans-serif" font-size="${key.black ? Math.min(14,Math.max(9,key.width*.4)) : Math.min(16,Math.max(11,key.width*.35))}" font-weight="650">${session.names ? (key.black ? NAMES[key.m%12] : nameOf(key.m)) : ''}</text></g>`;
            }
            markup += `<line id="modernHitLine" data-modern-hit="true" x1="0" x2="${width}" y1="${hit}" y2="${hit}" stroke="#ff756c" stroke-width="3" pointer-events="none"/>`;
            svg.innerHTML = markup;
            layoutKey = nextLayout;
            layoutHeight = height;
        }
        if (layoutHeight !== height) {
            $('modernClipRect').setAttribute('height',height);
            $('modernBackground').setAttribute('height',height);
            $('modernLandingArea').setAttribute('y',hit-24);
            $('modernKeyboardBed').setAttribute('y',hit);
            $('modernKeyboardBed').setAttribute('height',keyboardHeight);
            $('modernHitLine').setAttribute('y1',hit);
            $('modernHitLine').setAttribute('y2',hit);
            for (const key of keys) {
                const keyHeight=key.black ? keyboardHeight*.63 : keyboardHeight;
                $('modernKeyFace'+key.m).setAttribute('y',hit+1);
                $('modernKeyFace'+key.m).setAttribute('height',keyHeight-2);
                $('modernKeyLabel'+key.m).setAttribute('y',hit+keyHeight-9);
                if (!key.black) $('modernLane'+key.m).setAttribute('y2',hit);
            }
            layoutHeight = height;
        }
        let bars = '';
        for (const note of session.queue) {
            const key = keyMap.get(note.m);
            if (!key) continue;
            const {bottom,top,length} = session.barBounds(note);
            if (bottom < 0 || top > height) continue;
            const color = note.result === 'correct' ? '#8ce6b7' : note.result ? '#ff827c'
                : note.clef === 'bass' ? '#6bdcff' : '#ffdd4a';
            const x = key.x+key.width*.09;
            const barWidth = key.width*.82;
            bars += `<g data-modern-note="${note.m}" data-note-at="${note.at}" data-hand="${note.clef}" data-result="${note.result || 'pending'}">`;
            bars += `<rect x="${x}" y="${bottom-length}" width="${barWidth}" height="${length}" rx="${Math.min(8,barWidth/4)}" fill="${color}" stroke="#fff" stroke-opacity=".3"/>`;
            bars += `<text x="${key.x+key.width/2}" y="${bottom-length/2+5}" text-anchor="middle" fill="#252313" font-family="system-ui,sans-serif" font-weight="750" font-size="${Math.min(18,Math.max(10,barWidth*.45))}">${session.names ? NAMES[note.m%12] : ''}</text></g>`;
        }
        $('modernFallingBars').innerHTML = bars;
        for (const key of keys) {
            const cue = session.queue.find(note => note.result === null && note.m === key.m && session.lineTouches(note));
            const recentlyPlayed = flash && flash.m === key.m && time < flash.until;
            const atLine = Boolean(cue);
            const activeColor = recentlyPlayed ? (flash.kind === 'correct' ? '#8ce6b7' : '#ff827c')
                : atLine ? (cue.clef === 'bass' ? '#6bdcff' : '#ffdd4a') : null;
            const fill = activeColor || (key.black ? '#15181e' : '#fffdf3');
            const ink = key.black && !activeColor ? '#ebedf0' : '#202329';
            $('modernKeyFace'+key.m).setAttribute('fill', fill);
            $('modernKeyLabel'+key.m).setAttribute('fill', ink);
        }
    }

    function press(midi, time = performance.now(), source = 'touch', options = {}) {
        if (!session) return false;
        session.setViewport($('modernStage').clientHeight || 360);
        const result = session.press(midi, time, source, options);
        if (!result || (result.kind !== 'correct' && options.scoreErrors === false)) return false;
        const message = result.kind === 'correct' ? 'Correct' : result.kind === 'timing' ? 'Too early or late' : 'Wrong key';
        feedback(message+' · '+nameOf(midi), result.kind === 'correct' ? 'good' : 'bad');
        flash = {m:midi, kind:result.kind, until:time+220};
        draw(time);
        return result.kind === 'correct';
    }

    function analyze(time) {
        if (!listening || !session || session.paused || time-lastAnalysis < 26) return;
        lastAnalysis = time;
        let frame;
        try {
            frame = microphone.read(time);
        } catch (error) {
            pause();
            text('modernStatus', error.message);
            return;
        }
        if (!frame) return;
        const minimum = microphoneThreshold($('modernSensitivity').value);
        const input = pianoInput.analyze(frame.samples, frame.sampleRate, minimum, time,
            (m,now,at) => press(m,now,'microphone',{scoreErrors:false,heardAt:at}),
            (m,now,at) => press(m,now,'microphone',{allowHit:false,heardAt:at}));
        if (!input) return;
        $('modernLevel').style.width = microphoneLevel(input.pitch.rms, minimum)+'%';
        if (input.midi !== null) {
            text('modernStatus', 'Heard '+nameOf(input.midi));
        } else if (!input.clear && pianoInput.tracker.quietFrames >= 2) {
            text('modernStatus', input.pitch.rms < minimum ? 'Listening · quiet input' : 'Listening for a clear note');
        }
    }

    function tick(time) {
        if (!session) return;
        session.setViewport($('modernStage').clientHeight || 360);
        const missed = session.advance(time);
        if (missed.length) feedback('Missed · '+nameOf(missed[missed.length-1].m), 'bad');
        analyze(time);
        draw(time);
        animation = requestAnimationFrame(tick);
    }

    async function resume() {
        if (!session || startingInput) return;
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
            const ready = await microphone.start(() => current === generation && session !== null);
            if (!ready || current !== generation || !session) return;
            listening = true;
            startingInput = false;
            session.paused = false;
            session.lastTime = null;
            feedback('Get ready…');
            text('modernStatus', 'Microphone listening · play your keyboard');
        } catch (error) {
            if (current !== generation || !session) return;
            stopInput();
            session.paused = true;
            text('modernStatus', error.message);
            feedback('Microphone unavailable · retry or use touch keys', 'bad');
        }
        draw();
    }

    function pause() {
        if (!session) return;
        session.paused = true;
        session.lastTime = null;
        stopInput();
        text('modernStatus', 'Paused · tap Resume to keep practicing');
        draw();
    }

    function background() {
        if (session) pause();
    }

    function stop() {
        stopInput();
        session = null;
        if (animation != null) cancelAnimationFrame(animation);
        animation = null;
        flash = null;
        layoutKey = '';
        $('modernScreen').hidden = true;
    }

    async function start(input = 'microphone') {
        stop();
        closeMic();
        options = {
            tempo:bpm(), hand, density:Number($('density').value),
            range:$('range').value, accidentals:$('acc').value, input,
            mode:$('mode').value, names:$('hintToggle').checked
        };
        session = new ModernSession(options);
        session.paused = true;
        $('modernSensitivity').value = $('micSensitivity').value;
        showScreen('modernScreen');
        $('modernScreen').hidden = false;
        feedback('Get ready…');
        draw();
        animation = requestAnimationFrame(tick);
        await resume();
    }

    function restart(preserveScore = false) {
        if (!session) return;
        const score = session.score;
        const paused = session.paused;
        options.tempo = session.tempo;
        options.hand = session.hand;
        options.density = session.density;
        options.input = session.input;
        options.range = session.range;
        options.accidentals = session.accidentals;
        options.mode = session.mode;
        options.names = session.names;
        session = new ModernSession(options);
        session.paused = paused;
        if (preserveScore) session.score = score;
        pianoInput.reset();
        flash = null;
        feedback('Get ready…');
        draw();
    }

    function getSettings() {
        if (!session) return null;
        return {hand:session.hand, range:session.range, accidentals:session.accidentals};
    }

    function openSettings() {
        if (!session || startingInput) return;
        pause();
        $('modernSettingsHand').value = session.hand;
        $('modernSettingsTempo').value = String(session.tempo);
        text('modernSettingsTempoOut', session.tempo+' BPM');
        $('modernSettingsDensity').value = String(session.density);
        $('modernSettingsMode').value = session.mode;
        $('modernSettingsRange').value = session.range;
        $('modernSettingsAcc').value = session.accidentals;
        $('modernSettingsMiddleC').value = $('middleCLabel').value;
        $('modernSettingsNames').checked = session.names;
        $('modernSettingsSensitivity').value = $('modernSensitivity').value;
        $('modernSettingsInput').value = session.input;
        showScreen('modernSettings');
    }

    function applySettings(useTouch = false) {
        if (!session) return;
        const next = {
            hand:$('modernSettingsHand').value, density:Number($('modernSettingsDensity').value),
            mode:$('modernSettingsMode').value, range:$('modernSettingsRange').value,
            accidentals:$('modernSettingsAcc').value
        };
        const rebuild = Object.keys(next).some(key => next[key] !== session[key]);
        Object.assign(session, next);
        session.names = $('modernSettingsNames').checked;
        session.input = useTouch ? 'touch' : $('modernSettingsInput').value;
        session.setTempo($('modernSettingsTempo').value, performance.now());
        $('modernSensitivity').value = $('modernSettingsSensitivity').value;
        const middle = $('modernSettingsMiddleC').value;
        if (middle !== $('middleCLabel').value) {
            $('middleCLabel').value = middle;
            $('middleCLabel').onchange();
        }
        showScreen('modernScreen');
        if (rebuild) restart(true);
        else draw();
        if (useTouch) return resume();
    }

    $('modernOpenSettings').onclick = openSettings;
    $('modernSettingsBack').onclick = () => applySettings();
    $('modernSettingsDemo').onclick = () => applySettings(true);
    $('modernSettingsTempo').oninput = () => text('modernSettingsTempoOut', $('modernSettingsTempo').value+' BPM');
    $('modernToggleNames').onclick = () => {
        if (!session) return;
        session.names = !session.names;
        draw();
    };
    $('modernNoteGuide').onclick = () => {
        if (!session || startingInput) return;
        pause();
        NoteStudy.openGuide('modernScreen');
    };
    $('modernQuit').onclick = () => {
        stop();
        showScreen('home');
    };

    $('modernPause').onclick = () => session && (session.paused ? resume() : pause());
    $('modernResume').onclick = resume;
    $('modernRestart').onclick = () => restart();
    $('modernTouch').onclick = () => {
        if (!session) return;
        stopInput();
        session.input = 'touch';
        resume();
    };
    $('modernInput').onchange = () => {
        if (!session) return;
        stopInput();
        session.input = $('modernInput').value;
        resume();
    };
    $('modernBpm').oninput = () => {
        if (!session) return;
        session.setTempo($('modernBpm').value, performance.now());
        draw();
    };
    $('modernHands').onchange = () => {
        if (!session) return;
        session.hand = $('modernHands').value;
        restart(true);
    };
    $('modernDensity').onchange = () => {
        if (!session) return;
        session.density = Number($('modernDensity').value);
        restart(true);
    };
    function touchKey(event) {
        if (!session || session.input !== 'touch') return;
        const key = event.target.closest('[data-modern-key]');
        if (key) press(Number(key.dataset.modernKey));
    }
    $('modernPiano').onpointerdown = touchKey;
    $('modernPiano').onclick = event => {
        if (event.detail === 0) touchKey(event);
    };
    $('modernPiano').onkeydown = event => {
        if (event.repeat || (event.key !== 'Enter' && event.key !== ' ')) return;
        if (!session || session.input !== 'touch') return;
        const key = event.target.closest('[data-modern-key]');
        if (!key) return;
        event.preventDefault();
        press(Number(key.dataset.modernKey));
    };
    window.addEventListener('resize', () => draw());
    document.addEventListener('visibilitychange', () => { if (document.hidden) background(); });
    window.addEventListener('pagehide', background);

    return {start, stop, pause, resume, background, getSettings};
})();
