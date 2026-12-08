import { describe, expect, it } from 'vitest'
import { parseEvent } from './sse.js'

describe('parseEvent', () => {
  it('reads the event name and JSON data', () => {
    expect(parseEvent('event:step\ndata: {"id":"write","status":"done"}')).toEqual({
      name: 'step',
      data: { id: 'write', status: 'done' },
    })
  })

  it('joins data split over several lines', () => {
    expect(parseEvent('event:result\ndata: {"a":\ndata: 1}').data).toEqual({ a: 1 })
  })

  it('ignores blocks without data', () => {
    expect(parseEvent(':keep-alive')).toBeNull()
  })
})
