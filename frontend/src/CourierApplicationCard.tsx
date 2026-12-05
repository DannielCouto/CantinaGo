import { useEffect, useRef, useState, type FormEvent } from 'react'
import { applyAsCourier, fetchMyApplication, type CourierApplication } from './api'

interface Props {
  token: string
  /** Called once when the service manager approves the application; a rejection offers a retry. */
  onApproved: () => Promise<void>
}

const REFRESH_MS = 5000

function message(err: unknown) {
  return err instanceof Error ? err.message : String(err)
}

/** US1.2: a student applies to be a courier with their student number and follows the decision. */
export default function CourierApplicationCard({ token, onApproved }: Props) {
  const [application, setApplication] = useState<CourierApplication | null>(null)
  const [loaded, setLoaded] = useState(false)
  const [loadFailed, setLoadFailed] = useState(false)
  // Bumped by "Tentar outra vez" to load the application again.
  const [attempt, setAttempt] = useState(0)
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
          setLoadFailed(false)
        })
        .catch(() => {
          if (active) setLoadFailed(true)
        })
    void load()
    return () => {
      active = false
    }
  }, [token, attempt])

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

  const [refreshFailed, setRefreshFailed] = useState(false)
  const notified = useRef(false)

  function notifyApproved() {
    notified.current = true
    setRefreshFailed(false)
    onApproved().catch(() => {
      notified.current = false
      setRefreshFailed(true)
    })
  }

  // The guards keep it to one call per approval, however often the effect runs.
  useEffect(() => {
    if (status === 'APPROVED' && !notified.current && !refreshFailed) notifyApproved()
  })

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

  if (!loaded) {
    if (!loadFailed) return null
    return (
      <section aria-label="Quero ser estafeta" className="panel">
        <h2>Quero ser estafeta</h2>
        <p role="alert" className="error">
          Não foi possível carregar a candidatura a estafeta.
        </p>
        <button type="button" className="secondary" onClick={() => setAttempt((n) => n + 1)}>
          Tentar outra vez
        </button>
      </section>
    )
  }

  if (status === 'APPROVED') {
    return (
      <section aria-label="Quero ser estafeta" className="panel">
        <h2>Quero ser estafeta</h2>
        {refreshFailed ? (
          <>
            <p role="alert" className="error">
              Candidatura aprovada, mas não foi possível atualizar a sessão.
            </p>
            <button type="button" className="secondary" onClick={notifyApproved}>
              Tentar outra vez
            </button>
          </>
        ) : (
          <p className="ok">Candidatura aprovada. A preparar o espaço do estafeta…</p>
        )}
      </section>
    )
  }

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
