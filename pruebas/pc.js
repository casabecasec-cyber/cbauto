const {chromium}=require('playwright-core');(async()=>{
const b=await chromium.launch({executablePath:'/usr/bin/google-chrome'}),p=await b.newPage({viewport:{width:1280,height:720}});
p.on('console',m=>console.log('consola',m.text()));p.on('pageerror',e=>console.log('ERROR',e.message));
await p.goto('http://127.0.0.1:8765/');await p.waitForTimeout(1500);await p.screenshot({path:'r/30-pc-pin.png'});
await p.fill('#pin','999999'===process.argv[2]?'111111':'999999');await p.click('form button');await p.waitForTimeout(2000);console.log('pin malo:',await p.textContent('#error'));
await p.fill('#pin',process.argv[2]);await p.check('#son');await p.screenshot({path:'r/30-pc-pin.png'});await p.click('form button');await p.waitForTimeout(9000);
const st=()=>p.evaluate(()=>{const v=document.getElementById('v');return{w:v.videoWidth,h:v.videoHeight,t:v.currentTime,q:v.getVideoPlaybackQuality().totalVideoFrames,atraso:v.buffered.length?v.buffered.end(v.buffered.length-1)-v.currentTime:null,err:document.getElementById('error').textContent}});
console.log(JSON.stringify(await st()));await p.screenshot({path:'r/31-pc-inicio.png'});
const cp=require('child_process'),nv=()=>p.evaluate(()=>({nivel,sonando,ac:ac&&ac.state,boton:document.getElementById('bs').textContent,aviso:document.getElementById('aviso').textContent}));
console.log('SONIDO al entrar',JSON.stringify(await nv()));cp.execSync("adb shell am broadcast -n ec.becas.auto/.Headless --ez tono true");await p.waitForTimeout(3500);console.log('SONIDO con tono',JSON.stringify(await nv()));
await p.evaluate(()=>document.getElementById('bs').click());await p.waitForTimeout(1500);await p.evaluate(()=>{nivel=0});cp.execSync("adb shell am broadcast -n ec.becas.auto/.Headless --ez tono true");await p.waitForTimeout(2500);console.log('SONIDO en celular',JSON.stringify(await nv()));
await p.evaluate(()=>document.getElementById('bs').click());await p.waitForTimeout(2500);console.log('SONIDO de vuelta',JSON.stringify(await nv()));
const foco=()=>cp.execSync("adb shell dumpsys activity activities | grep -E 'ResumedActivity|topResumed' | tr -s ' '").toString().replace(/\n/g,' | ').slice(0,420);
const f0=(await st()).q;await p.waitForTimeout(3000);console.log('cuadros en 3 s:',(await st()).q-f0);
await p.mouse.click(1195,620);await p.waitForTimeout(3000);await p.screenshot({path:'r/32-pc-todas.png'});
cp.execSync('adb shell am broadcast -n ec.becas.auto/.Headless --es abre com.android.settings/.Settings');await p.waitForTimeout(7000);console.log('ATRAS abierta:',foco());await p.screenshot({path:'r/34-app.png'});await p.mouse.click(38,65);await p.waitForTimeout(3000);console.log('ATRAS una vez:',foco());await p.screenshot({path:'r/36-atras.png'});await p.mouse.click(38,207);await p.waitForTimeout(3000);console.log('ATRAS tras Apps:',foco());await p.screenshot({path:'r/38-apps.png'});await p.mouse.move(600,500);await p.mouse.wheel(0,300);await p.waitForTimeout(1200);await p.screenshot({path:'r/33-pc-rueda.png'});
console.log(JSON.stringify(await st()));const mide=async n=>{const q=(await st()).q;await p.waitForTimeout(4000);console.log('APAGADO',n,'cuadros en 4 s:',(await st()).q-q,cp.execSync("adb shell \"dumpsys power | grep -E 'mWakefulness=' ; dumpsys window | grep -m1 -E 'mDreamingLockscreen|isKeyguardShowing|mShowingLockscreen'; dumpsys display | grep -m2 -E 'mGlobalDisplayState|mScreenState'\"").toString().replace(/\s+/g,' '))};
cp.execSync('adb shell settings put secure lockscreen.disabled 0');await mide('antes');await p.waitForTimeout(100000);await mide('tras 100 s sin tocar');cp.execSync('adb exec-out screencap -p > r/43-reposo.png',{shell:'/bin/bash'});
const usa=async n=>{await p.mouse.click(38,207);await p.waitForTimeout(2000);await p.mouse.click(1195,620);await p.waitForTimeout(2500);await p.screenshot({path:'r/4'+n+'-uso.png'});cp.execSync("adb shell am broadcast -n ec.becas.auto/.Headless --es abre com.android.settings/.Settings");await p.waitForTimeout(5000);console.log('APAGADO uso',n,foco());await p.mouse.click(38,207);await p.waitForTimeout(1500)};
await usa(4);cp.execSync('adb shell input keyevent 26');await p.waitForTimeout(6000);await mide('un boton');await usa(5);
for(let i=0;i<8;i++){cp.execSync('adb shell input keyevent 223');await p.waitForTimeout(2500)}await mide('insiste en dormir');await p.mouse.click(700,300);await p.waitForTimeout(3000);await mide('tras tocar');
const tapa=()=>p.evaluate(()=>document.getElementById('tapa').innerText+'|'+document.getElementById('tapa').className+'|'+document.getElementById('error').textContent);
console.log('MOTOR vivo',await tapa());cp.execSync("adb shell 'kill $(pidof becasauto_motor)'");await p.waitForTimeout(4000);console.log('MOTOR muerto',await tapa());await p.screenshot({path:'r/46-motor.png'});
cp.exec(process.env.MOTOR);await p.waitForTimeout(15000);console.log('MOTOR otra vez',await tapa());await p.screenshot({path:'r/47-motor.png'});
cp.execSync('adb exec-out screencap -p > r/42-celular.png',{shell:'/bin/bash'});
await b.close()})().catch(e=>{console.log('FALLO',e.message);process.exit(1)})
