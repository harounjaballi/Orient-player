import { Lang } from './lang'

export type Protocol = 'XTREAM' | 'M3U' | 'STALKER'

export type Playlist = {
  id: string; name: string; protocol: Protocol; server_url: string
  username: string; password: string; stalker_mac: string
}

export type Device = { mac: string; client_name: string; model: string; status: string; plan: string; expires_at_ms: number }

export type Credentials = { mac: string; key: string }

const ERRORS: Record<string, [fr: string, en: string]> = {
  invalid: ['Adresse MAC ou clé appareil incorrecte. Vérifiez-les dans l’application, puis ouvrez-la au moins une fois avec Internet.', 'Wrong MAC address or device key. Check them in the app, and open the app at least once while online.'],
  locked: ['Trop d’essais incorrects. Réessayez dans 15 minutes.', 'Too many wrong attempts. Try again in 15 minutes.'],
  invalid_url: ['L’adresse doit commencer par http:// ou https://.', 'The address must start with http:// or https://.'],
  missing_credentials: ['Le nom d’utilisateur et le mot de passe sont obligatoires.', 'The username and password are required.'],
  too_many_playlists: ['Vous avez atteint la limite de 20 playlists.', 'You have reached the limit of 20 playlists.'],
  too_many: ['Trop de messages reçus en ce moment. Réessayez dans une heure.', 'Too many messages right now. Try again in an hour.'],
  invalid_message: ['Remplissez votre nom, un moyen de vous répondre et votre message.', 'Fill in your name, a way to reply to you, and your message.'],
  not_found: ['Cette playlist n’existe plus. Actualisez la page.', 'This playlist no longer exists. Refresh the page.'],
  offline: ['Serveur injoignable. Vérifiez votre connexion Internet.', 'Cannot reach the server. Check your Internet connection.'],
  refused: ['Le serveur a refusé la demande. Réessayez plus tard.', 'The server refused the request. Try again later.'],
}

/** Les appels échouent avec un code ; la page l'affiche dans sa langue. */
export const errorText = (error: unknown, lang: Lang) =>
  (ERRORS[(error as Error).message] ?? ERRORS.refused)[lang === 'en' ? 1 : 0]

async function rpc<T>(name: string, params: object): Promise<T> {
  const key = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY!
  let response: Response
  try {
    response = await fetch(`${process.env.NEXT_PUBLIC_SUPABASE_URL}/rest/v1/rpc/${name}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', apikey: key, Authorization: `Bearer ${key}` },
      body: JSON.stringify(params),
    })
  } catch {
    throw new Error('offline')
  }
  const result = response.ok ? await response.json() : null
  if (!result?.ok) throw new Error(result?.error ?? 'refused')
  return result
}

const call = <T,>(name: string, credentials: Credentials, params: object = {}) =>
  rpc<T>(name, { p_mac: credentials.mac, p_key: credentials.key, ...params })

export const login = (credentials: Credentials) =>
  call<{ device: Device; playlists: Playlist[] }>('client_login', credentials)

export const savePlaylist = (credentials: Credentials, playlist: Omit<Playlist, 'id'>, id: string | null) =>
  call('client_save_playlist', credentials, {
    p_id: id, p_name: playlist.name, p_protocol: playlist.protocol, p_server_url: playlist.server_url,
    p_username: playlist.username, p_password: playlist.password, p_stalker_mac: playlist.stalker_mac,
  })

export const deletePlaylist = (credentials: Credentials, id: string) =>
  call('client_delete_playlist', credentials, { p_id: id })

export const sendMessage = (name: string, contact: string, mac: string, message: string) =>
  rpc('client_contact', { p_name: name, p_contact: contact, p_mac: mac, p_message: message })
