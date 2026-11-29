const HOUR_MINUTE = new Intl.DateTimeFormat('pt-PT', { hour: '2-digit', minute: '2-digit' })

export function hourMinute(iso: string): string {
  return HOUR_MINUTE.format(new Date(iso))
}
