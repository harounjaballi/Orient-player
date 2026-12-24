import subprocess as sp, re, time, sqlite3, os, base64, sys
PKG='com.aistudio.orientplayer.vqrxmk'; D=f'/data/data/{PKG}'
def adb(*a,ok=False,b=False):
    r=sp.run(['adb',*a],capture_output=True); o=r.stdout if b else (r.stdout+r.stderr).decode(errors='replace')
    if r.returncode and not ok: print('ERR',a,o[-300:])
    return o
sh=lambda c,**k: adb('shell',c,**k)
def shot(n):
    d=adb('exec-out','screencap -p',b=True); open('/tmp/s.png','wb').write(d)
    from PIL import Image; import io
    try: i=Image.open('/tmp/s.png').convert('RGB'); i.thumbnail((1000,1000)); f=io.BytesIO(); i.save(f,'JPEG',quality=70)
    except Exception as e: return print('shot',e)
    e=base64.b64encode(f.getvalue()).decode()
    for k in range(0,len(e),4000): print(f'IMG:{n}:{e[k:k+4000]}')
def tap(text,tries=8):
    for _ in range(tries):
        sh('uiautomator dump /sdcard/u.xml',ok=True); x=sh('cat /sdcard/u.xml',ok=True)
        m=re.search(r'(?:text|content-desc)="'+text+r'[^"]*"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
        if m: a=list(map(int,m.groups())); sh(f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}'); return True
        time.sleep(1.5)
    print('INTROUVABLE',text,re.findall(r'text="([^"]+)"',x)[:20]); return False
def ident():
    x=sh(f'cat {D}/shared_prefs/orient_player_secure_identity.xml'); return dict(re.findall(r'name="(\w+)">([^<]+)<',x))
def cpu():
    pid=sh(f'pidof {PKG}').split()[0]; f=sh(f'cat /proc/{pid}/stat').rsplit(')',1)[1].split(); return (int(f[11])+int(f[12]))/100
def lecture(): return len(re.findall(r'package=?:?\s*'+PKG,'')) or sh('dumpsys audio').count('state:started')
def start():
    sh(f'am force-stop {PKG}'); time.sleep(1.5); o=sh(f'am start -W -n {PKG}/com.example.MainActivity'); m=re.search(r'TotalTime: (\d+)',o); return int(m[1]) if m else o

old,new=sys.argv[1:3]
def textes():
    sh('uiautomator dump /sdcard/u.xml',ok=True); return [t for t in re.findall(r'text="([^"]+)"',sh('cat /sdcard/u.xml'))]
def version(): return re.search(r'versionName=(\S+)',sh(f'dumpsys package {PKG}'))[1]
adb('root'); time.sleep(4); adb('wait-for-device'); sh('settings put system accelerometer_rotation 0; settings put system user_rotation 1')
adb('install','-r',old); start(); time.sleep(12); print('RES ancienne',version()); tap('Refresh'); time.sleep(6); shot('v_1_ancienne')
print('RES maj:',adb('install','-r',new).strip()[-60:]); start(); time.sleep(12); print('RES nouvelle',version(),textes()[:8]); shot('v_2_nouvelle')
sh('input keyevent KEYCODE_MENU'); time.sleep(3); print('RES menu',textes()[:14]); shot('v_3_menu')
tap('Paramètres'); time.sleep(4); print('RES parametres',textes()[:14]); shot('v_4_parametres')
tap('English'); time.sleep(3); print('RES anglais',textes()[:14]); shot('v_5_anglais')
tap('Ocean'); time.sleep(3); shot('v_6_ocean')
tap('AMOLED'); time.sleep(3); shot('v_7_amoled')
tap('العربية'); time.sleep(3); print('RES arabe',textes()[:14]); shot('v_8_arabe')
start(); time.sleep(9); print('RES apres redemarrage',textes()[:14]); shot('v_9_redemarrage')
print('RES plantages',adb('logcat','-d','-b','crash').count('FATAL EXCEPTION'))
