import type { Key } from './keys.ts'
import { t } from './i18n.ts'
import type { Track } from './player.ts'
import { el, empty, List } from './ui.ts'

/** Minuterie : arrête la lecture à l'heure choisie. */
const DELAYS = [0, 30, 60, 90, 120]
let sleepAt = 0
let sleepChoice = 0
export const nextSleep = () => { sleepChoice = (sleepChoice + 1) % DELAYS.length; sleepAt = DELAYS[sleepChoice] ? Date.now() + DELAYS[sleepChoice] * 60_000 : 0 }
export const sleepLabel = () => (sleepAt ? t('%1 min', String(Math.max(1, Math.ceil((sleepAt - Date.now()) / 60_000)))) : t('Désactivée'))
export function sleepIsOver() { if (!sleepAt || Date.now() < sleepAt) return false; sleepAt = 0; sleepChoice = 0; return true }

type Row = { label: string; value: () => string; pick: () => void; adjust?: (way: number) => void }
interface Source { tracks(): Track[]; choose(kind: 'audio' | 'text', id: number | null): void }

/** Son, sous-titres et minuterie, par-dessus la vidéo. OK passe au choix suivant. */
export class OptionsPanel {
  readonly element: HTMLElement
  private readonly list: List<Row>
  constructor(source: Source, more: Row[]) {
    const of = (kind: 'audio' | 'text') => source.tracks().filter((track) => track.kind === kind)
    const name = (track: Track, all: Track[]) => track.label || t('Piste %1', String(all.indexOf(track) + 1))
    const rows: Row[] = []
    if (of('audio').length > 1) rows.push({
      label: 'Langue du son', value: () => { const all = of('audio'); const on = all.filter((track) => track.on)[0] || all[0]; return name(on, all) },
      pick: () => { const all = of('audio'); const at = all.map((track) => track.on).indexOf(true); source.choose('audio', all[(at + 1) % all.length].id) }
    })
    if (of('text').length) rows.push({
      label: 'Sous-titres', value: () => { const all = of('text'); const on = all.filter((track) => track.on)[0]; return on ? name(on, all) : t('Désactivés') },
      pick: () => { const all = of('text'); const at = all.map((track) => track.on).indexOf(true); source.choose('text', at + 1 < all.length ? all[at + 1].id : null) }
    })
    rows.push({ label: 'Minuterie', value: sleepLabel, pick: nextSleep }, ...more)
    this.list = new List<Row>(Math.min(rows.length, 8), 0.95, 'setting', (row, item) => {
      empty(row)
      row.appendChild(el('div', 'name', t(item.label)))
      row.appendChild(el('div', 'value', item.value()))
    }, (item) => this.pick(item), () => undefined)
    this.list.setItems(rows)
    this.list.setFocused(true)
    this.element = el('div', 'options-panel panel', el('div', 'part-title', t('Options')), this.list.element)
  }
  private pick(item: Row) {
    item.pick()
    this.list.render()
    // Certaines télés changent de piste avec un petit retard.
    setTimeout(() => this.list.render(), 500)
  }
  /** Faux quand la touche doit fermer le panneau. */
  onKey(key: Key): boolean {
    if (key === 'left' || key === 'right') {
      const item = this.list.item
      if (!item || !item.adjust) return false
      item.adjust(key === 'left' ? -1 : 1)
      this.list.render()
      return true
    }
    if (key === 'back') return false
    if (key === 'up') this.list.move(-1)
    else if (key === 'down') this.list.move(1)
    else if (key === 'ok' && this.list.item) this.pick(this.list.item)
    return true
  }
}
