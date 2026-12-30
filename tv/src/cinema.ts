import { isAdult, type Catalog, type Channel } from './catalog.ts'
import { categoryIcon, icon, type IconName } from './icons.ts'
import { language, t } from './i18n.ts'
import type { Key } from './keys.ts'
import { isLocked, layoutOf, options, setOption, visible } from './options.ts'
import { OptionsPanel } from './panel.ts'
import { FilmPlayer, type FilmState } from './player.ts'
import { read, write } from './store.ts'
import { fold, imageSize, loadShelf, movieDetails, seriesDetails, type Details, type Episode, type Kind, type Shelf, type Title } from './titles.ts'
import { Buttons, el, empty, Grid, List, picture, Rail, setText } from './ui.ts'

/** keepsPlaying : la chaîne en cours continue sur cet écran. */
export interface Screen { element: HTMLElement; keepsPlaying?: boolean; onKey(key: Key): void; onLeave?(): void; onShow?(): void; onText?(letter: string): void; now?(): Now | null; control?(action: string, ms: number): boolean }
/** Ce qui est en lecture, pour la télécommande du téléphone. Durées en millisecondes. */
export type Now = { key: string; title: string; subtitle: string; live: boolean; running: boolean; position: number; duration: number; next: boolean }
export type Hint = { icon?: IconName; text?: string; bare?: boolean; label: string; key: Key }
export type Tab = 'home' | 'live' | 'guide' | 'radio' | 'movie' | 'series' | 'favorites' | 'search' | 'settings'
/** Ce que la page met sous les onglets. onKey rend faux quand la touche n'a pas d'effet : la page peut alors s'en servir. */
export interface Body { element: HTMLElement; onKey(key: Key): boolean; focus(on: boolean): void; onLeave?(): void; onShow?(): void; onText?(letter: string): void }
export interface Host {
  show(screen: Screen): void
  isShown(screen: Screen): boolean
  page(tab: Tab, body: Body, hints?: Hint[]): Screen
  footer(hints: Hint[], className?: string): HTMLElement
  guard(item: { adult: boolean; name: string }, action: () => void): void
  wifi(): HTMLElement
  addPlaylist(): void
  openRemote(): void
  choosePlaylist(): void
  mac(): string
  date(): string
  isOnline(): boolean
  open(tab: Tab): void
  loading(text: string): Screen
  popup(title: string, text: string, labels: string[], onPick: (index: number) => void): void
  brand(tagline?: boolean): HTMLElement
  clock(): HTMLElement
  logo(channel: Channel): HTMLElement
  playChannel(channel: Channel): void
  catalog(): Catalog
  isFavorite(key: string): boolean
  toggleFavorite(key: string): void
  storageKey(name: string): string
  playlistName(): string
  askExit(): void
}

type Progress = { title: Title; at: number; position: number; duration: number; episode?: { id: string; season: number; number: number; name: string } }
type Card = Title | Channel
const isTitle = (card: Card): card is Title => 'kind' in card

export function createCinema(host: Host, videoHolder: HTMLElement) {
  // --- CATALOGUE, CHARGÉ À LA PREMIÈRE OUVERTURE ---
  let owner: Catalog | null = null
  let shelves: { [kind: string]: Promise<Shelf> } = {}
  function shelf(kind: Kind): Promise<Shelf> {
    const catalog = host.catalog()
    if (owner !== catalog) { owner = catalog; shelves = {} }
    if (!shelves[kind]) {
      const run = loadShelf(catalog, kind)
      shelves[kind] = run
      run.catch(() => { if (shelves[kind] === run) delete shelves[kind] })
    }
    return shelves[kind]
  }

  /** Montre l'attente, puis la page. Sans effet si le client est parti ailleurs entre-temps. */
  function withShelves(kinds: Kind[], done: (shelves: Shelf[]) => Screen, retry: () => void) {
    const waiting = host.loading(t('Chargement des films et séries…'))
    host.show(waiting)
    Promise.all(kinds.map(shelf)).then((all) => { if (host.isShown(waiting)) host.show(done(all)) }, () => {
      if (!host.isShown(waiting)) return
      host.open('home')
      host.popup(host.playlistName(), t('Le serveur n’a pas donné la liste des films et séries'), [t('Réessayer'), t('Accueil')], (index) => { if (index === 0) retry() })
    })
  }

  // --- REPRISE ---
  const progress = (): { [key: string]: Progress } => read(host.storageKey('progress'), {})
  function saveProgress(title: Title, episode: Episode | null, next: Episode | null, position: number, duration: number) {
    const all = progress()
    const finished = duration > 0 && position / duration > 0.95
    if (finished && !next) delete all[title.key]
    else if (finished && next) all[title.key] = { title, at: Date.now(), position: 0, duration: 0, episode: short(next) }
    else if (position > 20 || (all[title.key] && episode)) all[title.key] = { title, at: Date.now(), position, duration, episode: episode ? short(episode) : undefined }
    const keys = Object.keys(all).sort((a, b) => all[b].at - all[a].at)
    keys.slice(30).forEach((key) => delete all[key])
    write(host.storageKey('progress'), all)
  }
  const short = (episode: Episode) => ({ id: episode.id, season: episode.season, number: episode.number, name: episode.name })
  const minutes = (seconds: number) => Math.max(1, Math.round(seconds / 60))

  // --- CARTES ---
  function drawCard(cell: HTMLElement, card: Card) {
    const inside = el('div', 'card', isTitle(card) ? picture(imageSize(card.poster, 'w342'), 'poster', card.name) : el('div', 'poster channel-card', host.logo(card)), el('div', 'cell-name', card.name))
    if (isTitle(card) && card.rating > 0) inside.appendChild(el('div', 'badge rating', '★ ' + card.rating.toFixed(1)))
    inside.appendChild(el('div', 'badge star', isLocked(card) ? icon('lock', 'red-icon') : host.isFavorite(card.key) ? icon('star', 'gold-icon') : icon('star_border', 'star-icon')))
    cell.appendChild(inside)
  }
  const openCard = (card: Card, back: Screen) => { if (!isTitle(card)) host.playChannel(card); else host.guard(card, () => (card.kind === 'movie' ? movieScreen(card, back) : seriesScreen(card, back))) }

  // --- LES PLUS REGARDÉS ---
  type Views = { [key: string]: { count: number; title: Title } }
  const views = (): Views => read(host.storageKey('views'), {})
  function countView(title: Title) {
    const all = views()
    all[title.key] = { count: (all[title.key] ? all[title.key].count : 0) + 1, title }
    const keys = Object.keys(all).sort((a, b) => all[b].count - all[a].count)
    keys.slice(60).forEach((key) => delete all[key])
    write(host.storageKey('views'), all)
  }

  // --- ACCUEIL ---
  const TILES: { tab: Tab; title: string; text: string }[] = [
    { tab: 'live', title: 'TV en direct', text: 'Chaînes TV' }, { tab: 'movie', title: 'Films', text: 'Derniers ajouts' }, { tab: 'series', title: 'Séries', text: 'Vos séries préférées' }, { tab: 'radio', title: 'Radios', text: 'Toutes les radios' },
    { tab: 'favorites', title: 'Favoris', text: 'Vos contenus' }, { tab: 'search', title: 'Recherche', text: 'Trouvez facilement' }
  ]
  let tileIndex = 0
  let homeRecent: { owner: Catalog; titles: Title[] } | null = null
  function homeScreen(): Screen {
    const tiles = new Rail<typeof TILES[0]>(6, 3.05, (cell, tile) => {
      const card = el('div', 'tile', el('div', 'tile-name', t(tile.title)), el('div', 'tile-text', t(tile.text)))
      card.style.backgroundImage = `url(carte_${tile.tab}.png)`
      cell.appendChild(card)
    }, (tile) => { tileIndex = tiles.index; host.open(tile.tab) })
    tiles.index = tileIndex
    tiles.setItems(TILES)

    const going = new Rail<Progress>(4, 4.62, (cell, item) => {
      const left = item.duration - item.position
      const line = el('div', 'progress', el('div'))
      ;(line.firstChild as HTMLElement).style.width = (item.duration ? Math.round((100 * item.position) / item.duration) : 0) + '%'
      cell.appendChild(el('div', 'going', picture(imageSize(item.title.poster, 'w342'), 'going-poster', item.title.name),
        el('div', 'going-text', el('div', 'going-name', item.title.name), item.episode ? el('div', 'soft one-line', `S${item.episode.season} E${item.episode.number} • ${item.episode.name}`) : null,
          el('div', 'accent one-line', item.duration ? t('Reste %1 min', String(minutes(left))) : t('Épisode suivant')), line)))
    }, (item) => resume(item, self))
    const recent = new Rail<Title>(8, 2.3, (cell, title) => { cell.appendChild(picture(imageSize(title.poster, 'w342'), 'poster', title.name)) }, (title) => openCard(title, self))
    const goingPart = el('div', 'part', el('div', 'part-title', t('Continuer à regarder')), going.element)
    const recentTitle = el('div', 'part-title', '')
    const seeAll = el('div', 'see-all', t('Voir tout'), icon('keyboard_arrow_right'))
    seeAll.addEventListener('click', () => host.open('movie'))
    const recentPart = el('div', 'part', el('div', 'part-head', recentTitle, seeAll), recent.element)
    const scroller = el('div', 'home-scroll', tiles.element, goingPart, recentPart)
    const actions = new Buttons([el('span', 'tab-in', icon('qr_code_2'), host.mac()), el('span', 'tab-in', icon('settings_remote')), el('span', 'tab-in', icon('settings')), el('span', 'tab-in', icon('playlist_play'), el('span', 'playlist-name', host.playlistName())), el('span', 'tab-in', icon('add'), t('Ajouter une playlist'))],
      (index) => [host.addPlaylist, host.openRemote, () => host.open('settings'), host.choosePlaylist, host.addPlaylist][index]())
    const buttons: HTMLElement[] = [].slice.call(actions.element.children)
    actions.index = 3

    let zone = 1
    const rails = () => [tiles, going, recent].filter((rail) => rail.items.length > 0)
    const render = () => {
      const all = rails()
      zone = Math.min(zone, all.length)
      actions.render(zone === 0)
      all.forEach((rail, index) => rail.render(index === zone - 1))
      scroller.style.transform = zone === 3 ? 'translateY(-2.3rem)' : 'none'
    }
    const self: Screen = {
      element: el('div', 'home', el('div', 'home-art'),
        el('div', 'top', host.brand(true), el('div', 'spacer'), el('div', 'mac-pill', buttons[0]), host.wifi(), el('div', 'bar-line'), host.clock(), el('div', 'soft date-long', host.date()), el('div', 'gear phone', buttons[1]), el('div', 'gear', buttons[2])),
        el('div', 'hero', el('div', 'hero-text', el('div', 'hero-title', t('Le meilleur du divertissement')), el('div', 'soft', t('Films • Séries • TV en direct • Radios')), el('div', 'hero-line')), el('div', 'outline', buttons[3]), el('div', 'filled', buttons[4])),
        el('div', 'home-window', scroller),
        el('div', 'home-foot', el('div', 'server ' + (host.isOnline() ? 'good' : 'bad'), t(host.isOnline() ? 'Serveur connecté' : 'Pas de connexion Internet, ou serveur injoignable')), host.footer([{ text: 'OK', label: 'Sélectionner', key: 'ok' }, { icon: 'undo', label: 'Retour', key: 'back' }]))),
      onKey(key) {
        const all = rails()
        if (key === 'back') return host.askExit()
        if (key === 'up') { zone = Math.max(0, zone - 1); render() }
        else if (key === 'down') { zone = Math.min(zone + 1, all.length); render() }
        else if (key === 'left' || key === 'right') { if (zone === 0) actions.move(key === 'left' ? -1 : 1); else all[zone - 1].move(key === 'left' ? -1 : 1) }
        else if (key === 'ok') { if (zone === 0) actions.press(); else all[zone - 1].press() }
      },
      onShow() {
        const all = progress()
        going.setItems(Object.keys(all).map((key) => all[key]).filter((item) => !isLocked(item.title)).sort((a, b) => b.at - a.at))
        goingPart.style.display = going.items.length ? '' : 'none'
        showRecent()
        render()
      }
    }
    function showRecent() {
      const seen = views()
      const most = Object.keys(seen).map((key) => seen[key]).filter((item) => !isLocked(item.title)).sort((a, b) => b.count - a.count).map((item) => item.title).slice(0, 20)
      const titles = most.length ? most : homeRecent && homeRecent.owner === host.catalog() ? homeRecent.titles : []
      setText(recentTitle, t(most.length ? 'Les plus regardés' : 'Nouveautés'))
      recentPart.style.display = titles.length ? '' : 'none'
      recent.setItems(titles)
    }
    if (!homeRecent || homeRecent.owner !== host.catalog()) {
      // Les films arrivent après l'accueil : la télé en direct reste utilisable tout de suite.
      const catalog = host.catalog()
      const newest = (shelf: Shelf, count: number) => shelf.titles.filter((title) => !title.adult).sort((a, b) => b.added - a.added).slice(0, count)
      const none = () => [] as Title[]
      Promise.all([shelf('movie').then((all) => newest(all, 12), none), shelf('series').then((all) => newest(all, 8), none)]).then(([movies, series]) => {
        homeRecent = { owner: catalog, titles: movies.concat(series).sort((a, b) => b.added - a.added) }
        if (host.isShown(self)) { showRecent(); render() }
      })
    }
    return self
  }

  // --- FILMS, SÉRIES, FAVORIS ---
  const ALL = 'Tous', FAVORITES = 'Favoris'
  type Scope = Kind | 'live' | 'all'
  const chosen: { [kind: string]: string } = {}
  function gridPage(tab: Tab, groups: { name: string; label: string; items: () => Card[] }[], empties: string, searchLabel: string, scope: Scope): Screen {
    let zone: 'groups' | 'search' | 'cards' | 'side' = 'cards'
    let hinted = ''
    const groupList: List<typeof groups[0]> = new List(10, 0.83, 'category', (row, group) => {
      empty(row)
      const isChosen = group.name === chosen[tab]
      if (isChosen) row.className += ' chosen'
      row.appendChild(categoryIcon(group.name[0] === '/' ? group.name.slice(1) : group.name, 'theaters', isAdult(group.name, '')))
      row.appendChild(el('div', 'name', group.label))
      row.appendChild(el('div', 'count', `(${group.items().length})`))
      if (isChosen) row.appendChild(icon('keyboard_arrow_right', 'small-icon'))
    }, () => pick(), () => focus('groups'), groups[groups.length - 1].name === FAVORITES)
    const cards: Grid<Card> = new Grid<Card>(3, 2, 2.5, 3.66, (card) => card.key, drawCard, (card) => { if (hinted === card.key) openCard(card, self); else { hinted = card.key; focus('cards') } }, () => undefined)
    const nothing = el('div', 'nothing soft', t(empties))
    const search = el('div', 'panel search-field', icon('search', 'violet-icon'), t(searchLabel))
    search.addEventListener('click', () => searchScreen(scope))
    const side = el('div', 'panel card-side')
    let actions: Buttons | null = null
    let sideKey = '', timer = 0
    /** Fiche courte de l'affiche choisie ; le résumé n'est demandé que si la sélection s'arrête. */
    function drawSide() {
      const card = cards.item
      if (card && sideKey === card.key) return
      sideKey = card ? card.key : ''
      clearTimeout(timer)
      empty(side)
      actions = null
      if (!card) return
      const text = el('div', 'side-plot')
      const facts = el('div', 'side-facts', el('div', 'side-title', card.name))
      if (isTitle(card)) {
        if (card.rating) facts.appendChild(el('div', 'gold', '★ ' + card.rating.toFixed(1)))
        if (card.year) facts.appendChild(el('div', '', String(card.year)))
      }
      facts.appendChild(el('div', 'soft', card.category === 'Autres' ? t(card.category) : card.category))
      const star = el('span', 'tab-in', icon(host.isFavorite(card.key) ? 'star' : 'star_border', 'gold-icon'))
      actions = new Buttons([el('span', 'tab-in', icon('play_arrow'), t('Regarder')), star], (index) => {
        if (index === 0) return openCard(card, self)
        host.toggleFavorite(card.key)
        sideKey = ''
        cards.refresh()
        groupList.render()
        drawSide()
        actions!.index = 1
        focus('side')
      })
      side.appendChild(el('div', 'side-head', isTitle(card) ? picture(imageSize(card.poster, 'w342'), 'side-poster', card.name) : el('div', 'side-poster channel-card', host.logo(card)), facts))
      side.appendChild(text)
      side.appendChild(actions.element)
      if (!isTitle(card) || isLocked(card)) return
      timer = window.setTimeout(() => {
        const plot = card.kind === 'movie' ? movieDetails(host.catalog().account, card) : seriesDetails(host.catalog(), card).then((found) => found.details)
        plot.then((details) => { if (sideKey === card.key) setText(text, details.plot) }, () => undefined)
      }, 700)
    }
    function fill() {
      const group = groups.filter((item) => item.name === chosen[tab])[0] || groups[0]
      chosen[tab] = group.name
      const items = group.items()
      cards.setItems(items)
      nothing.style.display = items.length ? 'none' : ''
      if (!items.length) zone = 'groups'
      sideKey = ''
      drawSide()
    }
    function focus(next: typeof zone | null) {
      if (next) zone = next
      groupList.setFocused(next === 'groups')
      cards.setFocused(next === 'cards')
      search.classList.toggle('focused', next === 'search')
      drawSide()
      if (actions) actions.render(next === 'side')
      if (next === 'cards' && cards.item) hinted = cards.item.key
    }
    function pick() { chosen[tab] = groupList.item!.name; zone = 'cards'; fill(); focus(zone); groupList.render() }
    fill()
    groupList.setItems(groups, groups.map((item) => item.name).indexOf(chosen[tab]))
    focus(zone)
    const self = host.page(tab, {
      element: el('div', 'columns', el('div', 'panel side-list', groupList.element), el('div', 'card-list', search, el('div', 'panel cards', cards.element, nothing)), side),
      onKey(key) {
        if (key === 'back' && zone !== 'groups') { focus(zone === 'side' ? 'cards' : 'groups'); return true }
        if (zone === 'groups') {
          if (key === 'up') return groupList.move(-1)
          if (key === 'down') groupList.move(1)
          else if (key === 'chup' || key === 'chdown') groupList.move(key === 'chup' ? -8 : 8)
          else if (key === 'ok') pick()
          else if (key === 'right') { if (cards.items.length) focus('cards') }
          else return false
          return true
        }
        if (zone === 'search') {
          if (key === 'ok') searchScreen(scope)
          else if (key === 'down') { if (cards.items.length) focus('cards') }
          else if (key === 'left') focus('groups')
          else return key !== 'up' && key !== 'back'
          return true
        }
        if (zone === 'side') {
          if (key === 'left') { if (actions!.index > 0) actions!.move(-1); else focus('cards') }
          else if (key === 'right') actions!.move(1)
          else if (key === 'ok') actions!.press()
          else return key !== 'up'
          return true
        }
        if (key === 'up') { if (!cards.move(0, -1)) focus('search') }
        else if (key === 'down') cards.move(0, 1)
        else if (key === 'chup' || key === 'chdown') cards.move(0, key === 'chup' ? -2 : 2)
        else if (key === 'right') { if (!cards.move(1, 0)) { focus('side'); return true } }
        else if (key === 'left') { if (!cards.move(-1, 0)) { focus('groups'); return true } }
        else if (key === 'ok') { if (cards.item) openCard(cards.item, self); return true }
        else return false
        if (zone === 'cards') focus('cards')
        return true
      },
      focus: (on) => focus(on ? zone : null),
      onShow() {
        // Un favori a pu changer sur la fiche.
        if (chosen[tab] === FAVORITES || tab === 'favorites') { const at = cards.index; fill(); cards.setItems(cards.items, at) } else cards.refresh()
        sideKey = ''
        focus(zone)
        groupList.render()
      },
      onLeave: () => clearTimeout(timer)
    }, [{ text: 'OK', label: 'Ouvrir la fiche', key: 'ok' }, { icon: 'undo', label: 'Retour', key: 'back' }, { text: 'CH+', label: 'Page précédente', key: 'chup' }, { text: 'CH-', label: 'Page suivante', key: 'chdown' }])
    return self
  }

  function shelfScreen(kind: Kind) {
    withShelves([kind], ([own]) => {
      const byName: { [name: string]: Title[] } = Object.create(null)
      for (const title of own.titles) (byName[title.category] = byName[title.category] || []).push(title)
      const all = own.categories.map((item) => item.name), names = visible(all, layoutOf(host.storageKey('layout_' + kind)))
      const kept = names.length === all.length ? own.titles : own.titles.filter((title) => names.indexOf(title.category) >= 0)
      return gridPage(kind, [
        { name: ALL, label: t(ALL), items: () => kept },
        ...names.map((name) => ({ name: '/' + name, label: name === 'Autres' ? t(name) : name, items: () => byName[name] })),
        { name: FAVORITES, label: t(FAVORITES), items: () => own.titles.filter((title) => host.isFavorite(title.key)) }
      ], own.titles.length ? 'Aucun favori pour le moment' : 'Cette playlist ne contient rien ici', kind === 'movie' ? 'Rechercher un film' : 'Rechercher une série', kind)
    }, () => shelfScreen(kind))
  }
  /** Noms des catégories, pour les masquer ou les ranger. */
  function categoryNames(kind: Kind, done: (names: string[]) => void) {
    const waiting = host.loading(t('Chargement des films et séries…'))
    host.show(waiting)
    shelf(kind).then((own) => { if (host.isShown(waiting)) done(own.categories.map((item) => item.name)) }, () => { if (host.isShown(waiting)) host.open('settings') })
  }

  function favoritesScreen() {
    withShelves(['movie', 'series'], ([movies, series]) => {
      const only = (cards: Card[]) => cards.filter((card) => host.isFavorite(card.key))
      const channels = () => only(host.catalog().channels), films = () => only(movies.titles), shows = () => only(series.titles)
      return gridPage('favorites', [
        { name: ALL, label: t(ALL), items: () => [...channels(), ...films(), ...shows()] }, { name: 'live', label: t('Chaînes TV'), items: channels },
        { name: 'movie', label: t('Films'), items: films }, { name: 'series', label: t('Séries'), items: shows }
      ], 'Aucun favori pour le moment', 'Rechercher', 'all')
    }, favoritesScreen)
  }

  // --- RECHERCHE ---
  const LATIN = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789', ARABIC = 'ابتثجحخدذرزسشصضطظعغفقكلمنهويةىءأإآ'
  let setSearch: ((text: string) => boolean) | null = null
  /** Texte écrit sur le téléphone. */
  function remoteSearch(text: string) { if (!setSearch || !setSearch(text)) searchScreen('all', text) }
  function searchScreen(scope: Scope, first = '') {
    const kinds: Kind[] = scope === 'live' ? [] : scope === 'all' ? ['movie', 'series'] : [scope]
    withShelves(kinds, (found) => {
      const everything: Card[] = ([] as Card[]).concat(scope === 'live' || scope === 'all' ? host.catalog().channels : [], ...found.map((own) => own.titles))
      let folded: string[] | null = null
      let text = ''
      let zone: 'keys' | 'cards' = 'keys'
      let arabic = language === 'ar'
      let timer = 0
      const box = el('div', 'search-box')
      const count = el('div', 'soft search-count')
      const keys: Grid<string> = new Grid<string>(6, 8, 0.86, 0.8, (key) => key, (cell, key) => cell.appendChild(el('div', 'letter', key === ' ' ? '␣' : key)), (key) => type(key), () => focus('keys'))
      const cards: Grid<Card> = new Grid<Card>(5, 2, 2.5, 3.98, (card) => card.key, drawCard, (card) => openCard(card, self), () => focus('cards'))
      const letters = () => keys.setItems([...(arabic ? ARABIC : LATIN).split(''), ' ', '⌫', arabic ? 'ABC' : 'ع'], keys.index)
      function type(key: string) {
        if (key === 'ABC' || key === 'ع') { arabic = !arabic; keys.index = 0; letters(); return }
        change(key === '⌫' ? text.slice(0, -1) : text + key)
      }
      function change(next: string) {
        text = next.slice(0, 40)
        setText(box, text || t('Tapez au moins 2 lettres'))
        box.classList.toggle('soft', !text)
        clearTimeout(timer)
        timer = window.setTimeout(search, 250)
      }
      function search() {
        const words = fold(text).split(' ').filter((word) => word)
        if (words.join('').length < 2) { cards.setItems([]); setText(count, ''); return }
        const names = folded || (folded = everything.map((card) => fold(card.name)))
        const found: Card[] = []
        for (let at = 0; at < names.length && found.length < 200; at++) if (words.every((word) => names[at].indexOf(word) >= 0)) found.push(everything[at])
        cards.setItems(found)
        setText(count, found.length ? t('Résultats : %1', found.length === 200 ? '200+' : String(found.length)) : t('Aucun résultat'))
      }
      function focus(next: 'keys' | 'cards' | null) { if (next) zone = next; keys.setFocused(next === 'keys'); cards.setFocused(next === 'cards') }
      setText(box, t('Tapez au moins 2 lettres'))
      box.classList.add('soft')
      letters()
      const self = host.page('search', {
        element: el('div', 'columns', el('div', 'panel keyboard', box, keys.element, count), el('div', 'panel cards', cards.element)),
        onKey(key) {
          if (/^\d$/.test(key)) { type(key); return true }
          if (zone === 'keys') {
            if (key === 'up') return keys.move(0, -1)
            if (key === 'down') keys.move(0, 1)
            else if (key === 'left') keys.move(-1, 0)
            else if (key === 'right') { if (!keys.move(1, 0) && cards.items.length) focus('cards') }
            else if (key === 'ok') { if (keys.item) type(keys.item) }
            else return false
            return true
          }
          if (key === 'up') return cards.move(0, -1)
          if (key === 'down') cards.move(0, 1)
          else if (key === 'right') cards.move(1, 0)
          else if (key === 'left') { if (!cards.move(-1, 0)) focus('keys') }
          else if (key === 'back') focus('keys')
          else if (key === 'ok') { if (cards.item) openCard(cards.item, self) }
          else return false
          return true
        },
        focus: (on) => focus(on ? zone : null),
        onText: (letter) => type(letter),
        onShow: () => cards.refresh(),
        onLeave: () => clearTimeout(timer)
      })
      setSearch = (next) => { if (!host.isShown(self)) return false; change(next); return true }
      if (first) change(first)
      return self
    }, () => searchScreen(scope, first))
  }

  // --- FAVORIS VUS DU TÉLÉPHONE ---
  async function remoteFavorites() {
    const [movies, series] = await Promise.all((['movie', 'series'] as Kind[]).map((kind) => shelf(kind).then((own) => own.titles, () => [] as Title[])))
    const item = (type: string, image: (card: any) => string) => (card: Card) => ({ type, id: card.key, name: card.name, image: image(card) })
    const only = (cards: Card[]) => cards.filter((card) => host.isFavorite(card.key) && !isLocked(card))
    return [...only(host.catalog().channels).map(item('channel', (card) => card.logo)), ...only(movies).map(item('movie', (card) => imageSize(card.poster, 'w185'))), ...only(series).map(item('series', (card) => imageSize(card.poster, 'w185')))].slice(0, 100)
  }
  function remoteOpen(type: string, key: string): boolean {
    if (type === 'channel') {
      const channel = host.catalog().channels.filter((item) => item.key === key)[0]
      if (channel) host.playChannel(channel)
      return !!channel
    }
    if (type !== 'movie' && type !== 'series') return false
    shelf(type).then((own) => { const title = own.titles.filter((item) => item.key === key)[0]; if (title) openCard(title, homeScreen()) }, () => undefined)
    return true
  }

  // --- INTRO DES SÉRIES ---
  /** Début et fin de l'intro, en secondes. Notés une fois par série, ils servent à tous ses épisodes. */
  type Intro = { start: number; end: number }
  const intros = (): { [key: string]: Intro } => read(host.storageKey('intros'), {})
  function setIntro(key: string, intro: Intro | null) { const all = intros(); if (intro) all[key] = intro; else delete all[key]; write(host.storageKey('intros'), all) }

  // --- FICHES ---
  function describe(title: Title, details: Details, seasons = 0) {
    const rating = details.rating || title.rating, year = details.year || title.year
    const facts = [rating ? '★ ' + rating.toFixed(1) : '', year ? String(year) : '', details.minutes ? t('%1 min', String(details.minutes)) : '', seasons ? t('Saisons : %1', String(seasons)) : '', details.genre || title.category, details.country].filter((item) => item)
    return [
      el('div', 'facts', facts.join('   ')), el('div', 'plot', details.plot || t('Pas de résumé pour ce titre')),
      details.director ? el('div', 'soft one-line', t('Réalisation : %1', details.director)) : null, details.cast ? el('div', 'soft one-line', t('Avec : %1', details.cast)) : null
    ]
  }
  const fillWith = (box: HTMLElement, children: (HTMLElement | null)[]) => { empty(box); for (const child of children) if (child) box.appendChild(child) }
  const withIcon = (name: IconName, label: string) => el('span', 'tab-in', icon(name), label)
  const favoriteLabel = (key: string) => t(host.isFavorite(key) ? 'Retirer des favoris' : 'Ajouter aux favoris')

  function movieScreen(title: Title, back: Screen) {
    const text = el('div', 'about')
    const buttonBox = el('div')
    const backdrop = el('div', 'backdrop')
    let buttons: Buttons
    let actions: (() => void)[] = []
    fillWith(text, describe(title, EMPTY))
    const play = (from: number) => host.show(filmScreen(title, [], 0, from, () => host.show(self)))
    function drawButtons(at = 0) {
      const saved = progress()[title.key]
      const labels = saved ? [withIcon('play_arrow', t('Reprendre à %1', clockOf(saved.position))), withIcon('replay', t('Depuis le début'))] : [withIcon('play_arrow', t('Regarder'))]
      actions = saved ? [() => play(saved.position), () => play(0)] : [() => play(0)]
      labels.push(withIcon(host.isFavorite(title.key) ? 'star' : 'star_border', favoriteLabel(title.key)))
      actions.push(() => { const own = actions.length - 2; host.toggleFavorite(title.key); drawButtons(own) })
      labels.push(withIcon('arrow_back', t('Retour')))
      actions.push(() => host.show(back))
      buttons = new Buttons(labels, (index) => actions[index]())
      buttons.index = at
      buttons.render(true)
      empty(buttonBox)
      buttonBox.appendChild(buttons.element)
    }
    const self: Screen = {
      element: el('div', 'details', backdrop, el('div', 'top', host.brand(), host.clock()),
        el('div', 'columns', el('div', 'details-text', el('div', 'title', title.name), text, buttonBox), picture(imageSize(title.poster, 'w500'), 'big-poster', title.name))),
      onKey(key) {
        if (key === 'left') buttons.move(-1)
        else if (key === 'right') buttons.move(1)
        else if (key === 'ok') buttons.press()
        else if (key === 'back') host.show(back)
      },
      onShow: () => drawButtons()
    }
    host.show(self)
    movieDetails(host.catalog().account, title).then((details) => {
      fillWith(text, describe(title, details))
      if (details.backdrop) backdrop.style.backgroundImage = `url("${encodeURI(imageSize(details.backdrop, 'w1280')).replace(/%25/g, '%')}")`
    })
  }

  function seriesScreen(title: Title, back: Screen) {
    const waiting = host.loading(t('Chargement des épisodes…'))
    host.show(waiting)
    seriesDetails(host.catalog(), title).then(({ details, episodes }) => {
      if (!host.isShown(waiting)) return
      if (!episodes.length) { host.show(back); return host.popup(title.name, t('Aucun épisode trouvé pour cette série'), [t('Fermer')], () => undefined) }
      const seasons = episodes.map((episode) => episode.season).filter((season, at, all) => all.indexOf(season) === at)
      let zone: 'button' | 'seasons' | 'episodes' = 'episodes'
      let season = seasons[0]
      const button = el('div', 'button', favoriteLabel(title.key))
      const toggle = () => { host.toggleFavorite(title.key); setText(button, favoriteLabel(title.key)) }
      button.addEventListener('click', () => { focus('button'); toggle() })
      const at = () => { const saved = progress()[title.key]; return saved && saved.episode ? saved : null }
      const seasonList: List<number> = new List(9, 0.84, 'category', (row, item) => { empty(row); if (item === season) row.className += ' chosen'; row.appendChild(el('div', 'name', t('Saison %1', String(item)))) }, () => pickSeason(), () => focus('seasons'))
      const episodeList: List<Episode> = new List(9, 0.84, 'episode', (row, item) => {
        empty(row)
        const saved = at()
        const current = !!saved && saved.episode!.id === item.id
        if (current) row.className += ' chosen'
        row.appendChild(el('div', 'number', String(item.number)))
        row.appendChild(el('div', 'name', item.name || t('Épisode %1', String(item.number))))
        const note = current && saved!.duration ? t('Reste %1 min', String(minutes(saved!.duration - saved!.position))) : item.minutes ? t('%1 min', String(item.minutes)) : ''
        if (note) row.appendChild(el('div', 'count', note))
      }, (item) => playEpisode(item), () => focus('episodes'))
      function playEpisode(item: Episode) {
        const saved = at()
        host.show(filmScreen(title, episodes, episodes.indexOf(item), saved && saved.episode!.id === item.id ? saved.position : 0, () => host.show(self)))
      }
      function fill() {
        const items = episodes.filter((episode) => episode.season === season)
        const saved = at()
        episodeList.setItems(items, saved ? Math.max(0, items.map((item) => item.id).indexOf(saved.episode!.id)) : 0)
      }
      function pickSeason() { season = seasonList.item!; fill(); focus('episodes') }
      function focus(next: 'button' | 'seasons' | 'episodes') {
        zone = next
        button.className = 'button' + (next === 'button' ? ' focused' : '')
        seasonList.setFocused(next === 'seasons')
        episodeList.setFocused(next === 'episodes')
      }
      const text = el('div', 'about')
      fillWith(text, describe(title, details, seasons.length))
      const self: Screen = {
        element: el('div', 'details series', el('div', 'top', host.brand(), host.clock()), el('div', 'columns',
          el('div', 'panel series-about', el('div', 'series-head', picture(imageSize(title.poster || details.poster, 'w342'), 'small-poster', title.name), el('div', 'series-title', title.name)), text, el('div', 'buttons', button)),
          el('div', 'panel', seasonList.element), el('div', 'panel', episodeList.element))),
        onKey(key) {
          if (key === 'back') return host.show(back)
          if (zone === 'button') { if (key === 'ok') toggle(); else if (key === 'right') focus('seasons'); return }
          const list: List<any> = zone === 'seasons' ? seasonList : episodeList
          if (key === 'up') list.move(-1)
          else if (key === 'down') list.move(1)
          else if (key === 'chup' || key === 'chdown') list.move(key === 'chup' ? -8 : 8)
          else if (key === 'left') focus(zone === 'episodes' ? 'seasons' : 'button')
          else if (key === 'right') focus('episodes')
          else if (key === 'ok') { if (zone === 'seasons') pickSeason(); else if (episodeList.item) playEpisode(episodeList.item) }
        },
        onShow() {
          const saved = at()
          if (saved && seasons.indexOf(saved.episode!.season) >= 0) season = saved.episode!.season
          seasonList.setItems(seasons, seasons.indexOf(season))
          fill()
          focus('episodes')
        }
      }
      host.show(self)
    }, () => { if (host.isShown(waiting)) { host.show(back); host.popup(title.name, t('Le serveur n’a pas donné les épisodes'), [t('Fermer')], () => undefined) } })
  }

  /** Depuis « Continuer à regarder » : la lecture reprend tout de suite. */
  function resume(item: Progress, back: Screen) {
    const leave = () => host.show(back)
    if (!item.episode) return host.show(filmScreen(item.title, [], 0, item.position, leave))
    const waiting = host.loading(t('Chargement des épisodes…'))
    host.show(waiting)
    seriesDetails(host.catalog(), item.title).then(({ episodes }) => {
      if (!host.isShown(waiting)) return
      const at = episodes.map((episode) => episode.id).indexOf(item.episode!.id)
      if (at < 0) seriesScreen(item.title, back)
      else host.show(filmScreen(item.title, episodes, at, item.position, leave))
    }, () => { if (host.isShown(waiting)) { leave(); host.popup(item.title.name, t('Le serveur n’a pas donné les épisodes'), [t('Fermer')], () => undefined) } })
  }

  // --- LECTURE D'UN FILM OU D'UN ÉPISODE ---
  function filmScreen(title: Title, episodes: Episode[], at: number, from: number, leave: () => void): Screen {
    const message = el('div', 'message')
    const name = el('div', 'side-name'), under = el('div', 'soft one-line')
    const place = el('div', 'film-time'), length = el('div', 'film-time'), done = el('div'), line = el('div', 'progress film-line', done), sign = el('div', 'film-sign')
    const banner = el('div', 'banner film', el('div', 'film-head', el('div', 'banner-text', name, under), host.clock()), el('div', 'film-bar', sign, place, line, length), el('div', 'soft small film-help', t('OK : pause   ← → : avancer   ↓ : options (son, sous-titres, intro)')))
    const skip = el('div', 'skip-intro', icon('skip_next'), t('Passer l’intro'), el('div', 'badge-key ok', 'OK'))
    skip.style.display = 'none'
    skip.addEventListener('click', () => skipIntro())
    const element = el('div', 'player', message, banner, skip)
    const player = new FilmPlayer(videoHolder, onState)
    let panel: OptionsPanel | null = null
    const closePanel = () => { if (panel) { panel.element.remove(); panel = null } }
    let isCounted = false
    // L'intro déjà passée ne revient pas si le client recule exprès.
    let isPassed = false
    const canSkip = () => skip.style.display !== 'none'
    function skipIntro() { const intro = intros()[title.key]; isPassed = true; skip.style.display = 'none'; if (intro) seekTo(intro.end, 0) }
    function watchIntro() {
      const intro = episodes.length && options.intro !== 'off' && !isPassed ? intros()[title.key] : null
      const isInside = !!intro && player.state === 'playing' && target < 0 && player.position >= intro.start && player.position < intro.end - 1
      if (isInside && options.intro === 'auto') return skipIntro()
      skip.style.display = isInside ? '' : 'none'
    }
    /** Lignes du panneau : OK prend l'endroit actuel, gauche et droite corrigent de 5 secondes. */
    function introRows() {
      const draft = intros()[title.key] || { start: 0, end: 0 }
      const change = (next: Intro) => { draft.start = Math.max(0, next.start); draft.end = Math.max(0, next.end); setIntro(title.key, draft.end > draft.start ? draft : null); isPassed = true }
      const names: { [mode: string]: string } = { button: 'Proposer de passer', auto: 'Passer automatiquement', off: 'Ne pas passer' }
      const modes = Object.keys(names)
      return [
        { label: 'Début de l’intro', value: () => clockOf(draft.start), pick: () => change({ start: player.position, end: draft.end }), adjust: (way: number) => change({ start: draft.start + way * 5, end: draft.end }) },
        { label: 'Fin de l’intro', value: () => (draft.end > draft.start ? clockOf(draft.end) : t('OK pour marquer ici')), pick: () => change({ start: draft.start, end: player.position }), adjust: (way: number) => change({ start: draft.start, end: draft.end + way * 5 }) },
        { label: 'Intro', value: () => t(names[options.intro]), pick: () => setOption('intro', modes[(modes.indexOf(options.intro) + 1) % modes.length]) }
      ]
    }
    let target = -1, seekTimer = 0, hideTimer = 0, presses = 0, lastPress = 0, lastSave = Date.now()
    const episode = () => episodes[at] || null
    const url = () => (episode() ? episode()!.url : title.url)
    const save = () => { lastSave = Date.now(); if (player.duration) saveProgress(title, episode(), episodes[at + 1] || null, player.position, player.duration) }

    function onState(state: FilmState) {
      element.setAttribute('data-state', state)
      empty(message)
      setText(sign, state === 'paused' ? '❚❚' : '▶')
      if (state === 'loading') { message.appendChild(el('div', 'spinner')); message.appendChild(el('div', '', t('Chargement…'))) }
      if (state === 'failed') message.appendChild(el('div', '', t('Lecture impossible sur cet appareil. OK pour réessayer.')))
      if (state === 'playing' && !isCounted) { isCounted = true; countView(title) }
      if (state === 'ended') {
        closePanel()
        saveProgress(title, episode(), episodes[at + 1] || null, 1, 1)
        if (episodes[at + 1] && options.autoNext) go(at + 1); else leave()
      } else showBanner()
    }
    function showBanner() {
      banner.style.display = ''
      draw()
      clearTimeout(hideTimer)
      hideTimer = window.setTimeout(() => { if (player.state === 'playing' && target < 0) banner.style.display = 'none' }, 4_000)
    }
    function draw() {
      const now = target >= 0 ? target : player.position
      setText(name, title.name)
      const current = episode()
      setText(under, current ? `S${current.season} E${current.number}  ${current.name}` : '')
      setText(place, clockOf(now))
      setText(length, player.duration ? clockOf(player.duration) : '')
      done.style.width = (player.duration ? Math.min(100, (100 * now) / player.duration) : 0) + '%'
    }
    function go(next: number, start = 0) { at = next; target = -1; isPassed = false; skip.style.display = 'none'; player.play(url(), start); showBanner() }
    /** Rester appuyé avance de plus en plus vite ; le film ne saute qu'une fois la touche relâchée. */
    function seekBy(way: number) {
      if (!player.duration) return showBanner()
      presses = Date.now() - lastPress < 700 ? presses + 1 : 1
      lastPress = Date.now()
      const step = presses > 20 ? 120 : presses > 8 ? 60 : presses > 3 ? 30 : 10
      seekTo((target >= 0 ? target : player.position) + way * step, 600)
    }
    function seekTo(seconds: number, wait: number) {
      target = Math.max(0, Math.min(seconds, player.duration - 5))
      showBanner()
      clearTimeout(seekTimer)
      seekTimer = window.setTimeout(() => { player.seek(target); target = -1; showBanner() }, wait)
    }
    line.addEventListener('click', (event) => { const box = line.getBoundingClientRect(); if (player.duration) seekTo((player.duration * ((event as MouseEvent).clientX - box.left)) / box.width, 0) })
    element.addEventListener('click', (event) => { if (event.target === element) { player.toggle(); showBanner() } })
    const ticker = setInterval(() => { if (banner.style.display !== 'none') draw(); watchIntro(); if (player.state === 'playing' && Date.now() - lastSave > 10_000) save() }, 500)
    const onVisibility = () => { if (document.hidden) { save(); player.stop() } else player.play(url(), player.position) }
    return {
      element,
      onShow() {
        document.body.classList.add('watching')
        document.addEventListener('visibilitychange', onVisibility)
        go(at, from)
      },
      onKey(key) {
        if (panel) { if (!panel.onKey(key)) closePanel(); return }
        if (key === 'back' || key === 'stop') return leave()
        if (key === 'ok' && canSkip()) return skipIntro()
        if (key === 'down') {
          panel = new OptionsPanel(player, [{ label: 'Favori', value: () => t(host.isFavorite(title.key) ? 'Oui' : 'Non'), pick: () => host.toggleFavorite(title.key) }, { label: 'Depuis le début', value: () => '', pick: () => { closePanel(); go(at) } }, ...(episodes.length ? introRows() : [])])
          element.appendChild(panel.element)
          return
        }
        if (key === 'left' || key === 'rewind') return seekBy(-1)
        if (key === 'right' || key === 'forward') return seekBy(1)
        if (key === 'chup' && episodes[at + 1]) { save(); return go(at + 1) }
        if (key === 'chdown' && episodes[at - 1]) { save(); return go(at - 1) }
        if (key === 'ok' && player.state === 'failed') return go(at, player.position)
        if (key === 'ok' || key === 'playpause' || (key === 'play' && player.state === 'paused') || (key === 'pause' && player.state === 'playing')) player.toggle()
        showBanner()
      },
      now() {
        const current = episode()
        return { key: title.key, title: title.name, subtitle: current ? `S${current.season} E${current.number}  ${current.name}` : String(title.year || ''), live: false, running: player.state === 'playing', position: Math.round((target >= 0 ? target : player.position) * 1000), duration: Math.round(player.duration * 1000), next: !!episodes[at + 1] }
      },
      control(action, ms) {
        if (action === 'menu') this.onKey('down')
        else if (action === 'play_pause') { player.toggle(); showBanner() }
        else if (action === 'seek_by' || action === 'seek_to') { if (!player.duration) return false; seekTo(action === 'seek_to' ? ms / 1000 : (target >= 0 ? target : player.position) + ms / 1000, 400) }
        else if (action === 'next' && episodes[at + 1]) { save(); go(at + 1) }
        else return false
        return true
      },
      onLeave() {
        save()
        clearInterval(ticker)
        clearTimeout(seekTimer)
        clearTimeout(hideTimer)
        player.stop()
        document.removeEventListener('visibilitychange', onVisibility)
        document.body.classList.remove('watching')
      }
    }
  }

  return { homeScreen, shelfScreen, favoritesScreen, searchScreen, categoryNames, remoteSearch, remoteFavorites, remoteOpen }
}

const EMPTY: Details = { backdrop: '', poster: '', plot: '', cast: '', director: '', genre: '', country: '', year: 0, rating: 0, minutes: 0 }
const two = (value: number) => (value < 10 ? '0' : '') + value
function clockOf(seconds: number) {
  const all = Math.max(0, Math.floor(seconds))
  const hours = Math.floor(all / 3600)
  return (hours ? hours + ':' : '') + two(Math.floor(all / 60) % 60) + ':' + two(all % 60)
}
