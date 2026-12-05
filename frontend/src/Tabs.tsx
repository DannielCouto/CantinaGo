import { useId, useRef, type KeyboardEvent, type ReactNode } from 'react'

export interface Tab<Id extends string> {
  id: Id
  label: string
  /** Shown as a badge next to the label when above zero. */
  count?: number
  content: ReactNode
}

interface Props<Id extends string> {
  label: string
  tabs: Tab<Id>[]
  selected: Id
  onSelect: (id: Id) => void
}

/** All the panels stay mounted, so a cart or an offer survives a change of tab. */
export default function Tabs<Id extends string>({ label, tabs, selected, onSelect }: Props<Id>) {
  const base = useId()
  const buttons = useRef<(HTMLButtonElement | null)[]>([])

  function move(e: KeyboardEvent, index: number) {
    const step = { ArrowRight: 1, ArrowLeft: -1 }[e.key]
    if (!step) return
    e.preventDefault()
    const next = (index + step + tabs.length) % tabs.length
    onSelect(tabs[next].id)
    buttons.current[next]?.focus()
  }

  return (
    <>
      <div role="tablist" aria-label={label} className="tabs">
        {tabs.map((t, i) => (
          <button
            key={t.id}
            ref={(el) => {
              buttons.current[i] = el
            }}
            type="button"
            role="tab"
            id={`${base}-tab-${t.id}`}
            aria-controls={`${base}-panel-${t.id}`}
            aria-selected={t.id === selected}
            tabIndex={t.id === selected ? 0 : -1}
            onClick={() => onSelect(t.id)}
            onKeyDown={(e) => move(e, i)}
          >
            {t.label}
            {!!t.count && (
              <>
                {' '}
                <span className="badge">{t.count}</span>
              </>
            )}
          </button>
        ))}
      </div>
      {tabs.map((t) => (
        <div
          key={t.id}
          role="tabpanel"
          id={`${base}-panel-${t.id}`}
          aria-labelledby={`${base}-tab-${t.id}`}
          hidden={t.id !== selected}
        >
          {t.content}
        </div>
      ))}
    </>
  )
}
