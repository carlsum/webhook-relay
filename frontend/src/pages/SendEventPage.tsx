import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { api } from '../api.ts'
import { messageOf, shortId } from '../format.ts'
import type { PublishedMessage } from '../types.ts'

const EXAMPLE_PAYLOAD = `{
  "orderId": 42,
  "total": 99.5,
  "currency": "EUR"
}`

export function SendEventPage() {
  const [eventType, setEventType] = useState('order.created')
  const [payload, setPayload] = useState(EXAMPLE_PAYLOAD)
  const [idempotencyKey, setIdempotencyKey] = useState('')
  const [error, setError] = useState<string>()
  const [result, setResult] = useState<PublishedMessage>()
  const [sending, setSending] = useState(false)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError(undefined)
    setResult(undefined)

    let parsed: unknown
    try {
      parsed = JSON.parse(payload)
    } catch {
      setError('The payload is not valid JSON.')
      return
    }
    if (parsed === null || typeof parsed !== 'object' || Array.isArray(parsed)) {
      setError('The payload must be a JSON object.')
      return
    }

    setSending(true)
    try {
      setResult(await api.sendMessage(eventType.trim(), parsed, idempotencyKey.trim() || undefined))
    } catch (failure) {
      setError(messageOf(failure))
    } finally {
      setSending(false)
    }
  }

  return (
    <>
      <h1>Send event</h1>
      <p className="muted">
        Publishes an event the way a client would with <code>POST /api/v1/messages</code>. It is delivered to every
        enabled endpoint subscribed to its type.
      </p>
      <form className="card form-grid" onSubmit={submit}>
        <label>
          Event type
          <input value={eventType} onChange={(e) => setEventType(e.target.value)} required />
        </label>
        <label>
          Payload (JSON object)
          <textarea rows={8} value={payload} onChange={(e) => setPayload(e.target.value)} spellCheck={false} />
        </label>
        <label>
          <span>
            Idempotency key <span className="muted">(optional: sending again with the same key won't send twice)</span>
          </span>
          <input value={idempotencyKey} onChange={(e) => setIdempotencyKey(e.target.value)} />
        </label>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        {result && (
          <p className="success" role="status">
            Event …{shortId(result.id)} accepted:{' '}
            {result.deliveryCount === 0
              ? 'no enabled endpoint subscribes to this event type.'
              : `delivering to ${result.deliveryCount} ${result.deliveryCount === 1 ? 'endpoint' : 'endpoints'}.`}{' '}
            <Link to="/deliveries">View deliveries</Link>
          </p>
        )}
        <div>
          <button type="submit" disabled={sending}>
            {sending ? 'Sending…' : 'Send event'}
          </button>
        </div>
      </form>
    </>
  )
}
