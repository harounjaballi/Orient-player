'use client'

import { useEffect, useState } from 'react'

const SCREENS = [
  { id: 'live', name: 'TV en direct', text: 'Les catégories à gauche, les chaînes au centre, l’image et le programme à droite.' },
  { id: 'films', name: 'Films', text: 'Les affiches par genre, et la fiche du film choisi à côté.' },
  { id: 'series', name: 'Séries', text: 'Choisissez la saison, puis lancez l’épisode.' },
  { id: 'radios', name: 'Radios', text: 'Des radios classées par pays.' },
  { id: 'favoris', name: 'Favoris', text: 'Chaînes, films et séries marqués d’une étoile, réunis au même endroit.' },
]

export default function Demo() {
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
  }, [playing, index])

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
              alt={i === index ? `Capture de l’écran ${name} d’Orient Player` : ''} />
          ))}
        </div>
        <div className="stand" aria-hidden="true" />
        <p className="caption" aria-live={playing ? 'off' : 'polite'}><strong>{screen.name}</strong> {screen.text}</p>
      </div>

      <div className="remote" role="group" aria-label="Télécommande de la démonstration">
        <button className="play" onClick={() => { if (!playing) setIndex(0); setPlaying(!playing) }}>
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d={playing ? 'M7 5h4v14H7zM13 5h4v14h-4z' : 'M8 5v14l11-7z'} /></svg>
          {playing ? 'Arrêter' : 'Voir la démo'}
        </button>
        <div className="keys">
          {SCREENS.map(({ id, name }, i) => <button key={id} aria-pressed={i === index} onClick={() => choose(i)}>{name}</button>)}
        </div>
        <div className="rocker">
          <button aria-label="Écran précédent" onClick={() => choose(index - 1)}><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M15 6l-6 6 6 6" /></svg></button>
          <button aria-label="Écran suivant" onClick={() => choose(index + 1)}><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 6l6 6-6 6" /></svg></button>
        </div>
      </div>
      <p className="fiction">Vrais écrans de l’application. Les chaînes, les affiches et l’image du match sont inventées pour la démonstration.</p>
    </div>
  )
}
