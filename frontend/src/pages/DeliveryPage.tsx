import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { api } from '../api.ts'
import { StatusBadge } from '../components/StatusBadge.tsx'
import { dateTime, fromNow, messageOf } from '../format.ts'
import { useApi } from '../useApi.ts'

export function DeliveryPage() {
  const { id = '' } = useParams()
  const delivery = useApi(() => api.getDelivery(id), id, 3000)
  const [retrying, setRetrying] = useState(false)
  const [retryError, setRetryError] = useState<string>()

  async function retry() {
    setRetrying(true)
    setRetryError(undefined)
    try {
      await api.retryDelivery(id)
      delivery.reload()
    } catch (failure) {
      setRetryError(messageOf(failure))
    } finally {
      setRetrying(false)
    }
  }

  if (!delivery.data) {
    return delivery.error ? (
      <p className="error" role="alert">
        {delivery.error}
      </p>
    ) : (
      <p className="muted">Loading…</p>
    )
  }
  const d = delivery.data

  return (
    <>
      <p>
        <Link to="/deliveries">← Deliveries</Link>
      </p>
      <div className="page-header">
        <h1>{d.eventType}</h1>
        <StatusBadge status={d.status} />
        <button type="button" onClick={retry} disabled={d.status === 'pending' || retrying}>
          {d.status === 'failed' ? 'Retry now' : 'Send again'}
        </button>
      </div>
      {retryError && (
        <p className="error" role="alert">
          {retryError}
        </p>
      )}

      <dl className="facts">
        <dt>Endpoint</dt>
        <dd className="break">{d.endpointUrl}</dd>
        <dt>Message ID</dt>
        <dd>
          <code>{d.messageId}</code>
        </dd>
        <dt>Attempts</dt>
        <dd>{d.attempts}</dd>
        {d.nextAttemptAt && d.status === 'pending' && (
          <>
            <dt>Next attempt</dt>
            <dd title={dateTime(d.nextAttemptAt)}>{fromNow(d.nextAttemptAt)}</dd>
          </>
        )}
        {d.lastError && (
          <>
            <dt>Last error</dt>
            <dd className="error-text">{d.lastError}</dd>
          </>
        )}
        <dt>Created</dt>
        <dd>{dateTime(d.createdAt)}</dd>
      </dl>

      <section className="card">
        <h2>Payload</h2>
        <pre>{JSON.stringify(d.payload, null, 2)}</pre>
      </section>

      <section className="card">
        <h2>Attempts</h2>
        {d.attemptHistory.length === 0 ? (
          <p className="muted">Not sent yet.</p>
        ) : (
          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  <th className="number">#</th>
                  <th>When</th>
                  <th className="number">Status</th>
                  <th className="number">Time</th>
                  <th>Result</th>
                </tr>
              </thead>
              <tbody>
                {d.attemptHistory.map((attempt) => (
                  <tr key={attempt.attempt}>
                    <td className="number">{attempt.attempt}</td>
                    <td title={dateTime(attempt.createdAt)}>{fromNow(attempt.createdAt)}</td>
                    <td className="number">{attempt.statusCode ?? '–'}</td>
                    <td className="number">{attempt.durationMs} ms</td>
                    <td className="break">
                      {attempt.error ?? 'Delivered'}
                      {attempt.responseBody && <div className="muted response">{attempt.responseBody}</div>}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </>
  )
}
