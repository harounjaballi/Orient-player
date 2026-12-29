/** Petites données gardées sur la télé. Le stockage peut manquer ou être plein : l'application continue sans lui. */
export function read<T>(name: string, fallback: T): T {
  try {
    const text = localStorage.getItem('orient_' + name)
    return text === null ? fallback : (JSON.parse(text) as T)
  } catch {
    return fallback
  }
}

export function write(name: string, value: unknown) {
  try { localStorage.setItem('orient_' + name, JSON.stringify(value)) } catch { /* rien à faire */ }
}
