import type { ServiceWindow } from './api'

const HOUR_MINUTE = new Intl.DateTimeFormat('pt-PT', { hour: '2-digit', minute: '2-digit' })

export function hourMinute(iso: string): string {
  return HOUR_MINUTE.format(new Date(iso))
}

const EURO = new Intl.NumberFormat('pt-PT', { style: 'currency', currency: 'EUR' })

export function euros(amount: number): string {
  return EURO.format(amount)
}

const DATE_TIME = new Intl.DateTimeFormat('pt-PT', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' })

export function dayHourMinute(iso: string): string {
  return DATE_TIME.format(new Date(iso))
}

const LISBON_MONTH = new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Lisbon', year: 'numeric', month: '2-digit' })

/** The month `now` falls in on the Lisbon calendar, as `yyyy-MM` (the KPI API's months). */
export function lisbonMonth(now: Date): string {
  const parts = LISBON_MONTH.formatToParts(now)
  const part = (type: string) => parts.find((p) => p.type === type)?.value
  return `${part('year')}-${part('month')}`
}

const WEEKDAY = new Intl.DateTimeFormat('pt-PT', { weekday: 'long', day: '2-digit', month: '2-digit' })

function pad(n: number): string {
  return String(n).padStart(2, '0')
}

function isoDate(d: Date): string {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

/** The last day orders are taken for (BR15), as the API's date and as shown to people. */
export function nextWorkingDay(from: Date): { date: string; label: string } {
  const day = new Date(from.getFullYear(), from.getMonth(), from.getDate() + 1)
  while (day.getDay() === 0 || day.getDay() === 6) day.setDate(day.getDate() + 1)
  return { date: isoDate(day), label: WEEKDAY.format(day) }
}

const QUARTER_MS = 15 * 60_000
/** The 30 min orders need by default (BR15), plus time to fill in the order. */
const AHEAD_MS = 45 * 60_000

/**
 * The first time a point of sale can deliver on a day (BR15, BR16), as a datetime-local value.
 * `date` is empty for today; the result is empty when there is no service left.
 */
export function suggestDelivery(windows: ServiceWindow[], date: string, now: Date): string {
  const day = date || isoDate(now)
  const weekday = new Date(`${day}T00:00`).getDay()
  if (weekday === 0 || weekday === 6) return ''
  const earliest = new Date(Math.ceil((now.getTime() + AHEAD_MS) / QUARTER_MS) * QUARTER_MS)
  const from = `${isoDate(earliest)}T${pad(earliest.getHours())}:${pad(earliest.getMinutes())}`
  // Values in this format sort by time.
  for (const w of [...windows].sort((a, b) => a.opensAt.localeCompare(b.opensAt))) {
    const opens = `${day}T${w.opensAt.slice(0, 5)}`
    const at = from > opens ? from : opens
    if (at <= `${day}T${w.closesAt.slice(0, 5)}`) return at
  }
  return ''
}

const MONTHS = ['janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho', 'julho', 'agosto', 'setembro', 'outubro', 'novembro', 'dezembro']

/** US9.3: "novembro de 2026" or "semana de 23/11 a 29/11", from the API's ISO dates. */
export function periodLabel(period: 'WEEK' | 'MONTH', start: string, end: string): string {
  const [year, month, day] = start.split('-')
  if (period === 'MONTH') return `${MONTHS[Number(month) - 1]} de ${year}`
  const [, endMonth, endDay] = end.split('-')
  return `semana de ${day}/${month} a ${endDay}/${endMonth}`
}

const LISBON_DATE = new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Lisbon', year: 'numeric', month: '2-digit', day: '2-digit' })

/** US9.3: the start of the last period that is over on the Lisbon calendar (last month, or last week from Monday). */
export function lastPeriodStart(period: 'WEEK' | 'MONTH', now: Date): string {
  const [y, m, d] = LISBON_DATE.format(now).split('-').map(Number)
  if (period === 'MONTH') return m === 1 ? `${y - 1}-12-01` : `${y}-${pad(m - 1)}-01`
  const today = new Date(Date.UTC(y, m - 1, d))
  const sinceMonday = (today.getUTCDay() + 6) % 7
  const monday = new Date(today.getTime() - (sinceMonday + 7) * 86_400_000)
  return `${monday.getUTCFullYear()}-${pad(monday.getUTCMonth() + 1)}-${pad(monday.getUTCDate())}`
}
