import { useState, type FormEvent } from 'react'
import { tipOrder, type Order } from './api'
import { euros } from './time'

interface Props {
  token: string
  orderId: number
  onTipped: (order: Order) => void
}

/** SCRUM-58: from 0.50 to 10.00 EUR, as the backend accepts. */
const MIN_TIP = 0.5
const MAX_TIP = 10
const QUICK = [0.5, 1, 2]

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

function valid(amount: number) {
  return Number.isFinite(amount) && amount >= MIN_TIP && amount <= MAX_TIP && Math.abs(Math.round(amount * 100) - amount * 100) < 1e-6
}

/** SCRUM-58: after the delivery, the customer may tip the courier once. */
export default function TipForm({ token, orderId, onTipped }: Props) {
  const [other, setOther] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const otherAmount = Number(other)

  async function send(amount: number) {
    setBusy(true)
    setError(null)
    try {
      onTipped(await tipOrder(token, orderId, amount))
    } catch (err) {
      setError(message(err))
    } finally {
      setBusy(false)
    }
  }

  function submit(e: FormEvent) {
    e.preventDefault()
    if (valid(otherAmount)) void send(otherAmount)
  }

  return (
    <form className="tip-form" onSubmit={submit} aria-label="Gorjeta ao estafeta">
      <span className="muted">Gorjeta ao estafeta:</span>
      {QUICK.map((amount) => (
        <button
          key={amount}
          type="button"
          className="secondary small"
          disabled={busy}
          onClick={() => void send(amount)}
          aria-label={`Dar ${euros(amount)} de gorjeta`}
        >
          {euros(amount)}
        </button>
      ))}
      <input
        type="number"
        aria-label="Outro valor (€)"
        placeholder="Outro valor"
        min={MIN_TIP}
        max={MAX_TIP}
        step={0.01}
        value={other}
        onChange={(e) => setOther(e.target.value)}
      />
      <button type="submit" className="small" disabled={busy || !valid(otherAmount)}>
        Dar gorjeta
      </button>
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
    </form>
  )
}
