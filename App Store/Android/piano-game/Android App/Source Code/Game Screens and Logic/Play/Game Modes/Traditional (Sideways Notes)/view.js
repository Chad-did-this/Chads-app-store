'use strict';





const lookahead = () => {
    return Math.max(3.8, Math.min(7, ($('paper').clientWidth - 125) / 55));
};





function status(statusText) {
    setTextIfChanged('status', statusText);
    if (!$('home').hidden) {
        setTextIfChanged('homeStatus', statusText);
    }
}





function feedback(feedbackText, kind = '') {
    setTextIfChanged('feedback', feedbackText);
    const className = 'feedback ' + kind;
    if ($('feedback').className !== className) {
        $('feedback').className = className;
    }
}





function stats() {
    for (const [id, count] of Object.entries({
        correct,
        wrong,
        missed,
        streak
    })) {
        setTextIfChanged(id, count);
    }
}





function updateHint() {
    const nextNote = active();
    $('hintText').hidden = !hinting;
    const hintLabel =
        hinting && nextNote
            ? (hand === 'both'
                  ? nextNote.clef === 'treble'
                      ? 'Right: '
                      : 'Left: '
                  : 'Next note: ') + nextNote.spell.label
            : '';
    setTextIfChanged('hintText', hintLabel);
}





function drawPracticeRow(clef, svgId, paperId, labelId, instructionId) {
    const svg = $(svgId);
    const width = Math.max(300, $(paperId).clientWidth || 340);
    const leftBoundary = 8;
    const hitLineX = Math.max(135, width * 0.28);
    const rightBoundary = width - 12;
    const staffLineGap = 14;
    const clefScale = 0.056;
    const noteSpacing = (rightBoundary - hitLineX) / lookahead();
    const hitZoneHalfWidth = (windowBeats() / step()) * noteSpacing;
    const zoneStart = hitLineX - (inputDelayBeats() / step()) * noteSpacing - hitZoneHalfWidth;
    const clipLeft = Math.max(leftBoundary, zoneStart - 16);
    const bottomStaffStep = spelling(clef === 'treble' ? 64 : 43).step;
    const rowNotes = traditionalSong
        ? traditionalSong.notes
              .filter((note) => {
                  return note.clef === clef;
              })
              .map((note) => {
                  return note.m;
              })
        : poolFor(clef, $('range').value, $('acc').value);
    const staffPositions = (rowNotes.length ? rowNotes : [clef === 'treble' ? 60 : 48]).flatMap(
        (midiNote) => {
            return [
                spelling(midiNote).step - bottomStaffStep,
                spelling(midiNote, true).step - bottomStaffStep
            ];
        }
    );
    const staffBaseY = 111 + (Math.max(0, Math.max(...staffPositions) - 12) * staffLineGap) / 2;
    const labelY = Math.max(
        staffBaseY + 65,
        staffBaseY - (Math.min(0, ...staffPositions) * staffLineGap) / 2 + 28
    );
    const height = labelY + 16;
    const clipId = 'notesClip-' + svgId;
    svg.setAttribute('viewBox', `0 0 ${width} ${height}`);
    let svgMarkup = `<defs><clipPath id="${clipId}"><rect x="${clipLeft}" y="0" width="${width - clipLeft}" height="${height}"/></clipPath></defs>`;
    {
        const clefName = clef;
        const staffBaseline = staffBaseY;
        for (let lineIndex = 0; lineIndex < 5; lineIndex++) {
            svgMarkup +=
                `<line x1="${leftBoundary}" x2="${rightBoundary}" y1="${staffBaseline - lineIndex * staffLineGap}` +
                `" y2="${staffBaseline - lineIndex * staffLineGap}" stroke="#333a42"` +
                ' stroke-width="1.25"/>';
        }
        svgMarkup +=
            `<path d="${CLEFS[clefName]}" transform="translate(17 ${clefName === 'treble' ? staffBaseline : staffBaseline - 6}` +
            `) scale(${clefScale} ${-clefScale})" fill="#1d242b"/>`;
    }
    svgMarkup +=
        `<rect data-hit-zone="true" x="${zoneStart}" y="5" width="${hitZoneHalfWidth * 2}"` +
        ` height="${height - 10}" rx="6" fill="#23a66a" opacity=".15"/><line x1="${hitLineX}"` +
        ` x2="${hitLineX}" y1="5" y2="${height - 5}" stroke="#168654" stroke-width="2.5"` +
        ` stroke-dasharray="5 4"/><path d="M${hitLineX - 5} 3h10l-5 7z" fill="#168654"/><g` +
        ` clip-path="url(#${clipId})">`;
    for (const note of queue) {
        if (note.clef !== clef) {
            continue;
        }
        const noteX = hitLineX + ((note.at - beat) / step()) * noteSpacing;
        if (noteX < clipLeft - 8 || noteX > rightBoundary + 25) {
            continue;
        }
        const staffBaseline = staffBaseY;
        const staffPosition = note.spell.step - bottomStaffStep;
        const noteY = staffBaseline - (staffPosition * staffLineGap) / 2;
        const color = note.result === 'correct' ? '#168654' : note.result ? '#c64c48' : '#20252b';
        const alpha = note.result ? 0.65 : 1;
        svgMarkup += `<g opacity="${alpha}">`;
        for (let ledgerStep = -2; ledgerStep >= staffPosition; ledgerStep -= 2) {
            svgMarkup +=
                `<line x1="${noteX - 13}" x2="${noteX + 13}" y1="${staffBaseline - (ledgerStep * staffLineGap) / 2}` +
                `" y2="${staffBaseline - (ledgerStep * staffLineGap) / 2}" stroke="${color}"` +
                ' stroke-width="1.4"/>';
        }
        for (let ledgerStep = 10; ledgerStep <= staffPosition; ledgerStep += 2) {
            svgMarkup +=
                `<line x1="${noteX - 13}" x2="${noteX + 13}" y1="${staffBaseline - (ledgerStep * staffLineGap) / 2}` +
                `" y2="${staffBaseline - (ledgerStep * staffLineGap) / 2}" stroke="${color}"` +
                ' stroke-width="1.4"/>';
        }
        if (note.spell.acc === '♯') {
            svgMarkup +=
                `<path d="M${noteX - 22} ${noteY - 11}v22 m5 -24v22 M${noteX - 26} ${noteY - 3}` +
                `l13 -3 m-13 9l13 -3" stroke="${color}" stroke-width="1.6" fill="none"/>`;
        }
        if (note.spell.acc === '♭') {
            svgMarkup +=
                `<path d="M${noteX - 21} ${noteY - 15}v24 Q${noteX - 5} ${noteY - 2} ${noteX - 21} ${noteY - 2}` +
                `" stroke="${color}" stroke-width="1.7" fill="none"/>`;
        }
        const stemPointsUp = staffPosition < 4;
        const stemX = noteX + (stemPointsUp ? 6 : -6);
        const subdivision = traditionalSong ? 1 / note.duration : Number($('density').value);
        const stemEndY = noteY + (stemPointsUp ? -35 : 35);
        svgMarkup +=
            `<ellipse cx="${noteX}" cy="${noteY}" rx="7.5" ry="4.9" transform="rotate(-20 ${noteX}` +
            ` ${noteY})" fill="${color}"/><line x1="${stemX}" x2="${stemX}" y1="${noteY}" y2="${stemEndY}` +
            `" stroke="${color}" stroke-width="1.6"/>`;
        if (subdivision >= 2) {
            svgMarkup +=
                `<path d="M${stemX} ${stemEndY}q${stemPointsUp ? 14 : 13} ${stemPointsUp ? 12 : -12}` +
                ` 4 ${stemPointsUp ? 23 : -23}" fill="none" stroke="${color}" stroke-width="2.2"/>`;
        }
        if (hinting) {
            svgMarkup +=
                `<text x="${noteX}" y="${labelY}" text-anchor="middle" fill="${color}"` +
                ` font-family="system-ui,sans-serif" font-size="13" font-weight="700">${note.spell.label}` +
                '</text>';
        }
        svgMarkup += '</g>';
    }
    svg.innerHTML = svgMarkup + '</g>';
    setTextIfChanged(
        labelId,
        clef === 'treble' ? 'Right hand · Treble clef' : 'Left hand · Bass clef'
    );
    setTextIfChanged(
        instructionId,
        traditionalJudge.recovery
            ? 'Retry · play each note at the line.'
            : waitMode()
              ? 'Notes stop at the line until you play correctly.'
              : 'Play each note while it is in the green area.'
    );
    svg.setAttribute(
        'aria-label',
        (clef === 'treble' ? 'Right hand' : 'Left hand') + ' scrolling notes and a green hit area'
    );
}





function draw() {
    const both = hand === 'both';
    $('leftPaper').hidden = !both;
    $('gameScreen').dataset.hands = hand;
    drawPracticeRow(both ? 'treble' : hand, 'staff', 'paper', 'handLabel', 'instruction');
    if (both) {
        drawPracticeRow('bass', 'leftStaff', 'leftPaper', 'leftHandLabel', 'leftInstruction');
    }
}





function renderKeys() {
    const clefs = hand === 'both' ? ['treble', 'bass'] : [hand];
    const notes = [
        ...new Set(
            traditionalSong
                ? traditionalSong.pitches
                : clefs.flatMap((clefName) => {
                      return poolFor(clefName, $('range').value, $('acc').value);
                  })
        )
    ].sort((firstMidiNote, secondMidiNote) => {
        return firstMidiNote - secondMidiNote;
    });
    $('testkeys').replaceChildren(
        ...notes.map((midiNote) => {
            const keyButton = document.createElement('button');
            keyButton.textContent = nameOf(midiNote);
            if (!(midiNote % 12 in naturalSteps)) {
                keyButton.className = 'black';
            }
            keyButton.onclick = () => {
                return play(midiNote);
            };
            return keyButton;
        })
    );
}
