import { useState, type FormEvent } from 'react'
import { rateOrder, type Order } from './api'

interface Props {
  token: string
  orderId: number
  onRated: (order: Order) => void
}

const STARS = [1, 2, 3, 4, 5]

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/** SCRUM-60: the customer rates a delivery from 1 to 5 stars, once. */
export default function RatingForm({ token, orderId, onRated }: Props) {
  const [stars, setStars] = useState(0)
  const [comment, setComment] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      onRated(await rateOrder(token, orderId, stars, comment.trim()))
    } catch (err) {
      setError(message(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="rating-form" onSubmit={submit}>
      <div role="radiogroup" aria-label="Avalia a entrega" className="stars">
        {STARS.map((n) => (
          <label key={n} className={n <= stars ? 'star on' : 'star'}>
            <input
              type="radio"
              name={`stars-${orderId}`}
              value={n}
              checked={stars === n}
              onChange={() => setStars(n)}
              aria-label={n === 1 ? '1 estrela' : `${n} estrelas`}
            />
            ★
          </label>
        ))}
      </div>
      <input
        aria-label="Comentário (opcional)"
        placeholder="Comentário (opcional)"
        maxLength={300}
        value={comment}
        onChange={(e) => setComment(e.target.value)}
      />
      <button type="submit" disabled={busy || stars === 0}>
        Avaliar
      </button>
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
    </form>
  )
}
