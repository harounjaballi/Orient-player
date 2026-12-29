import type { Channel } from './catalog.ts'
import type { Body } from './cinema.ts'
import { categoryIcon, icon } from './icons.ts'
import { t } from './i18n.ts'
import type { Key } from './keys.ts'
import { download } from './net.ts'
import type { PlayerState } from './player.ts'
import { el, empty, List, picture, setText } from './ui.ts'

export type Station = { id: string; name: string; country: string; genre: string; quality: string; logo: string; url: string }
const ALL = 'Toutes'
const SERVERS = ['de1.api.radio-browser.info', 'all.api.radio-browser.info']

export function parseStations(text: string): Station[] {
  return (JSON.parse(text) as any[]).filter((item) => /^http/.test(String(item.url_resolved))).map((item) => ({
    id: String(item.stationuuid), name: String(item.name || '').trim(), country: String(item.country || ''),
    genre: String(item.tags || '').split(',').map((tag) => tag.trim()).filter((tag) => tag).slice(0, 3).join(' • '),
    quality: [item.codec, Number(item.bitrate) > 0 ? item.bitrate + ' kbps' : ''].filter((part) => part).join(' • '), logo: String(item.favicon || ''), url: String(item.url_resolved)
  }))
}

/** Annuaire public et libre de radios : https://www.radio-browser.info */
async function loadStations(): Promise<Station[]> {
  const own = (/-([a-z]{2})$/i.exec(navigator.language) || [])[1]
  const countries = ['TN', own ? own.toUpperCase() : 'FR', 'FR'].filter((code, at, all) => all.indexOf(code) === at)
  const lists = await Promise.all(countries.map(async (code) => {
    for (const server of SERVERS) {
      try { return parseStations(await download(`https://${server}/json/stations/search?countrycode=${code}&hidebroken=true&order=clickcount&reverse=true&limit=60`, 15_000)) } catch { /* serveur suivant */ }
    }
    return []
  }))
  const seen: { [id: string]: 1 } = {}
  return ([] as Station[]).concat(...lists).filter((station) => { if (seen[station.id]) return false; seen[station.id] = 1; return true })
}

let stations: Station[] = []
let country = ALL
let current: Station | null = null

interface RadioHost { listen(channel: Channel | null, onState: (state: PlayerState) => void): void }

export function radiosBody(host: RadioHost): Body {
  let zone: 'groups' | 'stations' = 'stations'
  let state: PlayerState = 'idle'
  const side = el('div', 'panel radio-side')
  const nothing = el('div', 'nothing soft', t('Chargement des radios…'))
  const countryOf = (station: Station) => station.country || t('Autres')
  const groups: List<{ name: string; count: number }> = new List<{ name: string; count: number }>(10, 0.83, 'category', (row, item) => {
    empty(row)
    if (item.name === country) row.className += ' chosen'
    row.appendChild(item.name === ALL ? categoryIcon(ALL) : icon('public', 'blue-icon'))
    row.appendChild(el('div', 'name', item.name === ALL ? t(ALL) : item.name))
    row.appendChild(el('div', 'count', `(${item.count})`))
  }, () => pickCountry(), () => focus('groups'))
  const list: List<Station> = new List<Station>(7, 1.18, 'station', (row, item) => {
    empty(row)
    if (current && item.id === current.id) row.className += ' chosen'
    row.appendChild(picture(item.logo, 'radio-logo', item.name.replace(/\s/g, '').slice(0, 3).toUpperCase()))
    row.appendChild(el('div', 'name', el('div', 'one-line', item.name), el('div', 'soft small one-line', item.genre || item.quality)))
    if (current && item.id === current.id && state !== 'idle') row.appendChild(icon('play_arrow', 'violet-icon'))
  }, (item) => toggle(item), () => focus('stations'))

  function drawSide() {
    empty(side)
    const station = current || list.item
    if (!station) return
    const button = el('div', 'button', icon(state === 'idle' ? 'play_arrow' : 'stop'), t(state === 'idle' ? 'Écouter' : 'Arrêter'))
    button.addEventListener('click', () => toggle(station))
    side.appendChild(picture(station.logo, 'radio-art', station.name))
    side.appendChild(el('div', 'radio-name', station.name))
    side.appendChild(el('div', 'soft', [station.country, station.quality].filter((part) => part).join(' • ')))
    side.appendChild(el('div', 'soft', station.genre))
    side.appendChild(button)
    side.appendChild(el('div', 'accent', state === 'loading' ? t('Chargement…') : state === 'playing' ? t('En écoute') : state === 'retrying' ? t('La radio revient…') : state === 'failed' ? t('Cette radio ne répond pas') : ''))
  }
  function onState(next: PlayerState) { state = next; list.render(); drawSide() }
  function toggle(station: Station) {
    const isSame = !!current && current.id === station.id
    current = station
    if (isSame && state !== 'idle' && state !== 'failed') { host.listen(null, onState); return onState('idle') }
    host.listen({ key: 'r' + station.id, num: 0, name: station.name, category: '', logo: station.logo, urls: [station.url], streamId: '', adult: false, kind: 'radio' }, onState)
  }
  function fill() {
    const shown = stations.filter((station) => country === ALL || countryOf(station) === country)
    list.setItems(shown, current ? shown.map((station) => station.id).indexOf(current.id) : 0)
    const counts: { [name: string]: number } = {}
    for (const station of stations) counts[countryOf(station)] = (counts[countryOf(station)] || 0) + 1
    const all = [{ name: ALL, count: stations.length }, ...Object.keys(counts).map((name) => ({ name, count: counts[name] }))]
    groups.setItems(all, all.map((item) => item.name).indexOf(country))
    nothing.style.display = shown.length ? 'none' : ''
    drawSide()
  }
  function pickCountry() { country = groups.item!.name; fill(); focus(list.items.length ? 'stations' : 'groups') }
  function focus(next: 'groups' | 'stations' | null) { if (next) zone = next; groups.setFocused(next === 'groups'); list.setFocused(next === 'stations') }
  return {
    element: el('div', 'columns', el('div', 'panel side-list', groups.element), el('div', 'panel radio-list', list.element, nothing), side),
    onKey(key: Key) {
      const own: List<any> = zone === 'groups' ? groups : list
      if (key === 'up') { const moved = own.move(-1); if (moved && !current) drawSide(); return moved }
      if (key === 'down') { own.move(1); if (!current) drawSide() }
      else if (key === 'chup' || key === 'chdown') own.move(key === 'chup' ? -6 : 6)
      else if (key === 'left') focus('groups')
      else if (key === 'right') { if (list.items.length) focus('stations') }
      else if (key === 'ok' || key === 'playpause') { if (zone === 'groups') pickCountry(); else if (list.item) toggle(list.item) }
      else if (key === 'stop') { host.listen(null, onState); onState('idle') }
      else return false
      return true
    },
    focus: (on) => focus(on ? zone : null),
    onShow() {
      fill()
      if (stations.length) return
      loadStations().then((found) => { stations = found; if (!found.length) setText(nothing, t('Aucune radio trouvée. Vérifiez Internet.')); fill() })
    },
    onLeave() { state = 'idle' }
  }
}
export const radioHints = [{ text: 'OK', label: 'Écouter', key: 'ok' as Key }, { icon: 'undo' as const, label: 'Retour', key: 'back' as Key }]
