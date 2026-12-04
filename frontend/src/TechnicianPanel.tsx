import { useEffect, useState } from 'react'
import { closeTicket, fetchMyTickets, type Ticket } from './api'
import { dayHourMinute } from './time'

interface Props {
  token: string
}

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/** US7.11: the technician's tickets by deadline; closing one puts the bike back in service. */
export default function TechnicianPanel({ token }: Props) {
  const [tickets, setTickets] = useState<Ticket[] | null>(null)
  const [interventions, setInterventions] = useState<Record<number, string>>({})
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    fetchMyTickets(token)
      .then((list) => active && setTickets(list))
      .catch((e) => active && setError(message(e)))
    return () => {
      active = false
    }
  }, [token])

  async function close(t: Ticket) {
    setError(null)
    setStatus(null)
    try {
      const closed = await closeTicket(token, t.id, interventions[t.id] ?? '')
      setTickets((list) => (list ?? []).filter((x) => x.id !== t.id))
      setStatus(`${closed.ebikeCode} de volta ao serviço (reparação em ${closed.repairMinutes} min).`)
    } catch (err) {
      setError(message(err))
    }
  }

  return (
    <section aria-label="Os meus tickets" className="panel">
      <h2>Os meus tickets</h2>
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
      {tickets && tickets.length === 0 && <p className="empty">Sem tickets atribuídos.</p>}
      {tickets && tickets.length > 0 && (
        <ul className="tickets">
          {tickets.map((t) => (
            <li key={t.id} className={t.overdue ? 'ticket overdue' : 'ticket'}>
              <div className="ticket-head">
                <span className="code">{t.ebikeCode}</span>
                {t.overdue && <span className="late">SLA ultrapassado</span>}
              </div>
              <p className="ticket-desc">
                {t.description} · prazo {dayHourMinute(t.slaDeadline)}
              </p>
              <form
                className="close-form"
                onSubmit={(e) => {
                  e.preventDefault()
                  void close(t)
                }}
              >
                <input
                  aria-label={`Intervenção em ${t.ebikeCode}`}
                  placeholder="Intervenção feita"
                  value={interventions[t.id] ?? ''}
                  onChange={(e) => setInterventions({ ...interventions, [t.id]: e.target.value })}
                  required
                />
                <button type="submit" aria-label={`Fechar ticket de ${t.ebikeCode}`}>
                  Fechar
                </button>
              </form>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
