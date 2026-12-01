'use strict';

const SongText = (() => {
    const LIMIT = 10000;
    const SECTION_NAMES = {
        treble: 'Right Hand',
        bass: 'Left Hand',
        both: 'Both Hands'
    };
    const SECTION_KEYS = {
        'right hand': 'treble',
        right: 'treble',
        'left hand': 'bass',
        left: 'bass',
        'both hands': 'both',
        both: 'both'
    };





    function pitch(value, middleC) {
        if (/^\d+$/.test(value)) {
            const midi = Number(value);
            if (midi >= 21 && midi <= 108) {
                return midi;
            }
        }
        const match = /^([A-Ga-g])([#b♯♭]?)(-?\d)$/.exec(value);
        if (!match) {
            throw new Error('Use a note such as C3, F#3 or Bb2, or a MIDI number.');
        }
        const semitone = {
            C: 0,
            D: 2,
            E: 4,
            F: 5,
            G: 7,
            A: 9,
            B: 11
        }[match[1].toUpperCase()];
        const accidental = ['#', '♯'].includes(match[2])
            ? 1
            : ['b', '♭'].includes(match[2])
              ? -1
              : 0;
        const midiNote = (Number(match[3]) + 5 - middleC) * 12 + semitone + accidental;
        if (midiNote < 21 || midiNote > 108) {
            throw new Error('Note is outside the 88-key piano.');
        }
        return midiNote;
    }





    function limitSongTitle(title) {
        return Array.from(title).slice(0, 120).join('');
    }





    function parse(text) {
        if (typeof text !== 'string' || text.length > 1000000) {
            throw new Error('Song TXT must be smaller than 1 MB.');
        }
        const song = {
            title: 'Imported song',
            bpm: 75,
            middleC: 4,
            notes: []
        };
        const rows = [];
        const sections = {};
        let sectioned = false;
        let currentSection = null;
        let middleCSeen = false;
        for (const [index, raw] of text
            .replace(/^\uFEFF/, '')
            .split(/\r?\n/)
            .entries()) {
            const line = raw.trim();
            if (!line || line.startsWith('#') || line === 'PIANO_SONG 1') {
                continue;
            }
            if (line === 'PIANO_SONG 2') {
                sectioned = true;
                continue;
            }
            const heading = /^\[(.+)\]$/.exec(line);
            if (heading) {
                const name = heading[1]
                    .trim()
                    .toLowerCase()
                    .replace(/[_\s-]+/g, ' ');
                if (!Object.prototype.hasOwnProperty.call(SECTION_KEYS, name)) {
                    throw new Error(
                        'Line ' + (index + 1) + ': use [Right Hand], [Left Hand] or [Both Hands].'
                    );
                }
                currentSection = SECTION_KEYS[name];
                if (Object.prototype.hasOwnProperty.call(sections, currentSection)) {
                    throw new Error(
                        'The ' + SECTION_NAMES[currentSection] + ' section is listed twice.'
                    );
                }
                sections[currentSection] = [];
                sectioned = true;
                continue;
            }
            if (currentSection && /^(title|bpm|middleC)=/.test(line)) {
                throw new Error('Put song headers before the hand sections.');
            }
            if (/^title=/.test(line)) {
                song.title = limitSongTitle(line.slice(6).trim()) || song.title;
                continue;
            }
            if (/^bpm=/.test(line)) {
                song.bpm = Number(line.slice(4));
                if (!Number.isFinite(song.bpm) || song.bpm < 30 || song.bpm > 180) {
                    throw new Error('Song tempo must be 30–180 BPM.');
                }
                continue;
            }
            if (/^middleC=/.test(line)) {
                if (!/^middleC=C[34]$/.test(line) || middleCSeen) {
                    throw new Error('Use one middleC=C3 or middleC=C4 header.');
                }
                song.middleC = Number(line.at(-1));
                middleCSeen = true;
                continue;
            }
            if (/^start_seconds\s*,/i.test(line)) {
                continue;
            }
            const cells = line.split(',').map((cell) => {
                return cell.trim();
            });
            if (
                cells.length < 3 ||
                cells.length > 4 ||
                cells.slice(0, 3).some((cell) => {
                    return !cell;
                })
            ) {
                throw new Error(
                    'Line ' + (index + 1) + ': use start_seconds,note,duration_seconds,hand.'
                );
            }
            rows.push({
                cells,
                line: index + 1,
                section: currentSection
            });
            if (rows.length > LIMIT) {
                throw new Error('A song can contain at most 10,000 notes.');
            }
        }
        if (sectioned && !Object.keys(sections).length) {
            throw new Error('Add a [Right Hand], [Left Hand] or [Both Hands] section.');
        }
        if (
            sectioned &&
            rows.some((row) => {
                return row.section === null;
            })
        ) {
            throw new Error('Put every note inside a hand section.');
        }
        for (const { cells, line, section } of rows) {
            try {
                const start = Number(cells[0]);
                const duration = Number(cells[2]);
                if (
                    !Number.isFinite(start) ||
                    start < 0 ||
                    start > 3600 ||
                    !Number.isFinite(duration) ||
                    duration < 0.001 ||
                    duration > 60 ||
                    start + duration > 3600
                ) {
                    throw new Error('Use seconds from 0 to 3600 and a duration from 0.001 to 60.');
                }
                const midiNote = pitch(cells[1], song.middleC);
                const defaultHand =
                    section === 'bass'
                        ? 'left'
                        : section === 'treble'
                          ? 'right'
                          : midiNote < 60
                            ? 'left'
                            : 'right';
                const label = cells[3] || defaultHand;
                if (!['left', 'right'].includes(label)) {
                    throw new Error('Hand must be left or right.');
                }
                if (
                    (section === 'treble' && label !== 'right') ||
                    (section === 'bass' && label !== 'left')
                ) {
                    throw new Error('The note hand does not match its section.');
                }
                const target = sectioned ? sections[section] : song.notes;
                target.push({
                    m: midiNote,
                    start,
                    duration,
                    clef: label === 'left' ? 'bass' : 'treble'
                });
            } catch (error) {
                throw new Error('Line ' + line + ': ' + error.message);
            }
        }
        for (const notes of sectioned ? Object.values(sections) : [song.notes]) {
            if (!notes.length) {
                throw new Error(
                    sectioned ? 'A hand section has no notes.' : 'This TXT has no notes.'
                );
            }
            notes.sort((firstNote, secondNote) => {
                return firstNote.start - secondNote.start || firstNote.m - secondNote.m;
            });
            const lastStarts = new Map();
            for (const note of notes) {
                const previousStart = lastStarts.get(note.m);
                if (previousStart !== undefined) {
                    const tooClose = note.start - previousStart < 0.001 - 1e-9;
                    const sameSavedTime =
                        Math.round(note.start * 1000) === Math.round(previousStart * 1000);
                    if (tooClose || sameSavedTime) {
                        throw new Error(
                            'The same key is listed twice at the same time in one section.'
                        );
                    }
                }
                lastStarts.set(note.m, note.start);
            }
        }
        if (sectioned) {
            song.sections = sections;
            song.notes = sections.treble || sections.bass || sections.both;
        }
        return song;
    }





    function stringify(song) {
        const middleC = song.middleC === 3 ? 3 : 4;
        const names = ['C', 'C#', 'D', 'D#', 'E', 'F', 'F#', 'G', 'G#', 'A', 'A#', 'B'];
        const lines = [
            'PIANO_SONG ' + (song.sections ? '2' : '1'),
            'title=' + limitSongTitle(song.title.replace(/[\r\n]/g, ' ')),
            'bpm=' + song.bpm,
            'middleC=C' + middleC
        ];
        const groups = song.sections
            ? Object.keys(SECTION_NAMES)
                  .filter((key) => {
                      return song.sections[key];
                  })
                  .map((key) => {
                      return [key, song.sections[key]];
                  })
            : [[null, song.notes]];
        for (const [key, notes] of groups) {
            if (key) {
                lines.push('', '[' + SECTION_NAMES[key] + ']');
            }
            lines.push('# start_seconds,note,duration_seconds,hand');
            for (const note of notes) {
                const label = names[note.m % 12] + (Math.floor(note.m / 12) - 5 + middleC);
                const startMilliseconds = Math.min(3599999, Math.round(note.start * 1000));
                const durationMilliseconds = Math.max(
                    1,
                    Math.min(60000, Math.round(note.duration * 1000), 3600000 - startMilliseconds)
                );
                lines.push(
                    [
                        (startMilliseconds / 1000).toFixed(3),
                        label,
                        (durationMilliseconds / 1000).toFixed(3),
                        note.clef === 'bass' ? 'left' : 'right'
                    ].join(',')
                );
            }
        }
        return lines.join('\n') + '\n';
    }





    function notesFor(song, hand) {
        if (!song) {
            return [];
        }
        if (song.sections) {
            return song.sections[hand] || [];
        }
        return song.notes.filter((note) => {
            return hand === 'both' || note.clef === hand;
        });
    }
    return {
        parse,
        stringify,
        notesFor,
        sectionName: (hand) => {
            return SECTION_NAMES[hand];
        }
    };
})();
class SongSequence {
    constructor(song, hand) {
        this.song = song;
        this.notes = SongText.notesFor(song, hand).map((note) => {
            return {
                m: note.m,
                clef: note.clef,
                at: 3 + (note.start * song.bpm) / 60,
                duration: (note.duration * song.bpm) / 60,
                spell: spelling(note.m),
                result: null
            };
        });
        this.cursor = 0;
        this.lastBeat = this.notes.reduce((last, note) => {
            return Math.max(last, note.at + note.duration);
        }, 3);
        this.pitches = [
            ...new Set(
                this.notes.map((note) => {
                    return note.m;
                })
            )
        ].sort((firstNote, secondNote) => {
            return firstNote - secondNote;
        });
    }





    fill(queue, limit) {
        while (this.cursor < this.notes.length && this.notes[this.cursor].at <= limit) {
            queue.push(this.notes[this.cursor++]);
        }
    }





    get end() {
        return this.lastBeat;
    }





    get done() {
        return this.cursor === this.notes.length;
    }
}
