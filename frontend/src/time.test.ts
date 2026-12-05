import { describe, expect, it } from 'vitest'
import { lisbonMonth, suggestDelivery } from './time'

const crasto = [
  { opensAt: '11:30:00', closesAt: '14:30:00' },
  { opensAt: '19:00:00', closesAt: '21:00:00' },
]

describe('suggestDelivery (BR15, BR16)', () => {
  // 2026-12-04 is a Friday.
  it.each([
    ['before opening: when it opens', '2026-12-04T09:00', '', '2026-12-04T11:30'],
    ['while open: 45 min ahead, on the next quarter', '2026-12-04T12:31', '', '2026-12-04T13:30'],
    ['exactly on a quarter', '2026-12-04T12:30', '', '2026-12-04T13:15'],
    ['right at closing time', '2026-12-04T13:45', '', '2026-12-04T14:30'],
    ['too late for lunch: dinner', '2026-12-04T13:46', '', '2026-12-04T19:00'],
    ['too late for today: nothing', '2026-12-04T20:16', '', ''],
    ['late at night: not the early hours of the next day', '2026-12-04T23:50', '', ''],
    ['at the weekend: nothing for today', '2026-12-05T10:00', '', ''],
    ['another day: when it opens', '2026-12-04T20:30', '2026-12-07', '2026-12-07T11:30'],
  ])('%s', (_, now, day, expected) => {
    expect(suggestDelivery(crasto, day, new Date(now))).toBe(expected)
  })
})

describe('lisbonMonth', () => {
  it.each([
    ['mid-month', '2026-12-05T10:00:00Z', '2026-12'],
    ['winter: Lisbon is on UTC, still the old month at 23:59', '2026-11-30T23:59:00Z', '2026-11'],
    ['summer: Lisbon is UTC+1, already the new month at 23:30 UTC', '2026-06-30T23:30:00Z', '2026-07'],
    ['new year in Lisbon', '2026-12-31T23:59:59Z', '2026-12'],
    ['first second of the year', '2027-01-01T00:00:00Z', '2027-01'],
  ])('%s', (_, now, month) => {
    expect(lisbonMonth(new Date(now))).toBe(month)
  })
})
