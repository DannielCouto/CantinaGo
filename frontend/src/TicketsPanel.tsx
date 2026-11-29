import { useEffect, useState, type FormEvent } from 'react'
import {
  assignTicket,
  fetchOpenTickets,
  fetchTechnicians,
  openTicket,
  type Severity,
  type Technician,
  type Ticket,
} from './api'
import { dayHourMinute } from './time'

interface Props {
  token: string
  /** The operator opens and assigns; the service manager only looks (US7.3). */
  canManage: boolean
}

const SEVERITY_LABEL: Record<Severity, string> = { NORMAL: 'Normal', CRITICAL: 'Crítico' }
const SOURCE_LABEL: Record<Ticket['source'], string> = { OPERATOR: 'operadora', COURIER: 'estafeta', TELEMETRY: 'telemetria' }

function message(err: unknown) {
  return err instanceof Error ? err.message : 'Erro inesperado.'
}

/** US7.10: open maintenance tickets ordered by SLA deadline, overdue ones highlighted (US7.3). */
export default function TicketsPanel({ token, canManage }: Props) {
  const [tickets, setTickets] = useState<Ticket[] | null>(null)
  const [technicians, setTechnicians] = useState<Technician[]>([])
  const [code, setCode] = useState('')
  const [severity, setSeverity] = useState<Severity>('NORMAL')
  const [description, setDescription] = useState('')
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    fetchOpenTickets(token)
      .then((list) => active && setTickets(list))
      .catch((e) => active && setError(message(e)))
    if (canManage) {
      fetchTechnicians(token)
        .then((list) => active && setTechnicians(list))
        .catch(() => undefined)
    }
    return () => {
      active = false
    }
  }, [token, canManage])

  function upsert(t: Ticket) {
    setTickets((list) => {
      const rest = (list ?? []).filter((x) => x.id !== t.id)
      return [...rest, t].sort((a, b) => a.slaDeadline.localeCompare(b.slaDeadline))
    })
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    setError(null)
    try {
      upsert(await openTicket(token, code.trim().toUpperCase(), severity, description))
      setCode('')
      setDescription('')
    } catch (err) {
      setError(message(err))
    }
  }

  async function assign(t: Ticket, technicianId: number) {
    setError(null)
    try {
      upsert(await assignTicket(token, t.id, technicianId))
    } catch (err) {
      setError(message(err))
    }
  }

  const nameOf = (id: number | null) => technicians.find((x) => x.id === id)?.name ?? `#${id}`

  return (
    <section aria-label="Tickets de manutenção" className="panel">
      <h2>Tickets de manutenção</h2>

      {canManage && (
        <form className="ticket-form" onSubmit={submit}>
          <label>
            E-bike
            <input value={code} onChange={(e) => setCode(e.target.value)} placeholder="EB-07" required />
          </label>
          <label>
            Gravidade
            <select value={severity} onChange={(e) => setSeverity(e.target.value as Severity)}>
              <option value="NORMAL">Normal (24 h)</option>
              <option value="CRITICAL">Crítico (4 h)</option>
            </select>
          </label>
          <label className="wide">
            Descrição
            <input value={description} onChange={(e) => setDescription(e.target.value)} required />
          </label>
          <button type="submit">Abrir ticket</button>
        </form>
      )}

      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
      {tickets && tickets.length === 0 && <p className="empty">Sem tickets abertos.</p>}
      {tickets && tickets.length > 0 && (
        <ul className="tickets">
          {tickets.map((t) => (
            <li key={t.id} className={t.overdue ? 'ticket overdue' : 'ticket'}>
              <div className="ticket-head">
                <span className="code">{t.ebikeCode}</span>
                <span className={`sev sev-${t.severity.toLowerCase()}`}>{SEVERITY_LABEL[t.severity]}</span>
                {t.overdue && <span className="late">SLA ultrapassado</span>}
              </div>
              <p className="ticket-desc">
                {t.description} · por {SOURCE_LABEL[t.source]} · prazo {dayHourMinute(t.slaDeadline)}
              </p>
              {t.technicianId != null && <p className="muted">Atribuído a {nameOf(t.technicianId)}</p>}
              {canManage && (
                <div className="assign">
                  <select
                    aria-label={`Técnico para ${t.ebikeCode}`}
                    value={t.technicianId ?? ''}
                    onChange={(e) => assign(t, Number(e.target.value))}
                  >
                    <option value="" disabled>
                      Atribuir a…
                    </option>
                    {technicians.map((x) => (
                      <option key={x.id} value={x.id}>
                        {x.name}
                      </option>
                    ))}
                  </select>
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
