import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api, onSessionExpired, setAccessToken } from './client'
import { errorMessage } from './errors'
import { postStream } from './stream'

const encoder = new TextEncoder()
/** Phản hồi SSE cắt thành các mẩu byte tùy ý, kể cả giữa một ký tự tiếng Việt. */
function sse(text: string, size = 3) {
  const bytes = encoder.encode(text)
  return new Response(
    new ReadableStream({
      start(c) {
        for (let i = 0; i < bytes.length; i += size) c.enqueue(bytes.slice(i, i + size))
        c.close()
      },
    }),
    { headers: { 'Content-Type': 'text/event-stream' } },
  )
}

const fetching = vi.fn<(url: string, init: RequestInit) => Promise<Response>>()
const run = (deltas: string[] = []) =>
  postStream<{ answer: string }>('/x', { question: 'q' }, new AbortController().signal, (t) => deltas.push(t))

beforeEach(() => {
  vi.stubGlobal('fetch', fetching)
  setAccessToken('cu')
})
afterEach(() => {
  fetching.mockReset()
  vi.unstubAllGlobals()
  setAccessToken(null)
  onSessionExpired(() => {})
})

describe('postStream', () => {
  it('ghép các sự kiện bị cắt mẩu, bỏ dòng ping, trả dữ liệu của done', async () => {
    fetching.mockResolvedValue(
      sse(
        ':ping\n\nevent:delta\ndata:{"text":"Mười "}\n\nevent:delta\ndata:{"text":"hai"}\n\nevent:done\ndata:{"answer":"Mười hai."}\n\n',
      ),
    )
    const deltas: string[] = []

    await expect(run(deltas)).resolves.toEqual({ answer: 'Mười hai.' })
    expect(deltas).toEqual(['Mười ', 'hai'])
    const [url, init] = fetching.mock.calls[0]
    expect(url).toBe('/api/x')
    expect(new Headers(init.headers).get('Authorization')).toBe('Bearer cu')
    expect(init.body).toBe('{"question":"q"}')
  })

  it('có kết quả hoặc lỗi thì đóng kết nối, không để dòng treo', async () => {
    for (const last of ['event:done\ndata:{"answer":"x"}\n\n', 'event:error\ndata:{"message":"lỗi"}\n\n']) {
      const cancel = vi.fn()
      const body = new ReadableStream({ start: (c) => c.enqueue(encoder.encode(last)), cancel })
      fetching.mockResolvedValueOnce(new Response(body))
      await run().catch(() => {})
      expect(cancel).toHaveBeenCalled()
    }
  })

  it('sự kiện error và phản hồi lỗi JSON đều cho ra thông báo của máy chủ', async () => {
    fetching.mockResolvedValueOnce(sse('event:error\ndata:{"code":"AI_UNAVAILABLE","message":"AI đang bận."}\n\n'))
    await expect(run().catch(errorMessage)).resolves.toBe('AI đang bận.')

    fetching.mockResolvedValueOnce(Response.json({ message: 'Tài liệu chưa sẵn sàng.' }, { status: 409 }))
    await expect(run().catch(errorMessage)).resolves.toBe('Tài liệu chưa sẵn sàng.')
  })

  it('dòng đứt trước done thì báo lỗi', async () => {
    fetching.mockResolvedValue(sse('event:delta\ndata:{"text":"nửa"}\n\n'))
    await expect(run()).rejects.toThrow()
  })

  it('401 thì làm mới token rồi gửi lại một lần', async () => {
    api.defaults.adapter = async (config) => ({
      status: 200,
      data: { accessToken: 'moi' },
      config,
      headers: {},
      statusText: '',
    })
    fetching.mockResolvedValueOnce(new Response(null, { status: 401 }))
    fetching.mockResolvedValueOnce(sse('event:done\ndata:{"answer":"a"}\n\n'))

    await expect(run()).resolves.toEqual({ answer: 'a' })
    expect(new Headers(fetching.mock.calls[1][1].headers).get('Authorization')).toBe('Bearer moi')
  })

  it('làm mới cũng 401 thì hết phiên', async () => {
    const expired = vi.fn()
    onSessionExpired(expired)
    const { AxiosError } = await import('axios')
    api.defaults.adapter = async (config) => {
      throw new AxiosError('x', undefined, config, null, { status: 401, data: {}, config, headers: {}, statusText: '' })
    }
    fetching.mockResolvedValue(new Response(null, { status: 401 }))

    await expect(run()).rejects.toThrow()
    expect(expired).toHaveBeenCalled()
    expect(fetching).toHaveBeenCalledTimes(1)
  })
})
