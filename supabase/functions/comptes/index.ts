// Crée un compte de connexion ou change son mot de passe, pour le super admin et les revendeurs.
// La clé de service reste sur le serveur Supabase : elle n'est jamais envoyée au site.
import { createClient } from 'npm:@supabase/supabase-js@2'

const HEADERS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Headers': 'authorization, x-client-info, apikey, content-type',
  'Access-Control-Allow-Methods': 'POST, OPTIONS',
}
const answer = (body: object, status = 200) => Response.json(body, { status, headers: HEADERS })
const refuse = (error: string, status = 200) => answer({ ok: false, error }, status)

Deno.serve(async (request) => {
  if (request.method === 'OPTIONS') return new Response('ok', { headers: HEADERS })
  if (request.method !== 'POST') return refuse('invalid_request', 405)

  const url = Deno.env.get('SUPABASE_URL')!
  const options = { auth: { persistSession: false, autoRefreshToken: false } }
  const service = createClient(url, Deno.env.get('SUPABASE_SERVICE_ROLE_KEY')!, options)

  const token = (request.headers.get('Authorization') ?? '').replace(/^Bearer /i, '')
  const { data: session } = await service.auth.getUser(token)
  if (!session?.user) return refuse('forbidden', 401)
  // Les droits sont vérifiés par la base, avec l'identité de la personne connectée.
  const caller = createClient(url, Deno.env.get('SUPABASE_ANON_KEY')!, { ...options, global: { headers: { Authorization: `Bearer ${token}` } } })

  let body: Record<string, unknown>
  try {
    body = await request.json()
  } catch {
    return refuse('invalid_request', 400)
  }
  const text = (name: string) => (typeof body?.[name] === 'string' ? (body[name] as string).trim() : '')
  const password = typeof body?.password === 'string' ? body.password : ''
  if (password.length < 8 || password.length > 72) return refuse('weak_password')

  if (body.action === 'create') {
    const allowed = await caller.rpc('panel_can_manage_account', { p_target: null })
    if (!allowed.data?.ok) return refuse('forbidden', 403)
    const email = text('email').toLowerCase()
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return refuse('invalid_email')
    if (!['RESELLER', 'USER'].includes(text('role'))) return refuse('invalid_role')

    const created = await service.auth.admin.createUser({ email, password, email_confirm: true })
    if (created.error || !created.data.user) {
      return refuse(created.error?.code === 'email_exists' ? 'email_exists' : created.error?.code === 'weak_password' ? 'weak_password' : 'failed')
    }
    const registered = await service.rpc('op_register_account', {
      p_id: created.data.user.id, p_email: email, p_name: text('name'), p_role: text('role'), p_parent: session.user.id,
    })
    if (!registered.data?.ok) {
      await service.auth.admin.deleteUser(created.data.user.id)
      return refuse(registered.data?.error ?? 'failed')
    }
    return answer({ ok: true, id: created.data.user.id })
  }

  if (body.action === 'password') {
    const id = text('id')
    if (!/^[0-9a-f-]{36}$/i.test(id)) return refuse('invalid_request', 400)
    const allowed = await caller.rpc('panel_can_manage_account', { p_target: id })
    if (!allowed.data?.ok) return refuse('forbidden', 403)
    const updated = await service.auth.admin.updateUserById(id, { password })
    if (updated.error) return refuse(updated.error.code === 'weak_password' ? 'weak_password' : 'failed')
    return answer({ ok: true })
  }

  return refuse('invalid_request', 400)
})
