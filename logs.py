import re
p='app/src/main/java/com/example/ui/player/OrientVideoPlayer.kt'; s=open(p).read()
s=s.replace('override fun onPlaybackStateChanged(playbackState: Int) {','override fun onRenderedFirstFrame() { android.util.Log.i("ORIENT", "IMAGE") }\n            override fun onPlaybackStateChanged(playbackState: Int) {\n                android.util.Log.i("ORIENT", "etat $playbackState")')
s=re.sub(r'\n(\s+)((?:miniP|p)layer\.setMediaItem\()',r'\n\1android.util.Log.i("ORIENT", "ouvre")\n\1\2',s); open(p,'w').write(s)
p='app/src/main/java/com/example/MainActivity.kt'; s=open(p).read()
if '"xt"' not in s:
    s=s.replace('''        enableEdgeToEdge()
''','''        enableEdgeToEdge()
        intent.getStringExtra("tab")?.let { androidx.lifecycle.ViewModelProvider(this)[OrientViewModel::class.java].selectTab(com.example.ui.viewmodel.OrientNavTab.valueOf(it)) }
        intent.getStringExtra("xt")?.let {
            androidx.lifecycle.ViewModelProvider(this)[OrientViewModel::class.java]
                .addPlaylist("Test", com.example.data.local.PlaylistProtocol.XTREAM, it, "u", "p", "")
        }
''',1); open(p,'w').write(s)
p='app/src/main/java/com/example/ui/player/PlayerEngine.kt'; s=open(p).read()
s=s.replace('.setSeekForwardIncrementMs(10_000L).build()','.setSeekForwardIncrementMs(10_000L).build().also { it.addAnalyticsListener(androidx.media3.exoplayer.util.EventLogger("ORIENT")) }'); open(p,'w').write(s)
p='app/src/main/java/com/example/ui/viewmodel/OrientViewModel.kt'; s=open(p).read()
s=s.replace("        val newView = positionMs >= VIEW_THRESHOLD_MS && isFirstView(active)\n","        val newView = positionMs >= VIEW_THRESHOLD_MS && isFirstView(active)\n        android.util.Log.i(\"ORIENT\", \"enregistre ${active.title} a $resumeAt sur $durationMs\")\n",1)
s=s.replace("startPositionMs = startPos\n","startPositionMs = startPos.also { android.util.Log.i(\"ORIENT\", \"demarre a $it\") }\n"); open(p,'w').write(s)
p='app/src/main/java/com/example/remote/OrientRemote.kt'; s=open(p).read()
s=s.replace('        address = if (ip','        val shown = address\n        address = if (ip',1).replace(' else null\n    }\n\n    fun closePairing',' else null\n        android.util.Log.i("ORIENT", "code $address")\n    }\n\n    fun closePairing',1); open(p,'w').write(s)

p='app/src/main/java/com/example/core/AppUpdater.kt'; s=open(p).read(); open(p,'w').write(s.replace('https://github.com/harounjaballi/Orient-player/releases','http://10.0.2.2:9'))

p='app/src/main/java/com/example/data/remote/SupabaseService.kt'; s=open(p).read(); assert 'startsWith("https://")' in s; open(p,'w').write(s.replace('startsWith("https://")','startsWith("http")'))
open('.env','w').write('SUPABASE_URL=http://10.0.2.2:8000\nSUPABASE_ANON_KEY=cle-de-test-assez-longue-123456\nCLIENT_SITE_URL=https://orient-player-client.vercel.app\n')
p='app/src/main/java/com/example/MainActivity.kt'; s=open(p).read(); a='        enableEdgeToEdge()\n'; assert a in s
s=s.replace(a,a+'        if (intent.getBooleanExtra("derniere", false)) androidx.lifecycle.ViewModelProvider(this)[OrientViewModel::class.java].setStartOnLastChannel(true)\n        if (intent.getBooleanExtra("natif", false)) kotlin.concurrent.thread { Thread.sleep(2500); android.system.Os.kill(android.system.Os.getpid(), 11) }\n        if (intent.getBooleanExtra("plante", false)) throw IllegalStateException("essai http://serveur.tv:80/live/jean/secret/1.ts")\n',1); open(p,'w').write(s)

p='app/src/main/java/com/example/MainActivity.kt'; s=open(p).read(); a='    override fun onNewIntent'
s=s.replace(a,'    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean { if (event.keyCode == 172) android.util.Log.i("ORIENT", "TOUCHE GUIDE " + event.action); return super.dispatchKeyEvent(event) }\n\n'+a,1); open(p,'w').write(s)
