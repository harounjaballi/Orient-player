import { type Catalog, type Channel } from './catalog.ts'
import { language, t } from './i18n.ts'
import type { Key } from './keys.ts'
import { FilmPlayer, type FilmState } from './player.ts'
import { read, write } from './store.ts'
import { fold, imageSize, loadShelf, movieDetails, seriesDetails, type Details, type Episode, type Kind, type Shelf, type Title } from './titles.ts'
import { Buttons, el, empty, Grid, List, picture, Rail, setText } from './ui.ts'

export interface Screen { element: HTMLElement; onKey(key: Key): void; onLeave?(): void; onShow?(): void; onText?(letter: string): void }
export type Tab = 'home' | 'live' | 'movie' | 'series' | 'favorites' | 'search' | 'settings'
/** Ce que la page met sous les onglets. onKey rend faux quand la touche n'a pas d'effet : la page peut alors s'en servir. */
export interface Body { element: HTMLElement; onKey(key: Key): boolean; focus(on: boolean): void; onLeave?(): void; onShow?(): void; onText?(letter: string): void }
export interface Host {
  show(screen: Screen): void
  isShown(screen: Screen): boolean
  page(tab: Tab, body: Body): Screen
  open(tab: Tab): void
  loading(text: string): Screen
  popup(title: string, text: string, labels: string[], onPick: (index: number) => void): void
  brand(): HTMLElement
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
  const heart = (key: string) => (host.isFavorite(key) ? el('div', 'badge star', '★') : null)
  function drawCard(cell: HTMLElement, card: Card) {
    if (isTitle(card)) {
      cell.appendChild(picture(imageSize(card.poster, 'w342'), 'poster', card.name))
      if (card.rating > 0) cell.appendChild(el('div', 'badge rating', '★ ' + card.rating.toFixed(1)))
    } else cell.appendChild(el('div', 'poster channel-card', host.logo(card)))
    const star = heart(card.key)
    if (star) cell.appendChild(star)
    cell.appendChild(el('div', 'cell-name', card.name))
  }
  const openCard = (card: Card, back: Screen) => { if (!isTitle(card)) host.playChannel(card); else if (card.kind === 'movie') movieScreen(card, back); else seriesScreen(card, back) }

  // --- ACCUEIL ---
  const TILES: { tab: Tab; title: string; text: string }[] = [
    { tab: 'live', title: 'TV en direct', text: 'Chaînes TV' }, { tab: 'movie', title: 'Films', text: 'Derniers ajouts' }, { tab: 'series', title: 'Séries', text: 'Vos séries préférées' },
    { tab: 'favorites', title: 'Favoris', text: 'Vos contenus' }, { tab: 'search', title: 'Recherche', text: 'Trouvez facilement' }
  ]
  let tileIndex = 0
  function homeScreen(): Screen {
    const tiles = new Rail<typeof TILES[0]>(5, 3.62, (cell, tile) => {
      const card = el('div', 'tile', el('div', 'tile-name', t(tile.title)), el('div', 'tile-text', t(tile.text)))
      card.style.backgroundImage = `url(carte_${tile.tab}.png)`
      cell.appendChild(card)
    }, (tile) => { tileIndex = tiles.index; host.open(tile.tab) })
    tiles.index = tileIndex
    tiles.setItems(TILES)

    const going = new Rail<Progress>(4, 4.5, (cell, item) => {
      const left = item.duration - item.position
      const line = el('div', 'progress', el('div'))
      ;(line.firstChild as HTMLElement).style.width = (item.duration ? Math.round((100 * item.position) / item.duration) : 0) + '%'
      cell.appendChild(el('div', 'going', picture(imageSize(item.title.poster, 'w342'), 'going-poster', item.title.name),
        el('div', 'going-text', el('div', 'going-name', item.title.name), item.episode ? el('div', 'soft one-line', `S${item.episode.season} E${item.episode.number}`) : null,
          el('div', 'accent one-line', item.duration ? t('Reste %1 min', String(minutes(left))) : t('Épisode suivant')), line)))
    }, (item) => resume(item, self))
    const recent = new Rail<Title>(8, 2.26, drawCard, (title) => openCard(title, self))
    const goingPart = el('div', 'part', el('div', 'part-title', t('Continuer à regarder')), going.element)
    const recentPart = el('div', 'part', el('div', 'part-title', t('Nouveautés')), recent.element)
    const scroller = el('div', 'home-scroll', tiles.element, goingPart, recentPart)

    let zone = 0
    const rails = () => [tiles, going, recent].filter((rail) => rail.items.length > 0)
    const render = (on = true) => {
      const shown = rails()
      zone = Math.min(zone, shown.length - 1)
      shown.forEach((rail, index) => rail.render(on && index === zone))
      scroller.style.transform = zone === 2 ? 'translateY(-2.5rem)' : 'none'
      scroller.classList.toggle('moved', zone === 2)
    }
    const date = new Date().toLocaleDateString(language === 'ar' ? 'ar-TN' : language, { weekday: 'short', day: 'numeric', month: 'short' })
    const body: Body = {
      element: el('div', 'home', el('div', 'hero', el('div', 'hero-title', t('Le meilleur du divertissement')), el('div', 'soft', `${host.playlistName()}  |  ${date}`)), el('div', 'home-window', scroller)),
      onKey(key) {
        const shown = rails()
        if (key === 'left') shown[zone].move(-1)
        else if (key === 'right') shown[zone].move(1)
        else if (key === 'down') { zone = Math.min(zone + 1, shown.length - 1); render() }
        else if (key === 'up') { if (zone === 0) return false; zone--; render() }
        else if (key === 'ok') shown[zone].press()
        else return false
        return true
      },
      focus: (on) => render(on),
      onShow() {
        const all = progress()
        going.setItems(Object.keys(all).map((key) => all[key]).sort((a, b) => b.at - a.at))
        goingPart.style.display = going.items.length ? '' : 'none'
        render()
      }
    }
    const self = host.page('home', body)
    recentPart.style.display = 'none'
    // Les films arrivent après l'accueil : la télé en direct reste utilisable tout de suite.
    const newest = (shelf: Shelf, count: number) => shelf.titles.slice().sort((a, b) => b.added - a.added).slice(0, count)
    shelf('movie').then((movies) => shelf('series').then((series) => newest(movies, 14).concat(newest(series, 10)), () => newest(movies, 20)), () => shelf('series').then((series) => newest(series, 20))).then((titles) => {
      if (!titles.length) return
      recent.setItems(titles.sort((a, b) => b.added - a.added))
      recentPart.style.display = ''
      recent.render(zone === rails().length - 1 && zone > 0 && host.isShown(self) && !!self.element.querySelector('.rail .focused'))
    }, () => undefined)
    return self
  }

  // --- FILMS, SÉRIES, FAVORIS ---
  const ALL = 'Tous', FAVORITES = 'Favoris'
  const chosen: { [kind: string]: string } = {}
  function gridPage(tab: Tab, groups: { name: string; label: string; items: () => Card[] }[], empties: string): Screen {
    let zone: 'groups' | 'cards' = 'cards'
    const groupList: List<typeof groups[0]> = new List(11, 0.84, 'category', (row, group) => {
      empty(row)
      if (group.name === chosen[tab]) row.className += ' chosen'
      row.appendChild(el('div', 'name', group.label))
      row.appendChild(el('div', 'count', String(group.items().length)))
    }, () => pick(), () => focus('groups'))
    const cards: Grid<Card> = new Grid<Card>(5, 2, 2.56, 4.6, (card) => card.key, drawCard, (card) => openCard(card, self), () => focus('cards'))
    const nothing = el('div', 'nothing soft', t(empties))
    function fill() {
      const group = groups.filter((item) => item.name === chosen[tab])[0] || groups[0]
      chosen[tab] = group.name
      const items = group.items()
      cards.setItems(items)
      nothing.style.display = items.length ? 'none' : ''
      if (!items.length) zone = 'groups'
    }
    function focus(next: 'groups' | 'cards' | null) {
      if (next) zone = next
      groupList.setFocused(next === 'groups')
      cards.setFocused(next === 'cards')
    }
    function pick() { chosen[tab] = groupList.item!.name; zone = 'cards'; fill(); focus(zone) }
    fill()
    groupList.setItems(groups, groups.map((item) => item.name).indexOf(chosen[tab]))
    focus(zone)
    const self = host.page(tab, {
      element: el('div', 'columns', el('div', 'panel', groupList.element), el('div', 'panel cards', cards.element, nothing)),
      onKey(key) {
        if (key === 'back' && zone === 'cards') { focus('groups'); return true }
        if (zone === 'groups') {
          if (key === 'up') return groupList.move(-1)
          if (key === 'down') groupList.move(1)
          else if (key === 'chup' || key === 'chdown') groupList.move(key === 'chup' ? -8 : 8)
          else if (key === 'ok') pick()
          else if (key === 'right') { if (cards.items.length) focus('cards') }
          else return false
          return true
        }
        if (key === 'up') return cards.move(0, -1)
        if (key === 'down') cards.move(0, 1)
        else if (key === 'chup' || key === 'chdown') cards.move(0, key === 'chup' ? -2 : 2)
        else if (key === 'right') cards.move(1, 0)
        else if (key === 'left') { if (!cards.move(-1, 0)) focus('groups') }
        else if (key === 'ok') { if (cards.item) openCard(cards.item, self) }
        else return false
        return true
      },
      focus: (on) => focus(on ? zone : null),
      onShow() {
        // Un favori a pu changer sur la fiche.
        if (chosen[tab] === FAVORITES || tab === 'favorites') { const at = cards.index; fill(); cards.setItems(cards.items, at); focus(zone) } else cards.refresh()
        groupList.render()
      }
    })
    return self
  }

  function shelfScreen(kind: Kind) {
    withShelves([kind], ([own]) => {
      const byName: { [name: string]: Title[] } = Object.create(null)
      for (const title of own.titles) (byName[title.category] = byName[title.category] || []).push(title)
      return gridPage(kind, [
        { name: ALL, label: t(ALL), items: () => own.titles }, { name: FAVORITES, label: t(FAVORITES), items: () => own.titles.filter((title) => host.isFavorite(title.key)) },
        ...own.categories.map(({ name }) => ({ name: '/' + name, label: name === 'Autres' ? t(name) : name, items: () => byName[name] }))
      ], own.titles.length ? 'Aucun favori pour le moment' : 'Cette playlist ne contient rien ici')
    }, () => shelfScreen(kind))
  }

  function favoritesScreen() {
    withShelves(['movie', 'series'], ([movies, series]) => {
      const only = (cards: Card[]) => cards.filter((card) => host.isFavorite(card.key))
      const channels = () => only(host.catalog().channels), films = () => only(movies.titles), shows = () => only(series.titles)
      return gridPage('favorites', [
        { name: ALL, label: t(ALL), items: () => [...channels(), ...films(), ...shows()] }, { name: 'live', label: t('Chaînes TV'), items: channels },
        { name: 'movie', label: t('Films'), items: films }, { name: 'series', label: t('Séries'), items: shows }
      ], 'Aucun favori pour le moment')
    }, favoritesScreen)
  }

  // --- RECHERCHE ---
  const LATIN = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789', ARABIC = 'ابتثجحخدذرزسشصضطظعغفقكلمنهويةىءأإآ'
  function searchScreen() {
    withShelves(['movie', 'series'], ([movies, series]) => {
      const everything: Card[] = [...host.catalog().channels, ...movies.titles, ...series.titles]
      let folded: string[] | null = null
      let text = ''
      let zone: 'keys' | 'cards' = 'keys'
      let arabic = language === 'ar'
      let timer = 0
      const box = el('div', 'search-box')
      const count = el('div', 'soft search-count')
      const keys: Grid<string> = new Grid<string>(6, 8, 0.86, 0.8, (key) => key, (cell, key) => cell.appendChild(el('div', 'letter', key === ' ' ? '␣' : key)), (key) => type(key), () => focus('keys'))
      const cards: Grid<Card> = new Grid<Card>(4, 2, 2.72, 4.6, (card) => card.key, drawCard, (card) => openCard(card, self), () => focus('cards'))
      const letters = () => keys.setItems([...(arabic ? ARABIC : LATIN).split(''), ' ', '⌫', arabic ? 'ABC' : 'ع'], keys.index)
      function type(key: string) {
        if (key === 'ABC' || key === 'ع') { arabic = !arabic; keys.index = 0; letters(); return }
        text = key === '⌫' ? text.slice(0, -1) : (text + key).slice(0, 40)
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
      return self
    }, searchScreen)
  }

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
      const labels = saved ? [t('Reprendre à %1', clockOf(saved.position)), t('Depuis le début')] : [t('Regarder')]
      actions = saved ? [() => play(saved.position), () => play(0)] : [() => play(0)]
      labels.push(favoriteLabel(title.key))
      actions.push(() => { host.toggleFavorite(title.key); drawButtons(actions.length - 1) })
      buttons = new Buttons(labels, (index) => actions[index]())
      buttons.index = at
      buttons.render(true)
      empty(buttonBox)
      buttonBox.appendChild(buttons.element)
    }
    const self: Screen = {
      element: el('div', 'details', backdrop, el('div', 'top', host.brand(), host.clock()),
        el('div', 'columns', picture(imageSize(title.poster, 'w500'), 'big-poster', title.name), el('div', 'details-text', el('div', 'title', title.name), text, buttonBox))),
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
    const banner = el('div', 'banner film', el('div', 'film-head', el('div', 'banner-text', name, under), host.clock()), el('div', 'film-bar', sign, place, line, length))
    const element = el('div', 'player', message, banner)
    const player = new FilmPlayer(videoHolder, onState)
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
      if (state === 'ended') {
        saveProgress(title, episode(), episodes[at + 1] || null, 1, 1)
        if (episodes[at + 1]) go(at + 1); else leave()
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
    function go(next: number, start = 0) { at = next; target = -1; player.play(url(), start); showBanner() }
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
    const ticker = setInterval(() => { if (banner.style.display !== 'none') draw(); if (player.state === 'playing' && Date.now() - lastSave > 10_000) save() }, 500)
    const onVisibility = () => { if (document.hidden) { save(); player.stop() } else player.play(url(), player.position) }
    return {
      element,
      onShow() {
        document.body.classList.add('watching')
        document.addEventListener('visibilitychange', onVisibility)
        go(at, from)
      },
      onKey(key) {
        if (key === 'back' || key === 'stop') return leave()
        if (key === 'left' || key === 'rewind') return seekBy(-1)
        if (key === 'right' || key === 'forward') return seekBy(1)
        if (key === 'chup' && episodes[at + 1]) { save(); return go(at + 1) }
        if (key === 'chdown' && episodes[at - 1]) { save(); return go(at - 1) }
        if (key === 'ok' && player.state === 'failed') return go(at, player.position)
        if (key === 'ok' || key === 'playpause' || (key === 'play' && player.state === 'paused') || (key === 'pause' && player.state === 'playing')) player.toggle()
        showBanner()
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

  return { homeScreen, shelfScreen, favoritesScreen, searchScreen }
}

const EMPTY: Details = { backdrop: '', poster: '', plot: '', cast: '', director: '', genre: '', country: '', year: 0, rating: 0, minutes: 0 }
const two = (value: number) => (value < 10 ? '0' : '') + value
function clockOf(seconds: number) {
  const all = Math.max(0, Math.floor(seconds))
  const hours = Math.floor(all / 3600)
  return (hours ? hours + ':' : '') + two(Math.floor(all / 60) % 60) + ':' + two(all % 60)
}
