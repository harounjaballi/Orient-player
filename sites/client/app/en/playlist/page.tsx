import type { Metadata } from 'next'
import PlaylistManager from '@/components/PlaylistManager'
import { alternates } from '@/components/lang'

export const metadata: Metadata = { title: 'My playlist', alternates: alternates('playlist', 'en'), robots: { index: false } }

export default function Page() {
  return <PlaylistManager lang="en" />
}
