'use client'

import Link from 'next/link'
import { usePathname } from 'next/navigation'
import { Lang, PATHS, translate } from './lang'

export default function Nav({ lang }: { lang: Lang }) {
  const t = translate(lang)
  const path = usePathname()
  const here = Object.values(PATHS).find((page) => page[lang] === path) ?? PATHS.home
  const links: [keyof typeof PATHS, string][] = [
    ['home', t('Accueil', 'Home')], ['playlist', 'Playlist'], ['download', t('Téléchargement', 'Download')], ['contact', 'Contact'],
  ]
  return (
    <header className="top">
      <div className="wrap">
        <Link href={PATHS.home[lang]} className="brand"><img src="/logo.png" alt="" width={44} height={44} />Orient Player</Link>
        <nav aria-label={t('Menu principal', 'Main menu')}>
          {links.map(([page, label]) => <Link key={page} href={PATHS[page][lang]} aria-current={path === PATHS[page][lang] ? 'page' : undefined}>{label}</Link>)}
        </nav>
        <div className="langs" role="group" aria-label={t('Langue', 'Language')}>
          {/* Liens simples : chaque langue a sa propre page complète (balise html lang comprise). */}
          <a href={here.fr} hrefLang="fr" lang="fr" aria-label="Français" aria-current={lang === 'fr' ? 'true' : undefined}>FR</a>
          <a href={here.en} hrefLang="en" lang="en" aria-label="English" aria-current={lang === 'en' ? 'true' : undefined}>EN</a>
        </div>
      </div>
    </header>
  )
}
