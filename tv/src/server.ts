import { changeIdentity, type Identity } from './identity.ts'
import { post } from './net.ts'
import { modelName, platformLabel } from './platform.ts'
import { read, write } from './store.ts'

declare const SUPABASE_URL: string
declare const SUPABASE_KEY: string

export type Playlist = { id: string; name: string; protocol: 'XTREAM' | 'M3U' | 'STALKER'; server_url: string; username: string; password: string }
export type Account = { status: 'ACTIVE' | 'PENDING' | 'EXPIRED' | 'BLOCKED'; plan: string; expiresAt: number; playlists: Playlist[] }
export type Notice = { id: number; title: string; body: string }

/** Fonctions device_* de supabase/schema.sql : les mêmes que l'application Android. */
async function call(name: string, params: object): Promise<any> {
  return JSON.parse(await post(`${SUPABASE_URL}/rest/v1/rpc/${name}`, params, { apikey: SUPABASE_KEY, 'Content-Type': 'application/json' }))
}
const proof = (id: Identity) => ({ p_mac: id.mac, p_secret: id.secret })

export type SyncResult = { identity: Identity; account: Account | null; error: string }

/** Sans Internet, le dernier état connu reste valable jusqu'à la date de fin. */
export async function sync(identity: Identity): Promise<SyncResult> {
  let id = identity
  for (let attempt = 0; attempt < 3; attempt++) {
    let answer: any
    try {
      answer = await call('device_sync', { ...proof(id), p_code: id.code, p_key: id.key, p_model: modelName(), p_type: platformLabel })
    } catch {
      return { identity: id, account: savedAccount(), error: 'offline' }
    }
    if (!answer.ok && answer.error === 'mac_conflict') { id = changeIdentity(); continue }
    if (!answer.ok) return { identity: id, account: savedAccount(), error: String(answer.error) }
    const account: Account = { status: answer.device.status, plan: answer.device.plan, expiresAt: answer.device.expires_at_ms, playlists: answer.playlists || [] }
    write('account', account)
    return { identity: id, account, error: '' }
  }
  return { identity: id, account: null, error: 'mac_conflict' }
}

export function savedAccount(): Account | null {
  const account = read<Account | null>('account', null)
  if (account && account.status === 'ACTIVE' && account.expiresAt > 0 && account.expiresAt < Date.now()) return { ...account, status: 'EXPIRED', playlists: [] }
  return account
}

export async function inbox(identity: Identity): Promise<{ notices: Notice[]; whatsapp: string } | null> {
  try {
    const answer = await call('device_notices', proof(identity))
    if (!answer.ok) return null
    write('whatsapp', answer.whatsapp || '')
    return { notices: answer.notices || [], whatsapp: answer.whatsapp || '' }
  } catch {
    return null
  }
}

/** Rapport d'erreur pour le panel admin. Rien d'autre que le texte de l'erreur n'est envoyé. */
export const reportCrash = (identity: Identity, version: string, trace: string) => call('device_crash', { ...proof(identity), p_kind: 'CRASH', p_version: 'TV ' + version, p_android: modelName(), p_trace: trace.slice(0, 4000), p_at_ms: Date.now() }).catch(() => null)

export const markRead = (identity: Identity, id: number) => call('device_notice_read', { ...proof(identity), p_id: id }).catch(() => null)
