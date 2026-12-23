'use client'

import { FormEvent, useState } from 'react'
import { sendMessage } from '../api'

export default function ContactForm() {
  const [state, setState] = useState<'idle' | 'busy' | 'sent'>('idle')
  const [error, setError] = useState('')

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const value = (name: string) => String(data.get(name) ?? '').trim()
    if (value('site')) return setState('sent') // champ invisible, rempli seulement par les robots
    setState('busy')
    setError('')
    try {
      await sendMessage(value('name'), value('contact'), value('mac').toUpperCase(), value('message'))
      setState('sent')
    } catch (failure) {
      setError((failure as Error).message)
      setState('idle')
    }
  }

  if (state === 'sent') {
    return (
      <section className="panel" role="status">
        <h2>Message envoyé</h2>
        <p>Nous vous répondrons à l’adresse ou au numéro que vous avez indiqué.</p>
        <button onClick={() => setState('idle')}>Écrire un autre message</button>
      </section>
    )
  }

  return (
    <form className="panel" onSubmit={submit}>
      {error && <p role="alert" className="notice bad">{error}</p>}
      <label>Votre nom<input name="name" required maxLength={80} autoComplete="name" /></label>
      <label>E-mail ou numéro WhatsApp<input name="contact" required maxLength={120} /></label>
      <label>Adresse MAC (facultatif)<input name="mac" className="mono" maxLength={17} placeholder="00:1A:79:00:00:00" autoComplete="off" /></label>
      <label>Message<textarea name="message" required maxLength={2000} rows={6} /></label>
      <input name="site" className="trap" tabIndex={-1} autoComplete="off" aria-hidden="true" />
      <button className="primary" disabled={state === 'busy'}>{state === 'busy' ? 'Envoi…' : 'Envoyer le message'}</button>
    </form>
  )
}
