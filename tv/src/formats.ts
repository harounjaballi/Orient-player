import { read, write } from './store.ts'

/**
 * Une chaîne Xtream existe en flux continu (.ts), qui démarre vite, et en HLS (.m3u8), qui attend des morceaux de vidéo.
 * Pour chaque serveur, on note combien de chaînes de suite n'ont marché qu'en HLS. Zéro : le .ts marche.
 */
type Known = { [server: string]: number }
const ENOUGH = 2
const serverOf = (url: string) => (/^https?:\/\/[^/]+/i.exec(url) || [''])[0].toLowerCase()
export const isPlaylist = (url: string) => /\.m3u8(?:\?|$)/i.test(url)

/** Adresses d'une chaîne, la plus rapide d'abord. */
export function fastestFirst(urls: string[]): string[] {
  if (urls.length < 2) return urls
  const hlsOnly = read<Known>('formats', {})[serverOf(urls[0])] >= ENOUGH
  return urls.slice().sort((a, b) => (isPlaylist(a) === isPlaylist(b) ? 0 : isPlaylist(a) === hlsOnly ? -1 : 1))
}

/** Le flux continu n'a encore jamais marché sur ce serveur : inutile de l'attendre longtemps. */
export const isUnproven = (url: string) => !isPlaylist(url) && read<Known>('formats', {})[serverOf(url)] !== 0

/** [url] vient de donner une image. [afterFailure] : l'autre format avait échoué juste avant. */
export function formatWorked(url: string, afterFailure: boolean) {
  const known = read<Known>('formats', {}), server = serverOf(url), before = known[server]
  if (isPlaylist(url) && (!afterFailure || before >= ENOUGH)) return
  const next = isPlaylist(url) ? (before || 0) + 1 : 0
  if (next === before) return
  known[server] = next
  write('formats', known)
}
