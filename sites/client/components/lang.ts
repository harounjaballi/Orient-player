export type Lang = 'fr' | 'en'

/** Les deux textes restent côte à côte : const t = translate(lang), puis t('Bonjour', 'Hello'). */
export const translate = (lang: Lang) => (fr: string, en: string) => (lang === 'en' ? en : fr)

export const PATHS = {
  home: { fr: '/', en: '/en' },
  playlist: { fr: '/playlist', en: '/en/playlist' },
  download: { fr: '/telechargement', en: '/en/download' },
  contact: { fr: '/contact', en: '/en/contact' },
  legal: { fr: '/mentions-legales', en: '/en/legal' },
}

export const alternates = (page: keyof typeof PATHS, lang: Lang) => ({ canonical: PATHS[page][lang], languages: PATHS[page] })
