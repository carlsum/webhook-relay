import type {
  DeliveryDetail,
  DeliveryStatus,
  DeliverySummary,
  Endpoint,
  EndpointWithSecret,
  NewEndpoint,
  Page,
  Problem,
  PublishedMessage,
  Stats,
} from './types'

const API_KEY_STORAGE = 'webhook-relay.api-key'

/** Fired on window when the API rejects the stored key, so the app can ask for a new one. */
export const UNAUTHORIZED_EVENT = 'webhook-relay:unauthorized'

export class ApiError extends Error {
  readonly status: number
  readonly problem: Problem | undefined

  constructor(status: number, message: string, problem?: Problem) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.problem = problem
  }
}

export function getApiKey(): string | null {
  try {
    return localStorage.getItem(API_KEY_STORAGE)
  } catch {
    return null
  }
}

export function setApiKey(key: string | null): void {
  try {
    if (key) {
      localStorage.setItem(API_KEY_STORAGE, key)
    } else {
      localStorage.removeItem(API_KEY_STORAGE)
    }
  } catch {
    // Storage can be unavailable (private mode); the key then lasts until the page reloads.
  }
}

type RequestOptions = {
  method?: string
  body?: unknown
  headers?: Record<string, string>
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const headers = new Headers(options.headers)
  const key = getApiKey()
  if (key) {
    headers.set('Authorization', `Bearer ${key}`)
  }
  if (options.body !== undefined) {
    headers.set('Content-Type', 'application/json')
  }

  const response = await fetch(`/api/v1${path}`, {
    method: options.method ?? 'GET',
    headers,
    body: options.body === undefined ? undefined : JSON.stringify(options.body),
  })

  if (!response.ok) {
    let problem: Problem | undefined
    try {
      problem = (await response.json()) as Problem
    } catch {
      // Not a JSON problem response.
    }
    if (response.status === 401) {
      window.dispatchEvent(new Event(UNAUTHORIZED_EVENT))
    }
    const message = problem?.detail ?? problem?.title ?? `Request failed with status ${response.status}`
    throw new ApiError(response.status, message, problem)
  }
  if (response.status === 204) {
    return undefined as T
  }
  return (await response.json()) as T
}

export const api = {
  stats: () => request<Stats>('/stats'),

  listEndpoints: () => request<Endpoint[]>('/endpoints'),
  getEndpoint: (id: string) => request<EndpointWithSecret>(`/endpoints/${id}`),
  createEndpoint: (endpoint: NewEndpoint) =>
    request<EndpointWithSecret>('/endpoints', { method: 'POST', body: endpoint }),
  setEndpointEnabled: (id: string, enabled: boolean) =>
    request<Endpoint>(`/endpoints/${id}`, { method: 'PATCH', body: { enabled } }),
  deleteEndpoint: (id: string) => request<void>(`/endpoints/${id}`, { method: 'DELETE' }),

  sendMessage: (eventType: string, payload: unknown, idempotencyKey?: string) =>
    request<PublishedMessage>('/messages', {
      method: 'POST',
      body: { eventType, payload },
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined,
    }),

  listDeliveries: (filter: { status?: DeliveryStatus; before?: string; limit?: number } = {}) => {
    const query = new URLSearchParams()
    if (filter.status) query.set('status', filter.status)
    if (filter.before) query.set('before', filter.before)
    if (filter.limit) query.set('limit', String(filter.limit))
    const suffix = query.size > 0 ? `?${query}` : ''
    return request<Page<DeliverySummary>>(`/deliveries${suffix}`)
  },
  getDelivery: (id: string) => request<DeliveryDetail>(`/deliveries/${id}`),
  retryDelivery: (id: string) => request<DeliverySummary>(`/deliveries/${id}/retry`, { method: 'POST' }),
}
