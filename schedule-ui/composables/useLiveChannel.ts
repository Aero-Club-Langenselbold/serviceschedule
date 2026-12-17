/**
 * Follows a live channel of the backend (package `live`): server-sent events that only say what changed, the page then asks
 * the ordinary endpoints. Read with `fetch`, as `EventSource` cannot send the token (which never belongs into an address).
 *
 * The server ends every channel after some minutes, so it is opened anew. `refresh` is called whenever something may have
 * been missed: after every connection, and every 10 seconds while there is none (e.g. a proxy that holds the signals back).
 */
const POLL_MS = 10_000
// the server sends a sign of life every 15 seconds; without any the connection is dead (e.g. after the device slept)
const SILENCE_MS = 40_000

export function useLiveChannel(path: string, { refresh, onSignal }: { refresh: () => void, onSignal: (name: string, data: string) => void }) {
  const baseURL = useRuntimeConfig().public.API_URL
  const userStore = useUserStore()
  const connected = ref(false)
  /** No channel for a while: the page is up to 10 seconds behind. */
  const delayed = ref(false)
  let controller: AbortController | null = null
  let lastSign = 0
  let retry: ReturnType<typeof setTimeout> | undefined
  let poll: ReturnType<typeof setInterval> | undefined

  const read = async (body: ReadableStream<Uint8Array>) => {
    const reader = body.pipeThrough(new TextDecoderStream() as ReadableWritablePair<string, Uint8Array>).getReader()
    let buffer = ''
    let name = ''
    while (true) {
      const { done, value } = await reader.read()
      if (done) return
      lastSign = Date.now()
      buffer += value
      const lines = buffer.split(/\r?\n/)
      buffer = lines.pop()!
      for (const line of lines) {
        if (line.startsWith('event:')) name = line.slice(6).trim()
        if (!line.startsWith('data:')) continue
        if (name === 'connected') {
          connected.value = true
          delayed.value = false
          refresh()
        } else {
          onSignal(name, line.slice(5).trim())
        }
      }
    }
  }

  const connect = async () => {
    const own = controller = new AbortController()
    lastSign = Date.now()
    let ended = false
    try {
      const response = await fetch(baseURL + path, { headers: { Authorization: `Bearer ${userStore.session?.token}`, Accept: 'text/event-stream' }, signal: own.signal })
      if (response.ok && response.body) {
        await read(response.body)
        ended = true
      }
    } catch {
      // closed on purpose or the network failed: the poll takes over
    }
    if (controller !== own) return
    // a channel that never said anything counts as failed; the others not all at once, they may have ended together
    const proper = ended && connected.value
    connected.value = false
    retry = setTimeout(connect, proper ? 500 + Math.random() * 1500 : POLL_MS)
  }

  const close = () => {
    const former = controller
    controller = null
    clearTimeout(retry)
    connected.value = false
    former?.abort()
  }

  /** Opens the channel (anew): what it tells depends on who somebody is, e.g. a participant after joining. */
  const open = () => {
    close()
    poll ??= setInterval(() => {
      if (connected.value && Date.now() - lastSign > SILENCE_MS) {
        open()
      } else if (!connected.value) {
        delayed.value = true
        refresh()
      }
    }, POLL_MS)
    connect()
  }

  const stop = () => {
    close()
    clearInterval(poll)
    poll = undefined
  }
  onScopeDispose(stop)

  return { connected, delayed, open, stop }
}
