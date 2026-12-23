import type { Metadata } from 'next'
import Download from '@/components/Download'
import { alternates } from '@/components/lang'

export const metadata: Metadata = { title: 'Download', alternates: alternates('download', 'en') }
export const revalidate = 600

export default function Page() {
  return <Download lang="en" />
}
