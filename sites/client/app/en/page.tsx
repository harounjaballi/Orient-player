import type { Metadata } from 'next'
import Home from '@/components/Home'
import { alternates } from '@/components/lang'

export const metadata: Metadata = { alternates: alternates('home', 'en') }

export default function Page() {
  return <Home lang="en" />
}
