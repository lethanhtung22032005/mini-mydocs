import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { useEffect, type ReactNode } from 'react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import App from '../App'

const pdf = vi.hoisted(() => ({ locked: false, originalWidth: 600 }))

vi.mock('../documents/pdf', () => ({
  Document: (props: {
    children: ReactNode
    suspense?: boolean
    onLoadSuccess: (d: { numPages: number }) => void
    onPassword?: () => void
  }) => {
    const { onLoadSuccess, onPassword } = props
    useEffect(() => {
      if (!pdf.locked) return onLoadSuccess({ numPages: 5 })
      onPassword?.()
    }, [onLoadSuccess, onPassword])
    // react-pdf 11 mặc định dùng Suspense, làm cả trang nhấp nháy "Đang tải…" liên tục (thấy trên trình duyệt thật)
    return <div>{props.suspense === false ? props.children : 'phải đặt suspense={false}'}</div>
  },
  Page: (props: {
    pageNumber: number
    width?: number
    scale: number
    onLoadSuccess?: (p: { originalWidth: number }) => void
    customTextRenderer?: (item: { str: string }) => string
  }) => {
    const { onLoadSuccess } = props
    useEffect(() => onLoadSuccess?.({ originalWidth: pdf.originalWidth }), [onLoadSuccess])
    const text = props.customTextRenderer?.({ str: 'Thời hạn thuê 12 tháng' })
    return (
      <div data-testid="page">
        {`trang ${props.pageNumber} rộng ${props.width} tỉ lệ ${props.scale}`}
        {text && <span data-testid="text" dangerouslySetInnerHTML={{ __html: text }} />}
      </div>
    )
  },
}))

let calls: { key: string; params?: unknown }[]
let doc: Record<string, unknown>
let failures: Record<string, number>
let errorBody: unknown
let hold: Promise<void> | undefined

const adapter: AxiosAdapter = async (config) => {
  const key = `${config.method!.toUpperCase()} ${config.url}`
  calls.push({ key, params: config.params })
  const reply = (data: unknown, status = 200) =>
    ({ status, data, config, headers: {}, statusText: '' }) as AxiosResponse
  if (failures[key]) {
    throw new AxiosError('lỗi', undefined, config, null, reply(errorBody, failures[key]))
  }
  if (key === 'POST /auth/refresh') return reply({ accessToken: 't' })
  if (key === 'GET /auth/me') return reply({ id: 1, email: 'a@b.c', fullName: 'An', hasAvatar: false })
  if (key === 'GET /documents/3') {
    const read = doc // máy chủ đọc lúc nhận request, phản hồi có thể về muộn
    await hold
    return reply(read)
  }
  if (key === 'PATCH /documents/3') {
    doc = { ...doc, ...(JSON.parse(config.data as string) as object) }
    return reply(doc)
  }
  if (key === 'GET /documents/3/file') return reply(new Blob(['%PDF']))
  if (key === 'GET /documents/3/summary') {
    return reply({
      overview: 'Tổng quan',
      keyPoints: [{ point: 'Ý', pages: [4] }],
      keywords: [],
      createdAt: doc.createdAt,
    })
  }
  if (key === 'GET /documents/3/chat') return reply({ sessionId: 1, messages: [] })
  return reply({}, 200)
}

beforeEach(() => {
  calls = []
  failures = {}
  errorBody = { message: 'Lỗi máy chủ' }
  hold = undefined
  pdf.locked = false
  pdf.originalWidth = 600
  doc = {
    id: 3,
    title: 'Hợp đồng',
    originalName: 'Hợp đồng.pdf',
    category: { id: 7, name: 'Công việc', color: '#4F46E5' },
    pageCount: 5,
    sizeBytes: 2 * 1024 * 1024,
    status: 'READY',
    errorMessage: null,
    createdAt: '2026-12-01T10:00:00Z',
    favorite: false,
    tags: [],
  }
  URL.createObjectURL = vi.fn(() => 'blob:pdf')
  URL.revokeObjectURL = vi.fn()
  api.defaults.adapter = adapter
})
afterEach(cleanup)

const open = (path = '/documents/3') =>
  render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  )
const page = async (text: RegExp) => waitFor(() => expect(screen.getByTestId('page').textContent).toMatch(text))
const press = (name: string) => fireEvent.click(screen.getByRole('button', { name }))
const jump = (value: string) => {
  const input = screen.getByLabelText('Trang đang xem')
  fireEvent.change(input, { target: { value } })
  fireEvent.submit(input.closest('form')!)
}

describe('Chi tiết tài liệu', () => {
  it('hiện tag dẫn tới danh sách đã lọc, bấm sao để đánh dấu yêu thích', async () => {
    doc.tags = [{ id: 5, name: 'Java' }]
    render(
      <MemoryRouter initialEntries={['/documents/3']}>
        <App />
      </MemoryRouter>,
    )
    expect((await screen.findByRole('link', { name: 'Java' })).getAttribute('href')).toBe('/documents?tagId=5')
    fireEvent.click(screen.getByRole('button', { name: 'Đánh dấu yêu thích' }))
    await screen.findByRole('button', { name: 'Bỏ yêu thích' })
    expect(doc.favorite).toBe(true)
  })

  it('đang hỏi trạng thái mà bấm sao thì phản hồi cũ về muộn không bỏ dấu sao', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    doc = { ...doc, status: 'PROCESSING' }
    open()
    await screen.findByText('Đang xử lý')
    let release = () => {}
    hold = new Promise((resolve) => (release = resolve))
    await act(async () => {
      await vi.advanceTimersByTimeAsync(3100)
    })
    expect(calls.filter((c) => c.key === 'GET /documents/3')).toHaveLength(2)
    hold = undefined
    press('Đánh dấu yêu thích')
    await screen.findByRole('button', { name: 'Bỏ yêu thích' })
    release()
    await act(async () => {
      await vi.advanceTimersByTimeAsync(100)
    })
    expect(screen.queryByRole('button', { name: 'Bỏ yêu thích' })).toBeTruthy()
    vi.useRealTimers()
  })

  it('hiện thông tin và trang đầu', async () => {
    open()
    await screen.findByRole('heading', { level: 1, name: 'Hợp đồng' })
    await page(/trang 1 /)
    await waitFor(() => expect(document.title).toBe('Hợp đồng – Mini MyDocs'))
    for (const text of ['Công việc', '5 trang', '2.0 MB', 'Sẵn sàng']) expect(screen.getByText(text)).toBeTruthy()
    expect(screen.getByText('/ 5')).toBeTruthy()
  })

  it('chuyển trang bằng nút và ô nhập, không vượt phạm vi', async () => {
    open()
    await page(/trang 1 /)
    expect((screen.getByRole('button', { name: 'Trang trước' }) as HTMLButtonElement).disabled).toBe(true)
    press('Trang sau')
    await page(/trang 2 /)
    jump('5')
    await page(/trang 5 /)
    expect((screen.getByRole('button', { name: 'Trang sau' }) as HTMLButtonElement).disabled).toBe(true)
    jump('99')
    await page(/trang 5 /)
    expect((screen.getByLabelText('Trang đang xem') as HTMLInputElement).value).toBe('5')
  })

  it('mở đúng trang theo ?page=n, ngoài phạm vi thì về trang 1', async () => {
    open('/documents/3?page=4')
    await page(/trang 4 /)
    cleanup()
    open('/documents/3?page=40')
    await page(/trang 1 /)
  })

  it('phóng to thu nhỏ trong khoảng 50–200% và vừa chiều rộng', async () => {
    open()
    await page(/tỉ lệ 1$/)
    expect(screen.getByTestId('page').textContent).not.toContain('rộng undefined')
    press('Phóng to')
    await page(/rộng undefined tỉ lệ 1\.25/)
    for (let i = 0; i < 6; i++) press('Phóng to')
    await page(/tỉ lệ 2$/)
    for (let i = 0; i < 9; i++) press('Thu nhỏ')
    await page(/tỉ lệ 0\.5$/)
    press('Vừa chiều rộng')
    await page(/tỉ lệ 1$/)
  })

  it('tải về bản gốc', async () => {
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
    open()
    await page(/trang 1 /)
    press('Tải về (PDF)')
    await waitFor(() => expect(click).toHaveBeenCalled())
    expect(calls.at(-1)).toEqual({ key: 'GET /documents/3/file', params: { download: true } })
    click.mockRestore()
  })

  it('tài liệu không tồn tại thì báo và có đường quay lại', async () => {
    failures['GET /documents/3'] = 404
    open()
    await screen.findByText('Không tìm thấy tài liệu.')
    await waitFor(() => expect(document.title).toBe('Tài liệu – Mini MyDocs'))
    expect(screen.getByRole('link', { name: 'Về Tài liệu của tôi' })).toBeTruthy()
  })

  it('tài liệu xử lý lỗi vẫn xem được file và thấy lý do', async () => {
    doc = { ...doc, status: 'FAILED', errorMessage: 'PDF này là bản scan' }
    open()
    await screen.findByText('PDF này là bản scan')
    await page(/trang 1 /)
  })

  it('lỗi tải file thì thử lại được', async () => {
    failures['GET /documents/3/file'] = 500
    open()
    await screen.findByRole('button', { name: 'Thử lại' })
    failures = {}
    press('Thử lại')
    await page(/trang 1 /)
  })

  it('PDF đặt mật khẩu thì báo, không hỏi mật khẩu', async () => {
    pdf.locked = true
    open()
    await screen.findByText('PDF này được đặt mật khẩu nên không xem được ở đây. Bạn có thể tải về.')
  })

  it('lỗi khi tải file (body là Blob) vẫn hiện đúng thông báo của máy chủ', async () => {
    failures['GET /documents/3/file'] = 404
    errorBody = new Blob([JSON.stringify({ message: 'Không tìm thấy file.' })], { type: 'application/json' })
    open()
    await screen.findByText('Không tìm thấy file.')
  })

  it('đang xử lý: lỗi mạng một lần vẫn hỏi tiếp, bị xóa thì báo không tìm thấy', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    doc = { ...doc, status: 'PROCESSING' }
    open()
    await screen.findByText('Đang xử lý')
    failures['GET /documents/3'] = 500
    await vi.advanceTimersByTimeAsync(3100)
    failures = {}
    doc = { ...doc, status: 'UPLOADED' }
    await vi.advanceTimersByTimeAsync(3100)
    await screen.findByText('Đã tải lên')
    failures['GET /documents/3'] = 404
    await vi.advanceTimersByTimeAsync(3100)
    await screen.findByText('Không tìm thấy tài liệu.')
    vi.useRealTimers()
  })

  it('đang "Vừa" thì phóng to, thu nhỏ tính từ cỡ đang thấy', async () => {
    pdf.originalWidth = 400 // khung 600 nên đang hiện ở 150%
    open()
    await page(/trang 1 /)
    await act(async () => {}) // chờ trang báo bề rộng gốc
    press('Phóng to')
    await page(/tỉ lệ 1\.75$/)
    press('Vừa chiều rộng')
    press('Thu nhỏ')
    await page(/tỉ lệ 1\.25$/)
  })

  it('mở từ nguồn ở AI Chat hay kết quả tìm kiếm thì tô sáng đoạn trích ở đúng trang', async () => {
    render(
      <MemoryRouter
        initialEntries={[
          { pathname: '/documents/3', search: '?page=2', state: { excerpt: '…Thời hạn thuê 12 tháng…' } },
        ]}
      >
        <App />
      </MemoryRouter>,
    )
    expect((await screen.findByTestId('text')).innerHTML).toBe('<mark>Thời hạn thuê 12 tháng</mark>')
    fireEvent.click(screen.getByRole('button', { name: 'Trang sau' }))
    await waitFor(() => expect(screen.queryByTestId('text')).toBeNull())
  })

  it('tài liệu sẵn sàng có tóm tắt, bấm số trang thì viewer nhảy tới', async () => {
    open()
    await page(/trang 1 /)
    fireEvent.click(await screen.findByRole('button', { name: 'Trang 4' }))
    await page(/trang 4 /)
  })

  it('chưa sẵn sàng thì chưa tải tóm tắt', async () => {
    doc = { ...doc, status: 'FAILED', errorMessage: 'PDF này là bản scan' }
    open()
    await screen.findByText('Tóm tắt và hỏi đáp dùng được khi tài liệu ở trạng thái Sẵn sàng.')
    expect(calls.map((c) => c.key)).not.toContain('GET /documents/3/summary')
  })

  it('tab Hỏi đáp chỉ tải khi mở, đổi tab không tải lại', async () => {
    open()
    await screen.findByRole('button', { name: 'Trang 4' })
    const chats = () => calls.filter((c) => c.key === 'GET /documents/3/chat').length
    expect(chats()).toBe(0)
    fireEvent.click(screen.getByRole('tab', { name: 'Hỏi đáp' }))
    await screen.findByLabelText('Câu hỏi')
    fireEvent.click(screen.getByRole('tab', { name: 'Tóm tắt' }))
    fireEvent.click(screen.getByRole('tab', { name: 'Hỏi đáp' }))
    expect(chats()).toBe(1)
  })

  it('bản scan nhận dạng xong thì trình xem tải lại bản có chữ', async () => {
    doc = { ...doc, status: 'PROCESSING', ocr: false }
    await open()
    await waitFor(() => expect(calls.filter((c) => c.key === 'GET /documents/3/file').length).toBe(1))
    doc = { ...doc, status: 'READY', ocr: true }
    await screen.findByRole('button', { name: 'Tải bản có chữ' }, { timeout: 8000 })
    await waitFor(() => expect(calls.filter((c) => c.key === 'GET /documents/3/file').length).toBe(2))
  })

  it('file Word đang chuyển đổi thì chưa gọi trình xem', async () => {
    doc = { ...doc, originalName: 'Hợp đồng.docx', status: 'PROCESSING' }
    open()
    await screen.findByText('Đang chuyển file Word sang PDF để xem…')
    expect(calls.some((c) => c.key === 'GET /documents/3/file')).toBe(false)
  })

  it('tải về file Word giữ đúng tên gốc', async () => {
    doc = { ...doc, originalName: 'Hợp đồng.docx' }
    const names: string[] = []
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      names.push(this.download)
    })
    open()
    expect(await screen.findByText('Word (.docx)')).toBeTruthy()
    fireEvent.click(await screen.findByRole('button', { name: 'Tải về (.docx)' }))
    await waitFor(() => expect(names).toEqual(['Hợp đồng.docx']))
    expect(calls.at(-1)).toEqual({ key: 'GET /documents/3/file', params: { download: true } })
    click.mockRestore()
  })

  it('file Word sẵn sàng thì tải được cả bản PDF đã chuyển đổi', async () => {
    doc = { ...doc, originalName: 'Hợp đồng.doc' }
    const names: string[] = []
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      names.push(this.download)
    })
    open()
    fireEvent.click(await screen.findByRole('button', { name: 'Tải bản PDF' }))
    await waitFor(() => expect(names).toEqual(['Hợp đồng.pdf']))
    expect(calls.at(-1)).toEqual({ key: 'GET /documents/3/file', params: undefined })
    click.mockRestore()
  })

  it('file Word chưa chuyển đổi xong thì chưa có nút tải bản PDF', async () => {
    doc = { ...doc, originalName: 'Hợp đồng.docx', status: 'FAILED', errorMessage: 'Không đổi được' }
    open()
    await screen.findByRole('button', { name: 'Tải về (.docx)' })
    expect(screen.queryByRole('button', { name: 'Tải bản PDF' })).toBeNull()
  })
})
