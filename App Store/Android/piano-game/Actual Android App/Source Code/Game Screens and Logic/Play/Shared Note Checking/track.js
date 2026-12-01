'use strict';

class TrackJudge {
    constructor() {
        this.history = [];
        this.epoch = 0;
        this.recovery = null;
    }





    inspect(queue, midiNote, playedAt, firstHeardAt, options) {
        const {
            window,
            lateWindow = window,
            touches = () => {
                return false;
            },
            wait = false,
            beat,
            strictOrder = false
        } = options;
        const target = queue.find((note) => {
            return note.result === null;
        });
        let eligible = [];
        if (wait) {
            if (target && Math.abs(target.at - beat) <= window + 1e-9) {
                eligible = queue.filter((note) => {
                    return note.result === null && Math.abs(note.at - target.at) < 1e-6;
                });
            }
        } else {
            eligible = queue.filter((note) => {
                if (note.result !== null) {
                    return false;
                }
                if (touches(note)) {
                    return true;
                }
                return [playedAt, firstHeardAt].some((heardBeat) => {
                    return (
                        heardBeat >= note.at - window - 1e-9 &&
                        heardBeat <= note.at + lateWindow + 1e-9
                    );
                });
            });
        }
        const matching = eligible
            .filter((note) => {
                return note.m === midiNote;
            })
            .sort((firstNote, secondNote) => {
                const contactPriority = Number(touches(secondNote)) - Number(touches(firstNote));
                if (contactPriority) {
                    return contactPriority;
                }
                if (touches(firstNote) && touches(secondNote)) {
                    return firstNote.at - secondNote.at;
                }
                return Math.abs(firstNote.at - playedAt) - Math.abs(secondNote.at - playedAt);
            })[0];
        if (matching) {
            const skipped =
                strictOrder &&
                queue.find((note) => {
                    return note.result === null && note.at < matching.at - 1e-6;
                });
            if (skipped) {
                return {
                    kind: 'skipped',
                    note: skipped,
                    played: matching
                };
            }
            return {
                kind: 'correct',
                note: matching
            };
        }
        const samePitch = queue.find((note) => {
            return note.result === null && note.m === midiNote;
        });
        let reason = 'pitch';
        if (samePitch) {
            reason = firstHeardAt < samePitch.at - window ? 'early' : 'late';
        }
        return {
            kind: eligible.length ? 'wrong' : 'timing',
            reason,
            note: null
        };
    }





    remember(result, midiNote, time, heardAt, beat, queue) {
        this.history.push({
            m: midiNote,
            heardAt,
            checkedAt: time,
            beat,
            epoch: this.epoch,
            kind: result.kind,
            expected: queue
                .filter((note) => {
                    return note.result === null && Math.abs(note.at - beat) <= 2;
                })
                .slice(0, 8)
                .map((note) => {
                    return {
                        m: note.m,
                        at: note.at
                    };
                }),
            matchedAt: result.note?.at ?? null
        });
        if (this.history.length > 500) {
            this.history.shift();
        }
    }





    rewind(queue, beat, missedNote, lead = 0.5) {
        const earlier = [
            ...new Set(
                queue
                    .filter((note) => {
                        return note.at < missedNote.at - 1e-9;
                    })
                    .map((note) => {
                        return note.at;
                    })
            )
        ].sort((firstBeat, secondBeat) => {
            return firstBeat - secondBeat;
        });
        const previous = earlier.slice(-2);
        const start = previous[0] ?? missedNote.at;
        const destination = Math.max(0, start - lead);
        let correct = 0;
        for (const note of queue) {
            if (note.at < start - 1e-9) {
                continue;
            }
            if (note.result === 'correct') {
                correct++;
            }
            note.result = null;
        }
        this.epoch++;
        this.recovery = {
            goal: missedNote.at,
            start,
            previous: previous.length
        };
        this.history.push({
            kind: 'rewind',
            from: beat,
            to: destination,
            missed: missedNote.m,
            epoch: this.epoch
        });
        if (this.history.length > 500) {
            this.history.shift();
        }
        return {
            beat: destination,
            correct,
            previous: previous.length
        };
    }





    resolve(queue) {
        if (
            this.recovery &&
            !queue.some((note) => {
                return note.result === null && note.at <= this.recovery.goal + 1e-9;
            })
        ) {
            this.recovery = null;
        }
    }





    retain(queue, beat, visible) {
        const anchor =
            queue.find((note) => {
                return note.result === null;
            })?.at ?? beat;
        const previous = [
            ...new Set(
                queue
                    .filter((note) => {
                        return note.at < anchor - 1e-9;
                    })
                    .map((note) => {
                        return note.at;
                    })
            )
        ]
            .sort((firstBeat, secondBeat) => {
                return firstBeat - secondBeat;
            })
            .slice(-2);
        const keepFrom = previous[0] ?? anchor;
        return queue.filter((note) => {
            return note.result === null || note.at >= keepFrom - 1e-9 || visible(note);
        });
    }
}
