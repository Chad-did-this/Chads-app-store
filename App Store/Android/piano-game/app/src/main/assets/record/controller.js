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





    function message(value) {
        setTextIfChanged('songStatus', value);
    }





    function render() {
        $('recordSong').disabled = running || starting;
        $('stopSongRecording').disabled = !running && !starting;
        for (const id of ['saveSong', 'practiceSong']) {
            $(id).disabled = running || starting || !song;
        }
        $('loadSong').disabled = running || starting;
        setTextIfChanged('songTitle', song ? song.title : 'No song loaded');
        const notes = recording && running ? recording.song.notes : SongText.notesFor(song, hand);
        const count = notes.length;
        const section =
            song?.sections && !running ? SongText.sectionName(hand) + ' section · ' : '';
        setTextIfChanged(
            'songSummary',
            song || running
                ? section +
                      count +
                      ' notes · ' +
                      (song?.bpm || bpm()) +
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
            return;
        }
        try {
            window.localStorage?.setItem('piano-song-v1', SongText.stringify(song));
        } catch {
            message('Song is ready. Save its TXT to keep a copy.');
        }
    }





    function load(text) {
        const parsed = SongText.parse(text);
        if (running || starting) {
            stop();
        }
        song = parsed;
        $('practiceSource').value = 'song';
        PracticeSettings.availability();
        PracticeSettings.save();
        persist();
        render();
        message('Loaded ' + song.title + '. Choose Practice this song.');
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
                persist();
            }
        }
        input.reset();
        $('songLevel').style.width = '0%';
        render();
        if (reason) {
            message(reason);
        } else if (hadRecording) {
            message(
                recording.song.notes.length
                    ? 'Recording saved in the app. Save its TXT for a separate copy.'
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
        if (running || starting) {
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
                middleC: Number($('middleCLabel').value)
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





    function importFile() {
        if (window.AndroidSongs?.load) {
            window.AndroidSongs.load();
            return;
        }
        const picker = document.createElement('input');
        picker.type = 'file';
        picker.accept = '.txt,text/plain';
        picker.onchange = async () => {
            try {
                const file = picker.files[0];
                if (file && file.size > 1000000) {
                    throw new Error('Song TXT must be smaller than 1 MB.');
                }
                if (file) {
                    load(await file.text());
                }
            } catch (error) {
                message(error.message);
            }
        };
        picker.click();
    }





    function saveFile() {
        if (!song) {
            return;
        }
        const text = SongText.stringify(song);
        if (window.AndroidSongs?.save) {
            window.AndroidSongs.save(text);
            return;
        }
        const url = URL.createObjectURL(
            new Blob([text], {
                type: 'text/plain;charset=utf-8'
            })
        );
        const link = document.createElement('a');
        link.href = url;
        link.download = 'piano-song.txt';
        link.click();
        setTimeout(() => {
            return URL.revokeObjectURL(url);
        }, 1000);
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
        if (!canPractice()) {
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
        const result = event.detail;
        if (result.error) {
            message(result.error);
            return;
        }
        if (result.cancelled) {
            message('File selection cancelled. Your song is still in the app.');
            return;
        }
        if (typeof result.text === 'string') {
            try {
                load(result.text);
            } catch (error) {
                message(error.message);
            }
        } else if (result.saved) {
            message('Song TXT saved.');
        }
    });





    function background() {
        if (running || starting) {
            stop('Recording stopped when the app left the screen. Your detected notes were kept.');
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
