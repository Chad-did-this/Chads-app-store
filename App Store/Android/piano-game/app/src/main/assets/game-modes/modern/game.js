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
        $('modernMicControls').style.visibility = session.input === 'touch' ? 'hidden' : 'visible';
        text('modernInstruction', session.mode === 'wait' ? 'Notes stop at the red line until you play correctly.' : 'Play while the red line touches the matching note.');
        text('modernLegend', session.song ? session.song.song.title : session.hand === 'both' ? 'Yellow: right hand · Blue: left hand' : 'Endless practice');
        for (const [key,value] of Object.entries(session.score)) {
            text('modern'+key[0].toUpperCase()+key.slice(1), value);
        }
    }

    function noteLabels(midi) {
        const sharp = NAMES[midi%12];
        return midi%12 in naturalSteps ? [sharp] : [sharp,NAMES[(midi+1)%12]+'♭'];
    }

    function keyFontSize(key) {
        return key.black ? Math.min(14,Math.max(9,key.width*.4)) : Math.min(16,Math.max(11,key.width*.35));
    }

    function labelLines(labels, x, lineHeight) {
        return labels.map((label,index) => `<tspan x="${x}" dy="${index ? lineHeight : 0}">${label}</tspan>`).join('');
    }

    function draw() {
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
            markup += '<g id="modernKeyboardKeys">';
            for (const key of keys) {
                const keyHeight = key.black ? keyboardHeight*.63 : keyboardHeight;
                const labels = session.names ? (key.black ? noteLabels(key.m) : [nameOf(key.m)]) : [];
                const fontSize = keyFontSize(key), x = key.x+key.width/2;
                const labelY = hit+keyHeight-9-Math.max(0,labels.length-1)*(fontSize+1);
                const accessibleName = noteLabels(key.m).map(label => label+octaveOf(key.m)).join(' or ');
                markup += `<g data-modern-key="${key.m}" role="button" tabindex="${session.input === 'touch' ? 0 : -1}" aria-label="Play ${accessibleName}">`;
                markup += `<rect id="modernKeyFace${key.m}" data-key-midi="${key.m}" x="${key.x+.6}" y="${hit+1}" width="${key.width-1.2}" height="${keyHeight-2}" rx="2" stroke="#30343b" fill="${key.black ? '#15181e' : '#fffdf3'}"/>`;
                markup += `<text id="modernKeyLabel${key.m}" x="${x}" y="${labelY}" text-anchor="middle" fill="${key.black ? '#ebedf0' : '#202329'}" font-family="system-ui,sans-serif" font-size="${fontSize}" font-weight="650">${labelLines(labels,x,fontSize+1)}</text></g>`;
            }
            markup += '</g>';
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
                $('modernKeyLabel'+key.m).setAttribute('y',hit+keyHeight-9-(key.black && session.names ? keyFontSize(key)+1 : 0));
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
            const labels = session.names ? noteLabels(note.m) : [];
            const fontSize = Math.min(18,Math.max(9,barWidth*.45));
            const labelY = bottom-length/2+fontSize*.35-Math.max(0,labels.length-1)*(fontSize+1)/2;
            bars += `<g data-modern-note="${note.m}" data-note-at="${note.at}" data-hand="${note.clef}" data-result="${note.result || 'pending'}">`;
            bars += `<rect x="${x}" y="${bottom-length}" width="${barWidth}" height="${length}" rx="${Math.min(8,barWidth/4)}" fill="${color}" stroke="#fff" stroke-opacity=".3"/>`;
            bars += `<text x="${key.x+key.width/2}" y="${labelY}" text-anchor="middle" fill="#252313" font-family="system-ui,sans-serif" font-weight="750" font-size="${fontSize}">${labelLines(labels,key.x+key.width/2,fontSize+1)}</text></g>`;
        }
        $('modernFallingBars').innerHTML = bars;
    }

    function press(midi, time = performance.now(), source = 'touch', options = {}) {
        if (!session) return false;
        session.setViewport($('modernStage').clientHeight || 360);
        const result = session.press(midi, time, source, options);
        if (!result) return false;
        if (result.kind === 'rewind') {retryFeedback();draw();return true;}
        if (result.kind !== 'correct' && options.scoreErrors === false) return false;
        const message = result.kind === 'correct' ? 'Correct' : result.reason === 'early' ? 'Too early' : result.reason === 'late' ? 'Too late' : result.kind === 'timing' ? 'Too early or late' : 'Wrong key';
        feedback(message+' · '+nameOf(midi), result.kind === 'correct' ? 'good' : 'bad');
        draw();
        return result.kind === 'correct';
    }

    function analyze(time) {
        if (!listening || !session || session.paused || time-lastAnalysis < 26) return;
        lastAnalysis = time;
        let frame;
        try {
            frame = microphone.read(time);
        } catch (error) {
            goHome('Microphone: '+error.message);
            return;
        }
        if (!frame) return;
        const minimum = microphoneThreshold($('micSensitivity').value);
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
        if (missed.length) {
            if (session.retry) {pianoInput.pending = null;retryFeedback();}
            else feedback('Missed · '+nameOf(missed[missed.length-1].m), 'bad');
        }
        analyze(time);
        if (!session) return;
        if (session.finished) {
            session.paused = true;
            stopInput();
            feedback('Song complete','good');
        }
        draw();
        if (session.finished) {animation = null;return;}
        animation = requestAnimationFrame(tick);
    }

    function retryFeedback() {
        if (!session?.lastRetry) return;
        pianoInput.pending = null;
        feedback('Missed '+nameOf(session.lastRetry.m)+' · replaying last 5 seconds','bad');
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
            goHome('Microphone: '+error.message+' Change input in Settings to use touch keys.');
        }
        draw();
    }

    function background() {
        if (session) goHome('Practice stopped. Tap Play to start again.');
    }

    function goHome(message = '') {
        stop();
        showScreen('home');
        text('homeStatus', message);
    }

    function stop() {
        stopInput();
        session = null;
        if (animation != null) cancelAnimationFrame(animation);
        animation = null;
        layoutKey = '';
        $('modernScreen').hidden = true;
    }

    async function start(input = $('practiceInput').value) {
        stop();
        closeMic();
        game = false;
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
        if (!session) return null;
        return {hand:session.hand, range:session.range, accidentals:session.accidentals};
    }

    $('modernHome').onclick = () => goHome();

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

    return {start, stop, background, getSettings};
})();
