import { useEffect, useState, type FormEvent } from 'react'
import { fetchFreeTime, saveFreeTime, type FreeTimeSlot, type Weekday } from './api'

interface Props {
  token: string
}

const DAYS: { id: Weekday; label: string }[] = [
  { id: 'MONDAY', label: 'Segunda-feira' },
  { id: 'TUESDAY', label: 'Terça-feira' },
  { id: 'WEDNESDAY', label: 'Quarta-feira' },
  { id: 'THURSDAY', label: 'Quinta-feira' },
  { id: 'FRIDAY', label: 'Sexta-feira' },
  { id: 'SATURDAY', label: 'Sábado' },
  { id: 'SUNDAY', label: 'Domingo' },
]
const MAX_SLOTS = 20

function dayLabel(day: Weekday): string {
  return DAYS.find((d) => d.id === day)?.label ?? day
}

function sorted(slots: FreeTimeSlot[]): FreeTimeSlot[] {
  const order = (d: Weekday) => DAYS.findIndex((x) => x.id === d)
  return [...slots].sort((a, b) => order(a.day) - order(b.day) || a.start.localeCompare(b.start))
}

function onQuarter(time: string): boolean {
  return /^\d{2}:(00|15|30|45)$/.test(time)
}

/** Why the slot cannot join the week, or null (same rules as the server). */
function problem(slot: FreeTimeSlot, week: FreeTimeSlot[]): string | null {
  if (!onQuarter(slot.start) || !onQuarter(slot.end)) return 'Usa horas certas ou quartos de hora (14:00, 14:15, …).'
  if (slot.start >= slot.end) return 'A hora de fim tem de ser depois da de início.'
  if (week.length >= MAX_SLOTS) return `No máximo ${MAX_SLOTS} tempos livres por semana.`
  const clash = week.find((s) => s.day === slot.day && slot.start < s.end && s.start < slot.end)
  return clash ? `Sobrepõe-se a ${dayLabel(clash.day).toLowerCase()} ${clash.start}–${clash.end}.` : null
}

/** US5.2: the courier's free time in the week. A plan for the managers; offers follow the availability switch. */
export default function FreeTimePanel({ token }: Props) {
  const [week, setWeek] = useState<FreeTimeSlot[] | null>(null)
  // The week as the server has it, to tell the courier about changes not saved yet.
  const [saved, setSaved] = useState<FreeTimeSlot[] | null>(null)
  const [day, setDay] = useState<Weekday>('MONDAY')
  const [start, setStart] = useState('14:00')
  const [end, setEnd] = useState('18:00')
  const [saving, setSaving] = useState(false)
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    fetchFreeTime(token)
      .then((w) => {
        if (!active) return
        setWeek(sorted(w))
        setSaved(sorted(w))
      })
      .catch(() => active && setError('Não foi possível carregar os tempos livres.'))
    return () => {
      active = false
    }
  }, [token])

  function add(e: FormEvent) {
    e.preventDefault()
    if (!week) return
    const slot = { day, start, end }
    const bad = problem(slot, week)
    setStatus(null)
    setError(bad)
    if (!bad) setWeek(sorted([...week, slot]))
  }

  function remove(slot: FreeTimeSlot) {
    setStatus(null)
    setError(null)
    setWeek((w) => (w ?? []).filter((s) => s !== slot))
  }

  async function save() {
    if (!week) return
    setSaving(true)
    setStatus(null)
    setError(null)
    try {
      const answer = sorted(await saveFreeTime(token, week))
      setWeek(answer)
      setSaved(answer)
      setStatus('Tempos livres guardados.')
    } catch {
      setError('Não foi possível guardar os tempos livres.')
    } finally {
      setSaving(false)
    }
  }

  const unsaved = week !== null && JSON.stringify(week) !== JSON.stringify(saved)

  return (
    <section aria-label="Tempos livres" className="panel">
      <h2>Tempos livres</h2>
      <p className="muted">
        Indica quando costumas estar livre durante a semana, para a equipa saber quantos estafetas há a cada hora. Só
        recebes pedidos com o estado “disponível” ligado.
      </p>
      {week && week.length === 0 && <p className="empty">Ainda não indicaste tempos livres.</p>}
      {week && week.length > 0 && (
        <ul className="menu" aria-label="Tempos livres">
          {week.map((s) => (
            <li key={`${s.day}-${s.start}`} className="dish">
              <span className="dish-name">
                {dayLabel(s.day)} · {s.start}–{s.end}
              </span>
              <button
                type="button"
                className="secondary"
                aria-label={`Remover ${dayLabel(s.day)} ${s.start}–${s.end}`}
                onClick={() => remove(s)}
              >
                Remover
              </button>
            </li>
          ))}
        </ul>
      )}
      {week && (
        <>
          <form className="rules" onSubmit={add}>
            <label>
              Dia
              <select value={day} onChange={(e) => setDay(e.target.value as Weekday)}>
                {DAYS.map((d) => (
                  <option key={d.id} value={d.id}>
                    {d.label}
                  </option>
                ))}
              </select>
            </label>
            <label>
              Das
              <input type="time" step={900} required value={start} onChange={(e) => setStart(e.target.value)} />
            </label>
            <label>
              Às
              <input type="time" step={900} required value={end} onChange={(e) => setEnd(e.target.value)} />
            </label>
            <button type="submit" className="secondary">
              Acrescentar
            </button>
          </form>
          <button type="button" disabled={saving} onClick={save}>
            Guardar
          </button>
          {unsaved && <p className="muted">Alterações por guardar: carrega em Guardar para não as perderes.</p>}
        </>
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
