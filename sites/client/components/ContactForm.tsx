'use client'

import { FormEvent, useState } from 'react'
import { errorText, sendMessage } from './api'
import { Lang, translate } from './lang'
import { formatMac } from './mac'

export default function ContactForm({ lang }: { lang: Lang }) {
  const t = translate(lang)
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
      await sendMessage(value('name'), value('contact'), value('mac'), value('message'))
      setState('sent')
    } catch (failure) {
      setError(errorText(failure, lang))
      setState('idle')
    }
  }

  if (state === 'sent') {
    return (
      <section className="panel" role="status">
        <h2>{t('Message envoyé', 'Message sent')}</h2>
        <p>{t('Nous vous répondrons à l’adresse ou au numéro que vous avez indiqué.', 'We will reply to the address or number you gave.')}</p>
        <button onClick={() => setState('idle')}>{t('Écrire un autre message', 'Write another message')}</button>
      </section>
    )
  }

  return (
    <form className="panel" onSubmit={submit}>
      {error && <p role="alert" className="notice bad">{error}</p>}
      <label>{t('Votre nom', 'Your name')}<input name="name" required maxLength={80} autoComplete="name" /></label>
      <label>{t('E-mail ou numéro WhatsApp', 'Email or WhatsApp number')}<input name="contact" required maxLength={120} /></label>
      <label>{t('Adresse MAC (facultatif)', 'MAC address (optional)')}<input name="mac" className="mono" onChange={(event) => { event.target.value = formatMac(event.target.value) }} placeholder="00:1A:79:00:00:00" autoComplete="off" /></label>
      <label>Message<textarea name="message" required maxLength={2000} rows={6} /></label>
      <input name="site" className="trap" tabIndex={-1} autoComplete="off" aria-hidden="true" />
      <button className="primary" disabled={state === 'busy'}>{state === 'busy' ? t('Envoi…', 'Sending…') : t('Envoyer le message', 'Send message')}</button>
    </form>
  )
}
