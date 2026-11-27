import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError, UNAUTHORIZED_EVENT, api, setApiKey } from './api.ts'

function respond(status: number, body?: unknown) {
  return vi.fn().mockResolvedValue(
    new Response(body === undefined ? null : JSON.stringify(body), {
      status,
      headers: { 'Content-Type': 'application/json' },
    }),
  )
}

describe('api client', () => {
  beforeEach(() => setApiKey('secret-key'))

  afterEach(() => {
    vi.unstubAllGlobals()
    setApiKey(null)
  })

  it('sends the API key, the idempotency key and a JSON body', async () => {
    const fetch = respond(202, { id: 'm1', eventType: 'order.created', createdAt: '2026-01-01T00:00:00Z', deliveryCount: 2 })
    vi.stubGlobal('fetch', fetch)

    const result = await api.sendMessage('order.created', { orderId: 1 }, 'order-1-created')

    expect(result.deliveryCount).toBe(2)
    const [url, init] = fetch.mock.calls[0]
    expect(url).toBe('/api/v1/messages')
    const headers = new Headers(init.headers)
    expect(headers.get('Authorization')).toBe('Bearer secret-key')
    expect(headers.get('Idempotency-Key')).toBe('order-1-created')
    expect(JSON.parse(init.body)).toEqual({ eventType: 'order.created', payload: { orderId: 1 } })
  })

  it('turns a problem detail into an ApiError', async () => {
    vi.stubGlobal(
      'fetch',
      respond(400, { title: 'Bad Request', detail: 'Some fields are invalid.', errors: { url: 'must not be blank' } }),
    )

    const error = await api.createEndpoint({ url: '' }).catch((failure: unknown) => failure)

    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).message).toBe('Some fields are invalid.')
    expect((error as ApiError).problem?.errors?.url).toBe('must not be blank')
  })

  it('announces a rejected API key so the app can ask for a new one', async () => {
    vi.stubGlobal('fetch', respond(401, { title: 'Unauthorized' }))
    const listener = vi.fn()
    window.addEventListener(UNAUTHORIZED_EVENT, listener)

    await expect(api.stats()).rejects.toThrow(ApiError)

    expect(listener).toHaveBeenCalledOnce()
    window.removeEventListener(UNAUTHORIZED_EVENT, listener)
  })

  it('builds the delivery list query from the filter', async () => {
    const fetch = respond(200, { items: [], nextCursor: null })
    vi.stubGlobal('fetch', fetch)

    await api.listDeliveries({ status: 'failed', limit: 25 })

    expect(fetch.mock.calls[0][0]).toBe('/api/v1/deliveries?status=failed&limit=25')
  })
})
