import type { Metadata } from 'next'
import './globals.css'

export const metadata: Metadata = { title: 'Orient Player : administration', robots: { index: false } }

export default function Layout({ children }: { children: React.ReactNode }) {
  return <html lang="fr"><body>{children}</body></html>
}
