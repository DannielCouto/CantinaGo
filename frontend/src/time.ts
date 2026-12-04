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

const WEEKDAY = new Intl.DateTimeFormat('pt-PT', { weekday: 'long', day: '2-digit', month: '2-digit' })

/** The last day orders are taken for (BR15), as the API's date and as shown to people. */
export function nextWorkingDay(from: Date): { date: string; label: string } {
  const day = new Date(from.getFullYear(), from.getMonth(), from.getDate() + 1)
  while (day.getDay() === 0 || day.getDay() === 6) day.setDate(day.getDate() + 1)
  const pad = (n: number) => String(n).padStart(2, '0')
  return { date: `${day.getFullYear()}-${pad(day.getMonth() + 1)}-${pad(day.getDate())}`, label: WEEKDAY.format(day) }
}
