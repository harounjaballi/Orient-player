import { readFileSync } from 'node:fs'
import { join } from 'node:path'

export const dynamic = 'force-static'

/** Télécommande sur téléphone des versions Samsung, LG et Hisense : ouverte par le QR code de la télé. */
export function GET() {
  const url = `${process.env.NEXT_PUBLIC_SUPABASE_URL!.replace(/^http/, 'ws')}/realtime/v1/websocket?apikey=${process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY}&vsn=1.0.0`
  const page = readFileSync(join(process.cwd(), 'app/telecommande/page.html'), 'utf8').replace('__REALTIME__', url)
  return new Response(page, { headers: { 'content-type': 'text/html; charset=utf-8' } })
}
