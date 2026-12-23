import type { Metadata } from 'next'
import Legal from '@/components/Legal'
import { alternates } from '@/components/lang'

export const metadata: Metadata = { title: 'Mentions légales', alternates: alternates('legal', 'fr') }

export default function Page() {
  return <Legal lang="fr" />
}
