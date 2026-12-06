import { useState, type FormEvent } from 'react'
import { setOrderHours, type ServiceWindow, type Vendor } from './api'

interface Props {
  token: string
  vendor: Vendor
  onSaved: (vendor: Vendor) => void
}

interface Row {
  service: ServiceWindow
  on: boolean
  opensAt: string
  closesAt: string
}

const hm = (t: string) => t.slice(0, 5)

/** The ordering window chosen inside each service window, if any. */
function rows(vendor: Vendor): Row[] {
  const chosen = vendor.orderWindows ?? vendor.windows
  return vendor.windows.map((s) => {
    const w = chosen.find((o) => hm(o.opensAt) >= hm(s.opensAt) && hm(o.closesAt) <= hm(s.closesAt))
    return { service: s, on: !!w, opensAt: hm((w ?? s).opensAt), closesAt: hm((w ?? s).closesAt) }
  })
}

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/** SCRUM-33 (US2.3): the staff choose when they take orders, within each service period. */
export default function OrderHoursForm({ token, vendor, onSaved }: Props) {
  const [list, setList] = useState<Row[]>(() => rows(vendor))
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [saved, setSaved] = useState(false)

  function change(i: number, patch: Partial<Row>) {
    setSaved(false)
    setList((l) => l.map((r, j) => (j === i ? { ...r, ...patch } : r)))
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    setSaved(false)
    try {
      const windows = list.filter((r) => r.on).map((r) => ({ opensAt: r.opensAt, closesAt: r.closesAt }))
      const v = await setOrderHours(token, vendor.id, windows)
      setList(rows(v))
      setSaved(true)
      onSaved(v)
    } catch (err) {
      setError(message(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="order-hours" onSubmit={submit}>
      <fieldset aria-label="Horário de encomendas">
        <legend>Horário de encomendas</legend>
        <p className="muted">Hora de entrega dos pedidos que aceitas, dentro do horário de funcionamento.</p>
        {list.map((r, i) => {
          const period = `${hm(r.service.opensAt)}–${hm(r.service.closesAt)}`
          return (
            <div key={period} className="order-hours-row">
              <label className="check">
                <input type="checkbox" checked={r.on} onChange={(e) => change(i, { on: e.target.checked })} />
                Aceitar encomendas entre {hm(r.service.opensAt)} e {hm(r.service.closesAt)}
              </label>
              <label>
                Desde
                <input
                  type="time"
                  aria-label={`Desde (${period})`}
                  min={hm(r.service.opensAt)}
                  max={hm(r.service.closesAt)}
                  value={r.opensAt}
                  disabled={!r.on}
                  required
                  onChange={(e) => change(i, { opensAt: e.target.value })}
                />
              </label>
              <label>
                Até
                <input
                  type="time"
                  aria-label={`Até (${period})`}
                  min={hm(r.service.opensAt)}
                  max={hm(r.service.closesAt)}
                  value={r.closesAt}
                  disabled={!r.on}
                  required
                  onChange={(e) => change(i, { closesAt: e.target.value })}
                />
              </label>
            </div>
          )
        })}
        <button type="submit" disabled={busy}>
          Guardar horário
        </button>
        {saved && (
          <p role="status" className="ok">
            Horário de encomendas guardado.
          </p>
        )}
        {error && (
          <p role="alert" className="error">
            {error}
          </p>
        )}
      </fieldset>
    </form>
  )
}
