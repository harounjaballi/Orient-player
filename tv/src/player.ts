import type { Channel } from './catalog.ts'
import { needsRelay, relayed } from './net.ts'
import { keepScreenOn, platform } from './platform.ts'

declare const webapis: any
type Events = { onPlaying: () => void; onError: () => void; onEnded?: () => void }
interface Engine {
  start(url: string, events: Events): void
  stop(): void
  /** Position en secondes, pour voir qu'une image est figée. */
  position(): number
  duration(): number
  seek(seconds: number): void
  pause(): void
  resume(): void
}

/** Lecteur de Samsung : il lit le HLS et le MPEG-TS avec la puce de la télé, derrière la page. */
class SamsungEngine implements Engine {
  private time = 0
  private open = false
  start(url: string, events: Events) {
    const player = webapis.avplay
    try {
      player.open(url)
      this.open = true
      player.setDisplayRect(0, 0, 1920, 1080)
      player.setDisplayMethod('PLAYER_DISPLAY_MODE_LETTER_BOX')
      player.setListener({
        oncurrentplaytime: (ms: number) => { this.time = ms / 1000 },
        onerror: () => { if (this.open) events.onError() },
        onstreamcompleted: () => { if (this.open) (events.onEnded || events.onError)() }
      })
      player.prepareAsync(() => { if (this.open) { player.play(); events.onPlaying() } }, () => { if (this.open) events.onError() })
    } catch {
      setTimeout(() => { if (this.open) events.onError() }, 0)
      this.open = true
    }
  }
  stop() {
    this.open = false
    try { webapis.avplay.stop() } catch { /* pas encore lancé */ }
    try { webapis.avplay.close() } catch { /* déjà fermé */ }
  }
  position() { return this.time }
  duration() { try { return webapis.avplay.getDuration() / 1000 } catch { return 0 } }
  seek(seconds: number) { try { webapis.avplay.seekTo(Math.round(seconds * 1000)); this.time = seconds } catch { /* le film continue où il en est */ } }
  pause() { try { webapis.avplay.pause() } catch { /* pas en lecture */ } }
  resume() { try { webapis.avplay.play() } catch { /* déjà en lecture */ } }
}

function script(name: string): Promise<void> {
  return new Promise((resolve, reject) => {
    const element = document.createElement('script')
    element.src = name
    element.onload = () => resolve()
    element.onerror = () => { element.remove(); reject(new Error(name)) }
    document.head.appendChild(element)
  })
}

/** Balise vidéo : directement (LG, VIDAA), ou avec une bibliothèque quand la télé ne connaît pas le format. */
class VideoEngine implements Engine {
  private video: HTMLVideoElement | null = null
  private library: { destroy(): void } | null = null
  constructor(private readonly kind: 'native' | 'hls' | 'mpegts', private readonly holder: HTMLElement) {}

  async start(url: string, events: Events) {
    const video = document.createElement('video')
    this.video = video
    video.autoplay = true
    this.holder.appendChild(video)
    const alive = () => this.video === video
    video.addEventListener('playing', () => { if (alive()) events.onPlaying() })
    video.addEventListener('ended', () => { if (alive()) (events.onEnded || events.onError)() })
    video.addEventListener('error', () => { if (alive()) events.onError() })
    const w = window as any
    try {
      if (this.kind === 'native') {
        const source = document.createElement('source')
        source.src = url
        const type = /\.m3u8(?:\?|$)/i.test(url) ? 'application/vnd.apple.mpegurl' : /\.(?:mp4|m4v)(?:\?|$)/i.test(url) ? 'video/mp4' : /\.(?:mkv|avi|mov|webm)(?:\?|$)/i.test(url) ? '' : 'video/mp2t'
        if (type) source.type = type
        source.onerror = () => { if (alive()) events.onError() }
        video.appendChild(source)
      } else if (this.kind === 'hls') {
        if (!w.Hls) await script('hls.js')
        if (!alive()) return
        if (!w.Hls.isSupported()) throw new Error('hls')
        const hls = new w.Hls({ maxBufferLength: 20, backBufferLength: 10, manifestLoadingMaxRetry: 1 })
        this.library = hls
        hls.on(w.Hls.Events.ERROR, (_: unknown, data: { fatal: boolean }) => { if (data.fatal && alive()) events.onError() })
        hls.loadSource(url)
        hls.attachMedia(video)
      } else {
        if (!w.mpegts) await script('mpegts.js')
        if (!alive()) return
        if (!w.mpegts.isSupported()) throw new Error('mpegts')
        const player = w.mpegts.createPlayer({ type: 'mpegts', isLive: true, url }, { lazyLoad: false, autoCleanupSourceBuffer: true, liveBufferLatencyChasing: true, liveBufferLatencyMaxLatency: 6, liveBufferLatencyMinRemain: 2 })
        this.library = player
        player.on(w.mpegts.Events.ERROR, () => { if (alive()) events.onError() })
        player.attachMediaElement(video)
        player.load()
      }
      const playing = video.play()
      // Un navigateur de PC refuse parfois le son avant le premier clic.
      if (playing) playing.catch((error) => { if (alive() && error.name === 'NotAllowedError') { video.muted = true; video.play().catch(() => null) } })
    } catch {
      if (alive()) events.onError()
    }
  }
  stop() {
    const video = this.video
    this.video = null
    if (this.library) { try { this.library.destroy() } catch { /* déjà détruit */ } this.library = null }
    if (!video) return
    // Vider la source rend le décodeur : une télé n'en a souvent qu'un.
    try { video.pause() } catch { /* rien */ }
    while (video.firstChild) video.removeChild(video.firstChild)
    video.removeAttribute('src')
    try { video.load() } catch { /* rien */ }
    video.remove()
  }
  position() { return this.video ? this.video.currentTime : 0 }
  duration() { const value = this.video ? this.video.duration : 0; return isFinite(value) ? value : 0 }
  seek(seconds: number) { if (this.video) this.video.currentTime = seconds }
  pause() { if (this.video) this.video.pause() }
  resume() { if (this.video) { const playing = this.video.play(); if (playing) playing.catch(() => null) } }
}

type Attempt = { engine: () => Engine; url: string }
export type PlayerState = 'idle' | 'loading' | 'playing' | 'retrying' | 'failed'

const START_MS = 15_000
const FROZEN_MS = 8_000
const ROUNDS = 2

/** Essaie chaque façon de lire la chaîne ; une chaîne qui a déjà joué est relancée sans fin, en direct. */
export class LivePlayer {
  private engine: Engine | null = null
  private attempts: Attempt[] = []
  private at = 0
  private rounds = 0
  private hasPlayed = false
  private failures = 0
  private timer = 0
  private watch = 0
  state: PlayerState = 'idle'
  constructor(private readonly holder: HTMLElement, private readonly onState: (state: PlayerState) => void) {}

  play(channel: Channel) {
    this.stop()
    this.attempts = this.waysToPlay(channel)
    this.at = this.rounds = this.failures = 0
    this.hasPlayed = false
    keepScreenOn(true)
    this.launch('loading')
  }

  stop() {
    clearTimeout(this.timer)
    clearInterval(this.watch)
    if (this.engine) this.engine.stop()
    this.engine = null
    if (this.state !== 'idle') keepScreenOn(false)
    this.set('idle')
  }

  private set(state: PlayerState) {
    if (this.state === state) return
    this.state = state
    this.onState(state)
  }

  private waysToPlay(channel: Channel): Attempt[] {
    if (platform === 'tizen') return channel.urls.slice().reverse().map((url) => ({ url, engine: () => new SamsungEngine() }))
    const ways: Attempt[] = []
    const add = (kind: 'native' | 'hls' | 'mpegts', url: string) => ways.push({ url, engine: () => new VideoEngine(kind, this.holder) })
    for (const url of channel.urls) {
      const other = relayed(url)
      const playlist = /\.m3u8(?:\?|$)/i.test(url)
      const library = playlist ? 'hls' : 'mpegts'
      if (platform !== 'web') add('native', url)
      if (platform === 'webos') continue
      if (other && needsRelay) add(library, other)
      add(library, url)
      if (other && !needsRelay) add(library, other)
    }
    return ways
  }

  private launch(state: PlayerState) {
    clearTimeout(this.timer)
    clearInterval(this.watch)
    if (this.engine) this.engine.stop()
    const attempt = this.attempts[this.at]
    const engine = attempt.engine()
    this.engine = engine
    this.set(state)
    const fail = () => { if (this.engine === engine) this.failed() }
    this.timer = window.setTimeout(fail, START_MS)
    engine.start(attempt.url, {
      onError: fail,
      onPlaying: () => {
        if (this.engine !== engine) return
        clearTimeout(this.timer)
        this.hasPlayed = true
        this.set('playing')
        clearInterval(this.watch)
        let last = -1, since = Date.now()
        this.watch = window.setInterval(() => {
          const position = engine.position()
          if (position !== last) {
            last = position
            since = Date.now()
            this.failures = 0
          } else if (Date.now() - since > FROZEN_MS) fail()
        }, 1000)
      }
    })
  }

  private failed() {
    clearTimeout(this.timer)
    clearInterval(this.watch)
    if (this.engine) this.engine.stop()
    this.engine = null
    if (this.hasPlayed) {
      this.failures++
      this.set('retrying')
      this.timer = window.setTimeout(() => this.launch('retrying'), Math.min(500 * this.failures, 5_000))
      return
    }
    this.at++
    if (this.at >= this.attempts.length) {
      this.at = 0
      if (++this.rounds >= ROUNDS) { keepScreenOn(false); return this.set('failed') }
    }
    this.timer = window.setTimeout(() => this.launch('loading'), 300)
  }
}

export type FilmState = 'idle' | 'loading' | 'playing' | 'paused' | 'ended' | 'failed'
const FILM_START_MS = 30_000
const FILM_FROZEN_MS = 20_000

/** Film ou épisode : pause, avance, reprise. Après une coupure, il repart de l'endroit où il s'était arrêté. */
export class FilmPlayer {
  private engine: Engine | null = null
  private attempts: Attempt[] = []
  private at = 0
  private restarts = 0
  private timer = 0
  private watch = 0
  private place = 0
  private length = 0
  state: FilmState = 'idle'
  constructor(private readonly holder: HTMLElement, private readonly onState: (state: FilmState) => void) {}

  get position() { return this.place }
  get duration() { return this.length }

  play(url: string, from: number) {
    this.stop()
    this.attempts = this.waysToPlay(url)
    this.at = this.restarts = this.length = 0
    this.place = from
    keepScreenOn(true)
    this.launch()
  }
  stop() {
    this.halt()
    if (this.state !== 'idle') keepScreenOn(false)
    this.set('idle')
  }
  toggle() {
    if (!this.engine) return
    if (this.state === 'playing') { this.engine.pause(); keepScreenOn(false); this.set('paused') }
    else if (this.state === 'paused') { this.engine.resume(); keepScreenOn(true); this.set('playing') }
  }
  seek(seconds: number) {
    if (!this.engine || (this.state !== 'playing' && this.state !== 'paused')) return
    this.place = seconds
    this.engine.seek(seconds)
  }

  private set(state: FilmState) { if (this.state !== state) { this.state = state; this.onState(state) } }
  private halt() {
    clearTimeout(this.timer)
    clearInterval(this.watch)
    if (this.engine) this.engine.stop()
    this.engine = null
  }
  private waysToPlay(url: string): Attempt[] {
    if (platform === 'tizen') return [{ url, engine: () => new SamsungEngine() }]
    const other = relayed(url)
    const ways: Attempt[] = []
    const add = (kind: 'native' | 'hls', address: string) => ways.push({ url: address, engine: () => new VideoEngine(kind, this.holder) })
    const playlist = /\.m3u8(?:\?|$)/i.test(url)
    if (!playlist || platform !== 'web') add('native', url)
    if (!playlist && other) add('native', other)
    if (playlist && platform !== 'webos') { add('hls', url); if (other) add('hls', other) }
    return ways
  }
  private launch() {
    this.halt()
    const attempt = this.attempts[this.at]
    const engine = attempt.engine()
    const from = this.place
    let started = false
    this.engine = engine
    this.set('loading')
    const fail = () => { if (this.engine === engine) this.failed(started) }
    this.timer = window.setTimeout(fail, FILM_START_MS)
    engine.start(attempt.url, {
      onError: fail,
      onEnded: () => {
        if (this.engine !== engine) return
        // Certains lecteurs annoncent la fin quand la connexion se coupe.
        if (this.length && this.place < this.length - 60) return fail()
        this.halt()
        keepScreenOn(false)
        this.set('ended')
      },
      onPlaying: () => {
        if (this.engine !== engine || started) return
        started = true
        clearTimeout(this.timer)
        if (from > 1) engine.seek(from)
        this.set('playing')
        let last = -1, since = Date.now()
        this.watch = window.setInterval(() => {
          const now = engine.position()
          this.length = engine.duration() || this.length
          if (this.state === 'paused') { since = Date.now(); return }
          if (now !== last) {
            if (last >= 0 && now > last) { this.place = now; this.restarts = 0 }
            last = now
            since = Date.now()
          } else if (Date.now() - since > FILM_FROZEN_MS) fail()
        }, 500)
      }
    })
  }
  private failed(started: boolean) {
    this.halt()
    if (started ? ++this.restarts > 4 : ++this.at >= this.attempts.length) {
      this.at = 0
      keepScreenOn(false)
      return this.set('failed')
    }
    this.set('loading')
    this.timer = window.setTimeout(() => this.launch(), started ? 1500 * this.restarts : 300)
  }
}
