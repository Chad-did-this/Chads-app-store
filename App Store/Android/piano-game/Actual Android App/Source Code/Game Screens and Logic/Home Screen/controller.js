'use strict';

$('start').onclick = PracticeModes.open;
$('openSettings').onclick = openSettings;
$('openSongs').onclick = SongBook.open;
$('openFlashcards').onclick = NoteStudy.openFlashcards;
$('openNoteGuide').onclick = () => {
    return NoteStudy.openGuide('home');
};

$('openMicrophoneTest').onclick = MicrophoneTest.open;
