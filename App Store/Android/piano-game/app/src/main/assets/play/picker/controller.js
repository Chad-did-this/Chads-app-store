'use strict';

const PracticeModes = (() => {
    function open() {
        if (!practiceSelectionReady()) {
            return;
        }
        ModernPractice.stop();
        const track =
            $('practiceSource').value === 'song'
                ? SongBook.current().title
                : 'Endless random notes';
        const timing = waitMode()
            ? 'Wait for correct note'
            : $('autoRetry').checked
              ? 'Timed with note retry'
              : 'Timed, keep scrolling';
        setTextIfChanged(
            'modeSummary',
            track + ' · ' + SongText.sectionName(hand) + ' · ' + timing
        );
        showScreen('modeChooser');
        $('modeChooser').hidden = false;
    }





    function close() {
        $('modeChooser').hidden = true;
    }
    $('modeBack').onclick = () => {
        close();
        showScreen('home');
    };
    $('chooseTraditional').onclick = () => {
        if (!practiceSelectionReady()) {
            return;
        }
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
    return {
        open
    };
})();
