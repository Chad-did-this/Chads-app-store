'use strict';

class SongRecorder {
    constructor({ bpm = 75, middleC = 3, hand = 'both' } = {}) {
        this.hand = ['treble', 'bass'].includes(hand) ? hand : 'both';
        this.song = {
            title: 'My recording',
            bpm,
            middleC,
            notes: []
        };
        this.startedAt = null;
        this.current = null;
        this.lastClear = 0;
    }





    observe(input, time, heardAt) {
        if (this.startedAt !== null && time - this.startedAt >= 3600000) {
            this.finishNote(Math.min(time, this.lastClear));
            throw new Error('Recording reached one hour. Save this song before recording more.');
        }
        if (input.midi !== null) {
            if (this.song.notes.length >= 10000) {
                throw new Error(
                    'Recording reached 10,000 notes. Save this song before recording more.'
                );
            }
            if (this.startedAt === null) {
                this.startedAt = heardAt;
            }
            this.finishNote(heardAt);
            this.current = {
                m: input.midi,
                start: Math.max(0, (heardAt - this.startedAt) / 1000),
                duration: 0.001,
                clef: this.hand === 'both' ? (input.midi < 60 ? 'bass' : 'treble') : this.hand
            };
            this.song.notes.push(this.current);
            this.lastClear = time;
        }
        if (this.current && input.clear) {
            this.lastClear = time;
        }
        if (this.current && !input.clear && time - this.lastClear >= 100) {
            this.finishNote(this.lastClear);
        }
    }





    finishNote(time) {
        if (!this.current) {
            return;
        }
        const start = this.startedAt + this.current.start * 1000;
        const end = Math.min(time, this.startedAt + 3600000);
        this.current.duration = Math.max(0.001, Math.min(60, (end - start) / 1000));
        this.current = null;
    }





    stop(time) {
        this.finishNote(Math.min(time, this.lastClear || time));
        return this.song;
    }
}
