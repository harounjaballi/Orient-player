import { api, isAdult, type Catalog, type Xtream } from './catalog.ts'

export type Kind = 'movie' | 'series'
/** Un film ou une série. Le résumé n'est pas gardé ici : 50 000 résumés rempliraient la mémoire d'une télé. */
export type Title = { key: string; kind: Kind; id: string; name: string; category: string; poster: string; rating: number; year: number; added: number; url: string; adult: boolean }
export type Episode = { id: string; season: number; number: number; name: string; url: string; minutes: number }
export type Details = { backdrop: string; poster: string; plot: string; cast: string; director: string; genre: string; country: string; year: number; rating: number; minutes: number }
export type Shelf = { titles: Title[]; categories: { name: string; count: number }[] }

const yearIn = (text: unknown) => Number((/(?:19|20)\d\d/.exec(String(text || '')) || [])[0]) || 0
const list = (value: any): any[] => (Array.isArray(value) ? value : [])
const path = (account: Xtream, folder: string) => `${account.server}/${folder}/${encodeURIComponent(account.username)}/${encodeURIComponent(account.password)}/`

/** Beaucoup de fournisseurs donnent les images de TMDB en très grande taille : on demande celle qui convient à l'écran. */
export const imageSize = (url: string, size: string) => url.replace(/(image\.tmdb\.org\/t\/p\/)[^/]+\//, `$1${size}/`)

export async function loadShelf(catalog: Catalog, kind: Kind): Promise<Shelf> {
  const own = catalog.titles.filter((title) => title.kind === kind)
  if (!catalog.account) return shelve(own, [])
  const movie = kind === 'movie'
  const groups = list(await api(catalog.account, movie ? 'get_vod_categories' : 'get_series_categories'))
  const items = list(await api(catalog.account, movie ? 'get_vod_streams' : 'get_series', '', 180_000))
  if (!items.length) return shelve(own, [])
  const names: { [id: string]: string } = {}
  for (const group of groups) names[group.category_id] = String(group.category_name)
  const folder = path(catalog.account, 'movie')
  const titles = items.map((item): Title => {
    const id = String(movie ? item.stream_id : item.series_id)
    const name = String(item.name || '')
    return {
      key: (movie ? 'f' : 's') + id, kind, id, name, category: names[item.category_id] || 'Autres', poster: String((movie ? item.stream_icon : item.cover) || ''),
      rating: Number(item.rating) || 0, year: Number(item.year) || yearIn(item.releaseDate || item.release_date) || yearIn(name),
      added: Number(movie ? item.added : item.last_modified) || 0, url: movie ? `${folder}${id}.${item.container_extension || 'mp4'}` : '', adult: String(item.is_adult) === '1' || isAdult(names[item.category_id] || '', name)
    }
  })
  return shelve(titles, groups.map((group) => String(group.category_name)))
}

function shelve(titles: Title[], order: string[]): Shelf {
  const counts: { [name: string]: number } = Object.create(null)
  const names = order.slice()
  for (const title of titles) {
    if (counts[title.category] === undefined) { counts[title.category] = 0; if (names.indexOf(title.category) < 0) names.push(title.category) }
    counts[title.category]++
  }
  return { titles, categories: names.filter((name, at) => counts[name] && names.indexOf(name) === at).map((name) => ({ name, count: counts[name] })) }
}

/** Le nom des champs change selon les serveurs. */
function detailsOf(info: any): Details {
  const text = (...names: string[]) => { for (const name of names) { const value = info[name]; if ((typeof value === 'string' || typeof value === 'number') && String(value).trim()) return String(value).trim() } return '' }
  const backdrop = [].concat(info.backdrop_path || []).filter((item) => /^http/.test(String(item)))[0] || ''
  return {
    backdrop, poster: text('cover_big', 'movie_image', 'cover'), plot: text('plot', 'description'), cast: text('cast', 'actors'), director: text('director'), genre: text('genre'), country: text('country'),
    year: yearIn(text('releasedate', 'releaseDate', 'release_date')), rating: Number(text('rating')) || 0, minutes: Math.floor((Number(text('duration_secs')) || 0) / 60)
  }
}
const NOTHING = detailsOf({})

export async function movieDetails(account: Xtream | null, title: Title): Promise<Details> {
  if (!account || title.key[0] !== 'f') return NOTHING
  try { return detailsOf((await api(account, 'get_vod_info', `&vod_id=${title.id}`)).info || {}) } catch { return NOTHING }
}

export async function seriesDetails(catalog: Catalog, title: Title): Promise<{ details: Details; episodes: Episode[] }> {
  if (!catalog.account || title.key[0] !== 's') return { details: NOTHING, episodes: catalog.episodes[title.key] || [] }
  const answer = await api(catalog.account, 'get_series_info', `&series_id=${title.id}`)
  const folder = path(catalog.account, 'series')
  // Selon les serveurs : { "1": [...], "2": [...] } ou [[...], [...]]
  const seasons = answer.episodes || {}
  const episodes: Episode[] = []
  for (const season of Object.keys(seasons)) list(seasons[season]).forEach((item, at) => {
    if (!item || !item.id) return
    const info = item.info || {}
    const number = Number(item.episode_num) || at + 1
    episodes.push({ id: String(item.id), season: Number(item.season) || Number(season) || 1, number, name: String(item.title || ''), url: `${folder}${item.id}.${item.container_extension || 'mp4'}`, minutes: Math.floor((Number(info.duration_secs) || 0) / 60) })
  })
  return { details: detailsOf(answer.info || {}), episodes: inOrder(episodes) }
}
export const inOrder = (episodes: Episode[]) => episodes.sort((a, b) => a.season - b.season || a.number - b.number)

/** Texte sans accents ni majuscules, pour la recherche. */
export const fold = (text: string) => text.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f\u064b-\u0652]/g, '')
