import { AxiosError, type AxiosResponse } from 'axios'
import { authorizedFetch } from './client'

/**
 * POST nhận về dòng SSE: `delta` gọi `onDelta`, `done` là kết quả. Lỗi của máy chủ (JSON hoặc sự kiện `error`)
 * ném dạng AxiosError để `errorMessage` đọc được như mọi lỗi khác.
 */
export async function postStream<T>(
  path: string,
  body: unknown,
  signal: AbortSignal,
  onDelta: (text: string) => void,
): Promise<T> {
  const response = await authorizedFetch(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Accept: 'text/event-stream, application/json' },
    body: JSON.stringify(body),
    signal,
  })
  if (!response.ok || !response.body) {
    throw serverError(await response.json().catch(() => ({})), response.status)
  }
  const reader = response.body.getReader()
  try {
    const decoder = new TextDecoder()
    let buffer = ''
    for (;;) {
      const { value, done } = await reader.read()
      if (done) throw new Error('Dòng trả lời bị đứt')
      buffer += decoder.decode(value, { stream: true })
      const blocks = buffer.split('\n\n')
      buffer = blocks.pop()!
      for (const block of blocks) {
        const lines = block.split('\n')
        const field = (name: string) => lines.find((line) => line.startsWith(name))?.slice(name.length)
        const event = field('event:')
        const data = field('data:')
        if (!event || data === undefined) continue // dòng ping
        if (event === 'delta') onDelta((JSON.parse(data) as { text: string }).text)
        if (event === 'done') return JSON.parse(data) as T
        if (event === 'error') throw serverError(JSON.parse(data), 503)
      }
    }
  } finally {
    void reader.cancel().catch(() => {}) // đứt giữa chừng thì cancel cũng ném lỗi
  }
}

function serverError(data: unknown, status: number) {
  return new AxiosError('Lỗi từ máy chủ', undefined, undefined, null, { data, status } as AxiosResponse)
}
