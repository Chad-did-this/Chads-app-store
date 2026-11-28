'use strict';

const PracticeModes = (() => {
    function open() {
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
        return startMic();
    };
    $('chooseModern').onclick = () => {
        close();
        return ModernPractice.start();
    };
    $('modernModes').onclick = open;

    return {open};
})();
