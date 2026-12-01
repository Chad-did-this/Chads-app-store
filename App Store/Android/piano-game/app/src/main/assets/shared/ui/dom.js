'use strict';





const $ = (id) => {
    return document.getElementById(id);
};





function setTextIfChanged(id, value) {
    const element = $(id);
    const text = String(value);
    if (element.textContent !== text) {
        element.textContent = text;
    }
}
