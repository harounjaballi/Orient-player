import subprocess,time,re,os,sys
P='com.aistudio.orientplayer.vqrxmk'; O='app/build/captures'; os.makedirs(O,exist_ok=True)
def sh(*a):
    try: return subprocess.run(['adb',*a],capture_output=True,timeout=90).stdout.decode(errors='ignore')
    except subprocess.TimeoutExpired: return ''
key=lambda k: sh('shell','input','keyevent',k)
def shot(n): sh('shell','screencap','-p','/data/local/tmp/s.png'); sh('pull','/data/local/tmp/s.png',f'{O}/{n}.png')
def start(*x): sh('shell','am','force-stop',P); sh('shell','am','start','-W','-n',P+'/com.example.MainActivity',*x)
def now(): return float(sh('shell','date','+%s.%N')[:14])
def mesure(tag,nom,*keys):
    sh('logcat','-c'); t=now()
    for k in keys: key(k)
    time.sleep(8); l=re.findall(r'(\d+\.\d+)\s+\d+\s+\d+ [ID] ORIENT\s*: (.*)',sh('logcat','-d','-v','epoch','-s','ORIENT:D'))
    im=[float(a) for a,b in l if 'IMAGE' in b]; op=[float(a) for a,b in l if 'ouvre' in b]
    print(f'[{tag}] {nom}: image apres touche={im[0]-t if im else None} connexions={len(op)} image apres ouverture={(im[0]-op[0]) if im and op else None}',[(round(float(a)-t,2),b[:70]) for a,b in l if any(w in b for w in ('IMAGE','ouvre','surface','decoder','Decoder','renderedFirst','dropped','state','isPlaying','discont'))][:26],flush=True)
import xml.etree.ElementTree as X
def arbre():
    sh('shell','rm','/data/local/tmp/u.xml'); sh('shell','uiautomator','dump','/data/local/tmp/u.xml'); return sh('shell','cat','/data/local/tmp/u.xml')
def etat(nom):
    t=arbre()
    try: n=list(X.fromstring(t).iter('node'))
    except Exception: return print('[apres]',nom,'?',t[:80])
    f=[e for e in n if e.get('focused')=='true']; tx=[e.get('text') for e in n if e.get('text')]
    print('[apres]',nom,'| focus:',' '.join(x for x in [y.get('text') or y.get('content-desc') for y in f[-1].iter('node')] if x)[:50] if f else 'RIEN','| menu:',any('Toutes' in x for x in tx),'| textes:',tx[:4],flush=True)
def joue(): return re.findall(r'(state \[.*(?:READY|IDLE|ENDED|BUFFERING)|isPlaying \[.*(?:true|false))',sh('logcat','-d','-s','ORIENT:D'))[-3:]
say=lambda *a: print('[apres]',*a,flush=True)
def touche(t):
    for e in reversed(list(X.fromstring(arbre()).iter('node'))):
        if t in (e.get('content-desc') or '')+(e.get('text') or ''):
            a=list(map(int,re.findall(r'\d+',e.get('bounds')))); sh('shell','input','tap',str((a[0]+a[2])//2),str((a[1]+a[3])//2)); return True
    return False
def rapports(): return [l for l in open('serveur.log').read().split('\n') if 'RAPPORT' in l]

import statistics
def zaps(tag):
    im=[];dec=0;con=[]
    for i in range(12):
        sh('logcat','-c'); t=now(); key('KEYCODE_CHANNEL_DOWN'); time.sleep(5)
        l=re.findall(r'(\d+\.\d+)\s+\d+\s+\d+ [A-Z] ORIENT\s*: (.*)',sh('logcat','-d','-v','epoch','-s','ORIENT:D'))
        o=[float(a) for a,b in l if 'ouvre' in b]; g=[float(a) for a,b in l if 'IMAGE' in b and o and float(a)>=o[0]]; d=[b for a,b in l if 'videoDecoderInitialized' in b]; dec+=len(d)
        if g: im.append(g[0]-t); con.append(g[0]-o[0])
        if i==0: print('['+tag+'] detail',[(round(float(a)-t,2),b[:80]) for a,b in l][:30],flush=True)
    print('['+tag+'] zaps',len(im),'mediane touche->image',round(statistics.median(im),2) if im else None,'ouverture->image',round(statistics.median(con),2) if con else None,'decodeurs crees',dec,[round(x,2) for x in con],flush=True)



n=[0]
def S(nom,w=1.5): time.sleep(w); n[0]+=1; shot(nom); say('capture',nom)
def va(tab,w=9): start('--es','tab',tab); time.sleep(w)
K=lambda *k:[(key('KEYCODE_'+x),time.sleep(.5)) for x in k]
def T(nom,f):
    try: f()
    except Exception as x: say('ERREUR',nom,repr(x)[:150])

sh('install','apres.apk'); start(); time.sleep(12); K('DPAD_CENTER'); time.sleep(40)
def cherche(t):
    for k in range(4):
        if touche(t): return True
        time.sleep(1)
    say('PAS TROUVE',t); return False

va('LIVE_TV',10); cherche('Stade Un HD'); time.sleep(3); cherche('Plein écran'); time.sleep(9)
K('DPAD_LEFT','DPAD_LEFT'); S('lecteur',.7); K('DPAD_CENTER'); S('audio',1.2); K('BACK'); time.sleep(1)
K('DPAD_RIGHT'); S('lecteur2',.5); cherche('inuterie'); S('minuterie',1.2)
va('MOVIES',10); cherche('Orbite'); time.sleep(2); cherche('Regarder'); time.sleep(25); K('DPAD_UP','DPAD_UP'); S('film_lecture',.8)
va('SEARCH',9); cherche('Tapez le nom'); time.sleep(1.5); sh('shell','input','text','dune'); time.sleep(3); S('recherche0',1); K('ENTER'); S('recherche',2); K('ESCAPE'); S('recherche2',1.5)
start(); time.sleep(12); K('DPAD_DOWN','MENU'); S('menu',2)
