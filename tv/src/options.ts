import { read, write } from './store.ts'

/** Réglages gardés sur la télé. */
export const TRACK_LANGUAGES: { code: string; label: string; names: string[] }[] = [
  { code: 'ar', label: 'العربية', names: ['ar', 'ara', 'arabic', 'arabe', 'العربية', 'عربي'] }, { code: 'fr', label: 'Français', names: ['fr', 'fra', 'fre', 'french', 'français', 'francais', 'vf', 'vff'] },
  { code: 'en', label: 'English', names: ['en', 'eng', 'english', 'anglais'] }, { code: 'es', label: 'Español', names: ['es', 'spa', 'spanish', 'espagnol', 'español', 'castellano'] },
  { code: 'it', label: 'Italiano', names: ['it', 'ita', 'italian', 'italien', 'italiano'] }, { code: 'de', label: 'Deutsch', names: ['de', 'deu', 'ger', 'german', 'allemand', 'deutsch'] },
  { code: 'tr', label: 'Türkçe', names: ['tr', 'tur', 'turkish', 'turc', 'türkçe'] }
]
export const isInLanguage = (code: string, text: string) => {
  const names = TRACK_LANGUAGES.filter((item) => item.code === code).map((item) => item.names)[0] || []
  return text.toLowerCase().split(/[\s\-_[\]().,:;/|]+/).some((word) => names.indexOf(word) >= 0)
}

const DEFAULTS = { theme: 'midnight', startOnLast: false, autoNext: true, intro: 'button', audio: '', subtitles: '', subtitleSize: 1, parental: true, pin: '0000' }
export type Options = typeof DEFAULTS
export const options: Options = { ...DEFAULTS, ...read<Partial<Options>>('options', {}) }
export function setOption<K extends keyof Options>(name: K, value: Options[K]) { options[name] = value; write('options', options); applyLook() }
export function applyLook() {
  const body = document.body.classList
  for (const theme of ['midnight', 'amoled', 'ocean']) body.toggle('theme-' + theme, options.theme === theme)
  for (const size of [0, 1, 2]) body.toggle('sub-' + size, options.subtitleSize === size)
}

// --- CONTRÔLE PARENTAL ---
let unlocked = false
export const isLocked = (item: { adult: boolean }) => item.adult && options.parental && !unlocked
export const unlock = () => { unlocked = true }

// --- BOUQUETS MASQUÉS ET RANGÉS ---
export type Section = 'live' | 'movie' | 'series'
export type Layout = { order: string[]; hidden: string[] }
export const layoutOf = (key: string): Layout => read(key, { order: [], hidden: [] })
/** Bouquets dans l'ordre choisi ; un bouquet ajouté depuis par le serveur garde sa place à la suite. */
export function arranged(names: string[], layout: Layout): string[] {
  const known = layout.order.filter((name) => names.indexOf(name) >= 0)
  return known.length ? known.concat(names.filter((name) => known.indexOf(name) < 0)) : names
}
export function visible(names: string[], layout: Layout): string[] {
  const shown = arranged(names, layout).filter((name) => layout.hidden.indexOf(name) < 0)
  return shown.length ? shown : arranged(names, layout)
}
