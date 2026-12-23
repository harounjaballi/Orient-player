import type { Metadata } from 'next'
import Link from 'next/link'
import '@fontsource-variable/plus-jakarta-sans'
import './globals.css'
import Nav from './Nav'

export const metadata: Metadata = {
  metadataBase: new URL('https://orient-player-client.vercel.app'),
  title: { default: 'Orient Player, le lecteur IPTV pour téléphone et télé Android', template: '%s | Orient Player' },
  description: 'Regardez vos chaînes, films, séries et radios sur téléphone, Android TV et Fire TV. Ajoutez votre playlist depuis ce site.',
  openGraph: { images: ['/captures/live.webp'], locale: 'fr_FR', type: 'website' },
}

export default function Layout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="fr">
      <body>
        <Nav />
        {children}
        <footer>
          <div className="wrap">
            <p>Orient Player est un lecteur. Il ne fournit ni chaîne, ni film, ni playlist : vous utilisez celle de votre fournisseur.</p>
            <p><Link href="/contact">Contact</Link></p>
          </div>
        </footer>
      </body>
    </html>
  )
}
