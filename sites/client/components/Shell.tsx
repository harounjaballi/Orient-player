import type { Metadata } from 'next'
import Link from 'next/link'
import '@fontsource-variable/plus-jakarta-sans'
import './globals.css'
import Nav from './Nav'
import { Lang, PATHS, translate } from './lang'

export function siteMetadata(lang: Lang): Metadata {
  const t = translate(lang)
  return {
    metadataBase: new URL('https://orient-player-client.vercel.app'),
    title: { default: t('Orient Player, lecteur multimédia pour téléphone et télé Android', 'Orient Player, media player for Android phones and TVs'), template: '%s | Orient Player' },
    description: t('Un lecteur pour votre propre playlist, sur téléphone, Android TV et Fire TV. Aucun contenu fourni.', 'A player for your own playlist, on phones, Android TV and Fire TV. No content provided.'),
    openGraph: { images: ['/captures/live.webp'], locale: t('fr_FR', 'en_US'), type: 'website' },
  }
}

export default function Shell({ lang, children }: { lang: Lang; children: React.ReactNode }) {
  const t = translate(lang)
  return (
    <html lang={lang}>
      <body>
        <Nav lang={lang} />
        {children}
        <footer>
          <div className="wrap">
            <div>
              <p><strong>{t('Orient Player est uniquement un lecteur. Nous ne fournissons aucun contenu.', 'Orient Player is only a player. We do not provide any content.')}</strong></p>
              <p>{t('Ni chaîne, ni film, ni série, ni playlist, ni abonnement IPTV.', 'No channels, movies, series, playlists or IPTV subscriptions.')}</p>
            </div>
            <p className="row"><Link href={PATHS.legal[lang]}>{t('Mentions légales', 'Legal notice')}</Link><Link href={PATHS.contact[lang]}>Contact</Link></p>
          </div>
        </footer>
      </body>
    </html>
  )
}
