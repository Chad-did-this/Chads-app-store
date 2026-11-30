'use strict';

let queue=[], nextBeat=0, beat=0, lastTime=null, game=false, paused=false, correct=0, wrong=0, missed=0, streak=0;
let lastNote=null, hinting=false, nextHand='treble';
const windowBeats=()=>Math.min(step()*.8,bpm()/60*.6);
const inputDelayBeats=()=>mic&&!waitMode()?bpm()/60000*MICROPHONE_TIMING.delay:0;
const active=()=>queue.find(n=>n.result===null);

function makeNote(at){
 const clef=hand==='both'?nextHand:hand;
 if(hand==='both')nextHand=nextHand==='treble'?'bass':'treble';
 const pool=poolFor(clef,$('range').value,$('acc').value).filter(m=>m!==lastNote);
 const m=pool[Math.floor(Math.random()*pool.length)];lastNote=m;
 return {m,clef,spell:spelling(m,Math.random()<.5),at,result:null};
}
function fill(){const limit=beat+step()*(lookahead()+2);while(nextBeat<=limit){queue.push(makeNote(nextBeat));nextBeat+=step();}}
function restart(clearScore=true){
 if(clearScore){correct=wrong=missed=streak=0;stats();}
 beat=0;lastTime=null;lastNote=null;nextHand='treble';queue=[];nextBeat=step()*3;hinting=$('hintToggle').checked;fill();draw();updateHint();feedback(game?'Get ready…':'Ready to play');renderKeys();
}
function advanceTo(time){
 if(!game||paused){lastTime=null;return;}
 if(lastTime===null){lastTime=time;return;}
 const dt=Math.max(0,Math.min(100,time-lastTime));lastTime=time;
 beat+=dt*bpm()/60000;
 if(waitMode()){const n=active();if(n&&beat>n.at)beat=n.at;}
 else {for(const n of queue){if(n.result===null&&beat-inputDelayBeats()-(mic?bpm()/60000*MICROPHONE_TIMING.confirmation:0)>n.at+windowBeats()){n.result='missed';missed++;streak=0;feedback('Missed note','bad');stats();}}}
 queue=queue.filter(n=>n.result===null||n.at>beat-step()*2.3);fill();updateHint();
}
function play(m,time=performance.now(),source='test',options={}){
 const {scoreErrors=true,heardAt=time,allowHit=true}=options;
 if(!game||paused)return false;
 advanceTo(time);
 const playedAt=beat-(source==='mic'?inputDelayBeats():0);
 const firstHeardAt=playedAt-(source==='mic'?Math.max(0,time-heardAt)*bpm()/60000:0);
 let n=null,inHitArea=false;
 if(waitMode()){
  const a=active();
  inHitArea=Boolean(a&&Math.abs(a.at-beat)<=windowBeats());
  if(inHitArea&&a.m===m)n=a;
 }
 else {
  const candidates=queue.filter(x=>x.result===null&&(Math.abs(x.at-playedAt)<=windowBeats()||Math.abs(x.at-firstHeardAt)<=windowBeats()));
  inHitArea=candidates.length>0;
  candidates.sort((a,b)=>Math.abs(a.at-playedAt)-Math.abs(b.at-playedAt));
  n=candidates.find(x=>x.m===m)||null;
 }
 if(!allowHit)n=null;
 if(!n&&!scoreErrors)return false;
 if(n){n.result='correct';correct++;streak++;feedback('Correct · '+nameOf(m),'good');}
 else {wrong++;streak=0;feedback((inHitArea?'Wrong · ':'Too early or late · ')+nameOf(m),'bad');}
 stats();updateHint();draw();
 return Boolean(n);
}
