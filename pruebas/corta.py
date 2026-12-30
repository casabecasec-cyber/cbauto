import subprocess,time,re,os
os.makedirs('r',exist_ok=True); L=open('r/informe.txt','a'); P='ec.becas.auto'; B=f'am broadcast -n {P}/.Headless '
def say(*a): print(*a,flush=True); print(*a,file=L,flush=True)
def sh(c,t=60):
    try: return subprocess.run(['adb','shell',c],capture_output=True,text=True,errors='replace',timeout=t).stdout.strip()
    except subprocess.TimeoutExpired: return 'TIEMPO'
sh('logcat -G 16M'); time.sleep(25); say('android',sh('getprop ro.build.version.release'))
for _ in range(3):
    r=subprocess.run(['adb','install','-r','becasauto.apk'],capture_output=True,text=True); say(r.stdout,r.stderr[:200])
    if 'Success' in r.stdout: break
    time.sleep(15)
for p in ('ACCESS_FINE_LOCATION','ACCESS_COARSE_LOCATION','ACCESS_BACKGROUND_LOCATION','POST_NOTIFICATIONS'): sh(f'pm grant {P} android.permission.{p}')
S=os.environ.get('SUAVE','0'); sh('setprop debug.becasauto.negro '+S); say('imita samsung',S); sh('setprop debug.becasauto.protegida com.google.android.deskclock')
sh(B+'--ez animado false'); sh('settings put system screen_off_timeout 15000')
sh('am start -n com.android.settings/.Settings'); time.sleep(5)
sh(f'am start -n {P}/.MainActivity'); time.sleep(6)
ap=''
for _ in range(6):
    o=sh(f'pm path {P}')
    if ':' in o: ap=o.split(':')[1]; break
    say('pm path:',o); time.sleep(10)
import shlex; M=f"trap '' HUP; CLASSPATH='{ap}' setsid app_process /system/bin --nice-name=becasauto_motor {P}.MotorMain </dev/null >/dev/null 2>&1 & sleep 2"; os.environ['MOTOR']='adb shell '+shlex.quote(M); subprocess.run(['adb','shell',M],timeout=60)
time.sleep(8); say('motor',sh('ps -A | grep becasauto_motor'))
sh(B+'--ez pc true'); time.sleep(5); o=sh(B+'--ez pc true'); pin=(re.findall(r'data="(\d{6})"',o) or ['000000'])[0]; say('PIN',pin,o[-120:])
subprocess.run(['adb','forward','tcp:8765','tcp:8765'])
try: r=subprocess.run(['node','pruebas/pc.js',pin],capture_output=True,text=True,timeout=500); say(r.stdout,r.stderr[:500])
except subprocess.TimeoutExpired as e: say('LENTO',(e.stdout or b'').decode())
sh('input keyevent 224'); sh('wm dismiss-keyguard'); sh(f'am start -n {P}/.MainActivity'); time.sleep(4)
subprocess.run('adb exec-out screencap -p > r/50-principal.png; adb logcat -d > r/logcat.txt',shell=True)
say(chr(10).join(l for l in open('r/logcat.txt',errors='replace') if re.search(r'AnyAuto|BecasAuto|E AndroidRuntime',l))[-9000:]); L.close()
