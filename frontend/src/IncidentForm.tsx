import { useState, type FormEvent } from 'react'
import { INCIDENT_LABEL, type IncidentKind } from './api'

interface Props {
  orderId: number
  onReport: (kind: IncidentKind, description: string) => Promise<void>
}

/** SCRUM-62: the courier asks the assistance for help with an order. */
export default function IncidentForm({ orderId, onReport }: Props) {
  const [open, setOpen] = useState(false)
  const [kind, setKind] = useState<IncidentKind>('CUSTOMER_ABSENT')
  const [description, setDescription] = useState('')

  if (!open) {
    return (
      <button
        type="button"
        className="secondary small"
        aria-label={`Reportar problema com o pedido ${orderId}`}
        onClick={() => setOpen(true)}
      >
        Reportar problema
      </button>
    )
  }

  function submit(e: FormEvent) {
    e.preventDefault()
    void onReport(kind, description.trim())
  }

  return (
    <form className="fault" onSubmit={submit}>
      <label>
        O que aconteceu?
        <select value={kind} onChange={(e) => setKind(e.target.value as IncidentKind)}>
          {Object.entries(INCIDENT_LABEL).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
      </label>
      <label>
        Detalhes (opcional)
        <input value={description} maxLength={300} onChange={(e) => setDescription(e.target.value)} />
      </label>
      <button type="submit">Pedir ajuda</button>
      <button type="button" className="secondary" onClick={() => setOpen(false)}>
        Voltar
      </button>
    </form>
  )
}
