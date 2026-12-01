'use strict';

const SongBook = (() => {
    const microphone = new NativeMicrophone();
    const input = new PianoMicrophoneInput();
    let song = null;
    let recording = null;
    let running = false;
    let starting = false;
    let generation = 0;
    let animation = null;
    let lastAnalysis = 0;
    let savedLocally = false;
    let pendingFileAction = null;
    let fileActionSequence = 0;





    function message(value) {
        setTextIfChanged('songStatus', value);
    }





    function render() {
        const busy = running || starting || pendingFileAction !== null;
        const displayedSong = recording && running ? recording.song : song;
        $('recordSong').disabled = busy;
        $('stopSongRecording').disabled = !running && !starting;
        for (const id of ['saveSong', 'practiceSong']) {
            $(id).disabled = busy || !song;
        }
        $('loadSong').disabled = busy;
        setTextIfChanged('songTitle', displayedSong ? displayedSong.title : 'No song loaded');
        const notes = recording && running ? recording.song.notes : SongText.notesFor(song, hand);
        const count = notes.length;
        const section =
            song?.sections && !running ? SongText.sectionName(hand) + ' section · ' : '';
        setTextIfChanged(
            'songSummary',
            displayedSong || running
                ? section +
                      count +
                      ' notes · ' +
                      (displayedSong?.bpm || bpm()) +
                      ' BPM · uses the hand and tempo in Settings'
                : ''
        );
        setTextIfChanged(
            'songPreview',
            notes
                .slice(-40)
                .map((note) => {
                    return (
                        note.start.toFixed(3) +
                        's  ' +
                        nameOf(note.m) +
                        '  ' +
                        note.duration.toFixed(3) +
                        's  ' +
                        (note.clef === 'bass' ? 'left' : 'right')
                    );
                })
                .join('\n')
        );
    }





    function persist() {
        if (!song) {
            return false;
        }
        try {
            if (!window.localStorage) {
                return false;
            }
            window.localStorage.setItem('piano-song-v1', SongText.stringify(song));
            return true;
        } catch {
            return false;
        }
    }





    function load(text) {
        const parsed = SongText.parse(text);
        if (running || starting) {
            stop();
        }
        pendingFileAction = null;
        song = parsed;
        $('practiceSource').value = 'song';
        PracticeSettings.availability();
        PracticeSettings.save();
        savedLocally = persist();
        render();
        message(
            'Loaded ' +
                song.title +
                '. ' +
                (savedLocally
                    ? 'Choose Practice this song.'
                    : 'Could not save this song in the app. Save its TXT before closing.')
        );
        return song;
    }





    function selected() {
        return $('practiceSource').value === 'song' ? song : null;
    }





    function open() {
        ModernPractice.stop();
        closeMic();
        game = false;
        stopTraditionalFrames();
        showScreen('songsScreen');
        render();
    }





    function stop(reason = '') {
        generation++;
        pendingFileAction = null;
        if (running || starting) {
            microphone.stop();
        }
        const hadRecording = running;
        running = false;
        starting = false;
        if (animation !== null) {
            cancelAnimationFrame(animation);
        }
        animation = null;
        if (recording && hadRecording) {
            const captured = recording.stop(performance.now() - MICROPHONE_TIMING.delay);
            if (captured.notes.length) {
                song = captured;
                $('practiceSource').value = 'song';
                PracticeSettings.availability();
                PracticeSettings.save();
                savedLocally = persist();
            }
        }
        input.reset();
        $('songLevel').style.width = '0%';
        render();
        if (reason) {
            const capturedNotes = hadRecording && recording?.song.notes.length;
            const saving = capturedNotes
                ? savedLocally
                    ? ' Your detected notes were saved in the app.'
                    : ' Could not save this song in the app. Save its TXT before closing.'
                : '';
            message(reason + saving);
        } else if (hadRecording) {
            message(
                recording.song.notes.length
                    ? savedLocally
                        ? 'Recording saved in the app. Save its TXT for a separate copy.'
                        : 'Could not save this recording in the app. Save its TXT before closing.'
                    : 'No clear notes heard. Try recording again.'
            );
        }
    }





    function tick(time) {
        if (!running) {
            return;
        }
        if (time - lastAnalysis >= 26) {
            lastAnalysis = time;
            try {
                const frame = microphone.read(time);
                if (frame) {
                    const minimum = microphoneThreshold($('micSensitivity').value);
                    const result = input.analyze(
                        frame.samples,
                        frame.sampleRate,
                        minimum,
                        time,
                        () => {
                            return true;
                        },
                        () => {}
                    );
                    if (result) {
                        recording.observe(
                            result,
                            time - MICROPHONE_TIMING.delay,
                            input.tracker.eventTime - MICROPHONE_TIMING.delay
                        );
                        $('songLevel').style.width =
                            microphoneLevel(result.pitch.rms, minimum) + '%';
                        if (result.midi !== null) {
                            message('Recording · heard ' + nameOf(result.midi));
                            render();
                        }
                    }
                }
            } catch (error) {
                stop('Recording stopped: ' + error.message);
                return;
            }
        }
        animation = requestAnimationFrame(tick);
    }





    async function record() {
        if (running || starting || pendingFileAction) {
            return;
        }
        open();
        const current = ++generation;
        starting = true;
        render();
        message('Opening microphone…');
        try {
            const ready = await microphone.start(() => {
                return current === generation;
            });
            if (!ready || current !== generation) {
                return;
            }
            input.reset();
            lastAnalysis = 0;
            recording = new SongRecorder({
                bpm: bpm(),
                middleC: Number($('middleCLabel').value),
                hand
            });
            starting = false;
            running = true;
            message('Recording · play one note at a time. Tap Stop recording when finished.');
            render();
            animation = requestAnimationFrame(tick);
        } catch (error) {
            if (current === generation) {
                stop(error.message);
            }
        }
    }





    function beginFileAction(kind) {
        const action = { requestId: String(++fileActionSequence), kind };
        pendingFileAction = action;
        render();
        message(kind === 'load' ? 'Loading song TXT…' : 'Saving song TXT…');
        return action;
    }





    function finishFileAction(result) {
        if (
            !result ||
            typeof result !== 'object' ||
            !pendingFileAction ||
            result.requestId !== pendingFileAction.requestId
        ) {
            return;
        }
        const action = pendingFileAction;
        pendingFileAction = null;
        render();
        if ($('songsScreen').hidden) {
            return;
        }
        if (typeof result.error === 'string') {
            message(result.error);
        } else if (result.cancelled === true) {
            message('File selection cancelled. Your song is still in the app.');
        } else if (action.kind === 'load' && typeof result.text === 'string') {
            try {
                load(result.text);
            } catch (error) {
                message(error.message);
            }
        } else if (action.kind === 'save' && result.saved === true) {
            message('Song TXT saved.');
        } else if (action.kind === 'save' && result.downloadStarted === true) {
            message('Song TXT download started.');
        } else {
            message('The file picker returned an invalid result. Try again.');
        }
    }





    function importFile() {
        if (running || starting || pendingFileAction) {
            return;
        }
        const action = beginFileAction('load');
        try {
            if (window.AndroidSongs?.load) {
                window.AndroidSongs.load(action.requestId);
                return;
            }
            const picker = document.createElement('input');
            picker.type = 'file';
            picker.accept = '.txt,text/plain';
            picker.oncancel = () => {
                finishFileAction({ requestId: action.requestId, cancelled: true });
            };
            picker.onchange = async () => {
                try {
                    const file = picker.files?.[0];
                    if (!file) {
                        picker.oncancel();
                        return;
                    }
                    if (file.size > 1000000) {
                        throw new Error('Song TXT must be smaller than 1 MB.');
                    }
                    const text = await file.text();
                    finishFileAction({ requestId: action.requestId, text });
                } catch (error) {
                    finishFileAction({ requestId: action.requestId, error: error.message });
                }
            };
            picker.click();
        } catch (error) {
            finishFileAction({ requestId: action.requestId, error: error.message });
        }
    }





    function saveFile() {
        if (!song || running || starting || pendingFileAction) {
            return;
        }
        const action = beginFileAction('save');
        try {
            const text = SongText.stringify(song);
            if (window.AndroidSongs?.save) {
                window.AndroidSongs.save(text, action.requestId);
                return;
            }
            const url = URL.createObjectURL(new Blob([text], { type: 'text/plain;charset=utf-8' }));
            const link = document.createElement('a');
            link.href = url;
            link.download = 'piano-song.txt';
            try {
                link.click();
            } finally {
                setTimeout(() => {
                    URL.revokeObjectURL(url);
                }, 1000);
            }
            finishFileAction({ requestId: action.requestId, downloadStarted: true });
        } catch (error) {
            finishFileAction({ requestId: action.requestId, error: error.message });
        }
    }





    function canPractice() {
        if (!song) {
            message('Load a song TXT or record a song first.');
            return false;
        }
        if (!SongText.notesFor(song, hand).length) {
            message(
                'This song has no notes for ' +
                    SongText.sectionName(hand) +
                    '. Choose another hand in Settings.'
            );
            return false;
        }
        return true;
    }
    $('recordSong').onclick = record;
    $('stopSongRecording').onclick = () => {
        return stop();
    };
    $('loadSong').onclick = importFile;
    $('saveSong').onclick = saveFile;
    $('practiceSong').onclick = () => {
        if (running || starting || pendingFileAction || !canPractice()) {
            return;
        }
        $('practiceSource').value = 'song';
        PracticeSettings.save();
        PracticeModes.open();
    };
    $('songsHome').onclick = () => {
        stop();
        showScreen('home');
    };
    window.addEventListener('piano-song-file', (event) => {
        finishFileAction(event.detail);
    });





    function background() {
        if (running || starting) {
            stop('Recording stopped when the app left the screen.');
        }
    }
    document.addEventListener('visibilitychange', () => {
        if (document.hidden) {
            background();
        }
    });
    window.addEventListener('pagehide', background);
    try {
        const saved = window.localStorage?.getItem('piano-song-v1');
        if (saved) {
            song = SongText.parse(saved);
            savedLocally = true;
        }
    } catch {}
    return {
        open,
        record,
        stop,
        load,
        selected,
        canPractice,
        background,
        current: () => {
            return song;
        }
    };
})();
