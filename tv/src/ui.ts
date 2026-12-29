type Child = Node | string | null
/** Crée un élément. Les textes venus d'une playlist passent toujours par textContent, jamais par du HTML. */
export function el(tag: string, className = '', ...children: Child[]): HTMLElement {
  const element = document.createElement(tag)
  if (className) element.className = className
  for (const child of children) if (child !== null) element.appendChild(typeof child === 'string' ? document.createTextNode(child) : child)
  return element
}

export function setText(element: Element, text: string) { if (element.textContent !== text) element.textContent = text }

export function empty(element: Element) { while (element.firstChild) element.removeChild(element.firstChild) }

/**
 * Liste qui ne crée que les lignes visibles : une télé ne supporte pas 20 000 éléments dans la page.
 * La sélection s'arrête aux deux bouts.
 */
export class List<T> {
  readonly element = el('div', 'list')
  private readonly rows: HTMLElement[] = []
  private readonly bar = el('div', 'list-bar')
  private top = 0
  items: T[] = []
  index = 0
  focused = false

  constructor(
    private readonly shown: number, private readonly rowRem: number, private readonly className: string,
    private readonly draw: (row: HTMLElement, item: T, index: number) => void,
    private readonly onPick: (item: T) => void, private readonly onHover: () => void,
    /** La première et la dernière ligne restent toujours visibles (« Toutes » et « Favoris »). */
    private readonly hasFixedEnds = false
  ) {
    this.element.style.height = shown * rowRem + 'rem'
    this.element.appendChild(this.bar)
    // Télécommande à pointeur de LG, ou souris.
    this.element.addEventListener('wheel', (event) => { event.preventDefault(); this.scroll((event as WheelEvent).deltaY > 0 ? 3 : -3) })
  }

  get item(): T | undefined { return this.items[this.index] }

  setItems(items: T[], index = 0) {
    this.items = items
    this.index = Math.max(0, Math.min(index, items.length - 1))
    this.top = this.clampTop(this.index - Math.floor(this.shown / 2))
    this.render()
  }

  /** Faux quand la sélection est déjà au bout. */
  move(by: number): boolean {
    const next = Math.max(0, Math.min(this.index + by, this.items.length - 1))
    if (next === this.index) return false
    this.index = next
    const edge = this.hasFixedEnds ? 1 : 0
    if (next < this.top + edge) this.top = this.clampTop(next - edge)
    if (next >= this.top + this.shown - edge) this.top = this.clampTop(next - this.shown + 1 + edge)
    this.render()
    return true
  }

  setFocused(focused: boolean) { this.focused = focused; this.render() }

  private scroll(by: number) {
    const top = this.clampTop(this.top + by)
    if (top === this.top) return
    this.top = top
    this.index = Math.max(top, Math.min(this.index, top + this.shown - 1))
    this.render()
  }

  private clampTop(top: number) { return Math.max(0, Math.min(top, this.items.length - this.shown)) }

  private indexAt(slot: number) {
    if (!this.hasFixedEnds || slot === 0) return slot === 0 && this.hasFixedEnds ? 0 : this.top + slot
    const last = this.items.length - 1
    return slot === this.shown - 1 ? last : this.top + slot < last ? this.top + slot : -1
  }

  render() {
    for (let slot = 0; slot < this.shown; slot++) {
      const index = this.indexAt(slot)
      const item = this.items[index]
      let row = this.rows[slot]
      if (item === undefined) { if (row) row.style.display = 'none'; continue }
      if (!row) {
        row = el('div')
        row.style.top = slot * this.rowRem + 'rem'
        row.style.height = this.rowRem + 'rem'
        row.addEventListener('click', () => {
          this.index = this.indexAt(slot)
          this.onHover()
          this.render()
          const picked = this.item
          if (picked !== undefined) this.onPick(picked)
        })
        this.rows[slot] = row
        this.element.appendChild(row)
      }
      row.style.display = ''
      row.className = `row ${this.className}${this.focused && index === this.index ? ' focused' : ''}`
      this.draw(row, item, index)
    }
    const total = this.items.length
    this.bar.style.display = total > this.shown ? '' : 'none'
    const height = Math.max((100 * this.shown) / total, 5)
    this.bar.style.height = height + '%'
    this.bar.style.top = ((100 - height) * this.top) / Math.max(1, total - this.shown) + '%'
  }
}

/** Rangée ou colonne de boutons. */
export class Buttons {
  readonly element: HTMLElement
  private readonly buttons: HTMLElement[]
  index = 0
  constructor(labels: (string | HTMLElement)[], private readonly onPick: (index: number) => void, className = '') {
    this.buttons = labels.map((label, index) => {
      const button = el('div', 'button', label)
      button.addEventListener('click', () => { this.index = index; this.render(true); onPick(index) })
      return button
    })
    this.element = el('div', 'buttons ' + className, ...this.buttons)
  }
  move(by: number) { this.index = Math.max(0, Math.min(this.index + by, this.buttons.length - 1)); this.render(true) }
  press() { this.onPick(this.index) }
  render(focused: boolean) { this.buttons.forEach((button, index) => { button.className = 'button' + (focused && index === this.index ? ' focused' : '') }) }
}

/** Grille d'affiches : comme la liste, elle ne crée que les cases visibles. Les affiches attendent que le défilement ralentisse. */
export class Grid<T> {
  readonly element = el('div', 'grid')
  private readonly cells: HTMLElement[] = []
  private readonly bar = el('div', 'list-bar')
  private top = 0
  items: T[] = []
  index = 0
  focused = false
  constructor(
    private readonly columns: number, private readonly rows: number, private readonly width: number, private readonly height: number,
    private readonly keyOf: (item: T) => string, private readonly draw: (cell: HTMLElement, item: T) => void,
    private readonly onPick: (item: T) => void, private readonly onHover: () => void
  ) {
    this.element.style.width = columns * width + 0.1 + 'rem'
    this.element.style.height = rows * height + 'rem'
    this.element.appendChild(this.bar)
    this.element.addEventListener('wheel', (event) => {
      event.preventDefault()
      const top = this.clampTop(this.top + ((event as WheelEvent).deltaY > 0 ? 1 : -1))
      if (top === this.top) return
      this.top = top
      const row = Math.max(top, Math.min(Math.floor(this.index / this.columns), top + this.rows - 1))
      this.index = Math.min(row * this.columns + (this.index % this.columns), this.items.length - 1)
      this.render()
    })
  }
  get item(): T | undefined { return this.items[this.index] }
  private clampTop(top: number) { return Math.max(0, Math.min(top, Math.ceil(this.items.length / this.columns) - this.rows)) }
  setItems(items: T[], index = 0) {
    this.items = items
    this.index = Math.max(0, Math.min(index, items.length - 1))
    this.top = this.clampTop(Math.floor(this.index / this.columns))
    this.refresh()
  }
  setFocused(focused: boolean) { this.focused = focused; this.render() }
  /** Redessine aussi les cases déjà remplies, après un changement de favori. */
  refresh() { this.cells.forEach((cell) => cell.removeAttribute('data-key')); this.render() }
  move(across: number, down: number): boolean {
    const column = this.index % this.columns
    if (across && (column + across < 0 || column + across >= this.columns || this.index + across >= this.items.length)) return false
    let next = this.index + across + down * this.columns
    const lastRow = Math.floor((this.items.length - 1) / this.columns)
    if (next >= this.items.length && Math.floor(this.index / this.columns) < lastRow) next = this.items.length - 1
    if (next < 0 && this.index >= this.columns) next = column
    if (next < 0 || next >= this.items.length) return false
    this.index = next
    const row = Math.floor(next / this.columns)
    if (row < this.top) this.top = row
    if (row >= this.top + this.rows) this.top = row - this.rows + 1
    this.render()
    return true
  }
  render() {
    for (let slot = 0; slot < this.columns * this.rows; slot++) {
      const index = this.top * this.columns + slot
      const item = this.items[index]
      let cell = this.cells[slot]
      if (item === undefined) { if (cell) { cell.style.display = 'none'; cell.removeAttribute('data-key') } continue }
      if (!cell) {
        cell = el('div')
        cell.style.left = (slot % this.columns) * this.width + 'rem'
        cell.style.top = Math.floor(slot / this.columns) * this.height + 'rem'
        cell.style.width = this.width + 'rem'
        cell.style.height = this.height + 'rem'
        cell.addEventListener('click', () => {
          const picked = this.items[this.top * this.columns + slot]
          if (picked === undefined) return
          this.index = this.top * this.columns + slot
          this.onHover()
          this.onPick(picked)
        })
        this.cells[slot] = cell
        this.element.appendChild(cell)
      }
      cell.style.display = ''
      cell.className = 'cell' + (this.focused && index === this.index ? ' focused' : '')
      const key = this.keyOf(item)
      if (cell.getAttribute('data-key') !== key) { cell.setAttribute('data-key', key); empty(cell); this.draw(cell, item) }
    }
    const total = Math.ceil(this.items.length / this.columns)
    this.bar.style.display = total > this.rows ? '' : 'none'
    const height = Math.max((100 * this.rows) / total, 5)
    this.bar.style.height = height + '%'
    this.bar.style.top = ((100 - height) * this.top) / Math.max(1, total - this.rows) + '%'
  }
}

/** Rangée qui glisse vers la gauche, pour quelques dizaines d'éléments. */
export class Rail<T> {
  readonly element = el('div', 'rail')
  private readonly track = el('div', 'track')
  private cells: HTMLElement[] = []
  items: T[] = []
  index = 0
  constructor(private readonly shown: number, private readonly width: number, private readonly draw: (cell: HTMLElement, item: T) => void, private readonly onPick: (item: T) => void) { this.element.appendChild(this.track) }
  setItems(items: T[]) {
    this.items = items
    this.index = Math.max(0, Math.min(this.index, items.length - 1))
    empty(this.track)
    this.cells = items.map((item, index) => {
      const cell = el('div', 'cell')
      cell.style.width = this.width + 'rem'
      this.draw(cell, item)
      cell.addEventListener('click', () => { this.index = index; this.onPick(item) })
      this.track.appendChild(cell)
      return cell
    })
  }
  move(by: number) { this.index = Math.max(0, Math.min(this.index + by, this.items.length - 1)); this.render(true) }
  press() { const item = this.items[this.index]; if (item !== undefined) this.onPick(item) }
  render(focused: boolean) {
    const first = Math.max(0, Math.min(this.index - this.shown + 2, this.items.length - this.shown))
    this.track.style.transform = `translateX(${-first * this.width}rem)`
    this.cells.forEach((cell, index) => { cell.className = 'cell' + (focused && index === this.index ? ' focused' : '') })
  }
}

/** Image qui n'apparaît qu'une fois chargée ; le texte dessous reste visible si elle manque. */
export function picture(url: string, className: string, fallback: string): HTMLElement {
  const box = el('div', className, el('div', 'fallback', fallback))
  if (/^https?:\/\//i.test(url)) {
    const image = el('img') as HTMLImageElement
    image.onload = () => { box.className = className + ' loaded' }
    image.onerror = () => image.remove()
    box.appendChild(image)
    setTimeout(() => { if (box.parentNode && box.parentNode.parentNode) image.src = url }, 150)
  }
  return box
}
