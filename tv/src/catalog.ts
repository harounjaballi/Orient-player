import type { Playlist } from './server.ts'
import { download, HttpError } from './net.ts'
import { inOrder, type Episode, type Title } from './titles.ts'

export type Channel = { key: string; num: number; name: string; category: string; logo: string; urls: string[]; streamId: string; adult: boolean; kind?: 'radio' }
/** titles et episodes : films et séries trouvés dans un fichier M3U. Un serveur Xtream les donne à part, quand on les demande. */
export type Catalog = { channels: Channel[]; categories: { name: string; count: number }[]; account: Xtream | null; titles: Title[]; episodes: { [key: string]: Episode[] } }
export const NO_CATALOG: Catalog = { channels: [], categories: [], account: null, titles: [], episodes: {} }
export type Program = { title: string; text: string; start: number; end: number }
export type Xtream = { server: string; username: string; password: string }

/** Raison d'un échec, à traduire à l'affichage. */
export class CatalogError extends Error {
  constructor(readonly text: string) { super(text); Object.setPrototypeOf(this, CatalogError.prototype) }
}

const ADULT = /(?:\badult|xxx|\+\s?18|\b18\s?\+|\bporn|للكبار)/i
export const isAdult = (category: string, name: string) => ADULT.test(category) || ADULT.test(name)

export function xtreamOf(playlist: Playlist): Xtream | null {
  if (playlist.protocol === 'XTREAM') {
    const server = playlist.server_url.trim().replace(/\/+$/, '').replace(/\/(?:player_api|get)\.php.*$/i, '')
    return { server: /^https?:\/\//i.test(server) ? server : 'http://' + server, username: playlist.username, password: playlist.password }
  }
  // Un lien M3U d'un serveur Xtream donne accès à la même liste, bien plus légère à lire pour une télé.
  const link = /^(https?:\/\/.+?)\/get\.php\?(.+)$/i.exec(playlist.server_url.trim())
  if (!link) return null
  const values: { [name: string]: string } = {}
  for (const pair of link[2].split('&')) {
    const at = pair.indexOf('=')
    if (at > 0) try { values[pair.slice(0, at)] = decodeURIComponent(pair.slice(at + 1)) } catch { return null }
  }
  return values.username && values.password ? { server: link[1], username: values.username, password: values.password } : null
}

export async function api(account: Xtream, action: string, more = '', timeout = 60_000): Promise<any> {
  const user = `username=${encodeURIComponent(account.username)}&password=${encodeURIComponent(account.password)}`
  const text = await download(`${account.server}/player_api.php?${user}${action ? '&action=' + action : ''}${more}`, timeout)
  try { return JSON.parse(text) } catch { throw new CatalogError('Réponse du serveur illisible') }
}

async function loadXtream(account: Xtream): Promise<Catalog> {
  const user = (await api(account, '')).user_info
  if (!user || String(user.auth) === '0') throw new CatalogError('Nom d’utilisateur ou mot de passe refusé par le serveur')
  if (user.status && !/^active$/i.test(user.status)) throw new CatalogError('L’abonnement de cette playlist n’est plus actif')
  const groups = await api(account, 'get_live_categories')
  const streams = await api(account, 'get_live_streams')
  const names: { [id: string]: string } = {}
  const order: string[] = []
  for (const group of Array.isArray(groups) ? groups : []) {
    names[group.category_id] = String(group.category_name)
    order.push(String(group.category_name))
  }
  const path = `${account.server}/live/${encodeURIComponent(account.username)}/${encodeURIComponent(account.password)}/`
  const channels: Channel[] = []
  for (const stream of Array.isArray(streams) ? streams : []) {
    const id = String(stream.stream_id)
    channels.push({
      key: 'x' + id, num: Number(stream.num) || channels.length + 1, name: String(stream.name || ''), category: names[stream.category_id] || 'Autres',
      logo: String(stream.stream_icon || ''), urls: [path + id + '.m3u8', path + id + '.ts'], streamId: id, adult: String(stream.is_adult) === '1'
    })
  }
  return arrange(channels, order, account)
}

/** Lecture ligne par ligne, sans découper tout le texte : une liste pèse parfois des dizaines de mégaoctets. */
export function parseM3u(text: string): { channels: Channel[]; titles: Title[]; episodes: { [key: string]: Episode[] } } {
  const channels: Channel[] = []
  const titles: Title[] = []
  const episodes: { [key: string]: Episode[] } = Object.create(null)
  let info = ''
  for (let at = 0; at < text.length;) {
    let end = text.indexOf('\n', at)
    if (end < 0) end = text.length
    const line = text.slice(at, end).trim()
    at = end + 1
    if (line.indexOf('#EXTINF') === 0) { info = line; continue }
    if (!line || line[0] === '#') continue
    const label = info
    info = ''
    if (/\.(?:mp3|aac)(?:\?|$)/i.test(line)) continue
    const attribute = (name: string) => { const found = new RegExp(name + '="([^"]*)"', 'i').exec(label); return found ? found[1] : '' }
    const comma = label.replace(/"[^"]*"/g, (quoted) => quoted.replace(/,/g, ' ')).indexOf(',')
    const name = (comma >= 0 ? label.slice(comma + 1).trim() : '') || attribute('tvg-name') || line
    const category = attribute('group-title') || 'Autres', logo = attribute('tvg-logo')
    if (/\/(?:movie|series)\//i.test(line) || /\.(?:mp4|mkv|avi)(?:\?|$)/i.test(line)) {
      const part = /^(.*?)[\s\-_.]*S(\d{1,2})\s*E(\d{1,4})/i.exec(name)
      const key = part ? 'n' + category + '/' + part[1] : 'm' + line
      const title: Title = { key, kind: part ? 'series' : 'movie', id: '', name: part ? part[1] : name, category, poster: logo, rating: 0, year: Number((/\b(?:19|20)\d\d\b/.exec(name) || [])[0]) || 0, added: 0, url: part ? '' : line, adult: isAdult(category, name) }
      if (!part || !episodes[key]) titles.push(title)
      if (part) (episodes[key] = episodes[key] || []).push({ id: line, season: Number(part[2]), number: Number(part[3]), name, url: line, minutes: 0 })
      continue
    }
    channels.push({ key: 'm' + line, num: Number(attribute('tvg-chno')) || channels.length + 1, name, category, logo, urls: [line], streamId: '', adult: false })
  }
  for (const key of Object.keys(episodes)) inOrder(episodes[key])
  return { channels, titles, episodes }
}

function arrange(all: Channel[], order: string[], account: Xtream | null): Catalog {
  const channels = all
  for (const channel of channels) channel.adult = channel.adult || isAdult(channel.category, channel.name)
  const counts: { [name: string]: number } = Object.create(null)
  const seen: string[] = []
  for (const channel of channels) {
    if (!counts[channel.category]) { counts[channel.category] = 0; seen.push(channel.category) }
    counts[channel.category]++
  }
  const rank: { [name: string]: number } = Object.create(null)
  order.forEach((name, at) => { if (rank[name] === undefined) rank[name] = at })
  const place = (name: string) => (rank[name] === undefined ? order.length : rank[name])
  const categories = seen.map((name, at) => ({ name, count: counts[name], at })).sort((a, b) => place(a.name) - place(b.name) || a.at - b.at)
  return { channels, categories: categories.map(({ name, count }) => ({ name, count })), account, titles: [], episodes: {} }
}

export async function loadCatalog(playlist: Playlist): Promise<Catalog> {
  if (playlist.protocol === 'STALKER') throw new CatalogError('Les playlists Stalker ne sont pas encore lues sur cette télé')
  try {
    const account = xtreamOf(playlist)
    if (account) {
      try {
        const catalog = await loadXtream(account)
        if (catalog.channels.length > 0 || playlist.protocol === 'XTREAM') return catalog
      } catch (error) {
        if (playlist.protocol === 'XTREAM') throw error
      }
    }
    const file = parseM3u(await download(playlist.server_url.trim(), 180_000))
    const catalog = arrange(file.channels, [], account)
    catalog.titles = file.titles
    catalog.episodes = file.episodes
    return catalog
  } catch (error) {
    if (error instanceof HttpError) throw new CatalogError(error.status === 0 ? 'Le serveur de la playlist ne répond pas' : 'Le serveur de la playlist a refusé la demande')
    throw error
  }
}

/** Connexions en cours et permises, par exemple « 1/2 ». Vide pour un simple fichier. */
export async function connections(playlist: Playlist): Promise<string> {
  try {
    const account = xtreamOf(playlist)
    if (!account) { await download(playlist.server_url.trim(), 60_000); return '' }
    const user = (await api(account, '')).user_info || {}
    return Number(user.max_connections) ? `${Number(user.active_cons) || 0}/${user.max_connections}` : ''
  } catch (error) {
    if (error instanceof HttpError) throw new CatalogError(error.status === 0 ? 'Le serveur de la playlist ne répond pas' : 'Le serveur de la playlist a refusé la demande')
    throw error
  }
}

const decode = (text: string) => { try { return decodeURIComponent(escape(atob(text))) } catch { return '' } }

/** Programme en cours et suivants, quand le serveur les donne. */
export async function loadPrograms(account: Xtream | null, channel: Channel, limit = 4): Promise<Program[]> {
  const id = channel.streamId || (/\/(\d+)(?:\.\w+)?$/.exec(channel.urls[0]) || [])[1]
  if (!account || !id) return []
  try {
    const answer = await api(account, 'get_short_epg', `&stream_id=${id}&limit=${limit}`)
    return (answer.epg_listings || [])
      .map((item: any) => ({ title: decode(item.title), text: decode(item.description || ''), start: Number(item.start_timestamp) * 1000, end: Number(item.stop_timestamp) * 1000 }))
      .filter((item: Program) => item.title && item.end > Date.now())
  } catch {
    return []
  }
}
