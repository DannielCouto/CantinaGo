import { useEffect, useState, type FormEvent } from 'react'
import { changeCapacity, fetchRules, fetchStations, updateRules, type Station, type UsageRules } from './api'

interface Props {
  token: string
}

type NumericRule = Exclude<keyof UsageRules, 'safetyTrainingRequired'>

const FIELDS: { key: NumericRule; label: string; step?: string }[] = [
  { key: 'maxRentalMinutes', label: 'Duração máxima de uso (min)' },
  { key: 'minBattery', label: 'Bateria mínima (%)' },
  { key: 'reservationMinutes', label: 'Duração da reserva (min)' },
  { key: 'deposit', label: 'Depósito (€)', step: '0.01' },
  { key: 'overtimeBlockMinutes', label: 'Bloco de overtime (min)' },
  { key: 'overtimeBlockPrice', label: 'Preço por bloco de overtime (€)', step: '0.01' },
]

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/** US7.14: the service manager sets the usage rules and the station capacities. */
export default function RulesPanel({ token }: Props) {
  const [rules, setRules] = useState<UsageRules | null>(null)
  const [stations, setStations] = useState<Station[]>([])
  const [capacity, setCapacity] = useState<Record<number, string>>({})
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    fetchRules(token).then(setRules).catch((e) => setError(message(e)))
    fetchStations()
      .then((list) => {
        setStations(list)
        setCapacity(Object.fromEntries(list.map((s) => [s.id, String(s.capacity)])))
      })
      .catch((e) => setError(message(e)))
  }, [token])

  async function saveRules(e: FormEvent) {
    e.preventDefault()
    if (!rules) return
    setStatus(null)
    setError(null)
    try {
      setRules(await updateRules(token, rules))
      setStatus('Regras guardadas. Aplicam-se aos usos que começarem a seguir.')
    } catch (err) {
      setError(message(err))
    }
  }

  async function saveCapacity(station: Station) {
    setStatus(null)
    setError(null)
    try {
      const saved = await changeCapacity(token, station.id, Number(capacity[station.id]))
      setStations((list) => list.map((s) => (s.id === saved.id ? saved : s)))
      setStatus(`Capacidade de ${saved.name}: ${saved.capacity}`)
    } catch (err) {
      setError(message(err))
    }
  }

  return (
    <section aria-label="Regras de uso" className="panel">
      <h2>Regras de uso</h2>
      {rules && (
        <form className="rules" onSubmit={saveRules}>
          {FIELDS.map((f) => (
            <label key={f.key}>
              {f.label}
              <input
                type="number"
                min="0"
                step={f.step ?? '1'}
                value={rules[f.key]}
                onChange={(e) => setRules({ ...rules, [f.key]: Number(e.target.value) })}
              />
            </label>
          ))}
          <label className="check">
            <input
              type="checkbox"
              checked={rules.safetyTrainingRequired}
              onChange={(e) => setRules({ ...rules, safetyTrainingRequired: e.target.checked })}
            />
            Estafetas precisam da formação de segurança
          </label>
          <button type="submit">Guardar regras</button>
        </form>
      )}

      <h3>Capacidade das estações</h3>
      <ul className="capacities">
        {stations.map((s) => (
          <li key={s.id}>
            <label>
              <span>{s.name}</span>
              <input
                type="number"
                min="0"
                aria-label={`Capacidade de ${s.name}`}
                value={capacity[s.id] ?? ''}
                onChange={(e) => setCapacity({ ...capacity, [s.id]: e.target.value })}
              />
            </label>
            <button
              type="button"
              className="secondary"
              aria-label={`Guardar capacidade de ${s.name}`}
              onClick={() => saveCapacity(s)}
            >
              Guardar
            </button>
          </li>
        ))}
      </ul>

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
