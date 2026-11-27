import type { DeliveryStatus } from '../types.ts'

export function StatusBadge({ status }: { status: DeliveryStatus }) {
  return <span className={`badge badge-${status}`}>{status}</span>
}
