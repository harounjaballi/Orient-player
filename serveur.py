import http.server,json,time,os,re,base64
D=open('demo_v.ts','rb').read(); BPS=len(D)/120; T0=time.time(); segs=sorted(os.listdir('demo_seg'))
C=['Atlas Info HD', 'Stade Un HD', 'Ciné Soir', 'Terra Docs', 'Kids Comète', 'Musique Plus', 'Cuisine du Sud', 'Rétro Séries', 'Stade Deux HD', 'Horizon Voyage', 'Matin Calme', 'Labo Sciences', 'Nuit Jazz', 'Histoire Vive']; P={2: ['Finale de la coupe', 'Avant-match', 'Le grand débrief', 'Foot en salle'], 1: ['Le journal', 'La météo', 'Grand angle', 'Débat du soir'], 3: ['Les Dunes bleues', 'Dernier quai', 'Orbite', 'Nuit blanche à Sfax'], 4: ['Oasis du sud', 'Abysses', 'Les bâtisseurs', 'Forêts de nuit'], 5: ['Petite Comète', 'Le club des curieux', 'Mes premières étoiles', 'Atelier pliage'], 6: ['Concert acoustique', 'Top du mois', 'Session live', 'Oud et cordes'], 7: ['Tajines du dimanche', 'Marché du matin', 'Pains du monde', 'Dessert minute']}; FF=['Les Dunes bleues', 'Dernier quai', 'Nuit blanche à Sfax', 'Le Gardien du phare', 'Orbite', 'Course contre la pluie', 'La Maison aux oliviers', 'Signal perdu', 'Petite Comète', 'Sous la médina']
N=['FR - TF1 FHD','AR: beIN SPORTS 1 HD','AR: beIN SPORTS 2 HD','FR - Canal+ Cinéma','FR - Canal+ Sport','Seulement TS','En panne']
class H(http.server.BaseHTTPRequestHandler):
    protocol_version='HTTP/1.1'
    def log_message(s,*a): pass
    def out(s,b,t='application/json',c=200): s.send_response(c); s.send_header('Content-Type',t); s.send_header('Content-Length',str(len(b))); s.end_headers(); s.wfile.write(b)
    def do_POST(s):
        b=json.loads(s.rfile.read(int(s.headers.get('Content-Length') or 0)) or '{}'); f=s.path.split('/')[-1]
        if f=='device_crash': print('RAPPORT',b['p_kind'],b['p_version'],b['p_android'],repr(b['p_trace'][:420]),flush=True)
        r={'device_sync':{'ok':True,'device':{'status':'ACTIVE','plan':'MONTH_12','expires_at_ms':int((T0+90*86400)*1000),'client_name':'Client exemple'},'playlists':[] if os.path.exists('sans_playlist') else [{'id':'p1','name':'Ma playlist','protocol':'XTREAM','server_url':'http://10.0.2.2:8000','username':'u','password':'p','stalker_mac':''}]},'device_notices':{'ok':True,'whatsapp':'','notices':[]}}.get(f,{'ok':True,'id':'p1'})
        s.out(json.dumps(r).encode())
    def do_GET(s):
        p=s.path; print(p[:90],flush=True)
        if 'player_api' in p:
            if 'live_categories' in p: r=[{"category_id":"3","category_name":"Sport"},{"category_id":"1","category_name":"Généraliste"},{"category_id":"4","category_name":"Cinéma"},{"category_id":"5","category_name":"Documentaires"},{"category_id":"6","category_name":"Jeunesse"}]
            elif 'live_streams' in p: r=[{"num":i,"name":C[i-1] if i<=len(C) else f"{C[i%14]} {i//14+1}","stream_id":i,"stream_icon":"","category_id":str([1,3,4,5,6,1,1,4,3,5,1,5,1,5][(i-1)%14])} for i in range(1,481)]
            elif 'get_vod_categories' in p: r=[{"category_id":"1","category_name":"Aventure"},{"category_id":"2","category_name":"Drame"},{"category_id":"3","category_name":"Science-fiction"}]
            elif 'get_vod_streams' in p: r=[{"stream_id":i,"name":FF[(i-1)%10],"stream_icon":f"http://10.0.2.2:8000/affiche/{i}.png" ,"category_id":str(1+i%3),"rating":str(round(7+(i*7%20)/10,1)),"added":str(1700000000-i),"container_extension":"mp4"} for i in range(1,11)]
            elif 'get_series_categories' in p: r=[{"category_id":"1","category_name":"Séries"}]
            elif 'get_series_info' in p: r={"info":{"plot":"Trois amis rouvrent un vieux café et découvrent un secret oublié.","cast":"A, B"},"episodes":{str(k):[{"id":str(k*100+e),"episode_num":e,"title":f"Épisode {e} de la saison {k}","season":k,"container_extension":"mp4","info":{"duration_secs":180}} for e in range(1,13)] for k in (1,2)}}
            elif 'get_series' in p: r=[{"series_id":i,"name":FF[(i+4)%10],"cover":f"http://10.0.2.2:8000/affiche/{(i+4)%10+1}.png","category_id":"1","rating":"7.5","last_modified":str(1700019990+i)} for i in range(1,11)]
            elif 'get_vod_info' in p: r={"info":{"plot":"Au bout d'un long voyage, deux inconnus suivent la lumière et découvrent une ville que personne n'avait dessinée sur les cartes. ","director":"Jean Exemple","cast":"Amel, Sami, Leïla","genre":"Aventure","duration_secs":7260,"releasedate":"2024-05-01","backdrop_path":["http://10.0.2.2:8000/affiche/9.png"]}}
            elif 'short_epg' in p:
                i=int(re.search(r'stream_id=(\d+)',p)[1]); t=int(time.time())//1800*1800; b=lambda x:base64.b64encode(x.encode()).decode()
                r={'epg_listings':[{'title':b(P.get((i-1)%7+1)[k%4]),'description':b('Une émission à suivre en direct.'),'start_timestamp':str(t+k*2700),'stop_timestamp':str(t+(k+1)*2700)} for k in range(int(re.search(r'limit=(\d+)',p)[1]))] }
            else: r={"user_info":{"auth":1,"status":"Active","active_cons":"1","max_connections":"2"}}
            return s.out(json.dumps(r).encode())
        m=re.match(r'/affiche/(\d+)',p)
        if m:
            return s.out(open('demo/aff/%d.png'%((int(m[1])-1)%10),'rb').read(),'image/png')
        if p.startswith('/movie/') or p.startswith('/series/'):
            if '/7.' in p or os.path.exists('/tmp/tv/coupure'): return s.out(b'',c=404)
            F=open('f.mp4','rb'); n=os.path.getsize('f.mp4'); g=re.match(r'bytes=(\d+)-(\d*)',s.headers.get('Range') or ''); a=int(g[1]) if g else 0; z=int(g[2]) if g and g[2] else n-1
            s.send_response(206 if g else 200); s.send_header('Content-Type','video/mp4'); s.send_header('Accept-Ranges','bytes'); s.send_header('Content-Length',str(z-a+1)); s.send_header('Content-Range',f'bytes {a}-{z}/{n}'); s.end_headers(); F.seek(a)
            try:
                left=z-a+1
                while left>0:
                    c=F.read(min(65536,left)); s.wfile.write(c); left-=len(c)
            except Exception: pass
            return
        if p=='/son.mp3': return s.out(open('/tmp/tv/son.mp3','rb').read(),'audio/mpeg')
        if p=='/logo.png': return s.out(open('/home/claude/orient-player/tv/public/icon80.png','rb').read(),'image/png')
        if os.path.exists('/tmp/tv/coupure') or '/7.' in p: return s.out(b'',c=503 if '/7.' not in p else 404)
        if re.search(r'/(3|4)\.(ts|m3u8)',p): time.sleep(9) # LENT
        if p.endswith('.m3u8') and '/6.' not in p:
            n=int((time.time()-T0)/4)+3
            return s.out(('#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:4\n#EXT-X-MEDIA-SEQUENCE:%d\n'%(n-3)+''.join(f'#EXT-X-DISCONTINUITY\n#EXTINF:4.0,\n/seg/{i}.ts\n' if i%len(segs)==0 else f'#EXTINF:4.0,\n/seg/{i}.ts\n' for i in range(n-3,n))).encode(),'application/x-mpegurl')
        m=re.match(r'/seg/(\d+)',p)
        if m: return s.out(open('demo_seg/'+segs[int(m[1])%len(segs)],'rb').read(),'video/mp2t')
        if p.endswith('.ts'):
            s.send_response(200); s.send_header('Content-Type','video/mp2t'); s.send_header('Connection','close'); s.end_headers(); st=time.time(); sent=0
            try:
                while sent<len(D) and not os.path.exists('/tmp/tv/coupure'):
                    want=int((time.time()-st+3)*BPS)
                    if want>sent: s.wfile.write(D[sent:want]); sent=want
                    time.sleep(.05)
            except Exception: pass
            s.close_connection=True; return
        s.out(b'',c=404)
http.server.ThreadingHTTPServer(('',8000),H).serve_forever()
