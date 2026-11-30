'use strict';

const $=id=>document.getElementById(id);
function setTextIfChanged(id, value) {
 const element=$(id), text=String(value);
 if(element.textContent!==text)element.textContent=text;
}
