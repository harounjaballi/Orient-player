import type { Metadata } from 'next'
import Legal from '@/components/Legal'
import { alternates } from '@/components/lang'

export const metadata: Metadata = { title: 'Legal notice', alternates: alternates('legal', 'en') }

export default function Page() {
  return <Legal lang="en" />
}
