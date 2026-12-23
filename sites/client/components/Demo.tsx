'use client'

import { useEffect, useState } from 'react'
import { Lang, translate } from './lang'

const SCREENS_FR = [
  { id: 'live', name: 'TV en direct', text: 'Les catégories à gauche, les chaînes au centre, l’image et le programme à droite.' },
  { id: 'films', name: 'Films', text: 'Les affiches par genre, et la fiche du film choisi à côté.' },
  { id: 'series', name: 'Séries', text: 'Choisissez la saison, puis lancez l’épisode.' },
  { id: 'radios', name: 'Radios', text: 'Des radios classées par pays.' },
  { id: 'favoris', name: 'Favoris', text: 'Chaînes, films et séries marqués d’une étoile, réunis au même endroit.' },
]

const SCREENS_EN = [
  { id: 'live', name: 'Live TV', text: 'Categories on the left, channels in the middle, picture and programme on the right.' },
  { id: 'films', name: 'Movies', text: 'Posters by genre, with the details of the selected movie beside them.' },
  { id: 'series', name: 'Series', text: 'Choose a season, then start an episode.' },
  { id: 'radios', name: 'Radio', text: 'Radio stations sorted by country.' },
  { id: 'favoris', name: 'Favourites', text: 'Channels, movies and series you have starred, all in one place.' },
]

export default function Demo({ lang }: { lang: Lang }) {
  const t = translate(lang)
  const SCREENS = lang === 'en' ? SCREENS_EN : SCREENS_FR
  const [index, setIndex] = useState(0)
  const [playing, setPlaying] = useState(false)
  const screen = SCREENS[index]

  useEffect(() => {
    if (!playing) return
    const timer = setTimeout(() => {
      if (index === SCREENS.length - 1) setPlaying(false)
      else setIndex(index + 1)
    }, 3500)
    return () => clearTimeout(timer)
  }, [playing, index, SCREENS.length])

  function choose(next: number) {
    setPlaying(false)
    setIndex((next + SCREENS.length) % SCREENS.length)
  }

  return (
    <div className="demo wrap">
      <div className="set">
        <div className="light" aria-hidden="true">
          {SCREENS.map(({ id }, i) => <img key={id} src={`/captures/${id}.webp`} alt="" className={i === index ? 'on' : ''} />)}
        </div>
        <div className="tv">
          {SCREENS.map(({ id, name }, i) => (
            <img key={id} src={`/captures/${id}.webp`} width={1920} height={1080} className={i === index ? 'on' : ''}
              alt={i === index ? `${t('Capture d’écran d’Orient Player :', 'Orient Player screenshot:')} ${name}` : ''} />
          ))}
        </div>
        <div className="stand" aria-hidden="true" />
        <p className="caption" aria-live={playing ? 'off' : 'polite'}><strong>{screen.name}</strong> {screen.text}</p>
      </div>

      <div className="remote" role="group" aria-label={t('Télécommande de la démonstration', 'Demo remote control')}>
        <button className="play" onClick={() => { if (!playing) setIndex(0); setPlaying(!playing) }}>
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d={playing ? 'M7 5h4v14H7zM13 5h4v14h-4z' : 'M8 5v14l11-7z'} /></svg>
          {playing ? t('Arrêter', 'Stop') : t('Voir la démo', 'Play demo')}
        </button>
        <div className="keys">
          {SCREENS.map(({ id, name }, i) => <button key={id} aria-pressed={i === index} onClick={() => choose(i)}>{name}</button>)}
        </div>
        <div className="rocker">
          <button aria-label={t('Écran précédent', 'Previous screen')} onClick={() => choose(index - 1)}><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M15 6l-6 6 6 6" /></svg></button>
          <button aria-label={t('Écran suivant', 'Next screen')} onClick={() => choose(index + 1)}><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 6l6 6-6 6" /></svg></button>
        </div>
      </div>
      <p className="fiction">{t('Vrais écrans de l’application. Les chaînes, les affiches et l’image du match sont inventées pour la démonstration et ne sont pas fournies.',
        'Real app screens, shown in French. The channels, posters and match picture were made up for the demo and are not provided.')}</p>
    </div>
  )
}
