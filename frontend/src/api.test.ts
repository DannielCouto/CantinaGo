import { afterEach, describe, expect, it, vi } from 'vitest'
import { changeLifecycle, fetchMenu, path } from './api'

function mockFetch() {
  const fetchMock = vi.fn(async () => new Response('{}', { status: 200 }))
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('path', () => {
  it('keeps each value inside its own URL segment', () => {
    expect(path`/api/ebikes/${'../orders/1?x=1#y'}/retire`).toBe('/api/ebikes/..%2Forders%2F1%3Fx%3D1%23y/retire')
  })

  it('leaves plain values and numbers unchanged', () => {
    expect(path`/api/vendors/${7}/products/${'EB-01'}`).toBe('/api/vendors/7/products/EB-01')
  })

  it.each(['.', '..'])('refuses the dot segment "%s"', (value) => {
    expect(() => path`/api/ebikes/${value}/retire`).toThrow()
  })
})

describe('API URLs', () => {
  it('sends an e-bike code with a slash to its own e-bike endpoint', async () => {
    const fetchMock = mockFetch()
    await changeLifecycle('t', '../../orders/1', 'retire')
    expect(fetchMock).toHaveBeenCalledWith('/api/ebikes/..%2F..%2Forders%2F1/retire', expect.anything())
  })

  it('keeps a menu date inside the query value', async () => {
    const fetchMock = mockFetch()
    await fetchMenu(3, '2026-11-30&vendor=9')
    expect(fetchMock).toHaveBeenCalledWith('/api/vendors/3/products?date=2026-11-30%26vendor%3D9', expect.anything())
  })
})
