import type { Metadata } from 'next'
import Contact from '@/components/Contact'
import { alternates } from '@/components/lang'

export const metadata: Metadata = { title: 'Contact', alternates: alternates('contact', 'fr') }

export default function Page() {
  return <Contact lang="fr" />
}
