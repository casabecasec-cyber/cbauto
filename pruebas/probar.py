import subprocess,time,re,os
import xml.etree.ElementTree as ET
os.makedirs('r',exist_ok=True); LOG=open('r/informe.txt','w'); P='ec.becas.auto'
def say(*a): print(*a,flush=True); print(*a,file=LOG,flush=True)
def sh(c,t=40):
    try: return subprocess.run(['adb','shell',c],capture_output=True,text=True,timeout=t,errors='replace').stdout.strip()
    except subprocess.TimeoutExpired: return 'TIEMPO'
def shot(n): 
    with open(f'r/{n}.png','wb') as f: subprocess.run(['adb','exec-out','screencap','-p'],stdout=f,timeout=40)
def nodes():
    for _ in range(4):
        try: x=subprocess.run(['adb','exec-out','uiautomator','dump','/dev/tty'],capture_output=True,text=True,errors='replace',timeout=15).stdout
        except subprocess.TimeoutExpired: say('(volcado lento)'); continue
        i=x.find('<?xml'); j=x.rfind('</hierarchy>')
        if j>0: return list(ET.fromstring(x[i:j+12]).iter('node'))
        time.sleep(1)
    return []
def texts(): return [n.get('text') or n.get('content-desc') for n in nodes() if n.get('text') or n.get('content-desc')]
def tap(rx,wait=8):
    end=time.time()+wait
    while time.time()<end:
        for n in nodes():
            if re.search(rx,n.get('text') or '\0') or re.search(rx,n.get('content-desc') or '\0'):
                a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds'))); sh(f'input tap {(a+c)//2} {(b+d)//2}'); time.sleep(1.5); return True
        time.sleep(1)
    return False
def log(rx): return '\n'.join(l for l in sh('logcat -d -v brief').splitlines() if re.search(rx,l))
def step(n,f):
    say('\n=====',n)
    try: f()
    except Exception as e: say('EXCEPCION',repr(e))
def car(n): subprocess.run(['adb','pull','/data/local/tmp/anyauto-headless.png',f'r/{n}.png'],capture_output=True)
def main(): sh(f'am start -n {P}/.MainActivity'); time.sleep(4)

def a():
    for _ in range(20):
        if sh('getprop sys.boot_completed')=='1' and 'mCurrentFocus' in sh('dumpsys window | grep mCurrentFocus'): break
        time.sleep(5)
    time.sleep(10); say(sh('getprop ro.build.version.release'),sh('getprop ro.build.version.sdk'))
    say(subprocess.run(['adb','install','-r','becasauto.apk'],capture_output=True,text=True).stdout); sh('logcat -G 16M'); sh('logcat -c'); main(); shot('1-inicio'); say(texts())
step('abre',a)
def b():
    say('wifi',sh('dumpsys wifi | grep -m2 -E "Wi-Fi is|mWifiInfo"'))
    sh('settings put global development_settings_enabled 1')
    for c in ('Settings\\$DevelopmentSettingsDashboardActivity','Settings\\$DevelopmentSettingsActivity'): say(sh('pm enable com.android.settings/.'+c))
    sh('pm disable-user com.android.settings/.development.DevelopmentSettingsDisabledActivity')
    main(); sh(f'pm grant {P} android.permission.POST_NOTIFICATIONS'); time.sleep(1)
    say('conectar',tap('^Conectar$')); time.sleep(6); shot('2-ajustes'); say(texts()[:40]); say(sh('dumpsys activity activities | grep -E "topResumed|ResumedActivity"')); say(log('ActivityTaskManager.*(START|abort|Background)'))
    if not any('eveloper' in t for t in texts()): say(subprocess.run(['adb','shell',"am start -n 'com.android.settings/.Settings$DevelopmentSettingsDashboardActivity'"],capture_output=True,text=True).stdout); time.sleep(5); say('abierto a mano',texts()[:10])
    for _ in range(12):
        if any(re.search('Wireless debugging',t) for t in texts()): break
        sh('input swipe 540 1800 540 700 300'); time.sleep(1)
    say('entra',tap('^Wireless debugging')); time.sleep(2); say(texts()[:20])
    say('enciende',tap('Use wireless debugging')); time.sleep(2); say(texts()[:20])
    tap('Always allow',3); say('permite',tap('(?i)^allow$',6)); time.sleep(3); shot('3-inalambrica'); say(texts()[:20])
    say('codigo',tap('Pair device with pairing code')); time.sleep(4); shot('4-codigo'); t=texts(); say(t)
    code=next((x for x in t if x and re.fullmatch(r'\d{6}',x)),None); say('CODIGO',code)
    sh('cmd statusbar expand-notifications'); time.sleep(3); shot('5-notificacion'); say(texts()[:30])
    if not tap('Escribir código',4):
        ns=nodes(); y=next((int(re.findall(r'\d+',n.get('bounds'))[1]) for n in ns if 'Escribe el código' in (n.get('text') or '')),None)
        ex=[n for n in ns if (n.get('content-desc') or '')=='Expand']
        if y and ex:
            n=min(ex,key=lambda n:abs(int(re.findall(r'\d+',n.get('bounds'))[1])-y)); q,w,e,r=map(int,re.findall(r'\d+',n.get('bounds'))); sh(f'input tap {(q+e)//2} {(w+r)//2}'); time.sleep(2)
    if not tap('Escribir código',5):
        tap('Escribe el código',3); say('segundo intento',tap('Escribir código',4))
    sh(f'input text {code}'); time.sleep(1); sh('input keyevent 66'); time.sleep(2); shot('6-escrito')
    tap('(?i)^(send|enviar)',3); time.sleep(20); shot('7-conectada'); say(texts()[:30])
    say(log('BecasAuto|AnyAuto|PairingConn')); say('motor vivo:',sh('ps -A | grep becasauto_motor'))
step('vinculacion real',b)
def c():
    sh('cmd statusbar collapse'); sh('input keyevent 3'); time.sleep(1)
    if 'becasauto_motor' not in sh('ps -A'):
        ap=sh(f'pm path {P}').split(':')[1]
        subprocess.run(['adb','shell',f"CLASSPATH='{ap}' setsid app_process /system/bin --nice-name=becasauto_motor {P}.MotorMain </dev/null >/dev/null 2>&1 &"],timeout=20); say('arranque manual')
    main(); time.sleep(8); say('motor:',sh('ps -A | grep becasauto_motor')); shot('8-motor'); say(texts()); say(log('BecasAuto.motor|AnyAuto|FATAL'))
step('motor',c)
def d():
    sh(f'am broadcast -n {P}/.Headless --ei w 1280 --ei h 720 --es app {P}/.HomeActivity'); time.sleep(8); car('9-auto-sin-ubicacion')
    for p in ('ACCESS_FINE_LOCATION','ACCESS_COARSE_LOCATION','ACCESS_BACKGROUND_LOCATION'): sh(f'pm grant {P} android.permission.{p}')
    sh(f'am broadcast -n {P}/.Headless --ei w 1280 --ei h 720 --es app com.android.settings/.Settings'); time.sleep(6); car('10-auto-ajustes')
    sh(f'am broadcast -n {P}/.Headless --ei w 1280 --ei h 720 --es app {P}/.HomeActivity'); time.sleep(6); car('11-auto-inicio')
    for i in range(8): subprocess.run(['adb','emu','geo','fix',str(-78.48+i*0.0003),'-0.18','2800','8','40'],capture_output=True); time.sleep(1)
    time.sleep(1); car('12-auto-en-marcha'); say(log('auto en marcha|auto detenido'))
    for i in range(8): subprocess.run(['adb','emu','geo','fix','-78.47','-0.18','2800','8','0'],capture_output=True); time.sleep(1)
    time.sleep(1); car('13-auto-detenido'); say(log('auto en marcha|auto detenido|FATAL|AnyAuto.shell'))
step('pantalla del auto',d)
def h():
    sh(f'am broadcast -n {P}/.Headless --ez stop true'); time.sleep(1)
    main(); sh('input swipe 540 600 540 1900 200'); time.sleep(1); shot('17-principal')
    say('abre pantallas',tap('Computadora')); time.sleep(2); say('enciende',tap('^Encender$')); time.sleep(4); shot('18-pantallas'); t=texts(); say(t)
    pin=next((x for x in t if re.fullmatch(r'\d{6}',x)),None); say('PIN',pin)
    subprocess.run(['adb','forward','tcp:8765','tcp:8765'])
    say(subprocess.run(['node','pruebas/pc.js',pin or '000000'],capture_output=True,text=True,timeout=120).stdout)
    say(log('BecasAuto.pc|AnyAuto: opened|car screen')); shot('19-pantallas-conectada')
    tap('^Apagar$'); sh('settings put global overlay_display_devices 1280x720/213'); time.sleep(7); shot('20-monitor'); say(texts()); say(log('E/AndroidRuntime'))
    sh('input swipe 300 1100 700 1000 400'); time.sleep(1); sh('input tap 500 1200'); time.sleep(3); shot('21-monitor-clic')
    sh('settings delete global overlay_display_devices'); time.sleep(2); sh('input keyevent 4'); time.sleep(1)
step('computadora y monitor',h)
def e():
    sh('am force-stop com.android.settings')
    sh(f'am broadcast -n {P}/.Headless --ez stop true'); time.sleep(2); pid=sh(f'pidof {P}'); sh(f'am force-stop {P}'); time.sleep(4); say('tras cerrar, motor:',sh('ps -A | grep becasauto_motor')); main(); time.sleep(6); say(log('BecasAuto.motor|motor propio')); say(texts()[:8])
step('reconecta tras cerrar la app',e)
def f():
    say('instalar',tap('^Instalar$')); time.sleep(4); shot('14-instalador'); say(texts()[:20])
    if tap('Allow from this source',3): sh('input keyevent 4'); time.sleep(1); main(); tap('^Instalar$'); time.sleep(4)
    say('confirma',tap('(?i)^(update|install)$')); time.sleep(12); shot('15-instalada'); say(sh(f'dumpsys package {P} | grep -iE "installerPackageName|initiatingPackage|installInitiat|versionCode"'))
    main(); time.sleep(6); shot('16-final'); say(texts()); say('motor',sh('ps -A | grep becasauto_motor'))
step('instalar para el auto',f)
def f2():
    if 'installerPackageName=com.android.vending' in sh(f'dumpsys package {P} | grep installerPackageName'): return
    say('segunda vez',tap('^Instalar$')); time.sleep(4); say(texts()[:10])
    if tap('Allow from this source',3): sh('input keyevent 4'); time.sleep(1); main(); tap('^Instalar$'); time.sleep(4)
    say('confirma',tap('(?i)^(update|install)$')); time.sleep(12); say(sh(f'dumpsys package {P} | grep -iE "installerPackageName|initiatingPackage"')); main(); time.sleep(4)
step('instalar, otra via',f2)
def g():
    say(sh(f'dumpsys package {P} | grep WRITE_SECURE'))
    sh('settings put global adb_wifi_enabled 0'); sh('pkill -f becasauto_motor'); time.sleep(1); say('muerto:',repr(sh('ps -A | grep becasauto_motor'))); main(); time.sleep(30)
    say('revive solo:',sh('ps -A | grep becasauto_motor')); say(texts()[:8]); say(log('BecasAuto.motor|motor propio')); say('wifi debug',sh('settings get global adb_wifi_enabled'))
step('revive solo',g)
say('\n===== cierres'); say(log('E/AndroidRuntime')[:6000])
subprocess.run('adb logcat -d > r/logcat.txt',shell=True); LOG.close()
