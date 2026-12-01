'use strict';

const SongText = (() => {
    const LIMIT = 10000;

    function pitch(value, middleC) {
        if (/^\d+$/.test(value)) {
            const midi = Number(value);
            if (midi >= 21 && midi <= 108) return midi;
        }
        const match = /^([A-Ga-g])([#b♯♭]?)(-?\d)$/.exec(value);
        if (!match) throw new Error('Use a note such as C3, F#3 or Bb2, or a MIDI number.');
        const semitone = {C:0,D:2,E:4,F:5,G:7,A:9,B:11}[match[1].toUpperCase()];
        const accidental = ['#','♯'].includes(match[2]) ? 1 : ['b','♭'].includes(match[2]) ? -1 : 0;
        const midi = (Number(match[3])+5-middleC)*12+semitone+accidental;
        if (midi < 21 || midi > 108) throw new Error('Note is outside the 88-key piano.');
        return midi;
    }

    function parse(text) {
        if (typeof text !== 'string' || text.length > 1000000) throw new Error('Song TXT must be smaller than 1 MB.');
        const song = {title:'Imported song',bpm:75,middleC:4,notes:[]};
        const rows = [];
        let middleCSeen = false;
        for (const [index,raw] of text.replace(/^\uFEFF/,'').split(/\r?\n/).entries()) {
            const line = raw.trim();
            if (!line || line.startsWith('#') || line === 'PIANO_SONG 1') continue;
            if (/^title=/.test(line)) {song.title = line.slice(6).trim().slice(0,120) || song.title;continue;}
            if (/^bpm=/.test(line)) {
                song.bpm = Number(line.slice(4));
                if (!Number.isFinite(song.bpm) || song.bpm < 30 || song.bpm > 180) throw new Error('Song tempo must be 30–180 BPM.');
                continue;
            }
            if (/^middleC=/.test(line)) {
                if (!/^middleC=C[34]$/.test(line) || middleCSeen) throw new Error('Use one middleC=C3 or middleC=C4 header.');
                song.middleC = Number(line.at(-1));middleCSeen = true;continue;
            }
            if (/^start_seconds\s*,/i.test(line)) continue;
            const cells = line.split(',').map(cell => cell.trim());
            if (cells.length < 3 || cells.length > 4 || cells.slice(0,3).some(cell => !cell)) {
                throw new Error('Line '+(index+1)+': use start_seconds,note,duration_seconds,hand.');
            }
            rows.push({cells,line:index+1});
            if (rows.length > LIMIT) throw new Error('A song can contain at most 10,000 notes.');
        }
        for (const {cells,line} of rows) {
            try {
                const start = Number(cells[0]),duration = Number(cells[2]);
                if (!Number.isFinite(start) || start < 0 || start > 3600
                    || !Number.isFinite(duration) || duration <= 0 || duration > 60 || start+duration > 3600) {
                    throw new Error('Use seconds from 0 to 3600 and a duration from 0.001 to 60.');
                }
                const m = pitch(cells[1],song.middleC);
                const label = cells[3] || (m < 60 ? 'left' : 'right');
                if (!['left','right'].includes(label)) throw new Error('Hand must be left or right.');
                song.notes.push({m,start,duration,clef:label === 'left' ? 'bass' : 'treble'});
            } catch (error) {throw new Error('Line '+line+': '+error.message);}
        }
        if (!song.notes.length) throw new Error('This TXT has no notes.');
        song.notes.sort((a,b) => a.start-b.start || a.m-b.m);
        for (let i=1;i<song.notes.length;i++) {
            const a=song.notes[i-1],b=song.notes[i];
            if (a.m === b.m && Math.abs(a.start-b.start)<.001) throw new Error('The same key is listed twice at the same time.');
        }
        return song;
    }

    function stringify(song) {
        const middleC = song.middleC === 3 ? 3 : 4;
        const names = ['C','C#','D','D#','E','F','F#','G','G#','A','A#','B'];
        const lines = ['PIANO_SONG 1','title='+song.title.replace(/[\r\n]/g,' ').slice(0,120),
            'bpm='+song.bpm,'middleC=C'+middleC,'# start_seconds,note,duration_seconds,hand'];
        for (const note of song.notes) {
            const label = names[note.m%12]+(Math.floor(note.m/12)-5+middleC);
            lines.push([note.start.toFixed(3),label,Math.max(.001,note.duration).toFixed(3),note.clef === 'bass' ? 'left' : 'right'].join(','));
        }
        return lines.join('\n')+'\n';
    }

    return {parse,stringify};
})();


class SongSequence {
    constructor(song, hand) {
        this.song = song;
        this.notes = song.notes.filter(note => hand === 'both' || note.clef === hand).map(note => ({
            m:note.m,clef:note.clef,at:3+note.start*song.bpm/60,duration:note.duration*song.bpm/60,
            spell:spelling(note.m),result:null
        }));
        this.cursor = 0;
        this.lastBeat = this.notes.reduce((last,note) => Math.max(last,note.at+note.duration),3);
        this.pitches = [...new Set(this.notes.map(note => note.m))].sort((a,b) => a-b);
    }

    fill(queue, limit) {
        while (this.cursor < this.notes.length && this.notes[this.cursor].at <= limit) queue.push(this.notes[this.cursor++]);
    }

    get end() {
        return this.lastBeat;
    }

    get done() {
        return this.cursor === this.notes.length;
    }
}
