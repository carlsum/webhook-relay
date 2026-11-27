import { describe, expect, it } from 'vitest'
import { fromNow } from './format.ts'

describe('fromNow', () => {
  const now = new Date('2026-01-01T12:00:00Z')

  it('describes past and future times in the largest fitting unit', () => {
    expect(fromNow('2026-01-01T11:57:00Z', now)).toBe('3 minutes ago')
    expect(fromNow('2026-01-01T12:00:20Z', now)).toBe('in 20 seconds')
    expect(fromNow('2025-12-30T12:00:00Z', now)).toBe('2 days ago')
  })
})
