'use client'

import { FormEvent, useCallback, useEffect, useState } from 'react'
import { CodeField, codeError } from './MfaCode'
import { supabase } from './shared'

/** Active ou désactive la double authentification du compte connecté. */
export default function Mfa() {
  const [activeId, setActiveId] = useState<string | null | undefined>(undefined)
  const [setup, setSetup] = useState<{ id: string; qr: string; secret: string } | null>(null)
  const [notice, setNotice] = useState<{ ok: boolean; text: string } | null>(null)
  const [busy, setBusy] = useState(false)

  const load = useCallback(async () => {
    const { data, error } = await supabase.auth.mfa.listFactors()
    if (error) setNotice({ ok: false, text: 'État indisponible. Actualisez la page.' })
    else setActiveId(data.totp[0]?.id ?? null)
  }, [])

  useEffect(() => { load() }, [load])

  async function start() {
    setBusy(true)
    setNotice(null)
    // Une activation abandonnée laisse un essai non vérifié : on l'efface avant d'en créer un autre.
    const { data: factors } = await supabase.auth.mfa.listFactors()
    for (const factor of factors?.all.filter((item) => item.status === 'unverified') ?? []) {
      await supabase.auth.mfa.unenroll({ factorId: factor.id })
    }
    const { data, error } = await supabase.auth.mfa.enroll({ factorType: 'totp', issuer: 'Orient Player', friendlyName: 'Panneau' })
    if (error) setNotice({ ok: false, text: 'Activation impossible pour le moment. Réessayez plus tard.' })
    else setSetup({ id: data.id, qr: data.totp.qr_code, secret: data.totp.secret })
    setBusy(false)
  }

  async function confirm(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const code = String(new FormData(event.currentTarget).get('code'))
    setBusy(true)
    const { error } = await supabase.auth.mfa.challengeAndVerify({ factorId: setup!.id, code })
    if (error) setNotice({ ok: false, text: codeError(error.code) })
    else {
      setSetup(null)
      setNotice({ ok: true, text: 'Double authentification activée. Le code sera demandé à chaque connexion.' })
      await load()
    }
    setBusy(false)
  }

  async function stop() {
    if (!window.confirm('Désactiver la double authentification ? Votre mot de passe suffira pour entrer dans le panneau.')) return
    setBusy(true)
    const { error } = await supabase.auth.mfa.unenroll({ factorId: activeId! })
    setNotice(error ? { ok: false, text: 'Désactivation impossible pour le moment. Réessayez plus tard.' } : { ok: true, text: 'Double authentification désactivée.' })
    await load()
    setBusy(false)
  }

  return (
    <section className="panel" style={{ maxWidth: 480 }}>
      <h3>Double authentification</h3>
      {notice && <p role={notice.ok ? 'status' : 'alert'} className={`notice ${notice.ok ? 'ok' : 'bad'}`} style={{ marginTop: 12 }}>{notice.text}</p>}
      {activeId === undefined && !notice && <p className="muted">Chargement…</p>}
      {activeId && <>
        <p className="muted"><span className="status ACTIVE">Activée.</span> Un code de votre téléphone est demandé après le mot de passe.</p>
        <button className="danger" disabled={busy} onClick={stop}>Désactiver</button>
      </>}
      {activeId === null && !setup && <>
        <p className="muted">Même avec votre mot de passe, personne ne pourra entrer sans le code de votre téléphone. Installez d’abord Google Authenticator ou une application semblable.</p>
        <button className="primary" disabled={busy} onClick={start}>Activer</button>
      </>}
      {setup && <form onSubmit={confirm} style={{ marginTop: 12 }}>
        <p style={{ margin: 0 }}>1. Scannez ce code avec l’application d’authentification.</p>
        <img src={setup.qr} alt="Code QR à scanner" width={200} height={200} style={{ background: '#fff', padding: 8, borderRadius: 8 }} />
        <p style={{ margin: 0 }}>2. Notez cette clé sur papier. Elle permet de retrouver vos codes si vous perdez le téléphone. Ne l’envoyez à personne.<br />
          <span className="mono" style={{ whiteSpace: 'normal', overflowWrap: 'anywhere' }}>{setup.secret}</span></p>
        <p style={{ margin: 0 }}>3. Tapez le code affiché dans l’application.</p>
        <CodeField />
        <div className="row"><button className="primary" disabled={busy}>{busy ? 'Vérification…' : 'Confirmer'}</button><button type="button" onClick={() => { setSetup(null); setNotice(null) }}>Annuler</button></div>
      </form>}
    </section>
  )
}
