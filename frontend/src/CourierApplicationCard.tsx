import { useEffect, useRef, useState, type FormEvent } from 'react'
import { applyAsCourier, fetchMyApplication, type CourierApplication } from './api'

interface Props {
  token: string
  /** Called once when the service manager approves the application. */
  onApproved: () => void
}

const REFRESH_MS = 5000

function message(err: unknown) {
  return err instanceof Error ? err.message : String(err)
}

/** US1.2: a student applies to be a courier with their student number and follows the decision. */
export default function CourierApplicationCard({ token, onApproved }: Props) {
  const [application, setApplication] = useState<CourierApplication | null>(null)
  const [loaded, setLoaded] = useState(false)
  const [reapplying, setReapplying] = useState(false)
  const [number, setNumber] = useState('')
  const [error, setError] = useState<string | null>(null)

  const status = application?.status

  useEffect(() => {
    let active = true
    const load = () =>
      fetchMyApplication(token)
        .then((a) => {
          if (!active) return
          setApplication(a)
          setLoaded(true)
        })
        .catch(() => undefined)
    void load()
    return () => {
      active = false
    }
  }, [token])

  // While pending, follow the manager's decision without reloading the page.
  useEffect(() => {
    if (status !== 'PENDING') return
    let active = true
    const timer = setInterval(() => {
      fetchMyApplication(token)
        .then((a) => active && setApplication(a))
        .catch(() => undefined)
    }, REFRESH_MS)
    return () => {
      active = false
      clearInterval(timer)
    }
  }, [token, status])

  const notified = useRef(false)
  useEffect(() => {
    if (status !== 'APPROVED' || notified.current) return
    notified.current = true
    onApproved()
  }, [status, onApproved])

  async function submit(e: FormEvent) {
    e.preventDefault()
    setError(null)
    try {
      setApplication(await applyAsCourier(token, number.trim()))
      setReapplying(false)
      setNumber('')
    } catch (err) {
      setError(message(err))
    }
  }

  if (!loaded || status === 'APPROVED') return null

  const showForm = !application || reapplying

  return (
    <section aria-label="Quero ser estafeta" className="panel">
      <h2>Quero ser estafeta</h2>
      {status === 'PENDING' && (
        <p className="ok">Candidatura pendente: a gestora do serviço vai analisá-la. Número {application?.studentNumber}.</p>
      )}
      {status === 'REJECTED' && !reapplying && (
        <>
          <p className="error">Recusada: {application?.rejectionReason}</p>
          <button type="button" className="secondary" onClick={() => setReapplying(true)}>
            Candidatar-me outra vez
          </button>
        </>
      )}
      {showForm && <p className="muted">Faz entregas nas e-bikes da universidade. Depois da candidatura, a gestora aprova-a.</p>}
      {showForm && (
        <form onSubmit={submit} className="ticket-form">
          <label>
            Número de estudante
            <input value={number} onChange={(e) => setNumber(e.target.value)} inputMode="numeric" required />
          </label>
          <button type="submit">Candidatar-me</button>
        </form>
      )}
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
    </section>
  )
}
