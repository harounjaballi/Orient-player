'use client'

import { useEffect } from 'react'

/** Le QR code de l'application ouvre l'accueil avec la MAC et la clé après le # : on les transmet à la page Playlist. */
export default function QrRedirect() {
  useEffect(() => {
    if (window.location.hash.startsWith('#mac=')) window.location.replace(`/playlist${window.location.hash}`)
  }, [])
  return null
}
