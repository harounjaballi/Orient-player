import qrcode from 'qrcode-generator'
import { CatalogError, loadCatalog, loadPrograms, NO_CATALOG, type Catalog, type Channel, type Program } from './catalog.ts'
import { createCinema, type Body, type Screen, type Tab } from './cinema.ts'
import { language, LANGUAGES, setLanguage, t } from './i18n.ts'
import { loadIdentity, type Identity } from './identity.ts'
import { keyOf, type Key } from './keys.ts'
import { findRelay } from './net.ts'
import { askForKeys, exitApp, modelName, platform } from './platform.ts'
import { LivePlayer, type PlayerState } from './player.ts'
import { inbox, markRead, savedAccount, sync, type Account, type Notice } from './server.ts'
import { read, write } from './store.ts'
import { Buttons, el, empty, List, setText } from './ui.ts'

declare const VERSION: string
declare const CLIENT_SITE: string

const root = document.getElementById('app')!
const videoHolder = document.getElementById('video')!
const ALL = 'Toutes', FAVORITES = 'Favoris'

let identity: Identity
let account: Account | null = null
let serverError = ''
let catalog: Catalog = NO_CATALOG
let screen: Screen | null = null
let popup: { element: HTMLElement; onKey(key: Key): void } | null = null

// --- ÉCRANS ET FENÊTRES ---
function show(next: Screen) {
  if (screen && screen.onLeave) screen.onLeave()
  empty(root)
  screen = next
  root.appendChild(next.element)
  if (next.onShow) next.onShow()
}

function openPopup(title: string, text: string, labels: string[], onPick: (index: number) => void) {
  closePopup()
  const buttons = new Buttons(labels, (index) => { closePopup(); onPick(index) })
  buttons.render(true)
  const element = el('div', 'popup-back', el('div', 'popup', el('div', 'popup-title', title), text ? el('div', 'popup-text', text) : null, buttons.element))
  document.body.appendChild(element)
  popup = {
    element,
    onKey(key) {
      if (key === 'left' || key === 'up') buttons.move(-1)
      else if (key === 'right' || key === 'down') buttons.move(1)
      else if (key === 'ok') buttons.press()
      else if (key === 'back') { closePopup(); onPick(0) }
    }
  }
}
function closePopup() { if (popup) { popup.element.remove(); popup = null } }

/** « Non » est choisi d'avance, et Retour ferme la question. */
const askExit = () => openPopup(t('Voulez-vous quitter l’application ?'), '', [t('Non, rester'), t('Oui, quitter')], (index) => { if (index === 1) exitApp() })

const brand = () => el('div', 'brand', 'Orient ', el('span', '', 'Player'))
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
function activationScreen(): Screen {
  const status = account ? account.status : 'PENDING'
  const whatsapp = read<string>('whatsapp', '')
  const renew = status === 'EXPIRED' && whatsapp
    ? `https://wa.me/${whatsapp}?text=${encodeURIComponent(t('Bonjour, je veux renouveler Orient Player. Adresse MAC : %1', identity.mac))}` : ''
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

// --- FAVORIS ET DERNIÈRE CHAÎNE ---
const currentPlaylist = () => (account && (account.playlists.filter((item) => item.id === read('playlist', ''))[0] || account.playlists[0])) || null
const perPlaylist = (name: string) => `${name}_${currentPlaylist() ? currentPlaylist()!.id : ''}`
let favorites: { [key: string]: 1 } = {}
function toggleFavorite(key: string) {
  if (favorites[key]) delete favorites[key]
  else favorites[key] = 1
  write(perPlaylist('favorites'), favorites)
}

function channelsOf(category: string): Channel[] {
  if (category === ALL) return catalog.channels
  if (category === FAVORITES) return catalog.channels.filter((channel) => favorites[channel.key])
  return catalog.channels.filter((channel) => channel.category === category)
}
let category = ALL
let playing: Channel | null = null

/** Bouquets et chaînes côte à côte : la même liste sur la page TV en direct et par-dessus la vidéo. */
class ChannelBrowser {
  readonly categories: List<{ name: string; count: number }>
  readonly channels: List<Channel>
  zone: 'categories' | 'channels' = 'channels'
  constructor(shown: number, onOpen: (channel: Channel) => void, private readonly onFocus: () => void) {
    this.categories = new List(shown, 0.84, 'category', (row, item) => {
      empty(row)
      if (item.name === category) row.className += ' chosen'
      row.appendChild(el('div', 'name', item.name === ALL || item.name === FAVORITES || item.name === 'Autres' ? t(item.name) : item.name))
      row.appendChild(el('div', 'count', String(item.name === FAVORITES ? channelsOf(FAVORITES).length : item.count)))
    }, () => this.pickCategory(), () => this.focus('categories'))
    this.channels = new List(shown, 0.84, 'channel', (row, item) => {
      empty(row)
      if (playing && item.key === playing.key) row.className += ' chosen'
      row.appendChild(el('div', 'number', String(item.num)))
      row.appendChild(logo(item))
      row.appendChild(el('div', 'name', item.name))
      if (favorites[item.key]) row.appendChild(el('div', 'star', '★'))
    }, onOpen, () => this.focus('channels'))
    this.reload()
  }
  reload() {
    const all = [{ name: ALL, count: catalog.channels.length }, { name: FAVORITES, count: 0 }, ...catalog.categories]
    let at = 0
    all.forEach((item, index) => { if (item.name === category) at = index })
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
    if (key === 'up' || key === 'down') { const moved = list.move(key === 'up' ? -1 : 1); if (moved) this.onFocus(); return moved || key === 'down' || this.zone === 'channels' }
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
      this.categories.render()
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
      if (!programs.length) { this.element.appendChild(el('div', 'soft', t('Pas de programme annoncé'))); return }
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
  stop() { clearTimeout(this.timer); this.key = '' }
}

// --- ONGLETS ET PAGES ---
const TABS: { tab: Tab; label: string }[] = [
  { tab: 'home', label: 'Accueil' }, { tab: 'live', label: 'TV en direct' }, { tab: 'movie', label: 'Films' }, { tab: 'series', label: 'Séries' },
  { tab: 'favorites', label: 'Favoris' }, { tab: 'search', label: 'Recherche' }, { tab: 'settings', label: 'Réglages' }
]
const clock = () => el('div', 'clock', hour(Date.now()))
setInterval(() => { const all = document.querySelectorAll('.clock'); for (let at = 0; at < all.length; at++) setText(all[at], hour(Date.now())) }, 5_000)

function open(tab: Tab) {
  if (tab === 'home') show(cinema.homeScreen())
  else if (tab === 'live') show(liveScreen())
  else if (tab === 'favorites') cinema.favoritesScreen()
  else if (tab === 'search') cinema.searchScreen()
  else if (tab === 'settings') show(settingsScreen())
  else cinema.shelfScreen(tab)
}

/** Les onglets en haut, la page dessous. Haut mène aux onglets, Retour à l'accueil, puis à la question avant de quitter. */
function page(tab: Tab, body: Body): Screen {
  const at = TABS.map((item) => item.tab).indexOf(tab)
  const tabs = new Buttons(TABS.map((item) => t(item.label)), (index) => open(TABS[index].tab), 'tabs')
  tabs.element.children[at].setAttribute('data-active', '1')
  let onTabs = false
  const focus = (up: boolean) => { onTabs = up; if (up) tabs.index = at; tabs.render(up); body.focus(!up) }
  // Un clic dans la page y ramène la sélection.
  body.element.addEventListener('click', () => { if (onTabs) { onTabs = false; tabs.render(false) } })
  return {
    element: el('div', 'page page-' + tab, el('div', 'top', brand(), tabs.element, clock()), body.element),
    onKey(key) {
      if (onTabs) {
        if (key === 'left') tabs.move(-1)
        else if (key === 'right') tabs.move(1)
        else if (key === 'ok') tabs.press()
        else if (key === 'down') focus(false)
        else if (key === 'back') { if (tab === 'home') askExit(); else open('home') }
      } else if (!body.onKey(key)) {
        if (key === 'up') focus(true)
        else if (key === 'back') { if (tab === 'home') askExit(); else open('home') }
      }
    },
    onShow() { if (body.onShow) body.onShow(); focus(false) },
    onLeave() { if (body.onLeave) body.onLeave() },
    onText(letter) { if (body.onText) { focus(false); body.onText(letter) } }
  }
}

const cinema = createCinema({
  show, page, open, clock, brand, logo, askExit, toggleFavorite,
  isShown: (item) => screen === item,
  loading: loadingScreen,
  popup: openPopup,
  playChannel: (channel) => playChannel(channel),
  catalog: () => catalog,
  isFavorite: (key) => !!favorites[key],
  storageKey: perPlaylist,
  playlistName: () => (currentPlaylist() ? currentPlaylist()!.name : '')
}, videoHolder)

// --- PAGE TV EN DIRECT ---
function liveScreen(): Screen {
  const programs = new ProgramView()
  const name = el('div', 'side-name'), art = el('div', 'side-logo')
  let isReady = false
  const browser: ChannelBrowser = new ChannelBrowser(11, playChannel, () => update())
  isReady = true
  function update() {
    if (!isReady) return // la liste signale sa sélection pendant sa création
    const channel = browser.channels.item
    setText(name, channel ? channel.name : t('Aucune chaîne ici'))
    if (art.getAttribute('data-key') !== (channel ? channel.key : '')) {
      art.setAttribute('data-key', channel ? channel.key : '')
      empty(art)
      if (channel) art.appendChild(logo(channel))
    }
    programs.show(channel)
  }
  update()
  return page('live', {
    element: el('div', 'columns',
      el('div', 'panel', browser.categories.element), el('div', 'panel', browser.channels.element),
      el('div', 'panel side', art, name, programs.element, el('div', 'hint', t('Flèche droite : ajouter ou retirer des favoris')))),
    onKey(key) {
      if (/^\d$/.test(key)) { typeDigit(key); return true }
      if (key === 'back' && browser.zone === 'channels') { browser.focus('categories'); return true }
      return browser.onKey(key, playChannel)
    },
    focus: (on) => browser.focus(on ? browser.zone : null),
    onLeave: () => programs.stop()
  })
}

// --- LECTEUR ---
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
  }, 1500)
}
const channelBefore = () => (watched && playing && watched.key !== playing.key ? watched : previous)

function playChannel(channel: Channel) {
  playing = channel
  if (screen && screen.element.id === 'player') (screen as PlayerScreen).change(channel)
  else show(new PlayerScreen(channel))
}

class PlayerScreen implements Screen {
  private readonly banner = el('div', 'banner')
  private readonly message = el('div', 'message')
  private readonly programs = new ProgramView()
  private readonly player = new LivePlayer(videoHolder, (state) => this.onState(state))
  private browser: ChannelBrowser | null = null
  private menu: HTMLElement | null = null
  private bannerTimer = 0
  private startTimer = 0
  readonly element = el('div', 'player', this.message, this.banner)
  private readonly onVisibility = () => {
    // La télé est passée à une autre application : on rend le lecteur, puis on reprend en direct.
    if (document.hidden) this.player.stop()
    else if (playing) this.player.play(playing)
  }

  constructor(channel: Channel) {
    this.element.id = 'player'
    document.body.classList.add('watching')
    document.addEventListener('visibilitychange', this.onVisibility)
    this.element.addEventListener('click', (event) => { if (event.target === this.element) this.menu ? this.closeMenu() : this.openMenu() })
    this.change(channel, 0)
  }

  change(channel: Channel, wait = 350) {
    this.closeMenu()
    this.player.stop()
    this.showBanner(channel)
    this.onState('loading')
    remember(channel)
    clearTimeout(this.startTimer)
    // Zapper vite ne doit pas ouvrir chaque chaîne traversée.
    this.startTimer = window.setTimeout(() => this.player.play(channel), wait)
  }

  private onState(state: PlayerState) {
    if (state === 'idle') return
    this.element.setAttribute('data-state', state)
    empty(this.message)
    if (state === 'playing') return
    if (state !== 'failed') this.message.appendChild(el('div', 'spinner'))
    this.message.appendChild(el('div', '', t(state === 'loading' ? 'Chargement…' : state === 'retrying' ? 'La chaîne revient…' : 'Cette chaîne ne répond pas. OK pour réessayer.')))
  }

  private showBanner(channel: Channel) {
    empty(this.banner)
    this.programs.stop()
    this.programs.show(channel, 600)
    this.banner.appendChild(logo(channel))
    this.banner.appendChild(el('div', 'banner-text', el('div', 'side-name', `${channel.num}. ${channel.name}`), this.programs.element))
    this.banner.appendChild(el('div', 'clock', hour(Date.now())))
    this.banner.style.display = ''
    clearTimeout(this.bannerTimer)
    this.bannerTimer = window.setTimeout(() => { this.banner.style.display = 'none' }, 5_000)
  }

  private openMenu() {
    // Le zapping a pu quitter le bouquet choisi : on ouvre celui de la chaîne en cours.
    if (playing && !channelsOf(category).some((item) => item.key === playing!.key)) category = playing.category
    this.browser = new ChannelBrowser(12, playChannel, () => undefined)
    this.menu = el('div', 'menu', this.browser.categories.element, this.browser.channels.element)
    this.banner.style.display = 'none'
    this.element.appendChild(this.menu)
  }
  private closeMenu() { if (this.menu) { this.menu.remove(); this.menu = null; this.browser = null } }

  private zap(by: number) {
    let list = channelsOf(category)
    let at = -1
    const find = () => list.forEach((item, index) => { if (playing && item.key === playing.key) at = index })
    find()
    if (at < 0) { list = catalog.channels; find() }
    if (list.length) playChannel(list[(at + by + list.length) % list.length])
  }

  onKey(key: Key) {
    if (/^\d$/.test(key)) return typeDigit(key)
    if (this.browser) {
      if (key === 'back') this.closeMenu()
      else this.browser.onKey(key, playChannel)
      return
    }
    if (key === 'back' || key === 'stop') show(liveScreen())
    else if (key === 'ok') { if (this.player.state === 'failed' && playing) this.player.play(playing); else this.openMenu() }
    else if (key === 'up' || key === 'chup') this.zap(1)
    else if (key === 'down' || key === 'chdown') this.zap(-1)
    else if (playing) this.showBanner(playing)
  }

  onLeave() {
    clearTimeout(this.startTimer)
    clearTimeout(this.bannerTimer)
    this.programs.stop()
    this.player.stop()
    document.removeEventListener('visibilitychange', this.onVisibility)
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

// --- RÉGLAGES ---
function settingsScreen(): Screen {
  const list = new List<{ label: string; value: () => string; pick?: () => void }>(8, 0.95, 'setting', (row, item) => {
    empty(row)
    row.appendChild(el('div', 'name', t(item.label)))
    row.appendChild(el('div', item.pick ? 'value' : 'value soft', item.value()))
  }, (item) => { if (item.pick) item.pick() }, () => list.setFocused(true))
  const playlists = account ? account.playlists : []
  list.setItems([
    { label: 'Playlist', value: () => (currentPlaylist() ? currentPlaylist()!.name : ''), pick: () => {
      if (playlists.length < 2) return
      write('playlist', playlists[(playlists.indexOf(currentPlaylist()!) + 1) % playlists.length].id)
      openPlaylist()
    } },
    { label: 'Langue', value: () => LANGUAGES.filter((item) => item.code === language)[0].label, pick: () => {
      const at = LANGUAGES.map((item) => item.code).indexOf(language)
      setLanguage(LANGUAGES[(at + 1) % LANGUAGES.length].code)
      show(settingsScreen())
      screen!.onKey('down')
    } },
    { label: 'Actualiser', value: () => '', pick: () => start(true) },
    { label: 'Adresse MAC', value: () => identity.mac },
    { label: 'Code (clé appareil)', value: () => identity.key },
    { label: 'Fin', value: endDate },
    { label: 'Appareil', value: () => `${modelName()}, ${t('Version d’essai')} ${VERSION}` },
    { label: 'Quitter', value: () => '', pick: askExit }
  ])
  return page('settings', {
    element: el('div', 'columns', el('div', 'panel settings', list.element)),
    onKey(key) {
      if (key === 'up') return list.move(-1)
      if (key === 'down') list.move(1)
      else if (key === 'ok') { if (list.item && list.item.pick) list.item.pick() }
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
async function checkInbox() {
  const answer = await inbox(identity)
  if (!answer || popup || document.body.classList.contains('watching')) return
  const next = answer.notices.filter((notice) => !closed[notice.id])[0]
  if (next) openNotice(next)
}
function openNotice(notice: Notice) {
  openPopup(notice.title, notice.body, [t('Fermer')], () => { closed[notice.id] = 1; markRead(identity, notice.id) })
}

let playlistRun = 0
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
  open('home')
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
setInterval(async () => {
  if (!screen || !account || account.status !== 'ACTIVE') return
  await refreshAccount()
  // Le serveur a répondu : un abonnement fini ou bloqué ferme la lecture.
  if (!serverError && account && (account as Account).status !== 'ACTIVE') openPlaylist()
}, 10 * 60_000)
start()
