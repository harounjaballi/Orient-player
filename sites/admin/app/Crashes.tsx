'use client'

import { useCallback, useEffect, useMemo, useState } from 'react'
import { Act, dateTime, supabase } from './shared'

type Crash = {
  id: number; mac: string; client_name: string; model: string; kind: 'CRASH' | 'NATIVE' | 'ANR'
  version: string; android: string; trace: string; happened_at: string
}
const KINDS = { CRASH: 'Plantage', NATIVE: 'Plantage du lecteur ou du système', ANR: 'Application bloquée' }

/** Deux rapports parlent du même problème quand l'erreur et l'endroit du code sont les mêmes. */
function signature(crash: Crash) {
  const lines = crash.trace.split('\n').map((line) => line.trim())
  const cause = [...lines].reverse().find((line) => line.startsWith('Caused by: ')) ?? lines[0]
  const place = lines.find((line) => line.startsWith('at com.example.')) ?? ''
  const error = cause.replace('Caused by: ', '')
  return { error, place: place.replace(/^at com\.example\./, ''), key: `${crash.kind}|${error.replace(/\d+/g, '#')}|${place.replace(/:\d+\)/, ')')}` }
}

export default function Crashes({ busy, act }: { busy: boolean; act: Act }) {
  const [crashes, setCrashes] = useState<Crash[] | null>(null)
  const load = useCallback(async () => {
    const { data } = await supabase.rpc('admin_crashes')
    setCrashes(data ?? [])
  }, [])
  useEffect(() => { load() }, [load])

  const groups = useMemo(() => {
    const found = new Map<string, { error: string; place: string; items: Crash[] }>()
    for (const crash of crashes ?? []) {
      const { key, error, place } = signature(crash)
      const group = found.get(key)
      if (group) group.items.push(crash)
      else found.set(key, { error, place, items: [crash] })
    }
    return [...found].sort(([, a], [, b]) => b.items.length - a.items.length)
  }, [crashes])

  if (!crashes) return <p className="muted">Chargement…</p>
  if (crashes.length === 0) return <p className="muted">Aucun plantage signalé. Les rapports arrivent ici quand le client rouvre l’application.</p>
  return <>
    <p className="muted">Les problèmes les plus fréquents d’abord. Les clients ne voient rien, et les rapports de plus de 60 jours sont effacés.</p>
    {groups.map(([key, { error, place, items }]) => {
      const last = items[0]
      const devices = new Set(items.map((item) => item.mac)).size
      return <section className="panel" key={key}>
        <div className="row between">
          <h3 style={{ overflowWrap: 'anywhere' }}>{KINDS[last.kind]}, {items.length} fois</h3>
          <div className="row">
            <button onClick={() => navigator.clipboard.writeText(`${KINDS[last.kind]}, version ${last.version}, ${last.android}, ${last.model}\n${last.trace}`)}>Copier</button>
            <button className="danger" disabled={busy} onClick={async () => {
              await act(() => supabase.rpc('admin_delete_crashes', { p_ids: items.map((item) => item.id) }), 'Rapports supprimés.')
              load()
            }}>Supprimer</button>
          </div>
        </div>
        <p style={{ margin: 0, overflowWrap: 'anywhere' }}><strong>{error}</strong>{place && <><br /><span className="mono small">{place}</span></>}</p>
        <p className="muted small" style={{ margin: 0 }}>
          {devices} appareil{devices > 1 ? 's' : ''}, versions {[...new Set(items.map((item) => item.version))].join(', ')}, dernier le {dateTime(last.happened_at)}
        </p>
        <details>
          <summary>Voir le détail</summary>
          <ul className="small">{items.slice(0, 20).map((item) => <li key={item.id}>
            {dateTime(item.happened_at)}, {item.client_name || item.mac}, {item.model}, {item.android}, version {item.version}
          </li>)}</ul>
          <pre className="small" style={{ whiteSpace: 'pre', overflowX: 'auto', margin: 0 }}>{last.trace}</pre>
        </details>
      </section>
    })}
  </>
}
