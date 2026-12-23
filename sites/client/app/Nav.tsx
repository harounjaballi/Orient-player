'use client'

import Link from 'next/link'
import { usePathname } from 'next/navigation'

const LINKS = [['/', 'Accueil'], ['/playlist', 'Playlist'], ['/telechargement', 'Téléchargement'], ['/contact', 'Contact']]

export default function Nav() {
  const path = usePathname()
  return (
    <header className="top">
      <div className="wrap">
        <Link href="/" className="brand"><img src="/logo.png" alt="" width={44} height={44} />Orient Player</Link>
        <nav aria-label="Menu principal">
          {LINKS.map(([href, label]) => <Link key={href} href={href} aria-current={path === href ? 'page' : undefined}>{label}</Link>)}
        </nav>
      </div>
    </header>
  )
}
