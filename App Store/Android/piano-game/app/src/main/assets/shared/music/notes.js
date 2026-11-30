'use strict';

const NAMES=['C','C♯','D','D♯','E','F','F♯','G','G♯','A','A♯','B'];
const octaveOf=m=>Math.floor(m/12)-5+Number($('middleCLabel').value||3);
const nameOf=m=>NAMES[m%12]+octaveOf(m);
const naturalSteps={0:0,2:1,4:2,5:3,7:4,9:5,11:6};
const letters=['C','D','E','F','G','A','B'];
function spelling(m,flat=false){let pc=m%12,base=m,acc='';if(!(pc in naturalSteps)){base=m+(flat?1:-1);acc=flat?'♭':'♯';}let step=(Math.floor(base/12)-1)*7+naturalSteps[base%12];return {step,acc,label:letters[naturalSteps[base%12]]+acc+octaveOf(base)};}
const beginnerRoots = {treble: 60, bass: 48};
function poolFor(clef,range,acc) {
 const bounds=range==='beginner'?[beginnerRoots[clef],beginnerRoots[clef]+7]:{
  treble:{staff:[64,77],extended:[57,84]},bass:{staff:[43,57],extended:[36,64]}
 }[clef][range];
 const pool=[];
 for(let m=bounds[0];m<=bounds[1];m++)if(acc==='all'||m%12 in naturalSteps)pool.push(m);
 return pool;
}
