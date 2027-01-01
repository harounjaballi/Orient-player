import type { Channel } from './catalog.ts'
import { fastestFirst, formatWorked, isPlaylist, isUnproven } from './formats.ts'
import { needsRelay, relayed } from './net.ts'
import { isInLanguage, options } from './options.ts'
import { keepScreenOn, platform } from './platform.ts'

declare const webapis: any
type Events = { onPlaying: () => void; onError: () => void; onEnded?: () => void }
export type Track = { kind: 'audio' | 'text'; id: number; label: string; on: boolean }

/** Place de la vidéo, en unités de l'écran (19,2 sur 10,8). Null : plein écran. */
export type Box = { x: number; y: number; width: number; height: number }
let box: Box | null = null
export function placeVideo(holder: HTMLElement, next: Box | null) {
  box = next
  const style = holder.style
  style.left = next ? next.x + 'rem' : '0'
  style.top = next ? next.y + 'rem' : '0'
  style.width = next ? next.width + 'rem' : '100%'
  style.height = next ? next.height + 'rem' : '100%'
  if (platform === 'tizen') { try { sendBox() } catch { /* aucune vidéo ouverte */ } }
}
// Samsung compte toujours en 1920 sur 1080, quelle que soit la télé.
const sendBox = () => box ? webapis.avplay.setDisplayRect(Math.round(box.x * 100), Math.round(box.y * 100), Math.round(box.width * 100), Math.round(box.height * 100)) : webapis.avplay.setDisplayRect(0, 0, 1920, 1080)

/** Sous-titres de Samsung : la télé donne le texte, l'application l'affiche. */
const subtitle = document.createElement('div')
subtitle.className = 'subtitle'
let subtitleTimer = 0
function showSubtitle(text: string, ms: number) {
  clearTimeout(subtitleTimer)
  subtitle.textContent = text.replace(/<br\s*\/?>/gi, '\n').replace(/<[^>]+>/g, '')
  if (!subtitle.parentNode) document.body.appendChild(subtitle)
  subtitleTimer = window.setTimeout(() => { subtitle.textContent = '' }, ms || 4000)
}
interface Engine {
  start(url: string, events: Events): void
  stop(): void
  /** Position en secondes, pour voir qu'une image est figée. */
  position(): number
  duration(): number
  seek(seconds: number): void
  pause(): void
  resume(): void
  tracks(): Track[]
  /** Null : plus de sous-titres. */
  choose(kind: 'audio' | 'text', id: number | null): void
}

/** Lecteur de Samsung : il lit le HLS et le MPEG-TS avec la puce de la télé, derrière la page. */
class SamsungEngine implements Engine {
  private time = 0
  private open = false
  private text: number | null = null
  /** [quick] : démarrer avec peu d'avance, pour zapper vite. */
  constructor(private readonly quick = false) {}
  start(url: string, events: Events) {
    const player = webapis.avplay
    try {
      player.open(url)
      this.open = true
      if (this.quick) { try { player.setBufferingParam('PLAYER_BUFFER_FOR_PLAY', 'PLAYER_BUFFER_SIZE_IN_SECOND', 1) } catch { /* la télé garde son réglage */ } }
      sendBox()
      player.setDisplayMethod('PLAYER_DISPLAY_MODE_LETTER_BOX')
      player.setListener({
        oncurrentplaytime: (ms: number) => { this.time = ms / 1000 },
        onsubtitlechange: (ms: string, text: string) => { if (this.open && this.text !== null) showSubtitle(String(text || ''), Number(ms)) },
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
    showSubtitle('', 1)
    try { webapis.avplay.stop() } catch { /* pas encore lancé */ }
    try { webapis.avplay.close() } catch { /* déjà fermé */ }
  }
  position() { return this.time }
  duration() { try { return webapis.avplay.getDuration() / 1000 } catch { return 0 } }
  seek(seconds: number) { try { webapis.avplay.seekTo(Math.round(seconds * 1000)); this.time = seconds } catch { /* le film continue où il en est */ } }
  pause() { try { webapis.avplay.pause() } catch { /* pas en lecture */ } }
  resume() { try { webapis.avplay.play() } catch { /* déjà en lecture */ } }
  tracks(): Track[] {
    try {
      const current: number[] = webapis.avplay.getCurrentStreamInfo().map((item: any) => Number(item.index))
      return webapis.avplay.getTotalTrackInfo().filter((item: any) => item.type === 'AUDIO' || item.type === 'TEXT').map((item: any): Track => {
        let extra: any = {}
        try { extra = JSON.parse(item.extra_info) } catch { /* pas de détails */ }
        const isText = item.type === 'TEXT'
        return { kind: isText ? 'text' : 'audio', id: Number(item.index), label: String(extra.language || extra.track_lang || '').trim(), on: isText ? this.text === Number(item.index) : current.indexOf(Number(item.index)) >= 0 }
      })
    } catch { return [] }
  }
  choose(kind: 'audio' | 'text', id: number | null) {
    if (kind === 'text') this.text = id
    if (id === null) return showSubtitle('', 1)
    try { webapis.avplay.setSelectTrack(kind === 'text' ? 'TEXT' : 'AUDIO', id) } catch { /* piste refusée par la télé */ }
  }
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
  private hls: any = null
  constructor(private readonly kind: 'native' | 'audio' | 'hls' | 'mpegts', private readonly holder: HTMLElement) {}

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
      if (this.kind === 'native' || this.kind === 'audio') {
        const source = document.createElement('source')
        source.src = url
        const type = this.kind === 'audio' ? '' : /\.m3u8(?:\?|$)/i.test(url) ? 'application/vnd.apple.mpegurl' : /\.(?:mp4|m4v)(?:\?|$)/i.test(url) ? 'video/mp4' : /\.(?:mkv|avi|mov|webm)(?:\?|$)/i.test(url) ? '' : 'video/mp2t'
        if (type) source.type = type
        source.onerror = () => { if (alive()) events.onError() }
        video.appendChild(source)
      } else if (this.kind === 'hls') {
        if (!w.Hls) await script('hls.js')
        if (!alive()) return
        if (!w.Hls.isSupported()) throw new Error('hls')
        const hls = new w.Hls({ maxBufferLength: 20, backBufferLength: 10, manifestLoadingMaxRetry: 1 })
        this.library = this.hls = hls
        hls.subtitleDisplay = false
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
    if (this.library) { try { this.library.destroy() } catch { /* déjà détruit */ } this.library = this.hls = null }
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
  tracks(): Track[] {
    if (!this.video) return []
    if (this.hls) return [
      ...this.hls.audioTracks.map((item: any, id: number): Track => ({ kind: 'audio', id, label: `${item.name || ''} ${item.lang || ''}`.trim(), on: id === this.hls.audioTrack })),
      ...this.hls.subtitleTracks.map((item: any, id: number): Track => ({ kind: 'text', id, label: `${item.name || ''} ${item.lang || ''}`.trim(), on: this.hls.subtitleDisplay && id === this.hls.subtitleTrack }))
    ]
    const list: Track[] = []
    const audio = (this.video as any).audioTracks, text = this.video.textTracks
    for (let id = 0; audio && id < audio.length; id++) list.push({ kind: 'audio', id, label: `${audio[id].label || ''} ${audio[id].language || ''}`.trim(), on: !!audio[id].enabled })
    for (let id = 0; text && id < text.length; id++) if (text[id].kind !== 'metadata') list.push({ kind: 'text', id, label: `${text[id].label || ''} ${text[id].language || ''}`.trim(), on: text[id].mode === 'showing' })
    return list
  }
  choose(kind: 'audio' | 'text', id: number | null) {
    if (!this.video) return
    if (this.hls) {
      if (kind === 'audio') { if (id !== null) this.hls.audioTrack = id } else { this.hls.subtitleTrack = id === null ? -1 : id; this.hls.subtitleDisplay = id !== null }
      return
    }
    const audio = (this.video as any).audioTracks, text = this.video.textTracks
    if (kind === 'audio') for (let at = 0; audio && at < audio.length; at++) audio[at].enabled = at === id
    else for (let at = 0; text && at < text.length; at++) text[at].mode = at === id ? 'showing' : 'disabled'
  }
}

/** Choisit la langue du son et des sous-titres demandée dans les réglages, quand la vidéo la propose. */
function choosePreferred(engine: Engine) {
  const tracks = engine.tracks()
  const find = (kind: 'audio' | 'text', code: string) => tracks.filter((track) => track.kind === kind && isInLanguage(code, track.label))[0]
  const audio = options.audio && find('audio', options.audio), text = options.subtitles && find('text', options.subtitles)
  if (audio && !audio.on) engine.choose('audio', audio.id)
  if (text) engine.choose('text', text.id)
  else if (tracks.some((track) => track.kind === 'text' && track.on)) engine.choose('text', null)
}

type Attempt = { engine: () => Engine; url: string; native?: boolean }
export type PlayerState = 'idle' | 'loading' | 'playing' | 'retrying' | 'failed'

const START_MS = 15_000
/** Attente d'un format qui n'a encore jamais marché sur ce serveur, quand il en reste un autre. */
const TRIAL_MS = 6_000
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
  private openedAt = 0
  private readonly openings: number[] = []
  state: PlayerState = 'idle'
  constructor(private readonly holder: HTMLElement, private readonly onState: (state: PlayerState) => void) {}

  /** Temps habituel entre la demande d'une chaîne et son image, en millisecondes. Zéro : aucune chaîne ouverte. */
  openingMs() { return this.openings.length ? this.openings.slice().sort((a, b) => a - b)[this.openings.length >> 1] : 0 }

  play(channel: Channel) {
    this.stop()
    this.attempts = this.waysToPlay(channel)
    this.at = this.rounds = this.failures = 0
    this.hasPlayed = false
    this.openedAt = channel.kind === 'radio' ? 0 : Date.now()
    keepScreenOn(true)
    this.launch('loading')
  }

  tracks() { return this.engine ? this.engine.tracks() : [] }
  choose(kind: 'audio' | 'text', id: number | null) { if (this.engine) this.engine.choose(kind, id) }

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
    if (platform === 'tizen') return fastestFirst(channel.urls).map((url) => ({ url, native: true, engine: () => new SamsungEngine(this.rounds === 0 && !this.hasPlayed) }))
    const ways: Attempt[] = []
    const add = (kind: 'native' | 'audio' | 'hls' | 'mpegts', url: string) => ways.push({ url, native: kind === 'native', engine: () => new VideoEngine(kind, this.holder) })
    if (channel.kind === 'radio' && !/\.m3u8(?:\?|$)/i.test(channel.urls[0])) { add('audio', channel.urls[0]); return ways }
    // Le lecteur de la télé d'abord, dans ses deux formats : il demande bien moins de travail que les bibliothèques.
    if (platform !== 'web') fastestFirst(channel.urls).forEach((url) => add('native', url))
    if (platform === 'webos') return ways
    for (const url of channel.urls) {
      const other = relayed(url)
      const library = isPlaylist(url) ? 'hls' : 'mpegts'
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
    const isTrial = attempt.native && !this.hasPlayed && this.at + 1 < this.attempts.length && isUnproven(attempt.url)
    this.timer = window.setTimeout(fail, isTrial ? TRIAL_MS : START_MS)
    engine.start(attempt.url, {
      onError: fail,
      onPlaying: () => {
        if (this.engine !== engine) return
        clearTimeout(this.timer)
        if (!this.hasPlayed) {
          // Une seule adresse, ou un format lu par une bibliothèque, n'apprend rien sur le serveur.
          if (attempt.native && this.attempts.some((other) => other.native && other.url !== attempt.url)) formatWorked(attempt.url, this.at > 0)
          if (this.openedAt) { this.openings.push(Date.now() - this.openedAt); if (this.openings.length > 10) this.openings.shift() }
        }
        this.hasPlayed = true
        this.set('playing')
        setTimeout(() => { if (this.engine === engine) choosePreferred(engine) }, 800)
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
  tracks() { return this.engine ? this.engine.tracks() : [] }
  choose(kind: 'audio' | 'text', id: number | null) { if (this.engine) this.engine.choose(kind, id) }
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
        setTimeout(() => { if (this.engine === engine) choosePreferred(engine) }, 800)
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
