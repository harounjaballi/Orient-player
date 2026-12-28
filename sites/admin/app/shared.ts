import { createClient } from '@supabase/supabase-js'

export const supabase = createClient(process.env.NEXT_PUBLIC_SUPABASE_URL!, process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY!)

export type Role = 'SUPER' | 'RESELLER' | 'USER'
export type Me = { id: string; email: string; name: string; role: Role; points: number }
export type Account = Me & { active: boolean; parent_id: string | null; parent_name: string | null; created_at: string; device_count: number }
export type Device = {
  mac: string; client_name: string; model: string; device_type: string; status: string; plan: string; expires_at_ms: number
  activation_code: string | null; device_key: string | null; last_seen_at: string; created_at: string; playlist_count: number
  owner_id: string | null; owner_name: string | null
}
export type Move = {
  id: number; kind: 'VERSEMENT' | 'REPRISE' | 'ACTIVATION'; from_id: string | null; from_name: string | null
  to_id: string | null; to_name: string | null; amount: number; mac: string; plan: string; created_at: string
}
export type Panel = { me: Me; accounts: Account[]; devices: Device[]; moves: Move[] }
export type Log = { id: number; mac: string; action: string; detail: string; actor: string; created_at: string }
export type Message = { id: number; name: string; contact: string; mac: string; message: string; created_at: string }
/** Données réservées au super admin. */
export type Admin = { trial_days: number; logs: Log[]; messages: Message[] }

export type Result = { ok: boolean; error?: string }
/** Exécute une action, recharge les données et affiche le message de réussite ou d'erreur. */
export type Act = (action: () => PromiseLike<{ data: Result | null; error: unknown }>, success: string) => Promise<boolean>

export const ROLES: Record<Role, string> = { SUPER: 'Super admin', RESELLER: 'Revendeur', USER: 'Utilisateur' }
export const STATUS: Record<string, string> = { ACTIVE: 'Actif', PENDING: 'En attente', EXPIRED: 'Expiré', BLOCKED: 'Bloqué' }
/** Les deux activations proposées et leur prix en points. */
export const OFFERS = [{ plan: 'MONTH_12', label: '1 an', cost: 1 }, { plan: 'PERMANENT', label: 'À vie', cost: 2 }]
export const PLANS: Record<string, string> = {
  MONTH_12: '1 an', MONTH_6: '6 mois', MONTH_3: '3 mois', MONTH_1: '1 mois', TRIAL: 'Essai gratuit', PERMANENT: 'À vie',
}

export const points = (count: number) => `${count.toLocaleString('fr-FR')} point${count > 1 ? 's' : ''}`
export const dateTime = (value: string) => new Date(value).toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'short' })
export const dateAndTime = (value: string) => {
  const date = new Date(value)
  return `${date.toLocaleDateString('fr-FR')} à ${date.toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })}`
}
/** L'application ouverte contacte le serveur toutes les 15 minutes. */
export const isOnline = (device: Pick<Device, 'last_seen_at'>) => Date.now() - Date.parse(device.last_seen_at) < 16 * 60_000
export function ago(value: string) {
  const minutes = Math.max(0, Math.floor((Date.now() - Date.parse(value)) / 60_000))
  if (minutes < 60) return `il y a ${Math.max(1, minutes)} min`
  if (minutes < 48 * 60) return `il y a ${Math.floor(minutes / 60)} h`
  return `il y a ${Math.floor(minutes / 1440)} jours`
}
export const until = (device: Pick<Device, 'plan' | 'expires_at_ms'>) => device.plan === 'PERMANENT' ? 'À vie' : device.expires_at_ms > 0
  ? `${PLANS[device.plan] ?? ''}, jusqu’au ${new Date(device.expires_at_ms).toLocaleDateString('fr-FR')}` : ''

const ERRORS: Record<string, string> = {
  not_found: 'Introuvable. Pour un appareil, ouvrez d’abord l’application avec Internet, puis vérifiez l’adresse MAC.',
  other_owner: 'Cet appareil est déjà actif chez un autre revendeur.',
  blocked: 'Cet appareil est bloqué. Débloquez-le avant de l’activer.',
  blocked_above: 'Cet appareil a été bloqué par un compte au-dessus du vôtre. Contactez-le.',
  already_permanent: 'Cet appareil est déjà activé à vie.',
  no_points: 'Vous n’avez pas assez de points.',
  balance_too_low: 'Ce compte n’a pas autant de points.',
  invalid_amount: 'Saisissez un nombre entier de points, entre 1 et 100 000.',
  suspended: 'Ce compte est suspendu. Réactivez-le avant de lui verser des points.',
  email_exists: 'Un compte existe déjà avec cet e-mail.',
  invalid_email: 'Cet e-mail n’est pas valide.',
  weak_password: 'Choisissez un mot de passe plus sûr, de 8 caractères au moins.',
  invalid_whatsapp: 'Écrivez le numéro avec l’indicatif du pays, par exemple +216 20 123 456.',
  invalid_backup: 'Ce fichier n’est pas une sauvegarde Orient Player.',
  invalid_notice: 'Écrivez un titre et un message.',
  forbidden: 'Votre compte ne permet pas cette action.',
}
export const errorText = (code?: string) => ERRORS[code ?? ''] ?? 'L’action n’a pas été enregistrée. Réessayez.'

/** Appelle la fonction « comptes » de Supabase, seule autorisée à créer un compte de connexion. */
export async function accountsFunction(body: object): Promise<{ data: Result | null; error: unknown }> {
  const { data, error } = await supabase.functions.invoke('comptes', { body })
  if (!error) return { data, error: null }
  const response = (error as { context?: Response }).context
  const reason = response instanceof Response ? await response.json().catch(() => null) : null
  return { data: reason, error: reason ? null : error }
}
