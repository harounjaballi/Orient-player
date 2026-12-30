import { read, write } from './store.ts'

declare const SUPABASE_URL: string, SUPABASE_KEY: string, REALTIME_URL: string

/**
 * Téléphone comme télécommande. Une application Samsung ou LG ne peut pas ouvrir de serveur sur le Wi-Fi, comme le fait
 * Android : le téléphone et la télé se parlent donc par la messagerie instantanée de Supabase (Realtime, « broadcast »).
 * Rien n'est enregistré dans la base. Le nom de chaque canal est un secret tiré au hasard, connu du téléphone et de la télé.
 */
type Message = { [name: string]: any }
const secret = () => { const bytes = crypto.getRandomValues(new Uint8Array(18)); let text = ''; for (let at = 0; at < bytes.length; at++) text += ('0' + bytes[at].toString(16)).slice(-2); return text }

class Line {
  private socket: WebSocket | null = null
  private topics: string[] = []
  private ref = 0
  private beat = 0
  private retry = 0
  private tries = 0
  private answered = true
  constructor(private readonly onMessage: (topic: string, message: Message) => void) {}

  /** Canaux à écouter. Sans canal, aucune connexion ne reste ouverte. */
  listen(topics: string[]) {
    const before = this.topics
    this.topics = topics
    if (!topics.length) return this.close()
    if (!this.socket) return this.open()
    if (this.socket.readyState !== 1) return
    topics.filter((topic) => before.indexOf(topic) < 0).forEach((topic) => this.join(topic))
    before.filter((topic) => topics.indexOf(topic) < 0).forEach((topic) => this.push(topic, 'phx_leave', {}))
  }
  send(topic: string, message: Message) { this.push(topic, 'broadcast', { type: 'broadcast', event: 'm', payload: message }) }

  private push(topic: string, event: string, payload: Message) {
    if (!this.socket || this.socket.readyState !== 1) return
    const ref = String(++this.ref)
    this.socket.send(JSON.stringify({ topic: event === 'heartbeat' ? 'phoenix' : 'realtime:' + topic, event, payload, ref, join_ref: event === 'phx_join' ? ref : undefined }))
  }
  private join(topic: string) { this.push(topic, 'phx_join', { config: { broadcast: { ack: false, self: false }, presence: { key: '' }, private: false } }) }
  private open() {
    clearTimeout(this.retry)
    const socket = new WebSocket(`${REALTIME_URL || SUPABASE_URL.replace(/^http/, 'ws')}/realtime/v1/websocket?apikey=${SUPABASE_KEY}&vsn=1.0.0`)
    this.socket = socket
    socket.onopen = () => {
      this.tries = 0
      this.answered = true
      this.topics.forEach((topic) => this.join(topic))
      this.beat = window.setInterval(() => { if (!this.answered) return socket.close(); this.answered = false; this.push('', 'heartbeat', {}) }, 25_000)
    }
    socket.onmessage = (event) => {
      this.answered = true
      let data: any
      try { data = JSON.parse(String(event.data)) } catch { return }
      if (data.event === 'broadcast' && data.payload && data.payload.payload) this.onMessage(String(data.topic).replace(/^realtime:/, ''), data.payload.payload)
    }
    socket.onclose = () => {
      clearInterval(this.beat)
      if (this.socket !== socket) return
      this.socket = null
      if (this.topics.length) this.retry = window.setTimeout(() => this.open(), Math.min(60_000, 1000 * Math.pow(2, this.tries++)))
    }
  }
  private close() {
    clearTimeout(this.retry)
    clearInterval(this.beat)
    const socket = this.socket
    this.socket = null
    if (socket) socket.close()
  }
}

type Phone = { key: string; name: string }
export type PhoneRequest = { name: string; number: number }
interface Target {
  /** Réponse à une demande du téléphone. */
  answer(path: string, body: Message): unknown
  /** Demande de connexion à montrer ; null quand elle n'attend plus. */
  onRequest(request: PhoneRequest | null): void
}

const CODE_MS = 5 * 60_000, ANSWER_MS = 60_000, MAX_PHONES = 4

export class Remote {
  private phones: Phone[] = read<Phone[]>('phones', [])
  private code = ''
  private codeUntil = 0
  private asked: { phone: Phone; number: number; nonce: string } | null = null
  private timer = 0
  private readonly line = new Line((topic, message) => this.receive(topic, message))
  constructor(private readonly target: Target) {}

  get names() { return this.phones.map((phone) => phone.name) }
  /** À l'ouverture et au retour à l'écran. */
  start() { this.update() }
  stop() { this.line.listen([]) }

  /** Nouveau code pour le QR ; l'ancien ne marche plus. */
  newCode() { this.code = secret(); this.codeUntil = Date.now() + CODE_MS; this.update(); return this.code }
  cancelCode() { this.code = ''; this.refuse(); this.update() }
  forgetAll() { this.save([]) }
  approve() {
    if (!this.asked) return
    const { phone, nonce } = this.asked
    this.asked = null
    clearTimeout(this.timer)
    this.save(this.phones.concat(phone).slice(-MAX_PHONES))
    this.line.send('p' + this.code, { nonce, allowed: true })
    // Le téléphone reçoit la réponse avant la fermeture de ce canal.
    setTimeout(() => { if (!this.asked) this.cancelCode() }, 3000)
  }
  refuse() {
    if (!this.asked) return
    this.line.send('p' + this.code, { nonce: this.asked.nonce, allowed: false })
    this.asked = null
    clearTimeout(this.timer)
    this.target.onRequest(null)
  }

  private save(phones: Phone[]) { this.phones = phones; write('phones', phones); this.update() }
  private update() { this.line.listen(this.phones.map((phone) => 't' + phone.key).concat(this.code ? ['p' + this.code] : [])) }

  private receive(topic: string, message: Message) {
    if (this.code && topic === 'p' + this.code) return this.pair(message)
    if (!message.id || !this.phones.some((phone) => topic === 't' + phone.key)) return
    // Un téléphone déjà connecté ne doit pas pouvoir répondre « Autoriser » à la place de la télévision.
    const answer = this.asked && message.path === 'command' ? { done: false } : this.target.answer(String(message.path), message.body || {})
    Promise.resolve(answer).then((value) => this.line.send(topic, { re: message.id, value }), () => this.line.send(topic, { re: message.id, value: null }))
  }
  private pair(message: Message) {
    if (typeof message.ask !== 'string' || Date.now() > this.codeUntil) return
    const nonce = message.ask
    // Un seul téléphone par code ; le même téléphone peut répéter sa demande si la réponse s'est perdue.
    if (!this.asked) {
      const name = String(message.name || '').replace(/[^0-9A-Za-zÀ-ÿ\u0600-\u06ff _.()-]/g, '').trim().slice(0, 30) || 'Smartphone'
      this.asked = { phone: { key: secret(), name }, number: 10 + (crypto.getRandomValues(new Uint8Array(1))[0] % 90), nonce }
      this.timer = window.setTimeout(() => this.refuse(), ANSWER_MS)
      this.target.onRequest({ name, number: this.asked.number })
    }
    if (this.asked.nonce === nonce) this.line.send('p' + this.code, { nonce, key: this.asked.phone.key, number: this.asked.number })
  }
}
