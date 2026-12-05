import { useState, type FormEvent } from 'react'
import { MAX_PHOTO_BYTES, reportProblem, type OrderLine, type Problem } from './api'
import { euros } from './time'

interface Props {
  token: string
  order: { id: number; lines: OrderLine[] }
  onReported: (problem: Problem) => void
}

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/** SCRUM-61: the customer says which dishes were missing or wrong, with a photo, to be refunded. */
export default function ProblemForm({ token, order, onReported }: Props) {
  const [open, setOpen] = useState(false)
  /** How many of each chosen dish, by product id. */
  const [chosen, setChosen] = useState<Record<number, number>>({})
  const [description, setDescription] = useState('')
  const [photo, setPhoto] = useState<File | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  if (!open) {
    return (
      <button
        type="button"
        className="secondary small"
        aria-label={`Reportar problema com o pedido ${order.id}`}
        onClick={() => setOpen(true)}
      >
        Reportar problema
      </button>
    )
  }

  const items = Object.entries(chosen).map(([productId, quantity]) => ({ productId: Number(productId), quantity }))
  const amount = order.lines.reduce((sum, l) => sum + l.unitPrice * (chosen[l.productId] ?? 0), 0)

  function toggle(productId: number) {
    setChosen(({ [productId]: current, ...rest }) => (current ? rest : { ...rest, [productId]: 1 }))
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    setError(null)
    if (photo && photo.size > MAX_PHOTO_BYTES) {
      setError('A fotografia tem de ter até 5 MB.')
      return
    }
    setBusy(true)
    try {
      onReported(await reportProblem(token, order.id, description.trim(), items, photo))
    } catch (err) {
      setError(message(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="problem-form" onSubmit={submit}>
      <fieldset>
        <legend>O que faltou ou veio mal?</legend>
        {order.lines.map((l) => (
          <div key={l.productId} className="problem-dish">
            <label className="radio">
              <input type="checkbox" checked={!!chosen[l.productId]} onChange={() => toggle(l.productId)} />
              {l.productName}
            </label>
            {chosen[l.productId] && l.quantity > 1 && (
              <select
                aria-label={`Quantas ${l.productName}?`}
                value={chosen[l.productId]}
                onChange={(e) => setChosen({ ...chosen, [l.productId]: Number(e.target.value) })}
              >
                {Array.from({ length: l.quantity }, (_, i) => i + 1).map((n) => (
                  <option key={n} value={n}>
                    {n}
                  </option>
                ))}
              </select>
            )}
          </div>
        ))}
      </fieldset>
      <label>
        O que aconteceu?
        <textarea value={description} maxLength={500} onChange={(e) => setDescription(e.target.value)} required />
      </label>
      <label>
        Fotografia (opcional)
        <input
          type="file"
          accept="image/jpeg,image/png,image/webp"
          onChange={(e) => setPhoto(e.target.files?.[0] ?? null)}
        />
      </label>
      {items.length > 0 && <p className="muted">Pedes {euros(amount)} de reembolso.</p>}
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
      <div className="actions">
        <button type="submit" disabled={busy || items.length === 0 || !description.trim()}>
          Pedir reembolso
        </button>
        <button type="button" className="secondary" onClick={() => setOpen(false)}>
          Voltar
        </button>
      </div>
    </form>
  )
}
