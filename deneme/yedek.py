import subprocess, threading, time, sys
P='io.github.tekno5005.ecreader'
def adb(*a):
    r=subprocess.run(['adb',*a],capture_output=True,timeout=180); return (r.stdout+r.stderr).decode(errors='replace')
def sh(c): return adb('shell',c)
adb('install','-r','/tmp/'+sys.argv[1]+'.apk')
sh('settings put global hidden_api_policy 1')
sh(f'am start -W -n {P}/.MainActivity'); time.sleep(6)
sh(f'run-as {P} sh -c "dd if=/dev/urandom of=files/dolgu bs=1048576 count=20"')
print(sh('bmgr enable true; bmgr list transports'))
for tr in ('android/com.android.internal.backup.LocalTransport','com.android.localtransport/.LocalTransport'): print(sh('bmgr transport '+tr))
bad=hit=alive=0; n=14
for i in range(n):
    sh(f'am start -W -n {P}/.MainActivity'); sh('input keyevent 3'); time.sleep(2); sh(f'am kill {P}'); time.sleep(1); sh('logcat -b all -c')
    out=[]
    t=threading.Thread(target=lambda: out.append(sh(f'bmgr backupnow {P}').strip()[-160:])); t.start()
    time.sleep(0.2+0.12*i); sh(f'am start -n {P}/.MainActivity'); t.join(); time.sleep(3)
    mode=sh('logcat -d -s YEDEKKIPI'); crash=sh('logcat -d -b crash'); top=sh('dumpsys activity activities | grep -m1 -i ResumedActivity')
    h='kisitli=true' in mode; c='Process: '+P in crash; a=P in top
    hit+=h; bad+=c; alive+=a
    print(i,'kisitli' if h else '-', 'COKTU' if c else 'ok','ekranda' if a else 'kapali',out)
    if h and hit<3: print('   ',mode.strip()[-200:], sh('logcat -d -s ActivityManager | grep -i "ecreader" | tail -6'))
    if c and bad<3: print(crash[-2500:])
print(f'SONUC: {n} acilis, {hit} kez yedekleme kipinde, {bad} cokme, {alive} kez sonunda ekranda')
