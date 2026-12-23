export type Protocol = 'XTREAM' | 'M3U' | 'STALKER'

export type Playlist = {
  id: string; name: string; protocol: Protocol; server_url: string
  username: string; password: string; stalker_mac: string
}

export type Device = { mac: string; client_name: string; model: string; status: string; plan: string; expires_at_ms: number }

export type Credentials = { mac: string; key: string }

const ERRORS: Record<string, string> = {
  invalid: 'Adresse MAC ou clé appareil incorrecte. Vérifiez-les dans l’application, puis ouvrez-la au moins une fois avec Internet.',
  locked: 'Trop d’essais incorrects. Réessayez dans 15 minutes.',
  invalid_url: 'L’adresse doit commencer par http:// ou https://.',
  missing_credentials: 'Le nom d’utilisateur et le mot de passe sont obligatoires.',
  too_many_playlists: 'Vous avez atteint la limite de 20 playlists.',
  not_found: 'Cette playlist n’existe plus. Actualisez la page.',
}

async function call<T>(name: string, credentials: Credentials, params: object = {}): Promise<T> {
  const key = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY!
  let response: Response
  try {
    response = await fetch(`${process.env.NEXT_PUBLIC_SUPABASE_URL}/rest/v1/rpc/${name}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', apikey: key, Authorization: `Bearer ${key}` },
      body: JSON.stringify({ p_mac: credentials.mac, p_key: credentials.key, ...params }),
    })
  } catch {
    throw new Error('Serveur injoignable. Vérifiez votre connexion Internet.')
  }
  const result = response.ok ? await response.json() : null
  if (!result?.ok) throw new Error(ERRORS[result?.error] ?? 'Le serveur a refusé la demande. Réessayez plus tard.')
  return result
}

export const login = (credentials: Credentials) =>
  call<{ device: Device; playlists: Playlist[] }>('client_login', credentials)

export const savePlaylist = (credentials: Credentials, playlist: Omit<Playlist, 'id'>, id: string | null) =>
  call('client_save_playlist', credentials, {
    p_id: id, p_name: playlist.name, p_protocol: playlist.protocol, p_server_url: playlist.server_url,
    p_username: playlist.username, p_password: playlist.password, p_stalker_mac: playlist.stalker_mac,
  })

export const deletePlaylist = (credentials: Credentials, id: string) =>
  call('client_delete_playlist', credentials, { p_id: id })
