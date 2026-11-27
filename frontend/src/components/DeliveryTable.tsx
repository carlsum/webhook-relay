import { Link, useNavigate } from 'react-router'
import { dateTime, fromNow } from '../format.ts'
import type { DeliverySummary } from '../types.ts'
import { StatusBadge } from './StatusBadge.tsx'

export function DeliveryTable({ deliveries }: { deliveries: DeliverySummary[] | undefined }) {
  const navigate = useNavigate()

  if (!deliveries) {
    return <p className="muted">Loading…</p>
  }
  if (deliveries.length === 0) {
    return (
      <p className="muted">
        No deliveries yet. <Link to="/send">Send an event</Link> to create some.
      </p>
    )
  }
  return (
    <div className="table-scroll">
      <table>
        <thead>
          <tr>
            <th>Status</th>
            <th>Event</th>
            <th>Endpoint</th>
            <th className="number">Attempts</th>
            <th className="number">Last response</th>
            <th>Updated</th>
          </tr>
        </thead>
        <tbody>
          {deliveries.map((delivery) => (
            <tr key={delivery.id} className="clickable" onClick={() => navigate(`/deliveries/${delivery.id}`)}>
              <td>
                <StatusBadge status={delivery.status} />
              </td>
              <td>
                <Link to={`/deliveries/${delivery.id}`} onClick={(e) => e.stopPropagation()}>
                  {delivery.eventType}
                </Link>
              </td>
              <td className="truncate" title={delivery.endpointUrl}>
                {delivery.endpointUrl}
              </td>
              <td className="number">{delivery.attempts}</td>
              <td className="number">{delivery.lastStatusCode ?? '–'}</td>
              <td className="nowrap" title={dateTime(delivery.updatedAt)}>
                {delivery.status === 'pending' && delivery.nextAttemptAt
                  ? `retry ${fromNow(delivery.nextAttemptAt)}`
                  : fromNow(delivery.updatedAt)}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
