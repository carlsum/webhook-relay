const relative = new Intl.RelativeTimeFormat(undefined, { numeric: 'auto' })

const UNITS: [Intl.RelativeTimeFormatUnit, number][] = [
  ['day', 86_400],
  ['hour', 3_600],
  ['minute', 60],
  ['second', 1],
]

/** "3 minutes ago", "in 20 seconds". */
export function fromNow(iso: string, now: Date = new Date()): string {
  const seconds = Math.round((new Date(iso).getTime() - now.getTime()) / 1000)
  for (const [unit, size] of UNITS) {
    if (Math.abs(seconds) >= size || unit === 'second') {
      return relative.format(Math.round(seconds / size), unit)
    }
  }
  return iso
}

export function dateTime(iso: string): string {
  return new Date(iso).toLocaleString()
}

export function shortId(id: string): string {
  return id.slice(-8)
}

export function messageOf(error: unknown): string {
  return error instanceof Error ? error.message : String(error)
}
