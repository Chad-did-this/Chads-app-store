import path from 'node:path';
import fs from 'node:fs';
import zlib from 'node:zlib';
import {pathToFileURL} from 'node:url';

const source = process.argv[2];
const target = process.argv[3];
if (!source || !target) throw new Error('Usage: node render-effects.mjs /path/to/pixelfx-main /path/to/drawable-nodpi');

const core = await import(pathToFileURL(path.join(path.resolve(source),'src/core/index.js')));
const flame = await import(pathToFileURL(path.join(path.resolve(source),'src/fx/fire/spirit-flame.js')));
const slash = await import(pathToFileURL(path.join(path.resolve(source),'src/fx/melee/sword-slash.js')));

const table=Array.from({length:256},(_,n)=>{for(let k=0;k<8;k++)n=n&1?0xedb88320^(n>>>1):n>>>1;return n>>>0;});
function crc(bytes){
    let n=0xffffffff;
    for(const b of bytes)n=table[(n^b)&255]^(n>>>8);
    return(n^0xffffffff)>>>0;
}
function chunk(type,data){
    const header=Buffer.alloc(8);
    header.writeUInt32BE(data.length);
    header.write(type,4);
    const sum=Buffer.alloc(4);
    sum.writeUInt32BE(crc(Buffer.concat([header.subarray(4),data])));
    return Buffer.concat([header,data,sum]);
}
function writePng(filename,width,height,pixels){
    const header=Buffer.alloc(13);
    header.writeUInt32BE(width);
    header.writeUInt32BE(height,4);
    header[8]=8;header[9]=6;
    const scan=Buffer.alloc((width*4+1)*height);
    for(let y=0;y<height;y++)pixels.copy(scan,y*(width*4+1)+1,y*width*4,(y+1)*width*4);
    fs.writeFileSync(filename,Buffer.concat([Buffer.from([137,80,78,71,13,10,26,10]),chunk('IHDR',header),chunk('IDAT',zlib.deflateSync(scan)),chunk('IEND',Buffer.alloc(0))]));
}
function renderAtlas(mod,name,frameCount,columns,options,duration){
    const [w,h]=mod.meta.size;
    const [x,y]=mod.meta.origin;
    const rows=Math.ceil(frameCount/columns),width=w*columns,height=h*rows;
    const image=Buffer.alloc(width*height*4);
    const frame=core.createFrame(w,h);
    const fx=core.createFx(mod,{x,y,...options});
    const rgba=new Uint8ClampedArray(w*h*4);
    const dt=duration/frameCount;
    let previous=null,changes=0;
    for(let i=0;i<frameCount;i++){
        fx.update(dt);
        core.clearFrame(frame);
        fx.draw(frame,'back');
        fx.draw(frame,'front');
        core.composite(frame,rgba,null);
        const bytes=Buffer.from(rgba);
        if(previous&&!bytes.equals(previous))changes++;
        previous=bytes;
        for(let py=0;py<h;py++){
            const destination=((Math.floor(i/columns)*h+py)*width+i%columns*w)*4;
            bytes.copy(image,destination,py*w*4,(py+1)*w*4);
        }
    }
    if(changes<frameCount/3)throw Error('Insufficient changing animation frames: '+name);
    writePng(path.join(target,name+'.png'),width,height,image);
    console.log(name,frameCount+' frames',changes+' frame changes',width+'x'+height);
}
fs.mkdirSync(target,{recursive:true});
renderAtlas(flame,'px_spirit_flame',45,9,{palette:['#10000c','#320815','#650f24','#a01c35','#dc273a','#ff4831','#ff7b43','#ffd2a0','#fff6de'],seed:7},3);
renderAtlas(slash,'px_sword_slash',15,5,{palette:['#3d0515','#761324','#b42235','#f74242','#ff8670','#ffe3b4','#ffffff'],sparks:['#fff3cb','#ffc275','#ff8145','#e82932'],seed:2},.5);
