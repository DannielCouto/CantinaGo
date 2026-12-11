import { useEffect, useState, type FormEvent } from 'react'
import { fetchOrderRules, updateOrderRules, type OrderRules } from './api'

interface Props {
  token: string
}

/** The rules edited here; the service area has its own panel (ServiceAreaPanel). */
type Field = Exclude<keyof OrderRules, 'serviceRadiusKm' | 'campusLatitude' | 'campusLongitude'>

/** Limits as in the backend's OrderRulesRequest. */
const FIELDS: { key: Field; label: string; min: string; max?: string; step: string }[] = [
  { key: 'campusFee', label: 'Taxa de entrega no campus (€)', min: '0', step: '0.01' },
  { key: 'addressFee', label: 'Taxa de entrega numa morada (€)', min: '0', step: '0.01' },
  { key: 'minLeadMinutes', label: 'Antecedência mínima do pedido (min)', min: '0', step: '1' },
  { key: 'maxOrdersNormalBike', label: 'Pedidos em simultâneo, e-bike normal', min: '1', step: '1' },
  { key: 'maxOrdersCargoBike', label: 'Pedidos em simultâneo, e-bike de carga', min: '1', step: '1' },
  { key: 'acceptSeconds', label: 'Tempo para o estafeta aceitar (s)', min: '1', step: '1' },
  { key: 'kmPerBatteryPercent', label: 'Autonomia (km por % de bateria)', min: '0.01', max: '999.99', step: '0.01' },
  { key: 'rangeMarginPercent', label: 'Margem de autonomia (%)', min: '0', step: '1' },
  { key: 'minCouriersPerHour', label: 'Mínimo de estafetas por hora', min: '0', step: '1' },
]

type Form = Record<Field, string>

function toForm(rules: OrderRules): Form {
  return Object.fromEntries(FIELDS.map((f) => [f.key, String(rules[f.key])])) as Form
}

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/**
 * The service manager sets the delivery rules: fees (BR13), lead time (BR15), orders per e-bike (BR8),
 * time to accept (BR17), range (BR18) and the courier shortage threshold (US5.3).
 */
export default function DeliveryRulesPanel({ token }: Props) {
  const [form, setForm] = useState<Form | null>(null)
  const [busy, setBusy] = useState(false)
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    fetchOrderRules(token)
      .then((rules) => active && setForm(toForm(rules)))
      .catch((err: unknown) => active && setError(message(err)))
    return () => {
      active = false
    }
  }, [token])

  async function save(e: FormEvent) {
    e.preventDefault()
    if (!form) return
    setBusy(true)
    setStatus(null)
    setError(null)
    try {
      // Read again, so a service area saved meanwhile in its own panel is not put back as it was.
      const current = await fetchOrderRules(token)
      const changed = Object.fromEntries(FIELDS.map((f) => [f.key, Number(form[f.key])]))
      const saved = await updateOrderRules(token, { ...current, ...changed })
      setForm(toForm(saved))
      setStatus('Regras dos pedidos guardadas. Aplicam-se aos pedidos novos.')
    } catch (err) {
      setError(message(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <section aria-label="Regras dos pedidos" className="panel">
      <h2>Regras dos pedidos</h2>
      {form && (
        <form className="rules" onSubmit={save}>
          {FIELDS.map((f) => (
            <label key={f.key}>
              {f.label}
              <input
                type="number"
                min={f.min}
                max={f.max}
                step={f.step}
                value={form[f.key]}
                onChange={(e) => setForm({ ...form, [f.key]: e.target.value })}
                required
              />
            </label>
          ))}
          <button type="submit" disabled={busy}>
            Guardar regras dos pedidos
          </button>
        </form>
      )}
      {status && (
        <p role="status" className="ok">
          {status}
        </p>
      )}
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
    </section>
  )
}
