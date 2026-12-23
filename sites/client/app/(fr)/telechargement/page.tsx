import type { Metadata } from 'next'
import Download from '@/components/Download'
import { alternates } from '@/components/lang'

export const metadata: Metadata = { title: 'Téléchargement', alternates: alternates('download', 'fr') }
export const revalidate = 600

export default function Page() {
  return <Download lang="fr" />
}
