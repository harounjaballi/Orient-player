import { type Channel, type Program } from './catalog.ts'
import type { Body } from './cinema.ts'
import { t } from './i18n.ts'
import type { Key } from './keys.ts'
import { isLocked } from './options.ts'
import { el, empty, List } from './ui.ts'

const SLOT = 30 * 60_000, STEP = 2 * SLOT, WINDOW = 5 * SLOT, LENGTH = 24 * 3_600_000
const ROWS = 7
type Cell = { start: number; end: number; program: Program | null }
type Group = { name: string; count: number }

/** Cases qui remplissent exactement la durée demandée ; les programmes qui se chevauchent sont mis bout à bout. */
export function cellsBetween(programs: Program[], from: number, to: number): Cell[] {
  const cells: Cell[] = []
  let filled = from
  for (const program of programs.slice().sort((a, b) => a.start - b.start)) {
    if (program.end <= filled || program.start >= to || program.end <= program.start) continue
    if (program.start > filled) cells.push({ start: filled, end: program.start, program: null })
    cells.push({ start: cells.length ? Math.max(program.start, filled) : program.start, end: program.end, program })
    filled = program.end
  }
  if (filled < to) cells.push({ start: filled, end: to, program: null })
  return cells
}

interface GuideHost {
  groups(): Group[]
  drawGroup(row: HTMLElement, group: Group, chosen: string): void
  channelsOf(name: string): Channel[]
  group: { get(): string; set(name: string): void }
  playing(): Channel | null
  logo(channel: Channel): HTMLElement
  programs(channel: Channel): Promise<Program[]>
  open(channel: Channel): void
  hour(time: number): string
}

/** Une ligne par chaîne, les heures de gauche à droite. */
export function guideBody(host: GuideHost): Body {
  const slotOf = (time: number) => time - (time % SLOT)
  let channels: Channel[] = []
  let row = 0, top = 0, time = Date.now(), from = slotOf(time)
  let zone: 'groups' | 'grid' = 'grid', focused = false
  let timer = 0
  const known: { [key: string]: Program[] } = {}
  const asked: { [key: string]: 1 } = {}
  const details = el('div', 'panel guide-details'), hours = el('div', 'guide-hours'), lines = el('div', 'guide-lines')
  const grid = el('div', 'panel guide-grid', hours, lines)
  const groups: List<Group> = new List<Group>(10, 0.83, 'category', (line, group) => host.drawGroup(line, group, host.group.get()), () => pickGroup(), () => focus('groups'), true)

  const programsOf = (channel: Channel) => (isLocked(channel) ? [] : known[channel.key] || [])
  const cellAt = (channel: Channel) => { const cells = cellsBetween(programsOf(channel), from, from + WINDOW); return cells.filter((cell) => time < cell.end)[0] || cells[cells.length - 1] }

  function fill() {
    channels = host.channelsOf(host.group.get())
    const playing = host.playing()
    row = Math.max(0, playing ? channels.map((channel) => channel.key).indexOf(playing.key) : 0)
    top = Math.max(0, Math.min(row - 2, channels.length - ROWS))
    if (!channels.length) zone = 'groups'
  }
  function pickGroup() { host.group.set(groups.item!.name); zone = 'grid'; fill(); groups.render(); focus(zone) }
  function focus(next: 'groups' | 'grid' | null) {
    if (next) zone = next
    focused = next === 'grid'
    groups.setFocused(next === 'groups')
    render()
  }
  function load() {
    clearTimeout(timer)
    // Un défilement rapide ne demande rien.
    timer = window.setTimeout(() => {
      for (const channel of channels.slice(top, top + ROWS)) {
        if (asked[channel.key] || isLocked(channel)) continue
        asked[channel.key] = 1
        host.programs(channel).then((programs) => { known[channel.key] = programs; render() }, () => { known[channel.key] = []; render() })
      }
    }, 250)
  }
  function render() {
    const now = Date.now()
    const first = slotOf(now)
    if (from < first) { from = first; time = Math.max(time, now) }
    empty(details); empty(hours); empty(lines)
    const channel = channels[row]
    if (!channel) { details.appendChild(el('div', 'soft', t('Aucune chaîne ici'))); return }
    const cell = cellAt(channel), program = cell.program
    const isNow = !!program && program.start <= now && now < program.end
    details.appendChild(host.logo(channel))
    details.appendChild(el('div', 'guide-text', el('div', 'guide-title one-line', program ? program.title : channel.name),
      el('div', 'soft one-line', program ? `${channel.name}  •  ${host.hour(program.start)} - ${host.hour(program.end)}${isNow ? '  •  ' + t('en cours') : ''}` : t('Chaîne %1', String(channel.num))),
      el('div', 'guide-plot', isLocked(channel) ? t('Verrouillée') : program ? program.text : known[channel.key] ? t('Aucun programme annoncé par votre fournisseur pour ces heures.') : t('Chargement du guide…'))))
    hours.appendChild(el('div', 'guide-day', new Date(from).getDate() === new Date(now).getDate() ? t('Aujourd’hui') : t('Demain')))
    for (let slot = 0; slot < 5; slot++) hours.appendChild(el('div', 'guide-hour', host.hour(from + slot * SLOT)))
    channels.slice(top, top + ROWS).forEach((item, slot) => {
      const at = top + slot
      const cells = el('div', 'guide-cells')
      for (const part of cellsBetween(programsOf(item), from, from + WINDOW)) {
        const start = Math.max(part.start, from), end = Math.min(part.end, from + WINDOW)
        const chosen = at === row && time >= start && time < end
        const current = !!part.program && part.program.start <= now && now < part.program.end
        const box = el('div', `guide-cell${part.program ? '' : ' none'}${current ? ' now' : ''}${chosen ? ' chosen' : ''}${chosen && focused ? ' focused' : ''}`,
          el('div', 'one-line', part.program ? part.program.title : isLocked(item) ? t('Verrouillée') : known[item.key] ? t('Pas d’information') : t('Chargement du guide…')))
        box.style.left = (100 * (start - from)) / WINDOW + '%'
        box.style.width = (100 * (end - start)) / WINDOW + '%'
        box.addEventListener('click', () => { if (chosen) return host.open(item); row = at; time = start; focus('grid') })
        cells.appendChild(box)
      }
      const x = (100 * (now - from)) / WINDOW
      if (x >= 0 && x <= 100) { const line = el('div', 'guide-now'); line.style.left = x + '%'; cells.appendChild(line) }
      const name = el('div', 'guide-name' + (at === row ? ' strong' : ''), el('div', 'number', String(item.num)), host.logo(item), el('div', 'name one-line', item.name))
      name.addEventListener('click', () => { if (at === row) return host.open(item); row = at; focus('grid') })
      lines.appendChild(el('div', 'guide-row', name, cells))
    })
    load()
  }
  function moveRow(by: number) {
    row = Math.max(0, Math.min(row + by, channels.length - 1))
    if (row < top) top = row
    if (row >= top + ROWS) top = row - ROWS + 1
  }
  function right() {
    const last = slotOf(Date.now()) + LENGTH, next = cellAt(channels[row]).end
    if (next >= last) return
    while (next >= from + WINDOW - SLOT / 2 && from < last - WINDOW) from += STEP
    from = Math.min(from, last - WINDOW)
    time = next
  }
  /** Faux au début du guide : la sélection passe aux bouquets. */
  function left(): boolean {
    const first = slotOf(Date.now()), start = cellAt(channels[row]).start
    if (start <= first) { if (from <= first) return false; from = first; time = first; return true }
    while (start <= from) from -= STEP
    from = Math.max(from, first)
    time = start - 1
    time = Math.max(cellAt(channels[row]).start, from)
    return true
  }
  function shift(by: number) {
    const first = slotOf(Date.now())
    from = Math.max(first, Math.min(from + by, first + LENGTH - WINDOW))
    time = Math.max(from, Math.min(time, from + WINDOW - 1))
  }
  const ticker = setInterval(render, 30_000)
  return {
    element: el('div', 'columns', el('div', 'panel side-list', groups.element), el('div', 'guide', details, grid)),
    onKey(key: Key) {
      if (zone === 'groups') {
        if (key === 'up') return groups.move(-1)
        if (key === 'down') groups.move(1)
        else if (key === 'chup' || key === 'chdown') groups.move(key === 'chup' ? -8 : 8)
        else if (key === 'ok') pickGroup()
        else if (key === 'right') { if (channels.length) focus('grid') }
        else return false
        return true
      }
      if (key === 'up') { if (row === 0) return false; moveRow(-1) }
      else if (key === 'down') moveRow(1)
      else if (key === 'chup' || key === 'chdown') moveRow(key === 'chup' ? -ROWS : ROWS)
      else if (key === 'right') right()
      else if (key === 'left') { if (!left()) { focus('groups'); return true } }
      else if (key === 'rewind' || key === 'forward') shift(key === 'forward' ? STEP : -STEP)
      else if (key === 'playpause' || key === 'play') { from = slotOf(Date.now()); time = Date.now() }
      else if (key === 'ok') { host.open(channels[row]); return true }
      else return false
      render()
      return true
    },
    focus: (on) => focus(on ? zone : null),
    onShow() { const all = host.groups(); groups.setItems(all, Math.max(0, all.map((group) => group.name).indexOf(host.group.get()))); fill(); render() },
    onLeave() { clearInterval(ticker); clearTimeout(timer) }
  }
}
export const guideHints = [
  { text: 'OK', label: 'Regarder la chaîne', key: 'ok' as Key }, { icon: 'undo' as const, label: 'Retour', key: 'back' as Key },
  { icon: 'keyboard_arrow_left' as const, label: 'Plus tôt', key: 'rewind' as Key }, { icon: 'schedule' as const, label: 'Maintenant', key: 'playpause' as Key }, { icon: 'keyboard_arrow_right' as const, label: 'Plus tard', key: 'forward' as Key }
]
