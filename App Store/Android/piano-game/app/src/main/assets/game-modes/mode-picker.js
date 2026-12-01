'use strict';

const PracticeModes = (() => {
    function open() {
        if ($('practiceSource').value === 'song' && !SongBook.canPractice()) {SongBook.open();return;}
        ModernPractice.stop();
        showScreen('modeChooser');
        $('modeChooser').hidden = false;
    }

    function close() {
        $('modeChooser').hidden = true;
    }

    $('start').onclick = open;
    $('modeBack').onclick = () => {
        close();
        showScreen('home');
    };
    $('chooseTraditional').onclick = () => {
        close();
        showScreen('home');
        if ($('practiceInput').value === 'touch') {
            closeMic();
            begin();
            status('Touch keys · tap the keyboard below');
            return;
        }
        return startMic();
    };
    $('chooseModern').onclick = () => {
        close();
        return ModernPractice.start();
    };

    return {open};
})();
