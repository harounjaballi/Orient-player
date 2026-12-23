import type { Metadata } from 'next'
import PlaylistManager from './PlaylistManager'

export const metadata: Metadata = { title: 'Ma playlist', robots: { index: false } }

export default function Page() {
  return <PlaylistManager />
}
