// Shapes of the JSON returned by the Spring Boot API (see the controllers in src/main/java).

export type DeliveryStatus = 'pending' | 'succeeded' | 'failed'

export type Endpoint = {
  id: string
  url: string
  description: string | null
  eventTypes: string[] | null
  enabled: boolean
  createdAt: string
}

export type EndpointWithSecret = Endpoint & { secret: string }

export type NewEndpoint = {
  url: string
  description?: string
  eventTypes?: string[]
}

export type PublishedMessage = {
  id: string
  eventType: string
  createdAt: string
  deliveryCount: number
}

export type DeliverySummary = {
  id: string
  messageId: string
  endpointId: string
  endpointUrl: string
  eventType: string
  status: DeliveryStatus
  attempts: number
  lastStatusCode: number | null
  nextAttemptAt: string | null
  createdAt: string
  updatedAt: string
}

export type DeliveryAttempt = {
  attempt: number
  statusCode: number | null
  error: string | null
  responseBody: string | null
  durationMs: number
  createdAt: string
}

export type DeliveryDetail = DeliverySummary & {
  lastError: string | null
  payload: unknown
  attemptHistory: DeliveryAttempt[]
}

export type Page<T> = {
  items: T[]
  nextCursor: string | null
}

export type Stats = {
  endpoints: number
  last24Hours: Record<DeliveryStatus, number>
}

/** An RFC 9457 problem detail, the API's error format. */
export type Problem = {
  title?: string
  status?: number
  detail?: string
  errors?: Record<string, string>
}
