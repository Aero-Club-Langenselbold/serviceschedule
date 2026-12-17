import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { effectScope } from 'vue'

type Channel = { send: (text: string) => void, end: () => void, signal: AbortSignal, headers: Record<string, string>, url: string }
let channels: Channel[]
let refused: boolean
let scope: ReturnType<typeof effectScope>

beforeEach(() => {
  vi.useFakeTimers()
  channels = []
  refused = false
  scope = effectScope()
  vi.stubGlobal('fetch', vi.fn(async (url: string, { signal, headers }: any) => {
    if (refused) return { ok: false, body: null }
    const body = new ReadableStream({
      start: (controller) => {
        channels.push({ url, signal, headers, send: text => controller.enqueue(new TextEncoder().encode(text)), end: () => controller.close() })
        signal.addEventListener('abort', () => controller.error(new Error('aborted')))
      }
    })
    return { ok: true, body }
  }))
})
afterEach(() => {
  scope.stop()
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

const follow = async () => {
  const refresh = vi.fn()
  const onSignal = vi.fn()
  const channel = scope.run(() => useLiveChannel('/events/e1/stream', { refresh, onSignal }))!
  channel.open()
  await vi.advanceTimersByTimeAsync(0)
  return { ...channel, refresh, onSignal }
}

it('passes on signals, also in pieces, and refreshes once connected', async () => {
  const { refresh, onSignal, connected } = await follow()
  expect(channels[0]!.headers.Authorization).toMatch(/^Bearer /)
  expect(channels[0]!.url).not.toContain('token')
  channels[0]!.send('event:connected\ndata:\n\n:\n\nevent:atten')
  channels[0]!.send('dance\ndata:1')
  channels[0]!.send('2\n\n')
  await vi.advanceTimersByTimeAsync(0)
  expect(connected.value).toBe(true)
  expect(refresh).toHaveBeenCalledTimes(1)
  expect(onSignal.mock.calls).toEqual([['attendance', '12']])
})

it('connects anew when the channel ends', async () => {
  const { refresh, delayed } = await follow()
  channels[0]!.send('event:connected\ndata:\n\n')
  await vi.advanceTimersByTimeAsync(0)
  channels[0]!.end()
  await vi.advanceTimersByTimeAsync(2000)
  expect(channels).toHaveLength(2)
  channels[1]!.send('event:connected\ndata:\n\n')
  await vi.advanceTimersByTimeAsync(0)
  expect(refresh).toHaveBeenCalledTimes(2)
  expect(delayed.value).toBe(false)
})

it('refreshes every ten seconds without a channel until there is one', async () => {
  refused = true
  const { refresh, delayed } = await follow()
  await vi.advanceTimersByTimeAsync(30_000)
  expect(refresh).toHaveBeenCalledTimes(3)
  expect(delayed.value).toBe(true)
  refused = false
  await vi.advanceTimersByTimeAsync(10_000)
  channels[0]!.send('event:connected\ndata:\n\n')
  await vi.advanceTimersByTimeAsync(0)
  expect(delayed.value).toBe(false)
})

it('gives up a connection that went quiet and stops with the page', async () => {
  await follow()
  channels[0]!.send('event:connected\ndata:\n\n')
  await vi.advanceTimersByTimeAsync(50_000)
  expect(channels[0]!.signal.aborted).toBe(true)
  expect(channels).toHaveLength(2)
  scope.stop()
  expect(channels[1]!.signal.aborted).toBe(true)
  await vi.advanceTimersByTimeAsync(60_000)
  expect(channels).toHaveLength(2)
})
