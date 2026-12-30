// Render a silent demo from the same HTML, with simulated taps and a fixed clock.
const {chromium}=require('playwright-core'),path=require('path'),{pathToFileURL}=require('url'),{spawn}=require('child_process'),{once}=require('events')
;(async()=>{
 const browser=await chromium.launch({channel:'chrome'})
 const ff=spawn('ffmpeg',['-y','-loglevel','error','-f','image2pipe','-framerate','25','-i','-','-vf','pad=ceil(iw/2)*2:ceil(ih/2)*2','-c:v','libx264','-pix_fmt','yuv420p','-crf','17','-movflags','+faststart','exports/floating-demo.mp4'],{stdio:['pipe','inherit','inherit']})
 try{
 const p=await browser.newPage({viewport:{width:960,height:850}})
 await p.clock.install({time:new Date('2026-01-01T00:00:00Z')})
 await p.clock.pauseAt(new Date('2026-01-01T00:00:05Z'))
 await p.goto(pathToFileURL(path.resolve('Thumbnapp.html')).href)
 await p.evaluate(async()=>{await document.fonts.ready;document.querySelector('.controls').style.visibility='hidden';document.querySelector('#lead').style.height='78px';let t=document.createElement('div');t.id='finger';t.style.cssText='position:absolute;pointer-events:none;z-index:20;background:#ffb69288;border:3px solid #fff;border-radius:50%;width:40px;height:40px;display:none';document.body.append(t)})
 const clip=await p.locator('main').boundingBox()
 for(let i=0;i<205;i++){
 await p.evaluate(i=>{
 let t=document.querySelector('#finger')
 if(i===36||i===111){let target=document.querySelector(i===36?'#bubble':'#stop'),r=target.getBoundingClientRect();t.style.left=r.x+r.width/2-20+'px';t.style.top=r.y+r.height/2-20+'px';target.click()}
 let count=i<111?i-36:i-111;t.style.display=count>=0&&count<10?'block':'none';t.style.transform='scale('+(1+count/12)+')';t.style.opacity=1-count/10
 document.getAnimations().forEach(a=>{a.pause();a.currentTime=(i-36)*40})
 },i)
 await p.clock.runFor(40)
 const buf=await p.screenshot({type:'jpeg',quality:96,clip})
 if(!ff.stdin.write(buf))await once(ff.stdin,'drain')
 }
 }finally{ff.stdin.end();await browser.close()}
 const [status]=await once(ff,'close');if(status)throw Error('ffmpeg failed')
})().catch(e=>{console.error(e);process.exitCode=1})
