import type { NextConfig } from 'next'

const headers = [
  { key: 'X-Frame-Options', value: 'DENY' },
  { key: 'X-Content-Type-Options', value: 'nosniff' },
  { key: 'Referrer-Policy', value: 'no-referrer' },
]

const config: NextConfig = {
  headers: async () => [{ source: '/(.*)', headers }],
}

export default config
