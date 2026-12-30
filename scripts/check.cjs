const {chromium}=require('playwright-core'),assert=require('node:assert/strict'),path=require('path'),{pathToFileURL}=require('url'),fs=require('fs')
const base=path.resolve(__dirname,'..')
;(async()=>{
 const b=await chromium.launch({channel:'chrome'})
 try{
 const p=await b.newPage({viewport:{width:944,height:980},deviceScaleFactor:2}),errors=[]
 p.setDefaultTimeout(3500)
 p.on('pageerror',e=>errors.push(e.message))
 p.on('request',r=>{if(/^https?:/.test(r.url()))errors.push(r.url())})
 const click=s=>p.locator(s).click(),save=async(n,s='.phone')=>{await p.waitForTimeout(250);await p.locator(s).screenshot({path:path.join(base,'exports',n+'.png')})}
 await p.goto(pathToFileURL(path.join(base,'Thumbnapp.html')).href)
 await p.evaluate(()=>document.fonts.ready)
 await save('playground','main');await save('floating')
 await click('.keyrow button:text-is("a")')
 await click('#bubble');await click('#cancel')
 const val=()=>p.inputValue('textarea')
 assert.equal(await val(),'a')
 await p.locator('textarea').evaluate(e=>e.setSelectionRange(0,1))
 await click('#bubble');await click('#stop');await p.waitForSelector('#undo');assert.match(await val(),/^Yes!/)
 await save('inserted');await click('#undo');assert.equal(await val(),'a')
 await click('#secondary')
 const box=await p.locator('#bubble').boundingBox()
 await p.mouse.move(box.x+20,box.y+20);await p.mouse.down();await p.mouse.move(box.x-175,box.y+20,{steps:8});await p.mouse.up()
 assert((await p.locator('#bubble').boundingBox()).x<box.x-100)
 await click('#bubble');await save('listening');await click('#stop');await click('[data-view=app]');await save('welcome')
 for(const n of ['privacy','languages','mic','access']){await click('#app .cta');await save(n)}
 assert(await p.locator('.cta').isDisabled());await click('#consent');await click('.cta');await save('success')
 await click('.cta');assert.equal(await val(),'')
 await click('[data-view=app]');await click('#primary');await save('home');await click('#prefs');await save('settings');await click('#still');await click('.cta')
 await click('[data-view=brand]');await save('brand','#brand')
 assert.equal(await p.locator('img').evaluateAll(imgs=>imgs.filter(i=>!i.naturalWidth&&i.src).length),0)
 for(const width of [320,360,412,680,728,980]){
 await p.setViewportSize({width,height:1000})
 for(const v of ['demo','app','brand']){
 await click('[data-view='+v+']')
 assert(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),'horizontal overflow '+width+v)
 if(v==='app'){await click('#primary');await click('#prefs');assert(await p.locator('#app').evaluate(a=>a.scrollWidth<=a.clientWidth))}
 }}
 assert.deepEqual(errors,[])
 for(const name of ['launcher','square','bubble']){
 await p.goto(pathToFileURL(path.join(base,'brand/icons',name+'.svg')).href)
 await p.setViewportSize({width:512,height:512})
 await p.screenshot({path:path.join(base,'exports',name+'-1024.png'),omitBackground:true})
 }
 console.log('PASS: cancel, replace, undo, drag, focus loss, setup consent, settings, gallery, six widths, offline.')
 }finally{await b.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
