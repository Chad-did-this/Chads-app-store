'use strict';

const ModernView = (() => {
    let layoutKey = '';
    let layoutHeight = 0;





    function noteLabels(midiNote) {
        const sharp = NAMES[midiNote % 12];
        return midiNote % 12 in naturalSteps ? [sharp] : [sharp, NAMES[(midiNote + 1) % 12] + '♭'];
    }





    function keyFontSize(key) {
        return key.black
            ? Math.min(14, Math.max(9, key.width * 0.4))
            : Math.min(16, Math.max(11, key.width * 0.35));
    }





    function labelLines(labels, x, lineHeight) {
        return labels
            .map((label, index) => {
                return `<tspan x="${x}" dy="${index ? lineHeight : 0}">${label}</tspan>`;
            })
            .join('');
    }





    function draw(session) {
        if (!session || $('modernScreen').hidden) {
            return;
        }
        const stage = $('modernStage');
        session.setViewport(stage.clientHeight || 360);
        const { height, keyboardHeight, hit } = session.fallLayout;
        const layout = modernKeyboardLayout(
            session.pitches(),
            Math.max(280, stage.clientWidth || 360)
        );
        const { width, keys } = layout;
        const keyMap = new Map(
            keys.map((key) => {
                return [key.m, key];
            })
        );
        const svg = $('modernPiano');
        svg.setAttribute('viewBox', `0 0 ${width} ${height}`);
        svg.style.width = width + 'px';
        svg.style.height = height + 'px';
        const nextLayout = [
            width,
            session.input,
            session.names,
            $('middleCLabel').value,
            ...session.pitches()
        ].join(':');
        if (nextLayout !== layoutKey) {
            let markup = `<defs><clipPath id="modernFallingClip"><rect id="modernClipRect" width="${width}" height="${height}"/></clipPath></defs>`;
            markup += `<rect id="modernBackground" width="${width}" height="${height}" fill="#15171d"/>`;
            for (const key of keys) {
                if (!key.black) {
                    markup += `<line id="modernLane${key.m}" x1="${key.x}" x2="${key.x}" y1="0" y2="${hit}" stroke="#ffffff" stroke-opacity=".065"/>`;
                }
            }
            markup += `<rect id="modernLandingArea" x="0" y="${hit - 24}" width="${width}" height="24" fill="#ffdd4a" opacity=".055"/>`;
            markup +=
                '<g id="modernFallingBars" clip-path="url(#modernFallingClip)" pointer-events="none"></g>';
            markup += `<rect id="modernKeyboardBed" x="0" y="${hit}" width="${width}" height="${keyboardHeight}" fill="#15181e"/>`;
            markup += '<g id="modernKeyboardKeys">';
            for (const key of keys) {
                const keyHeight = key.black ? keyboardHeight * 0.63 : keyboardHeight;
                const labels = session.names
                    ? key.black
                        ? noteLabels(key.m)
                        : [nameOf(key.m)]
                    : [];
                const fontSize = keyFontSize(key);
                const x = key.x + key.width / 2;
                const labelY =
                    hit + keyHeight - 9 - Math.max(0, labels.length - 1) * (fontSize + 1);
                const accessibleName = noteLabels(key.m)
                    .map((label) => {
                        return label + octaveOf(key.m);
                    })
                    .join(' or ');
                markup += `<g data-modern-key="${key.m}" role="button" tabindex="${session.input === 'touch' ? 0 : -1}" aria-label="Play ${accessibleName}">`;
                markup +=
                    `<rect id="modernKeyFace${key.m}" data-key-midi="${key.m}" x="${key.x + 0.6}" y="${hit + 1}` +
                    `" width="${key.width - 1.2}" height="${keyHeight - 2}" rx="2" stroke="#30343b" fill="${key.black ? '#15181e' : '#fffdf3'}` +
                    '"/>';
                markup +=
                    `<text id="modernKeyLabel${key.m}" x="${x}" y="${labelY}" text-anchor="middle" fill="${key.black ? '#ebedf0' : '#202329'}` +
                    `" font-family="system-ui,sans-serif" font-size="${fontSize}" font-weight="650">${labelLines(labels, x, fontSize + 1)}` +
                    '</text></g>';
            }
            markup += '</g>';
            markup +=
                `<line id="modernHitLine" data-modern-hit="true" x1="0" x2="${width}" y1="${hit}" y2="${hit}` +
                '" stroke="#ff756c" stroke-width="3" pointer-events="none"/>';
            svg.innerHTML = markup;
            layoutKey = nextLayout;
            layoutHeight = height;
        }
        if (layoutHeight !== height) {
            $('modernClipRect').setAttribute('height', height);
            $('modernBackground').setAttribute('height', height);
            $('modernLandingArea').setAttribute('y', hit - 24);
            $('modernKeyboardBed').setAttribute('y', hit);
            $('modernKeyboardBed').setAttribute('height', keyboardHeight);
            $('modernHitLine').setAttribute('y1', hit);
            $('modernHitLine').setAttribute('y2', hit);
            for (const key of keys) {
                const keyHeight = key.black ? keyboardHeight * 0.63 : keyboardHeight;
                $('modernKeyFace' + key.m).setAttribute('y', hit + 1);
                $('modernKeyFace' + key.m).setAttribute('height', keyHeight - 2);
                $('modernKeyLabel' + key.m).setAttribute(
                    'y',
                    hit + keyHeight - 9 - (key.black && session.names ? keyFontSize(key) + 1 : 0)
                );
                if (!key.black) {
                    $('modernLane' + key.m).setAttribute('y2', hit);
                }
            }
            layoutHeight = height;
        }
        let bars = '';
        for (const note of session.queue) {
            const key = keyMap.get(note.m);
            if (!key) {
                continue;
            }
            const { bottom, top, length } = session.barBounds(note);
            if (bottom < 0 || top > height) {
                continue;
            }
            const color =
                note.result === 'correct'
                    ? '#8ce6b7'
                    : note.result
                      ? '#ff827c'
                      : note.clef === 'bass'
                        ? '#6bdcff'
                        : '#ffdd4a';
            const x = key.x + key.width * 0.09;
            const barWidth = key.width * 0.82;
            const labels = session.names ? noteLabels(note.m) : [];
            const fontSize = Math.min(18, Math.max(9, barWidth * 0.45));
            const labelY =
                bottom -
                length / 2 +
                fontSize * 0.35 -
                (Math.max(0, labels.length - 1) * (fontSize + 1)) / 2;
            bars += `<g data-modern-note="${note.m}" data-note-at="${note.at}" data-hand="${note.clef}" data-result="${note.result || 'pending'}">`;
            bars +=
                `<rect x="${x}" y="${bottom - length}" width="${barWidth}" height="${length}" rx="${Math.min(8, barWidth / 4)}` +
                `" fill="${color}" stroke="#fff" stroke-opacity=".3"/>`;
            bars +=
                `<text x="${key.x + key.width / 2}" y="${labelY}" text-anchor="middle" fill="#252313"` +
                ` font-family="system-ui,sans-serif" font-weight="750" font-size="${fontSize}">${labelLines(labels, key.x + key.width / 2, fontSize + 1)}` +
                '</text></g>';
        }
        $('modernFallingBars').innerHTML = bars;
    }





    function reset() {
        layoutKey = '';
        layoutHeight = 0;
    }
    return {
        draw,
        reset
    };
})();
