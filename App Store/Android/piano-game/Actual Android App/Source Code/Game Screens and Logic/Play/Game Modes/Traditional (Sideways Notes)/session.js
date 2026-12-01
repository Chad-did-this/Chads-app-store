'use strict';

let queue = [];
let nextBeat = 0;
let beat = 0;
let lastTime = null;
let game = false;
let paused = false;
let correct = 0;
let wrong = 0;
let missed = 0;
let streak = 0;
let lastNote = null;
let hinting = false;
let nextHand = 'treble';
let traditionalSong = null;
let traditionalJudge = new TrackJudge();





const windowBeats = () => {
    return Math.min(step() * 0.8, (bpm() / 60) * 0.6);
};





const inputDelayBeats = () => {
    return mic && !waitMode() ? (bpm() / 60000) * MICROPHONE_TIMING.delay : 0;
};





const active = () => {
    return queue.find((note) => {
        return note.result === null;
    });
};





const retryEnabled = () => {
    return !waitMode() && $('autoRetry').checked;
};





const traditionalWaiting = () => {
    return waitMode() || Boolean(traditionalJudge.recovery);
};





function makeNote(scheduledBeat) {
    const clef = hand === 'both' ? nextHand : hand;
    if (hand === 'both') {
        nextHand = nextHand === 'treble' ? 'bass' : 'treble';
    }
    const pool = poolFor(clef, $('range').value, $('acc').value).filter((m) => {
        return m !== lastNote;
    });
    const midiNote = pool[Math.floor(Math.random() * pool.length)];
    lastNote = midiNote;
    return {
        m: midiNote,
        clef,
        spell: spelling(midiNote, Math.random() < 0.5),
        at: scheduledBeat,
        result: null
    };
}





function fill() {
    const limit = beat + step() * (lookahead() + 2);
    if (traditionalSong) {
        traditionalSong.fill(queue, limit);
        return;
    }
    while (nextBeat <= limit) {
        queue.push(makeNote(nextBeat));
        nextBeat += step();
    }
}





function restart(clearScore = true) {
    if (clearScore) {
        correct = wrong = missed = streak = 0;
        stats();
    }
    beat = 0;
    lastTime = null;
    lastNote = null;
    nextHand = 'treble';
    queue = [];
    nextBeat = step() * 3;
    traditionalJudge = new TrackJudge();
    const song = typeof SongBook === 'undefined' ? null : SongBook.selected();
    traditionalSong = song ? new SongSequence(song, hand) : null;
    hinting = $('hintToggle').checked;
    fill();
    draw();
    updateHint();
    feedback(game ? 'Get ready…' : 'Ready to play');
    renderKeys();
}





function rewindTraditional(note, time) {
    const retry = traditionalJudge.rewind(queue, beat, note, Math.min(step(), bpm() / 120));
    beat = retry.beat;
    correct = Math.max(0, correct - retry.correct);
    streak = 0;
    lastTime = Math.max(lastTime ?? time, time);
    pianoInput.pending = null;
    feedback(
        'Retry · ' +
            (retry.previous ? 'replay ' + retry.previous + ' notes' : 'play ' + nameOf(note.m)),
        'bad'
    );
    stats();
    updateHint();
    draw();
}





function advanceTo(time) {
    if (!game || paused) {
        lastTime = null;
        return;
    }
    if (lastTime === null) {
        lastTime = time;
        return;
    }
    const elapsedMilliseconds = Math.max(0, Math.min(100, time - lastTime));
    lastTime = Math.max(lastTime, time);
    beat += (elapsedMilliseconds * bpm()) / 60000;
    if (traditionalWaiting()) {
        const note = active();
        if (note && beat > note.at) {
            beat = note.at;
        }
    } else {
        const confirmation = mic ? (bpm() / 60000) * MICROPHONE_TIMING.confirmation : 0;
        for (const note of queue) {
            if (
                note.result !== null ||
                beat - inputDelayBeats() - confirmation <= note.at + windowBeats()
            ) {
                continue;
            }
            note.result = 'missed';
            missed++;
            streak = 0;
            if (retryEnabled()) {
                rewindTraditional(note, time);
                return;
            }
            feedback('Missed note', 'bad');
            stats();
        }
    }





    const visible = (note) => {
        return note.at > beat - step() * 2.3;
    };
    queue = retryEnabled()
        ? traditionalJudge.retain(queue, beat, visible)
        : queue.filter((note) => {
              return note.result === null || visible(note);
          });
    fill();
    updateHint();
    if (traditionalSong && traditionalSong.done && !active() && beat > traditionalSong.end + 1) {
        game = false;
        closeMic();
        feedback('Song complete', 'good');
        draw();
    }
}





function play(midiNote, time = performance.now(), source = 'test', options = {}) {
    const { scoreErrors = true, heardAt = time, allowHit = true } = options;
    if (!game || paused) {
        return false;
    }
    const epoch = traditionalJudge.epoch;
    advanceTo(time);
    if (!game || paused) {
        return false;
    }
    if (epoch !== traditionalJudge.epoch) {
        return true;
    }
    const playedAt = beat - (source === 'mic' ? inputDelayBeats() : 0);
    const firstHeardAt =
        playedAt - (source === 'mic' ? (Math.max(0, time - heardAt) * bpm()) / 60000 : 0);
    const result = traditionalJudge.inspect(queue, midiNote, playedAt, firstHeardAt, {
        window: windowBeats(),
        wait: traditionalWaiting(),
        beat,
        strictOrder: retryEnabled()
    });
    const note = result.kind === 'correct' && allowHit ? result.note : null;
    if (note || scoreErrors || result.kind === 'skipped') {
        traditionalJudge.remember(result, midiNote, time, heardAt, firstHeardAt, queue);
    }
    if (result.kind === 'skipped' && allowHit) {
        missed++;
        rewindTraditional(result.note, time);
        return true;
    }
    if (!note && !scoreErrors) {
        return false;
    }
    if (note) {
        note.result = 'correct';
        correct++;
        streak++;
        feedback('Correct · ' + nameOf(midiNote), 'good');
        traditionalJudge.resolve(queue);
    } else {
        wrong++;
        streak = 0;
        const message =
            result.reason === 'early'
                ? 'Too early'
                : result.reason === 'late'
                  ? 'Too late'
                  : result.kind === 'timing'
                    ? 'Too early or late'
                    : 'Wrong';
        feedback(message + ' · ' + nameOf(midiNote), 'bad');
    }
    stats();
    updateHint();
    draw();
    return Boolean(note);
}
