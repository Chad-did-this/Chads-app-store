'use strict';

class TrackJudge {
    constructor() {
        this.history = [];
        this.epoch = 0;
        this.recovery = null;
    }

    inspect(queue, midi, playedAt, firstHeardAt, options) {
        const {window, lateWindow = window, touches = () => false, wait = false, beat, strictOrder = false} = options;
        const target = queue.find(note => note.result === null);
        const eligible = wait
            ? (target && Math.abs(target.at-beat) <= window+1e-9
                ? queue.filter(note => note.result === null && Math.abs(note.at-target.at)<1e-6) : [])
            : queue.filter(note => note.result === null && (touches(note)
                || [playedAt,firstHeardAt].some(at => at >= note.at-window-1e-9 && at <= note.at+lateWindow+1e-9)));
        const matching = eligible.filter(note => note.m === midi).sort((a,b) =>
            Number(touches(b))-Number(touches(a)) || (touches(a) && touches(b)
                ? a.at-b.at : Math.abs(a.at-playedAt)-Math.abs(b.at-playedAt)))[0];
        if (matching) {
            const skipped = strictOrder && queue.find(note => note.result === null && note.at < matching.at-1e-6);
            return skipped ? {kind:'skipped',note:skipped,played:matching} : {kind:'correct',note:matching};
        }
        const samePitch = queue.find(note => note.result === null && note.m === midi);
        const reason = samePitch ? (firstHeardAt < samePitch.at-window ? 'early' : 'late') : 'pitch';
        return {kind:eligible.length ? 'wrong' : 'timing',reason,note:null};
    }

    remember(result, midi, time, heardAt, beat, queue) {
        this.history.push({m:midi,heardAt,checkedAt:time,beat,epoch:this.epoch,kind:result.kind,
            expected:queue.filter(note => note.result === null && Math.abs(note.at-beat) <= 2)
                .slice(0,8).map(note => ({m:note.m,at:note.at})),
            matchedAt:result.note?.at ?? null});
        if (this.history.length > 500) this.history.shift();
    }

    rewind(queue, beat, missedNote, lead = .5) {
        const earlier = [...new Set(queue.filter(note => note.at < missedNote.at-1e-9).map(note => note.at))].sort((a,b) => a-b);
        const previous = earlier.slice(-2);
        const start = previous[0] ?? missedNote.at;
        const destination = Math.max(0,start-lead);
        let correct = 0;
        for (const note of queue) {
            if (note.at < start-1e-9) continue;
            if (note.result === 'correct') correct++;
            note.result = null;
        }
        this.epoch++;
        this.recovery = {goal:missedNote.at,start,previous:previous.length};
        this.history.push({kind:'rewind',from:beat,to:destination,missed:missedNote.m,epoch:this.epoch});
        if (this.history.length > 500) this.history.shift();
        return {beat:destination,correct,previous:previous.length};
    }

    resolve(queue) {
        if (this.recovery && !queue.some(note => note.result === null && note.at <= this.recovery.goal+1e-9)) this.recovery = null;
    }

    retain(queue, beat, visible) {
        const anchor = queue.find(note => note.result === null)?.at ?? beat;
        const previous = [...new Set(queue.filter(note => note.at < anchor-1e-9).map(note => note.at))].sort((a,b) => a-b).slice(-2);
        const keepFrom = previous[0] ?? anchor;
        return queue.filter(note => note.result === null || note.at >= keepFrom-1e-9 || visible(note));
    }
}
