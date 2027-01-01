import qrcode from 'qrcode-generator'
import { CatalogError, connections, isAdult, loadCatalog, loadPrograms, NO_CATALOG, type Catalog, type Channel, type Program } from './catalog.ts'
import { createCinema, type Body, type Hint, type Screen, type Tab } from './cinema.ts'
import { guideBody, guideHints } from './guide.ts'
import { categoryIcon, icon } from './icons.ts'
import { language, LANGUAGES, setLanguage, t } from './i18n.ts'
import { loadIdentity, type Identity } from './identity.ts'
import { keyOf, type Key } from './keys.ts'
import { download, findRelay } from './net.ts'
import { askForKeys, exitApp, modelName, platform, volume } from './platform.ts'
import { applyLook, arranged, isLocked, layoutOf, options, setOption, TRACK_LANGUAGES, unlock, visible, type Layout, type Section } from './options.ts'
import { OptionsPanel, sleepIsOver } from './panel.ts'
import { LivePlayer, placeVideo, type Box, type PlayerState } from './player.ts'
import { Remote, type PhoneRequest } from './remote.ts'
import { radioHints, radiosBody } from './radios.ts'
import { inbox, markRead, reportCrash, savedAccount, sync, type Account, type Notice } from './server.ts'
import { read, write } from './store.ts'
import { Buttons, el, empty, Grid, List, setText } from './ui.ts'

declare const VERSION: string
declare const CLIENT_SITE: string

const root = document.getElementById('app')!
const videoHolder = document.getElementById('video')!
const ALL = 'Toutes', FAVORITES = 'Favoris', HISTORY = 'Historique récent'

let identity: Identity
let account: Account | null = null
let serverError = ''
let catalog: Catalog = NO_CATALOG
let screen: Screen | null = null
let popup: { element: HTMLElement; onKey(key: Key): void } | null = null

// --- ÉCRANS ET FENÊTRES ---
function show(next: Screen) {
  const wasWatching = document.body.classList.contains('watching')
  if (screen && screen.onLeave) screen.onLeave()
  if (!next.keepsPlaying) untune()
  empty(root)
  screen = next
  root.appendChild(next.element)
  if (next.onShow) next.onShow()
  // À la sortie du lecteur : le message arrivé pendant la vidéo.
  if (wasWatching && !document.body.classList.contains('watching')) setTimeout(showNotices, 500)
}

/** Fenêtre avec des boutons. Retour choisit le premier, sauf si [onBack] est donné. */
function openPopup(title: string | HTMLElement, content: string | HTMLElement, labels: string[], onPick: (index: number) => void, onBack: () => void = () => onPick(0), className = '') {
  closePopup()
  const buttons = new Buttons(labels, (index) => { closePopup(); onPick(index) })
  buttons.render(true)
  const element = el('div', 'popup-back', el('div', 'popup ' + className, el('div', 'popup-title', title), content ? el('div', 'popup-text', content) : null, buttons.element))
  document.body.appendChild(element)
  popup = {
    element,
    onKey(key) {
      if (key === 'left' || key === 'up') buttons.move(-1)
      else if (key === 'right' || key === 'down') buttons.move(1)
      else if (key === 'ok') buttons.press()
      else if (key === 'back') { closePopup(); onBack() }
    }
  }
}
function closePopup() { if (popup) { popup.element.remove(); popup = null } }

/** Code à 4 chiffres, avec les chiffres de la télécommande ou ceux de l'écran. */
function askPin(title: string, onDone: (pin: string) => void) {
  closePopup()
  let pin = ''
  const dots = el('div', 'pin-dots', '○○○○')
  const type = (digit: string) => {
    pin = digit === '⌫' ? pin.slice(0, -1) : pin + digit
    setText(dots, '●●●●'.slice(0, pin.length) + '○○○○'.slice(pin.length))
    if (pin.length === 4) { closePopup(); onDone(pin) }
  }
  const pad: Grid<string> = new Grid<string>(3, 4, 1.1, 0.86, (key) => key, (cell, key) => cell.appendChild(el('div', 'letter', key)), type, () => undefined)
  pad.setItems(['1', '2', '3', '4', '5', '6', '7', '8', '9', '⌫', '0'])
  pad.setFocused(true)
  const element = el('div', 'popup-back', el('div', 'popup', el('div', 'popup-title', title), dots, pad.element))
  document.body.appendChild(element)
  popup = {
    element,
    onKey(key) {
      if (/^\d$/.test(key)) type(key)
      else if (key === 'up' || key === 'down') pad.move(0, key === 'up' ? -1 : 1)
      else if (key === 'left' || key === 'right') pad.move(key === 'left' ? -1 : 1, 0)
      else if (key === 'ok') type(pad.item!)
      else if (key === 'back') closePopup()
    }
  }
}
/** Demande le code d'un contenu réservé aux adultes, une seule fois par ouverture de l'application. */
function guard(item: { adult: boolean; name: string }, action: () => void) {
  if (!isLocked(item)) return action()
  askPin(t('Code parental pour « %1 »', item.name), (pin) => {
    if (pin === options.pin) { unlock(); action() } else openPopup(t('Code incorrect'), '', [t('Fermer')], () => undefined)
  })
}

/** « Non » est choisi d'avance, et Retour ferme la question. */
const askExit = () => openPopup(t('Voulez-vous quitter l’application ?'), '', [t('Non, rester'), t('Oui, quitter')], (index) => { if (index === 1) exitApp() })

const brand = (tagline = false) => {
  const image = el('img', 'brand-logo') as HTMLImageElement
  image.src = 'logo.png'
  return el('div', 'brand', image, el('div', '', el('div', 'brand-name', 'Orient ', el('span', '', 'Player')), tagline ? el('div', 'tagline', 'BEYOND THE SCREEN') : null))
}
const two = (value: number) => (value < 10 ? '0' : '') + value
const hour = (time: number) => { const date = new Date(time); return two(date.getHours()) + ':' + two(date.getMinutes()) }
// Après le # : ces codes ne partent pas au serveur web.
const activationLink = () => `${CLIENT_SITE}/#mac=${identity.mac}&key=${identity.key}`
const day = (time: number) => { const date = new Date(time); return `${two(date.getDate())}/${two(date.getMonth() + 1)}/${date.getFullYear()}` }
const endDate = () => (!account ? '' : account.plan === 'PERMANENT' ? t('À vie') : account.expiresAt > 0 ? day(account.expiresAt) : '')
const statusLabel = () => t(({ ACTIVE: 'Actif', PENDING: 'En attente', EXPIRED: 'Expiré', BLOCKED: 'Bloqué' })[account ? account.status : 'PENDING'])

function qrImage(text: string): HTMLElement {
  const qr = qrcode(0, 'M')
  qr.addData(unescape(encodeURIComponent(text)), 'Byte')
  qr.make()
  const image = el('img', 'qr') as HTMLImageElement
  image.src = qr.createDataURL(8, 24)
  return image
}

function loadingScreen(text: string): Screen {
  return { element: el('div', 'center', brand(), el('div', 'spinner'), el('div', 'soft', text)), onKey(key) { if (key === 'back') askExit() } }
}

// --- ACTIVATION ---
const renewLink = (whatsapp: string) => `https://wa.me/${whatsapp}?text=${encodeURIComponent(t('Bonjour, je veux renouveler Orient Player. Adresse MAC : %1', identity.mac))}`
function activationScreen(): Screen {
  const status = account ? account.status : 'PENDING'
  const whatsapp = read<string>('whatsapp', '')
  const renew = status === 'EXPIRED' && whatsapp
    ? renewLink(whatsapp) : ''
  const title = status === 'ACTIVE' ? 'Ajoutez votre playlist' : status === 'EXPIRED' ? (account!.plan === 'TRIAL' ? 'Essai gratuit terminé' : 'Abonnement terminé') : status === 'BLOCKED' ? 'Appareil bloqué' : 'Activation nécessaire'
  const help = status === 'ACTIVE' ? 'Scannez le code avec votre téléphone, ajoutez la playlist, puis choisissez Actualiser.'
    : status === 'BLOCKED' ? 'Contactez votre revendeur.' : 'Pour continuer, envoyez l’adresse MAC à votre revendeur. Après l’activation, choisissez Actualiser.'
  const line = (label: string, value: string, big = false) => (value ? el('div', 'line' + (big ? ' big' : ''), el('div', 'line-label', t(label)), el('div', 'line-value', value)) : null)
  const buttons = new Buttons([t('Actualiser'), t('Quitter')], (index) => { if (index === 1) askExit(); else start(true) })
  buttons.render(true)
  const server = serverError === '' ? t('Serveur connecté') : serverError === 'offline' ? t('Pas de connexion Internet, ou serveur injoignable') : serverError
  // Le client peut être activé depuis le panel pendant que cet écran est ouvert.
  const timer = setInterval(async () => {
    const before = JSON.stringify([account && account.status, account && account.playlists.length])
    await refreshAccount()
    if (screen === self && before !== JSON.stringify([account && account.status, account && account.playlists.length])) openPlaylist()
  }, 30_000)
  const self: Screen = {
    element: el('div', 'activation', el('div', 'top', brand(), el('div', 'soft', `Version ${VERSION}`)),
      el('div', 'columns',
        el('div', 'panel info', el('div', 'title' + (status === 'ACTIVE' ? '' : ' bad'), t(title)), el('div', 'soft help', t(help)),
          line('Adresse MAC', identity.mac, true), line('Code (clé appareil)', identity.key, true), line('Statut', statusLabel()), line('Fin', endDate()), line('Appareil', modelName()), line('Serveur', server)),
        el('div', 'panel side', qrImage(renew || activationLink()),
          el('div', 'soft', t(renew ? 'Scannez ce code pour renouveler par WhatsApp :' : 'Ajoutez votre playlist en scannant ce code ou sur :')),
          el('div', 'gold', renew ? '\u200E+' + whatsapp : CLIENT_SITE.replace('https://', '')))),
      buttons.element),
    onKey(key) {
      if (key === 'left') buttons.move(-1)
      else if (key === 'right') buttons.move(1)
      else if (key === 'ok') buttons.press()
      else if (key === 'back') askExit()
    },
    onLeave() { clearInterval(timer) }
  }
  return self
}

// --- FAVORIS, HISTORIQUE ET BOUQUETS ---
const currentPlaylist = () => (account && (account.playlists.filter((item) => item.id === read('playlist', ''))[0] || account.playlists[0])) || null
const perPlaylist = (name: string) => `${name}_${currentPlaylist() ? currentPlaylist()!.id : ''}`
let favorites: { [key: string]: 1 } = {}
function toggleFavorite(key: string) {
  if (favorites[key]) delete favorites[key]
  else favorites[key] = 1
  write(perPlaylist('favorites'), favorites)
}

/** Bouquets et chaînes à montrer, après les choix faits dans Réglages. */
let shown: { channels: Channel[]; categories: { name: string; count: number }[]; recent: Channel[] } = { channels: [], categories: [], recent: [] }
function arrangeChannels() {
  const layout = layoutOf(perPlaylist('layout_live'))
  const names = visible(catalog.categories.map((item) => item.name), layout)
  const counts: { [name: string]: number } = Object.create(null)
  for (const item of catalog.categories) counts[item.name] = item.count
  const kept: { [name: string]: 1 } = Object.create(null)
  for (const name of names) kept[name] = 1
  shown = { channels: names.length === catalog.categories.length ? catalog.channels : catalog.channels.filter((channel) => kept[channel.category]), categories: names.map((name) => ({ name, count: counts[name] })), recent: [] }
  readRecent()
}
function readRecent() {
  const keys = read<string[]>(perPlaylist('recent'), [])
  const found: { [key: string]: Channel } = {}
  if (keys.length) for (const channel of catalog.channels) if (keys.indexOf(channel.key) >= 0) found[channel.key] = channel
  shown.recent = keys.map((key) => found[key]).filter((channel) => channel)
}

function channelsOf(category: string): Channel[] {
  if (category === ALL) return shown.channels
  if (category === FAVORITES) return catalog.channels.filter((channel) => favorites[channel.key])
  if (category === HISTORY) return shown.recent
  return shown.channels.filter((channel) => channel.category === category)
}
const groupsOfChannels = () => [{ name: ALL, count: shown.channels.length }, ...(shown.recent.length ? [{ name: HISTORY, count: shown.recent.length }] : []), ...shown.categories, { name: FAVORITES, count: channelsOf(FAVORITES).length }]
let category = ALL
let playing: Channel | null = null

function drawGroup(row: HTMLElement, item: { name: string; count: number }, chosen: string) {
  empty(row)
  const isOwn = item.name === ALL || item.name === FAVORITES || item.name === HISTORY || item.name === 'Autres'
  if (item.name === chosen) row.className += ' chosen'
  row.appendChild(categoryIcon(item.name, 'folder', isAdult(item.name, '')))
  row.appendChild(el('div', 'name', isOwn ? t(item.name) : item.name))
  row.appendChild(el('div', 'count', `(${item.count})`))
  if (item.name === chosen) row.appendChild(icon('keyboard_arrow_right', 'small-icon'))
}

/** Nom qui défile lentement quand il est choisi et trop long pour la ligne. */
function scrollingName(row: HTMLElement, text: string) {
  const inner = el('span', 'inner', text)
  const box = el('div', 'name', inner)
  row.appendChild(box)
  if (!/ focused/.test(row.className)) return
  setTimeout(() => {
    const extra = inner.offsetWidth - box.clientWidth
    if (!box.parentNode || extra <= 0) return
    box.classList.add('scrolls')
    inner.style.transition = `transform ${Math.max(1.5, extra / 60)}s linear`
    inner.style.transform = `translateX(-${extra + 8}px)`
  }, 900)
}

/** Bouquets et chaînes côte à côte : la même liste sur la page TV en direct et par-dessus la vidéo. */
class ChannelBrowser {
  readonly categories: List<{ name: string; count: number }>
  readonly channels: List<Channel>
  zone: 'categories' | 'channels' = 'channels'
  constructor(rows: [number, number, number, number], onOpen: (channel: Channel) => void, private readonly onFocus: () => void) {
    this.categories = new List(rows[0], rows[1], 'category', (row, item) => drawGroup(row, item, category), () => this.pickCategory(), () => this.focus('categories'), true)
    this.channels = new List(rows[2], rows[3], 'channel', (row, item) => {
      empty(row)
      const isPlaying = !!playing && item.key === playing.key
      if (isPlaying) row.className += ' chosen'
      row.appendChild(el('div', 'number', item.num < 100 ? ('00' + item.num).slice(-3) : String(item.num)))
      row.appendChild(logo(item))
      scrollingName(row, item.name)
      if (isLocked(item)) row.appendChild(icon('lock', 'red-icon small-icon'))
      if (isPlaying) row.appendChild(icon('play_arrow', 'violet-icon'))
      row.appendChild(favorites[item.key] ? icon('star', 'gold-icon') : icon('star_border', 'star-icon'))
    }, onOpen, () => this.focus('channels'))
    this.reload()
  }
  reload() {
    const all = groupsOfChannels()
    let at = 0
    all.forEach((item, index) => { if (item.name === category) at = index })
    if (at === 0) category = ALL
    this.categories.setItems(all, at)
    this.fill()
  }
  private fill() {
    const items = channelsOf(category)
    let at = 0
    if (playing) items.forEach((item, index) => { if (item.key === playing!.key) at = index })
    this.channels.setItems(items, at)
    this.focus(items.length ? this.zone : 'categories')
  }
  private pickCategory() {
    category = this.categories.item!.name
    this.zone = 'channels'
    this.fill()
    this.categories.render()
  }
  focus(zone: 'categories' | 'channels' | null) {
    if (zone) this.zone = zone
    this.categories.setFocused(zone === 'categories')
    this.channels.setFocused(zone === 'channels')
    this.onFocus()
  }
  /** Faux quand la touche n'a pas d'effet ici : l'écran peut alors s'en servir. */
  onKey(key: Key, open: (channel: Channel) => void): boolean {
    const list = this.zone === 'channels' ? this.channels : this.categories
    if (key === 'up' || key === 'down') { const moved = list.move(key === 'up' ? -1 : 1); if (moved) this.onFocus(); return moved || key === 'down' }
    if (key === 'chup' || key === 'chdown') { list.move(key === 'chup' ? -8 : 8); this.onFocus(); return true }
    if (this.zone === 'categories') {
      if (key === 'ok') this.pickCategory()
      else if (key === 'right' && this.channels.items.length) this.focus('channels')
      else return key === 'right' || key === 'left'
      return true
    }
    const channel = this.channels.item
    if (key === 'left') this.focus('categories')
    else if (key === 'right' && channel) {
      toggleFavorite(channel.key)
      if (category === FAVORITES) this.fill()
      this.channels.render()
      this.categories.setItems(groupsOfChannels(), this.categories.index)
      this.onFocus()
    } else if (key === 'ok' && channel) open(channel)
    else return false
    return true
  }
}

function logo(channel: Channel): HTMLElement {
  const box = el('div', 'logo', channel.name.replace(/[\s\-_|.,:;+*#!?()[\]{}'"\/\\]/g, '').slice(0, 3).toUpperCase())
  if (/^https?:\/\//i.test(channel.logo)) {
    const image = el('img') as HTMLImageElement
    image.onload = () => { box.className = 'logo loaded' }
    image.onerror = () => image.remove()
    image.src = channel.logo
    box.appendChild(image)
  }
  return box
}

// --- PROGRAMMES ---
const programCache: { [key: string]: { at: number; programs: Program[] } } = {}
async function programsOf(channel: Channel): Promise<Program[]> {
  const known = programCache[channel.key]
  if (known && Date.now() - known.at < 10 * 60_000 && (!known.programs.length || known.programs[0].end > Date.now())) return known.programs
  const programs = await loadPrograms(catalog.account, channel)
  programCache[channel.key] = { at: Date.now(), programs }
  return programs
}
/** Attend que la sélection s'arrête avant de demander le programme. */
class ProgramView {
  readonly element = el('div', 'programs')
  private timer = 0
  private key = ''
  /** [full] : la page TV en direct, avec le résumé et la durée. */
  constructor(private readonly full = false) {}
  show(channel: Channel | undefined, wait = 400) {
    clearTimeout(this.timer)
    if (channel && channel.key === this.key) return
    empty(this.element)
    this.key = channel ? channel.key : ''
    if (!channel) return
    this.timer = window.setTimeout(async () => {
      const programs = await programsOf(channel)
      if (this.key !== channel.key) return
      empty(this.element)
      if (!programs.length && this.full) { this.element.appendChild(el('div', 'panel now-card', el('div', 'now-logo', logo(channel)), el('div', 'now-text', el('div', 'now-title one-line', channel.name), el('div', 'soft', t('Guide TV non disponible pour cette chaîne'))))); return }
      if (!programs.length) { this.element.appendChild(el('div', 'soft', t('Pas de programme annoncé'))); return }
      if (this.full) return this.drawFull(channel, programs)
      programs.slice(0, 2).forEach((program, index) => {
        const current = index === 0 && program.start <= Date.now()
        this.element.appendChild(el('div', 'soft', `${t(current ? 'En ce moment' : 'Ensuite')}  ${hour(program.start)} - ${hour(program.end)}`))
        this.element.appendChild(el('div', 'program', program.title))
        if (current) {
          const bar = el('div', 'progress', el('div'))
          ;(bar.firstChild as HTMLElement).style.width = Math.round((100 * (Date.now() - program.start)) / (program.end - program.start)) + '%'
          this.element.appendChild(bar)
        }
      })
    }, wait)
  }
  private drawFull(channel: Channel, programs: Program[]) {
    const now = Date.now(), current = programs[0].start <= now ? programs[0] : null, next = programs[current ? 1 : 0]
    const card = el('div', 'panel now-card', el('div', 'now-logo', logo(channel)))
    if (current) {
      const bar = el('div', 'progress', el('div'))
      ;(bar.firstChild as HTMLElement).style.width = Math.round((100 * (now - current.start)) / (current.end - current.start)) + '%'
      card.appendChild(el('div', 'now-text', el('div', 'now-title one-line', current.title), el('div', 'one-line', `${hour(current.start)} – ${hour(current.end)}`),
        el('div', 'now-line', bar, el('div', '', '+' + t('%1 min', String(Math.ceil((current.end - now) / 60_000))))), el('div', 'soft one-line', current.text)))
    } else card.appendChild(el('div', 'now-text', el('div', 'now-title one-line', channel.name)))
    this.element.appendChild(card)
    if (next) this.element.appendChild(el('div', 'panel next-card', icon('schedule', 'soft-icon'), el('div', 'name', el('div', 'soft small', t('Prochain programme :')), el('div', 'one-line', `${hour(next.start)}   ${next.title}`)),
      icon('calendar_month', 'soft-icon'), el('div', '', t('Durée : %1', t('%1 min', String(Math.round((next.end - next.start) / 60_000)))))))
  }
  stop() { clearTimeout(this.timer); this.key = '' }
}

// --- ONGLETS ET PAGES ---
const PAGES: { tab: Tab; label: string; image: Parameters<typeof icon>[0] }[] = [
  { tab: 'live', label: 'TV en direct', image: 'live_tv' }, { tab: 'guide', label: 'Guide TV', image: 'calendar_month' }, { tab: 'movie', label: 'Films', image: 'theaters' }, { tab: 'series', label: 'Séries', image: 'movie' },
  { tab: 'radio', label: 'Radios', image: 'radio' }, { tab: 'favorites', label: 'Favoris', image: 'favorite' }, { tab: 'search', label: 'Recherche', image: 'search' }, { tab: 'settings', label: 'Réglages', image: 'settings' }
]
const shortDate = (long = false) => {
  const text = new Date().toLocaleDateString(language === 'ar' ? 'ar-TN' : language, long ? { weekday: 'short', day: 'numeric', month: 'short', year: 'numeric' } : { weekday: 'short', day: 'numeric', month: 'short' })
  return text.charAt(0).toUpperCase() + text.slice(1)
}
const clock = () => el('div', 'clock', hour(Date.now()))
const wifi = () => (navigator.onLine === false ? icon('wifi_off', 'red-icon') : icon('wifi', 'blue-icon'))
setInterval(() => { const all = document.querySelectorAll('.clock'); for (let at = 0; at < all.length; at++) setText(all[at], hour(Date.now())) }, 5_000)

function open(tab: Tab) {
  if (tab === 'home') show(cinema.homeScreen())
  else if (tab === 'live') show(liveScreen())
  else if (tab === 'guide') show(guideScreen())
  else if (tab === 'radio') show(radioScreen())
  else if (tab === 'favorites') cinema.favoritesScreen()
  else if (tab === 'search') cinema.searchScreen('all')
  else if (tab === 'settings') show(settingsScreen())
  else cinema.shelfScreen(tab)
}

/** Barre du bas : ce que fait chaque touche. Un clic a le même effet que la touche. */
function footer(hints: Hint[], className = '') {
  const bar = el('div', 'footer ' + className)
  for (const hint of hints) {
    const badge = hint.icon ? el('div', 'badge-key' + (hint.bare ? ' bare' : ''), icon(hint.icon, hint.icon === 'star' ? 'gold-icon' : '')) : el('div', 'badge-key' + (hint.text === 'OK' ? ' ok' : ''), hint.text || '')
    const item = el('div', 'hint-item', badge, t(hint.label))
    item.addEventListener('click', () => press(hint.key))
    bar.appendChild(item)
  }
  return bar
}
const BASIC: Hint[] = [{ text: 'OK', label: 'Sélectionner', key: 'ok' }, { icon: 'undo', label: 'Retour', key: 'back' }]

/** Les onglets en haut, la page au milieu, les touches en bas. Haut mène aux onglets, Retour à l'accueil. */
function page(tab: Tab, body: Body, hints: Hint[] = BASIC): Screen {
  const items = PAGES.filter((item) => item.tab !== 'radio' || tab === 'radio')
  const at = items.map((item) => item.tab).indexOf(tab)
  const tabs = new Buttons(items.map((item) => el('span', 'tab-in', icon(item.image), item.tab === 'search' || item.tab === 'settings' ? '' : t(item.label))), (index) => open(items[index].tab))
  const buttons: HTMLElement[] = [].slice.call(tabs.element.children)
  buttons[at].setAttribute('data-active', '1')
  const pill = el('div', 'pill', ...buttons.slice(0, -2))
  const top = brand()
  top.addEventListener('click', () => open('home'))
  let onTabs = false
  const focus = (up: boolean) => { onTabs = up; if (up) tabs.index = at; tabs.render(up); body.focus(!up) }
  // Un clic dans la page y ramène la sélection.
  body.element.addEventListener('click', () => { if (onTabs) { onTabs = false; tabs.render(false) } })
  return {
    keepsPlaying: tab === 'live' || tab === 'radio',
    element: el('div', 'page page-' + tab, el('div', 'top', top, pill, el('div', 'round', buttons[buttons.length - 2]), el('div', 'round', buttons[buttons.length - 1]), el('div', 'when', clock(), el('div', 'date', shortDate())), wifi()), body.element, footer(hints)),
    onKey(key) {
      if (onTabs) {
        if (key === 'left') tabs.move(-1)
        else if (key === 'right') tabs.move(1)
        else if (key === 'ok') tabs.press()
        else if (key === 'down') focus(false)
        else if (key === 'back') open('home')
      } else if (!body.onKey(key)) {
        if (key === 'up') focus(true)
        else if (key === 'back') open('home')
      }
    },
    onShow() { if (body.onShow) body.onShow(); focus(false) },
    onLeave() { if (body.onLeave) body.onLeave() },
    onText(letter) { if (body.onText) { focus(false); body.onText(letter) } }
  }
}

const cinema = createCinema({
  show, page, open, clock, brand, logo, askExit, toggleFavorite, footer, guard, wifi, addPlaylist, choosePlaylist, openRemote,
  isShown: (item) => screen === item,
  loading: loadingScreen,
  popup: openPopup,
  playChannel: (channel) => playChannel(channel),
  catalog: () => catalog,
  isFavorite: (key) => !!favorites[key],
  storageKey: perPlaylist,
  playlistName: () => (currentPlaylist() ? currentPlaylist()!.name : ''),
  mac: () => identity.mac,
  date: () => shortDate(true),
  isOnline: () => serverError === ''
}, videoHolder)

// --- LECTURE EN DIRECT, PARTAGÉE ENTRE LA PETITE VIDÉO ET LE PLEIN ÉCRAN ---
let tuned: Channel | null = null
let onLive: (state: PlayerState) => void = () => undefined
let startTimer = 0
let lastTune = 0
const FAST_ZAP_MS = 700
const live = new LivePlayer(videoHolder, (state) => { if (state !== 'idle') onLive(state) })
/** Un seul changement de chaîne est immédiat. */
function tune(channel: Channel, wait = 0) {
  if (tuned && tuned.key === channel.key && live.state !== 'idle' && live.state !== 'failed') return
  const now = Date.now()
  if (now - lastTune < FAST_ZAP_MS) wait = Math.max(wait, 350)
  lastTune = now
  tuned = channel
  live.stop()
  onLive('loading')
  clearTimeout(startTimer)
  // Zapper vite ne doit pas ouvrir chaque chaîne traversée.
  startTimer = window.setTimeout(() => live.play(channel), wait)
  if (channel.kind !== 'radio') remember(channel)
}
function untune() { clearTimeout(startTimer); tuned = null; live.stop() }
// La télé est passée à une autre application : on rend le lecteur, puis on reprend en direct.
document.addEventListener('visibilitychange', () => { if (!tuned) return; if (document.hidden) live.stop(); else live.play(tuned) })

function drawState(box: HTMLElement, state: PlayerState) {
  empty(box)
  // Ouverture : une barre fine en bas, puis un mot si la chaîne tarde. Le CSS règle les deux attentes.
  const old = box.parentNode!.querySelector('.opening')
  if (old) old.parentNode!.removeChild(old)
  if (state === 'playing' || state === 'idle') return
  if (state === 'loading') {
    box.parentNode!.appendChild(el('div', 'opening', el('div')))
    box.appendChild(el('div', 'slow', t('La chaîne met du temps à répondre')))
    return
  }
  if (state === 'retrying') box.appendChild(el('div', 'spinner'))
  box.appendChild(el('div', '', t(state === 'retrying' ? 'La chaîne revient…' : 'Cette chaîne ne répond pas. OK pour réessayer.')))
}

// --- PAGE TV EN DIRECT ---
const PREVIEW: Box = { x: 10, y: 1.18, width: 8.94, height: 5.36 }
const LIVE_HINTS: Hint[] = [...BASIC, { text: 'CH+', label: 'Chaîne +', key: 'chup' }, { text: 'CH-', label: 'Chaîne -', key: 'chdown' }, { icon: 'star_border', bare: true, label: 'Flèche droite : favori', key: 'right' }, { icon: 'fullscreen', bare: true, label: 'OK encore : plein écran', key: 'ok' }]
function liveScreen(): Screen {
  const programs = new ProgramView(true)
  const name = el('div', 'preview-name one-line'), under = el('div', 'one-line'), message = el('div', 'preview-message')
  const preview = el('div', 'preview', message, el('div', 'preview-band', name, under))
  preview.addEventListener('click', () => { if (playing) playChannel(playing) })
  let onSearch = false
  const search = el('div', 'panel search-field', icon('search', 'violet-icon'), t('Rechercher une chaîne'))
  search.addEventListener('click', () => cinema.searchScreen('live'))
  const browser: ChannelBrowser = new ChannelBrowser([10, 0.83, 8, 0.9], (channel) => choose(channel), () => undefined)
  function setSearch(on: boolean) { onSearch = on; search.classList.toggle('focused', on); if (on) browser.focus(null) }
  function drawChosen() {
    setText(name, playing ? playing.name : t('Choisissez une chaîne'))
    setText(under, playing ? playing.category : '')
    programs.show(playing || undefined, 100)
    drawState(message, playing ? live.state : 'idle')
  }
  /** Un premier OK montre la chaîne dans la petite vidéo, un second l'ouvre en plein écran. */
  function choose(channel: Channel) {
    if (playing && tuned && channel.key === playing.key && live.state !== 'failed') return playChannel(channel)
    guard(channel, () => {
      playing = channel
      tune(channel)
      browser.channels.render()
      drawChosen()
    })
  }
  const self = page('live', {
    element: el('div', 'columns', el('div', 'panel side-list', browser.categories.element), el('div', 'channel-side', search, el('div', 'panel channel-list', browser.channels.element)), el('div', 'live-side', preview, programs.element), el('div', 'hole')),
    onKey(key) {
      if (/^\d$/.test(key)) { typeDigit(key); return true }
      if (onSearch) {
        if (key === 'down') { setSearch(false); browser.focus('channels') }
        else if (key === 'left') { setSearch(false); browser.focus('categories') }
        else if (key === 'ok') cinema.searchScreen('live')
        else if (key === 'up') { setSearch(false); return false }
        else return key === 'right'
        return true
      }
      if (key === 'back' && browser.zone === 'channels') { browser.focus('categories'); return true }
      if (key === 'up' && browser.zone === 'channels' && browser.channels.index === 0) { setSearch(true); return true }
      return browser.onKey(key, choose)
    },
    focus: (on) => { setSearch(false); browser.focus(on ? browser.zone : null) },
    onShow() {
      onLive = (state) => drawState(message, state)
      placeVideo(videoHolder, PREVIEW)
      document.body.classList.add('previewing')
      if (tuned && tuned.kind === 'radio') untune()
      if (playing && !isLocked(playing)) tune(playing, 300)
      drawChosen()
    },
    onLeave() {
      programs.stop()
      document.body.classList.remove('previewing')
      placeVideo(videoHolder, null)
    }
  }, LIVE_HINTS)
  return self
}

// --- GUIDE ET RADIOS ---
const guideCache: { [key: string]: { at: number; programs: Program[] } } = {}
function guideScreen(): Screen {
  return page('guide', guideBody({
    groups: groupsOfChannels, drawGroup, channelsOf, hour, logo,
    group: { get: () => category, set: (name) => { category = name } },
    playing: () => playing,
    async programs(channel) {
      const known = guideCache[channel.key]
      if (known && Date.now() - known.at < 30 * 60_000) return known.programs
      const programs = await loadPrograms(catalog.account, channel, 40)
      guideCache[channel.key] = { at: Date.now(), programs }
      return programs
    },
    open: (channel) => playChannel(channel)
  }), guideHints)
}
function radioScreen(): Screen {
  if (tuned && tuned.kind !== 'radio') untune()
  return page('radio', radiosBody({
    listen(channel, onState) {
      onLive = onState
      if (!channel) return untune()
      placeVideo(videoHolder, { x: 0, y: 0, width: 0.02, height: 0.02 })
      untune()
      tune(channel)
    }
  }), radioHints)
}

// --- PLEIN ÉCRAN ---
let previous: Channel | null = null
let settle = 0
/** La chaîne d'avant est celle où l'on s'est arrêté, pas celles traversées en zappant. */
let watched: Channel | null = null
function remember(channel: Channel) {
  clearTimeout(settle)
  settle = window.setTimeout(() => {
    if (watched && watched.key !== channel.key) previous = watched
    watched = channel
    write(perPlaylist('last'), channel.key)
    write(perPlaylist('recent'), [channel.key].concat(read<string[]>(perPlaylist('recent'), []).filter((key) => key !== channel.key)).slice(0, 30))
    readRecent()
  }, 1500)
}
const channelBefore = () => (watched && playing && watched.key !== playing.key ? watched : previous)

function playChannel(channel: Channel) {
  guard(channel, () => {
    playing = channel
    if (screen instanceof PlayerScreen) screen.change(channel)
    else show(new PlayerScreen())
  })
}

class PlayerScreen implements Screen {
  readonly keepsPlaying = true
  private readonly banner = el('div', 'banner')
  private readonly message = el('div', 'message')
  private readonly programs = new ProgramView()
  private browser: ChannelBrowser | null = null
  private panel: OptionsPanel | null = null
  private menu: HTMLElement | null = null
  private bannerTimer = 0
  readonly element = el('div', 'player', this.message, this.banner)

  constructor() {
    this.element.addEventListener('click', (event) => { if (event.target === this.element) this.menu ? this.closeMenu() : this.openMenu() })
  }
  onShow() {
    document.body.classList.add('watching')
    placeVideo(videoHolder, null)
    onLive = (state) => this.onState(state)
    this.change(playing!)
  }

  change(channel: Channel) {
    this.closeMenu()
    this.showBanner(channel)
    tune(channel)
    this.onState(live.state === 'idle' ? 'loading' : live.state)
  }

  private onState(state: PlayerState) {
    this.element.setAttribute('data-state', state)
    drawState(this.message, state)
  }

  private showBanner(channel: Channel) {
    empty(this.banner)
    this.programs.stop()
    this.programs.show(channel, 600)
    this.banner.appendChild(logo(channel))
    this.banner.appendChild(el('div', 'banner-text', el('div', 'side-name', `${channel.num}. ${channel.name}`), this.programs.element))
    this.banner.appendChild(el('div', 'banner-end', clock(), el('div', 'soft small', t('OK : chaînes   → : options'))))
    this.banner.style.display = ''
    clearTimeout(this.bannerTimer)
    // Le nom reste tant que la chaîne s'ouvre.
    const hide = () => { if (live.state === 'loading') this.bannerTimer = window.setTimeout(hide, 1_000); else this.banner.style.display = 'none' }
    this.bannerTimer = window.setTimeout(hide, 5_000)
  }

  private openMenu() {
    // Le zapping a pu quitter le bouquet choisi : on ouvre celui de la chaîne en cours.
    if (playing && !channelsOf(category).some((item) => item.key === playing!.key)) category = playing.category
    this.browser = new ChannelBrowser([12, 0.84, 12, 0.84], playChannel, () => undefined)
    this.menu = el('div', 'menu', this.browser.categories.element, this.browser.channels.element)
    this.banner.style.display = 'none'
    this.element.appendChild(this.menu)
  }
  private openOptions() {
    this.panel = new OptionsPanel(live, [{ label: 'Favori', value: () => t(playing && favorites[playing.key] ? 'Oui' : 'Non'), pick: () => { if (playing) toggleFavorite(playing.key) } }])
    this.menu = this.panel.element
    this.banner.style.display = 'none'
    this.element.appendChild(this.menu)
  }
  private closeMenu() { if (this.menu) { this.menu.remove(); this.menu = null; this.browser = null; this.panel = null } }

  private zap(by: number) {
    let list = channelsOf(category)
    let at = -1
    const find = () => list.forEach((item, index) => { if (playing && item.key === playing.key) at = index })
    find()
    if (at < 0) { list = shown.channels; find() }
    // Une chaîne verrouillée est sautée.
    for (let step = 1; step <= list.length; step++) {
      const next = list[(((at + by * step) % list.length) + list.length) % list.length]
      if (!isLocked(next)) return playChannel(next)
    }
  }

  onKey(key: Key) {
    if (this.panel) { if (!this.panel.onKey(key)) this.closeMenu(); return }
    if (/^\d$/.test(key)) return typeDigit(key)
    if (this.browser) {
      if (key === 'back') this.closeMenu()
      else this.browser.onKey(key, playChannel)
      return
    }
    if (key === 'back' || key === 'stop') show(liveScreen())
    else if (key === 'ok') { if (live.state === 'failed' && playing) tune(playing); else this.openMenu() }
    else if (key === 'up' || key === 'chup') this.zap(1)
    else if (key === 'down' || key === 'chdown') this.zap(-1)
    else if (key === 'right') this.openOptions()
    else if (playing) this.showBanner(playing)
  }

  now() { return playing && { key: playing.key, title: playing.name, subtitle: playing.category, live: true, running: live.state === 'playing', position: 0, duration: 0, next: false } }
  control(action: string) {
    if (action !== 'menu') return false
    if (this.menu) this.closeMenu(); else this.openOptions()
    return true
  }

  onLeave() {
    clearTimeout(this.bannerTimer)
    this.programs.stop()
    document.body.classList.remove('watching')
  }
}

// --- NUMÉRO DE CHAÎNE ---
const typedBox = el('div', 'typed')
let typed = ''
let typedTimer = 0
const typedChannel = () => (/^0+$/.test(typed) ? channelBefore() : catalog.channels.filter((channel) => channel.num === Number(typed))[0] || null)
function typeDigit(digit: string) {
  typed = (typed + digit).slice(0, 5)
  const found = typedChannel()
  empty(typedBox)
  typedBox.appendChild(el('div', 'typed-number', typed))
  typedBox.appendChild(el('div', 'soft', found ? found.name : t('Aucune chaîne à ce numéro')))
  document.body.appendChild(typedBox)
  clearTimeout(typedTimer)
  typedTimer = window.setTimeout(openTyped, typed === '0' ? 900 : 1800)
}
function openTyped() {
  const found = typedChannel()
  cancelTyped()
  if (!found) return
  if (category !== ALL && category !== found.category) category = ALL
  playChannel(found)
}
function cancelTyped() { clearTimeout(typedTimer); typed = ''; typedBox.remove() }

// --- PLAYLISTS ---
function addPlaylist() {
  openPopup(t('Ajouter une playlist'), el('div', 'add-playlist', qrImage(activationLink()), el('div', '',
    el('div', '', t('Scannez le code avec votre téléphone, ou ouvrez ce site :')), el('div', 'gold', CLIENT_SITE.replace('https://', '')),
    el('div', 'soft', `${t('Adresse MAC')} : ${identity.mac}`), el('div', 'soft', `${t('Code (clé appareil)')} : ${identity.key}`))), [t('Fermer')], async () => {
    // La playlist ajoutée entre-temps s'ouvre tout de suite.
    const before = JSON.stringify(account && account.playlists)
    const known = (account ? account.playlists : []).map((item) => item.id)
    await refreshAccount()
    if (before === JSON.stringify(account && account.playlists) || document.body.classList.contains('watching')) return
    const added = (account ? account.playlists : []).filter((item) => known.indexOf(item.id) < 0)[0]
    if (added) write('playlist', added.id)
    openPlaylist()
  })
}
function choosePlaylist() {
  const all = account ? account.playlists : []
  if (all.length < 2) return addPlaylist()
  openPopup(t('Choisir une playlist'), '', all.map((item) => item.name), (index) => { write('playlist', all[index].id); openPlaylist() }, () => undefined, 'vertical')
}

// --- TÉLÉPHONE COMME TÉLÉCOMMANDE ---
const REMOTE_KEYS = ['up', 'down', 'left', 'right', 'ok', 'back']
const remote = new Remote({
  answer(path, body) {
    if (path === 'state') return remoteState()
    if (path === 'favorites') return catalog === NO_CATALOG ? [] : cinema.remoteFavorites()
    if (path === 'command') return Promise.resolve(remoteCommand(String(body.action), body)).then((done) => ({ done, state: remoteState() }))
    return null
  },
  onRequest: showPhoneRequest
})
function remoteState() {
  const now = screen && screen.now ? screen.now() : null
  const title = screen && screen.element.className.match(/page-(\w+)/)
  const page = PAGES.filter((item) => title && item.tab === title[1])[0]
  return { volume: volume.read(), screen: t(page ? page.label : 'Accueil'), favorite: now ? !!favorites[now.key] : null, playing: now }
}
function remoteCommand(action: string, body: { [name: string]: any }): boolean {
  if (REMOTE_KEYS.indexOf(action) >= 0) { press(action as Key); return true }
  if (action === 'volume_up' || action === 'volume_down' || action === 'mute') return volume.change(action)
  if (catalog === NO_CATALOG || !screen) return false
  const ms = Number(body.ms) || 0
  if (action === 'channel_up' || action === 'channel_down') { if (popup) return false; press(action === 'channel_up' ? 'chup' : 'chdown'); return true }
  if (action === 'home') { closePopup(); open('home'); return true }
  if (action === 'menu' && !screen.control) { closePopup(); open('settings'); return true }
  if (action === 'search') { closePopup(); cinema.remoteSearch(String(body.text || '').slice(0, 40)); return true }
  if (action === 'open') { closePopup(); return cinema.remoteOpen(String(body.type), String(body.id)) }
  if (action === 'unfavorite') { if (favorites[String(body.id)]) toggleFavorite(String(body.id)); return true }
  if (action === 'favorite') { const now = screen.now ? screen.now() : null; if (now) toggleFavorite(now.key); return !!now }
  return screen.control ? screen.control(action, ms) : false
}
/** QR code à scanner. Il change toutes les 4 minutes et ne sert qu'une fois. */
let pairing: { element: HTMLElement } | null = null
let renewCode = 0
function openRemote() {
  const names = remote.names
  const steps = [t('1. Scannez ce code avec l’appareil photo du téléphone.'), t('2. Ouvrez le lien.'), t('3. Choisissez Autoriser ici.')].map((text) => el('div', '', text))
  const stop = () => { clearTimeout(renewCode); pairing = null; remote.cancelCode() }
  openPopup('Orient Remote', el('div', 'add-playlist', qrImage(`${CLIENT_SITE}/telecommande#${remote.newCode()}`), el('div', '', ...steps,
    el('div', 'soft small', t('Ce code sert une seule fois. Ne le montrez qu’aux personnes de la maison.')), names.length ? el('div', 'accent', t('Connecté : %1', names.join(', '))) : null)),
    names.length ? [t('Fermer'), t('Déconnecter')] : [t('Fermer')], (index) => { stop(); if (index === 1) { remote.forgetAll(); openRemote() } })
  pairing = popup
  clearTimeout(renewCode)
  renewCode = window.setTimeout(() => { if (popup && popup === pairing) openRemote(); else if (!popup || popup !== asking) stop() }, 4 * 60_000)
}
let asking: { element: HTMLElement } | null = null
function showPhoneRequest(request: PhoneRequest | null) {
  if (!request) { if (popup && popup === asking) { closePopup(); asking = null; openRemote() } return }
  // La fenêtre du QR code a été fermée ou remplacée : personne n'attend de téléphone.
  if (!popup || popup !== pairing) return remote.cancelCode()
  // « Refuser » est choisi au départ : un appui sur OK sans regarder ne doit autoriser personne.
  openPopup(t('Autoriser ce téléphone ?'), el('div', '', el('div', 'accent phone-name', request.name), el('div', 'phone-number', t('Numéro affiché sur le téléphone : %1', String(request.number))),
    el('div', 'soft small', t('S’il n’est pas identique, refusez. Un téléphone autorisé commande toute l’application.'))), [t('Refuser'), t('Autoriser')], (index) => {
    asking = null
    if (index === 1) { remote.approve(); openPopup(t('Téléphone connecté'), request.name, [t('Fermer')], () => undefined) } else { remote.refuse(); remote.cancelCode() }
  })
  asking = popup
}

// --- RAPPEL DE FIN D'ABONNEMENT ---
const DAY = 86_400_000
/** 7, 3 et 1 jours avant la fin. Un rappel fermé ne revient pas avant l'étape suivante. */
function remindRenewal() {
  if (catalog === NO_CATALOG || !account || account.status !== 'ACTIVE' || account.plan === 'PERMANENT' || account.expiresAt <= Date.now() || popup || document.body.classList.contains('watching')) return
  const days = Math.ceil((account.expiresAt - Date.now()) / DAY)
  const step = [1, 3, 7].filter((item) => days <= item)[0]
  const key = `${account.expiresAt}/${step}`
  if (!step || read('reminded', '') === key) return
  const isTrial = account.plan === 'TRIAL', whatsapp = read<string>('whatsapp', '')
  const title = days <= 1 ? t(isTrial ? 'Votre essai gratuit se termine dans moins de 24 heures' : 'Votre abonnement se termine dans moins de 24 heures')
    : t(isTrial ? 'Votre essai gratuit se termine dans %1 jours' : 'Votre abonnement se termine dans %1 jours', String(days))
  openPopup(title, el('div', 'add-playlist', whatsapp ? qrImage(renewLink(whatsapp)) : null, el('div', '',
    el('div', '', t(whatsapp ? 'Pour renouveler, scannez ce code avec votre téléphone : WhatsApp s’ouvre avec le message déjà écrit.' : 'Pour continuer, donnez l’adresse MAC à votre revendeur.')),
    whatsapp ? el('div', 'gold', 'WhatsApp : \u200E+' + whatsapp) : null, el('div', 'soft', 'MAC : ' + identity.mac))), [t('Fermer')], () => write('reminded', key))
}

// --- BOUQUETS MASQUÉS ET RANGÉS ---
function organizer(section: Section, names: string[]) {
  const key = perPlaylist('layout_' + section)
  const layout: Layout = layoutOf(key)
  let order = arranged(names, layout)
  let hidden = layout.hidden.filter((name) => names.indexOf(name) >= 0)
  const save = () => write(key, { order, hidden })
  const list: List<string> = new List<string>(10, 0.83, 'category', (row, name) => {
    empty(row)
    const isHidden = hidden.indexOf(name) >= 0
    if (isHidden) row.className += ' is-hidden'
    row.appendChild(categoryIcon(name))
    row.appendChild(el('div', 'name', name))
    row.appendChild(el('div', 'count', t(isHidden ? 'Masqué' : 'Affiché')))
  }, () => toggle(), () => list.setFocused(true))
  function toggle() { const name = list.item!; hidden = hidden.indexOf(name) >= 0 ? hidden.filter((item) => item !== name) : hidden.concat(name); save(); list.render() }
  function move(by: number) {
    const at = list.index, to = at + by
    if (to < 0 || to >= order.length) return
    order = order.slice()
    order.splice(to, 0, order.splice(at, 1)[0])
    save()
    list.setItems(order, to)
  }
  list.setItems(order)
  show(page('settings', {
    element: el('div', 'columns', el('div', 'panel organizer', list.element)),
    onKey(pressed) {
      if (pressed === 'up') return list.move(-1)
      if (pressed === 'down') list.move(1)
      else if (pressed === 'ok') toggle()
      else if (pressed === 'left' || pressed === 'right') move(pressed === 'left' ? -1 : 1)
      else if (pressed === 'chup') { order = names; hidden = []; save(); list.setItems(order) }
      else if (pressed === 'back') show(settingsScreen())
      else return false
      return true
    },
    focus: (on) => list.setFocused(on),
    onLeave: arrangeChannels
  }, [{ text: 'OK', label: 'Masquer ou afficher', key: 'ok' }, { icon: 'keyboard_arrow_left', label: 'Monter', key: 'left' }, { icon: 'keyboard_arrow_right', label: 'Descendre', key: 'right' }, { text: 'CH+', label: 'Ordre du serveur', key: 'chup' }, { icon: 'undo', label: 'Retour', key: 'back' }]))
}
function chooseSection() {
  openPopup(t('Masquer et ranger les bouquets'), '', [t('TV en direct'), t('Films'), t('Séries')], (index) => {
    if (index === 0) organizer('live', catalog.categories.map((item) => item.name))
    else cinema.categoryNames(index === 1 ? 'movie' : 'series', (names) => organizer(index === 1 ? 'movie' : 'series', names))
  }, () => undefined)
}

// --- DIAGNOSTIC ---
function diagnostic() {
  const lines = el('div', 'diagnostic')
  const line = (label: string, value = '') => {
    const box = el('div', 'line-value', value || t('Mesure en cours…'))
    lines.appendChild(el('div', 'line', el('div', 'line-label', label), box))
    return (text: string, health: 'good' | 'weak' | 'bad') => { setText(box, text); box.className = 'line-value ' + health }
  }
  const internet = line(t('Internet')), speed = line(t('Vitesse')), server = currentPlaylist() ? line(t('Serveur de %1', currentPlaylist()!.name)) : null, orient = line(t('Serveur Orient Player'))
  const opening = live.openingMs()
  line(t('Ouverture des chaînes'), opening ? (opening / 1000).toFixed(1) + ' s' : t('Regardez d’abord une chaîne'))
  line(t('Version'), VERSION)
  line(t('Appareil'), modelName())
  line('MAC', identity.mac)
  openPopup(t('Diagnostic'), lines, [t('Fermer'), t('Recommencer')], (index) => { if (index === 1) diagnostic() })
  const ms = async (action: () => Promise<unknown>) => { const start = Date.now(); await action(); return Date.now() - start }
  // Les mesures se suivent : ensemble, elles se fausseraient.
  ;(async () => {
    try {
      await download('https://speed.cloudflare.com/__down?bytes=1', 8000)
      const ping = await ms(() => download('https://speed.cloudflare.com/__down?bytes=1', 8000))
      internet(ping + ' ms', ping < 200 ? 'good' : 'weak')
      const time = await ms(() => download('https://speed.cloudflare.com/__down?bytes=8000000', 25_000))
      const rate = 64_000 / time
      const text = (rate < 10 ? rate.toFixed(1) : String(Math.round(rate))) + ' Mbit/s'
      speed(t(rate >= 25 ? '%1 : suffisant pour la 4K' : rate >= 10 ? '%1 : suffisant pour la Full HD' : rate >= 4 ? '%1 : HD possible, avec des coupures' : '%1 : trop lent pour la HD', text), rate >= 10 ? 'good' : rate >= 4 ? 'weak' : 'bad')
    } catch { internet(t('Pas de réponse'), 'bad'); speed(t('Mesure impossible'), 'bad') }
    if (server) {
      try {
        let users = ''
        const time = await ms(async () => { users = await connections(currentPlaylist()!) })
        server(time + ' ms' + (users ? `, ${t('connexions utilisées : %1', users)}` : ''), time < 1500 ? 'good' : 'weak')
      } catch (error) { server(error instanceof CatalogError ? t(error.text) : t('Pas de réponse'), 'bad') }
    }
    const time = await ms(() => sync(identity).then((result) => { if (result.error) serverError = result.error; else serverError = '' }))
    if (serverError) orient(t('Pas de réponse'), 'bad'); else orient(time + ' ms', time < 1500 ? 'good' : 'weak')
  })()
}

// --- RÉGLAGES ---
const INTRO_MODES: { [mode: string]: string } = { button: 'Proposer de passer', auto: 'Passer automatiquement', off: 'Ne pas passer' }
let settingIndex = 0
function settingsScreen(): Screen {
  type Row = { label: string; image: Parameters<typeof icon>[0]; value: () => string; pick?: () => void }
  const yes = (on: boolean) => t(on ? 'Oui' : 'Non')
  const cycle = <T>(all: T[], now: T): T => all[(all.indexOf(now) + 1) % all.length]
  const codes = ['', ...TRACK_LANGUAGES.map((item) => item.code)]
  const trackName = (code: string, none: string) => (code ? TRACK_LANGUAGES.filter((item) => item.code === code)[0].label : t(none))
  const withPin = (action: () => void) => askPin(t('Code parental actuel (0000 au début)'), (pin) => { if (pin === options.pin) action(); else openPopup(t('Code incorrect'), '', [t('Fermer')], () => undefined) })
  const themes: { [name: string]: string } = { midnight: 'Bleu nuit', amoled: 'Noir et turquoise', ocean: 'Océan et cyan' }
  const list: List<Row> = new List<Row>(10, 0.83, 'setting', (row, item) => {
    empty(row)
    row.appendChild(icon(item.image, 'soft-icon'))
    row.appendChild(el('div', 'name', t(item.label)))
    row.appendChild(el('div', item.pick ? 'value' : 'value soft', item.value()))
  }, (item) => { settingIndex = list.index; if (item.pick) { item.pick(); list.render() } }, () => list.setFocused(true))
  list.setItems([
    { label: 'Playlist', image: 'playlist_play', value: () => (currentPlaylist() ? currentPlaylist()!.name : ''), pick: choosePlaylist },
    { label: 'Ajouter une playlist', image: 'add', value: () => '', pick: addPlaylist },
    { label: 'Téléphone comme télécommande', image: 'settings_remote', value: () => remote.names.join(', '), pick: openRemote },
    { label: 'Actualiser', image: 'replay', value: () => '', pick: () => start(true) },
    { label: 'Langue', image: 'public', value: () => LANGUAGES.filter((item) => item.code === language)[0].label, pick: () => { setLanguage(cycle(LANGUAGES.map((item) => item.code), language)); show(settingsScreen()) } },
    { label: 'Thème', image: 'grid_view', value: () => t(themes[options.theme]), pick: () => setOption('theme', cycle(Object.keys(themes), options.theme)) },
    { label: 'Démarrer sur la dernière chaîne', image: 'live_tv', value: () => yes(options.startOnLast), pick: () => setOption('startOnLast', !options.startOnLast) },
    { label: 'Épisode suivant automatique', image: 'play_arrow', value: () => yes(options.autoNext), pick: () => setOption('autoNext', !options.autoNext) },
    { label: 'Intro des séries', image: 'skip_next', value: () => t(INTRO_MODES[options.intro]), pick: () => setOption('intro', cycle(Object.keys(INTRO_MODES), options.intro)) },
    { label: 'Langue du son préférée', image: 'music_note', value: () => trackName(options.audio, 'Automatique'), pick: () => setOption('audio', cycle(codes, options.audio)) },
    { label: 'Sous-titres préférés', image: 'newspaper', value: () => trackName(options.subtitles, 'Désactivés'), pick: () => setOption('subtitles', cycle(codes, options.subtitles)) },
    { label: 'Taille des sous-titres', image: 'fullscreen', value: () => t(['Petite', 'Normale', 'Grande'][options.subtitleSize]), pick: () => setOption('subtitleSize', (options.subtitleSize + 1) % 3) },
    { label: 'Masquer et ranger les bouquets', image: 'folder', value: () => '', pick: chooseSection },
    { label: 'Contrôle parental', image: 'lock', value: () => yes(options.parental), pick: () => withPin(() => { setOption('parental', !options.parental); list.render() }) },
    { label: 'Changer le code parental', image: 'lock', value: () => '••••', pick: () => withPin(() => askPin(t('Nouveau code'), (pin) => { setOption('pin', pin); openPopup(t('Code enregistré'), '', [t('Fermer')], () => undefined) })) },
    { label: 'Diagnostic', image: 'info', value: () => '', pick: diagnostic },
    { label: 'Adresse MAC', image: 'qr_code_2', value: () => identity.mac },
    { label: 'Code (clé appareil)', image: 'qr_code_2', value: () => identity.key },
    { label: 'Fin', image: 'calendar_month', value: endDate },
    { label: 'Appareil', image: 'tv', value: () => `${modelName()}, ${t('Version d’essai')} ${VERSION}` },
    { label: 'Quitter', image: 'arrow_back', value: () => '', pick: askExit }
  ], settingIndex)
  return page('settings', {
    element: el('div', 'columns', el('div', 'panel settings', list.element)),
    onKey(key) {
      if (key === 'up') return list.move(-1)
      if (key === 'down') list.move(1)
      else if (key === 'chup' || key === 'chdown') list.move(key === 'chup' ? -8 : 8)
      else if (key === 'ok') { settingIndex = list.index; if (list.item && list.item.pick) { list.item.pick(); list.render() } }
      else return false
      return true
    },
    focus: (on) => list.setFocused(on)
  })
}

// --- DÉMARRAGE ---
async function refreshAccount() {
  const result = await sync(identity)
  identity = result.identity
  account = result.account
  serverError = result.error
  await checkInbox()
}

const closed: { [id: number]: 1 } = {}
let notices: Notice[] = []
const announced: { [id: number]: 1 } = {}
/** Messages du panel admin. Un message fermé pendant une coupure est signalé au serveur plus tard. */
async function checkInbox() {
  for (const id of Object.keys(closed)) markRead(identity, Number(id))
  const answer = await inbox(identity)
  if (!answer) return
  notices = answer.notices.filter((notice) => !closed[notice.id])
  showNotices()
}
/** Pendant une vidéo, un bandeau suffit ; la fenêtre s'ouvre à la sortie du lecteur. */
function showNotices() {
  if (popup) return
  const notice = notices[0]
  if (!notice) return remindRenewal()
  if (document.body.classList.contains('watching')) {
    if (announced[notice.id]) return
    announced[notice.id] = 1
    const bar = el('div', 'notice-bar', icon('notifications', 'blue-icon'), el('div', '', el('div', 'notice-title one-line', notice.title), el('div', 'notice-text', notice.body)))
    document.body.appendChild(bar)
    setTimeout(() => bar.remove(), 15_000)
    return
  }
  const title = el('span', 'tab-in', icon('notifications', 'blue-icon'), notice.title)
  openPopup(title, notice.body, [t('Fermer')], () => { closed[notice.id] = 1; notices = notices.filter((item) => item !== notice); markRead(identity, notice.id); showNotices() })
}

let playlistRun = 0
let isFirstOpening = true
async function openPlaylist() {
  const run = ++playlistRun
  const playlist = currentPlaylist()
  if (!account || account.status !== 'ACTIVE' || !playlist) return show(activationScreen())
  show(loadingScreen(t('Chargement des chaînes…')))
  try {
    const next = await loadCatalog(playlist)
    if (run !== playlistRun) return
    catalog = next
  } catch (error) {
    if (run !== playlistRun) return
    const text = error instanceof CatalogError ? t(error.text) : t('Réponse du serveur illisible')
    return openPopup(playlist.name, text, [t('Réessayer'), t('Réglages')], (index) => {
      if (index === 0) return openPlaylist()
      catalog = NO_CATALOG
      show(settingsScreen())
    })
  }
  favorites = read(perPlaylist('favorites'), {})
  category = ALL
  previous = watched = null
  const last = read(perPlaylist('last'), '')
  playing = catalog.channels.filter((channel) => channel.key === last)[0] || null
  arrangeChannels()
  if (options.startOnLast && playing && !isLocked(playing) && isFirstOpening) playChannel(playing)
  else open('home')
  isFirstOpening = false
  showNotices()
}

async function start(again = false) {
  show(loadingScreen(t('Chargement…')))
  if (!again) {
    askForKeys()
    await findRelay()
    identity = await loadIdentity()
    account = savedAccount()
  }
  await refreshAccount()
  openPlaylist()
}

function onKeyDown(event: KeyboardEvent) {
  const key = keyOf(event)
  // Un vrai clavier peut écrire directement dans la recherche.
  if (!key && !popup && screen && screen.onText && event.key && event.key.length === 1 && !event.ctrlKey && !event.metaKey) { event.preventDefault(); return screen.onText(event.key.toUpperCase()) }
  if (!key) return
  event.preventDefault()
  press(key)
}
function press(key: Key) {
  if (popup) return popup.onKey(key)
  if (typed && key === 'ok') return openTyped()
  if (typed && key === 'back') return cancelTyped()
  if (screen) screen.onKey(key)
}

/** Une unité vaut 100 pixels sur un écran de 1920 : l'affichage est le même en 720p, 1080p et 4K. */
const resize = () => { document.documentElement.style.fontSize = (Math.min(window.innerWidth, (window.innerHeight * 16) / 9) / 19.2) + 'px' }
resize()
window.addEventListener('resize', resize)
document.addEventListener('keydown', onKeyDown)
document.body.className = 'on-' + platform
applyLook()
remote.start()
document.addEventListener('visibilitychange', () => { if (document.hidden) remote.stop(); else remote.start() })
setInterval(() => {
  if (!sleepIsOver() || !document.body.classList.contains('watching')) return
  open('home')
  openPopup(t('Minuterie terminée'), t('La lecture est arrêtée.'), [t('Fermer')], () => undefined)
}, 5_000)
let reports = 0
const report = (text: string) => { if (identity && reports++ < 3) reportCrash(identity, VERSION, text) }
window.addEventListener('error', (event) => { if (event.error) report(String(event.error.stack || event.message)) })
window.addEventListener('unhandledrejection', (event) => { const reason = (event as any).reason; report(String((reason && reason.stack) || reason)) })
setInterval(async () => {
  if (!screen || !account || account.status !== 'ACTIVE') return
  await refreshAccount()
  // Le serveur a répondu : un abonnement fini ou bloqué ferme la lecture.
  if (!serverError && account && (account as Account).status !== 'ACTIVE') openPlaylist()
}, 10 * 60_000)
start()
