'use strict';

const lookahead=()=>Math.max(3.8,Math.min(7,($('paper').clientWidth-125)/55));

function status(s){setTextIfChanged('status',s);if(!$('home').hidden)setTextIfChanged('homeStatus',s);}
function feedback(s,kind='') {
 setTextIfChanged('feedback',s);
 const className='feedback '+kind;
 if($('feedback').className!==className)$('feedback').className=className;
}
function stats(){for(const [id,v] of Object.entries({correct,wrong,missed,streak}))setTextIfChanged(id,v);}
function updateHint() {
 const n=active();
 $('hintText').hidden=!hinting;
 const label=hinting&&n?(hand==='both'?(n.clef==='treble'?'Right: ':'Left: '):'Next note: ')+n.spell.label:'';
 setTextIfChanged('hintText',label);
}
function drawPracticeRow(clef, svgId, paperId, labelId, instructionId) {
 const svg=$(svgId),w=Math.max(300,$(paperId).clientWidth||340);
 const left=8, hit=Math.max(135,w*.28), right=w-12, gap=14, scale=.056;
 const space=(right-hit)/lookahead(), zone=windowBeats()/step()*space;
 const zoneStart=hit-inputDelayBeats()/step()*space-zone, clipLeft=Math.max(left,zoneStart-16);
 const bottom=spelling(clef==='treble'?64:43).step;
 const rowNotes=traditionalSong?traditionalSong.notes.filter(note=>note.clef===clef).map(note=>note.m):poolFor(clef,$('range').value,$('acc').value);
 const positions=(rowNotes.length?rowNotes:[clef==='treble'?60:48]).flatMap(m=>[spelling(m).step-bottom,spelling(m,true).step-bottom]);
 const base=111+Math.max(0,Math.max(...positions)-12)*gap/2;
 const labelY=Math.max(base+65,base-Math.min(0,...positions)*gap/2+28);
 const h=labelY+16;
 const clipId='notesClip-'+svgId;
 svg.setAttribute('viewBox',`0 0 ${w} ${h}`);
 let s=`<defs><clipPath id="${clipId}"><rect x="${clipLeft}" y="0" width="${w-clipLeft}" height="${h}"/></clipPath></defs>`;
 {const c=clef,b=base;for(let i=0;i<5;i++)s+=`<line x1="${left}" x2="${right}" y1="${b-i*gap}" y2="${b-i*gap}" stroke="#333a42" stroke-width="1.25"/>`;s+=`<path d="${CLEFS[c]}" transform="translate(17 ${c==='treble'?b:b-6}) scale(${scale} ${-scale})" fill="#1d242b"/>`;}
 s+=`<rect data-hit-zone="true" x="${zoneStart}" y="5" width="${zone*2}" height="${h-10}" rx="6" fill="#23a66a" opacity=".15"/><line x1="${hit}" x2="${hit}" y1="5" y2="${h-5}" stroke="#168654" stroke-width="2.5" stroke-dasharray="5 4"/><path d="M${hit-5} 3h10l-5 7z" fill="#168654"/><g clip-path="url(#${clipId})">`;
 for(const n of queue){if(n.clef!==clef)continue;const x=hit+(n.at-beat)/step()*space;if(x<clipLeft-8||x>right+25)continue;
 const b=base,p=n.spell.step-bottom,y=b-p*gap/2;
 const color=n.result==='correct'?'#168654':n.result?'#c64c48':'#20252b';const alpha=n.result?.65:1;
 s+=`<g opacity="${alpha}">`;
 for(let j=-2;j>=p;j-=2)s+=`<line x1="${x-13}" x2="${x+13}" y1="${b-j*gap/2}" y2="${b-j*gap/2}" stroke="${color}" stroke-width="1.4"/>`;
 for(let j=10;j<=p;j+=2)s+=`<line x1="${x-13}" x2="${x+13}" y1="${b-j*gap/2}" y2="${b-j*gap/2}" stroke="${color}" stroke-width="1.4"/>`;
 if(n.spell.acc==='♯')s+=`<path d="M${x-22} ${y-11}v22 m5 -24v22 M${x-26} ${y-3}l13 -3 m-13 9l13 -3" stroke="${color}" stroke-width="1.6" fill="none"/>`;
 if(n.spell.acc==='♭')s+=`<path d="M${x-21} ${y-15}v24 Q${x-5} ${y-2} ${x-21} ${y-2}" stroke="${color}" stroke-width="1.7" fill="none"/>`;
 const up=p<4, stemX=x+(up?6:-6), subdivision=Number($('density').value), endY=y+(up?-35:35);
 s+=`<ellipse cx="${x}" cy="${y}" rx="7.5" ry="4.9" transform="rotate(-20 ${x} ${y})" fill="${color}"/><line x1="${stemX}" x2="${stemX}" y1="${y}" y2="${endY}" stroke="${color}" stroke-width="1.6"/>`;
 if(subdivision>=2)s+=`<path d="M${stemX} ${endY}q${up?14:13} ${up?12:-12} 4 ${up?23:-23}" fill="none" stroke="${color}" stroke-width="2.2"/>`;
 if(hinting){s+=`<text x="${x}" y="${labelY}" text-anchor="middle" fill="${color}" font-family="system-ui,sans-serif" font-size="13" font-weight="700">${n.spell.label}</text>`;}
 s+='</g>';
 }
 svg.innerHTML=s+'</g>';
 setTextIfChanged(labelId,clef==='treble'?'Right hand · Treble clef':'Left hand · Bass clef');
 setTextIfChanged(instructionId,traditionalJudge.recovery?'Retry · play each note at the line.':waitMode()?'Notes stop at the line until you play correctly.':'Play each note while it is in the green area.');
 svg.setAttribute('aria-label',(clef==='treble'?'Right hand':'Left hand')+' scrolling notes and a green hit area');
}
function draw() {
 const both=hand==='both';
 $('leftPaper').hidden=!both;
 $('gameScreen').dataset.hands=hand;
 drawPracticeRow(both?'treble':hand,'staff','paper','handLabel','instruction');
 if(both)drawPracticeRow('bass','leftStaff','leftPaper','leftHandLabel','leftInstruction');
}
function renderKeys(){const cs=hand==='both'?['treble','bass']:[hand],notes=[...new Set(traditionalSong?traditionalSong.pitches:cs.flatMap(c=>poolFor(c,$('range').value,$('acc').value)))].sort((a,b)=>a-b);$('testkeys').replaceChildren(...notes.map(m=>{const b=document.createElement('button');b.textContent=nameOf(m);if(!(m%12 in naturalSteps))b.className='black';b.onclick=()=>play(m);return b;}));}
