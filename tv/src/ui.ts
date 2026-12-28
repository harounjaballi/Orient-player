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
    private readonly onPick: (item: T) => void, private readonly onHover: () => void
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
    if (next < this.top) this.top = next
    if (next >= this.top + this.shown) this.top = next - this.shown + 1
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

  render() {
    for (let slot = 0; slot < this.shown; slot++) {
      const index = this.top + slot
      const item = this.items[index]
      let row = this.rows[slot]
      if (item === undefined) { if (row) row.style.display = 'none'; continue }
      if (!row) {
        row = el('div')
        row.style.top = slot * this.rowRem + 'rem'
        row.style.height = this.rowRem + 'rem'
        row.addEventListener('click', () => {
          this.index = this.top + slot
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
  constructor(labels: string[], private readonly onPick: (index: number) => void, className = '') {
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
