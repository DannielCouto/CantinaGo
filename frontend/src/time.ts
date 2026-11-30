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
