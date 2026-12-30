import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import App from '../App'

let uploads: { name: string; categoryId: string | null; allowDuplicate: string | null }[]
let lists: number
let statuses: string[]
let duplicate: boolean
let holds: Record<string, Promise<void>>

const item = (status: string) => ({
  id: 1,
  title: 'Đang chờ',
  category: null,
  pageCount: null,
  sizeBytes: 10,
  status,
  errorMessage: null,
  createdAt: '2026-12-01T10:00:00Z',
  favorite: false,
  tags: [],
})

const adapter: AxiosAdapter = async (config) => {
  const reply = (data: unknown, status = 200) =>
    ({ status, data, config, headers: {}, statusText: '' }) as AxiosResponse
  const fail = (status: number, data: unknown) => new AxiosError('lỗi', undefined, config, null, reply(data, status))
  if (config.url === '/auth/refresh') return reply({ accessToken: 't' })
  if (config.url === '/auth/me') return reply({ id: 1, email: 'a@b.c', fullName: 'An', hasAvatar: false })
  if (config.url === '/categories') return reply({ items: [{ id: 7, name: 'Công việc', color: '#4F46E5' }] })
  if (config.url === '/tags') return reply({ items: [] })
  if (config.method === 'post' && config.url === '/documents') {
    const form = config.data as FormData
    const file = form.get('file') as File
    const allowDuplicate = (config.params?.allowDuplicate as boolean | undefined) ? 'true' : null
    uploads.push({ name: file.name, categoryId: form.get('categoryId') as string | null, allowDuplicate })
    await holds[file.name]
    if (duplicate && !allowDuplicate) {
      throw fail(409, { code: 'DUPLICATE_DOCUMENT', message: 'Tài liệu đã tồn tại', details: { title: 'Hợp đồng' } })
    }
    config.onUploadProgress?.({ loaded: 1, total: 2, bytes: 1, lengthComputable: true })
    return reply({ id: 2 }, 201)
  }
  const status = statuses[Math.min(lists++, statuses.length - 1)]
  return reply({ items: [item(status)], page: 0, size: 12, totalItems: 1, totalPages: 1 })
}

beforeEach(() => {
  uploads = []
  lists = 0
  statuses = ['READY']
  duplicate = false
  holds = {}
  api.defaults.adapter = adapter
})
afterEach(() => {
  cleanup()
  vi.useRealTimers()
})

const open = async (path = '/documents') => {
  render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  )
  await screen.findByText('Đang chờ')
}

const pdf = (name: string, content = '%PDF-1.4 x') => new File([content], name, { type: 'application/pdf' })
const choose = (...files: File[]) =>
  fireEvent.change(screen.getByLabelText('Chọn file PDF hoặc Word'), { target: { files } })
const line = async (name: string) => (await screen.findByText(name)).closest('li')!

describe('tải lên', () => {
  it('tải từng file kèm danh mục rồi làm mới danh sách', async () => {
    await open()
    fireEvent.change(await screen.findByLabelText('Danh mục cho file tải lên'), { target: { value: '7' } })
    const before = lists
    choose(pdf('a.pdf'), pdf('b.PDF'))
    await within(await line('a.pdf')).findByText('Đã tải lên')
    await within(await line('b.PDF')).findByText('Đã tải lên')
    expect(uploads.map((u) => [u.name, u.categoryId])).toEqual([
      ['a.pdf', '7'],
      ['b.PDF', '7'],
    ])
    await waitFor(() => expect(lists).toBeGreaterThan(before))
  })

  it('đang tải mà đóng trang thì trình duyệt hỏi lại, tải xong thì thôi', async () => {
    const leaving = () => {
      const event = new Event('beforeunload', { cancelable: true })
      window.dispatchEvent(event)
      return event.defaultPrevented
    }
    let release = () => {}
    holds['a.pdf'] = new Promise((resolve) => (release = resolve))
    await open()
    expect(leaving()).toBe(false)
    choose(pdf('a.pdf'))
    await waitFor(() => expect(uploads).toHaveLength(1))
    expect(leaving()).toBe(true)
    release()
    await within(await line('a.pdf')).findByText('Đã tải lên')
    expect(leaving()).toBe(false)
  })

  it('kéo thả cũng tải lên', async () => {
    await open()
    fireEvent.drop(screen.getByTestId('drop-zone'), { dataTransfer: { types: ['Files'], files: [pdf('keo.pdf')] } })
    await within(await line('keo.pdf')).findByText('Đã tải lên')
  })

  it('từ chối file sai loại hoặc quá lớn ngay ở trình duyệt', async () => {
    await open()
    const big = pdf('to.pdf')
    Object.defineProperty(big, 'size', { value: 20 * 1024 * 1024 + 1 })
    choose(pdf('ghi-chu.txt'), pdf('gia.pdf', 'MZ khong phai pdf'), big)
    await within(await line('ghi-chu.txt')).findByText('Chỉ hỗ trợ file PDF hoặc Word')
    await within(await line('gia.pdf')).findByText('Chỉ hỗ trợ file PDF hoặc Word')
    await within(await line('to.pdf')).findByText('File vượt quá 20 MB.')
    expect(uploads).toEqual([])
  })

  it('quá 10 file một lần thì không tải file nào', async () => {
    await open()
    choose(...Array.from({ length: 11 }, (_, i) => pdf(`${i}.pdf`)))
    await screen.findByText('Mỗi lần chỉ tải tối đa 10 file.')
    expect(uploads).toEqual([])
  })

  it('file trùng thì cảnh báo và cho vẫn tải lên', async () => {
    duplicate = true
    await open()
    choose(pdf('trung.pdf'))
    const row = await line('trung.pdf')
    await within(row).findByText('Tài liệu đã tồn tại: Hợp đồng')
    fireEvent.click(within(row).getByRole('button', { name: 'Vẫn tải lên' }))
    await within(row).findByText('Đã tải lên')
    expect(uploads.map((u) => u.allowDuplicate)).toEqual([null, 'true'])
  })
})

const hold = (name: string) => {
  let release = () => {}
  holds[name] = new Promise<void>((r) => (release = r))
  return () => release()
}
const go = (link: string) => fireEvent.click(screen.getByRole('link', { name: link }))

describe('hàng đợi tải lên', () => {
  it('một file không đọc được không làm kẹt các file sau', async () => {
    await open()
    const broken = pdf('hong.pdf')
    Object.defineProperty(broken, 'slice', { value: () => ({ text: () => Promise.reject(new Error('mất file')) }) })
    choose(broken, pdf('sau.pdf'))
    await within(await line('hong.pdf')).findByText('Không đọc được file.')
    await within(await line('sau.pdf')).findByText('Đã tải lên')
  })

  it('bấm đúp Vẫn tải lên khi hàng đợi bận chỉ gửi một lần', async () => {
    duplicate = true
    await open()
    choose(pdf('trung.pdf'))
    const button = await within(await line('trung.pdf')).findByRole('button', { name: 'Vẫn tải lên' })
    const release = hold('cham.pdf')
    choose(pdf('cham.pdf'))
    fireEvent.click(button)
    fireEvent.click(button)
    release()
    await within(await line('trung.pdf')).findByText('Đã tải lên')
    expect(uploads.filter((u) => u.name === 'trung.pdf' && u.allowDuplicate)).toHaveLength(1)
  })

  it('thả file ra ngoài vùng không làm trình duyệt mở file', async () => {
    await open()
    const dataTransfer = { types: ['Files'], files: [] }
    expect(fireEvent.dragOver(document.body, { dataTransfer })).toBe(false)
    expect(fireEvent.drop(document.body, { dataTransfer })).toBe(false)
  })

  it('sang trang khác rồi quay lại vẫn thấy tiến trình', async () => {
    const release = hold('a.pdf')
    await open()
    choose(pdf('a.pdf'))
    await screen.findByLabelText('Tiến trình a.pdf')
    go('Danh mục')
    go('Tài liệu của tôi')
    expect(await screen.findByLabelText('Tiến trình a.pdf')).toBeTruthy()
    release()
    await within(await line('a.pdf')).findByText('Đã tải lên')
  })

  it('đăng xuất thì file còn chờ không được tải lên nữa', async () => {
    const release = hold('a.pdf')
    await open()
    choose(pdf('a.pdf'), pdf('b.pdf'))
    await screen.findByLabelText('Tiến trình a.pdf')
    fireEvent.click(screen.getByRole('button', { name: /^Tài khoản:/ }))
    fireEvent.click(screen.getByRole('button', { name: 'Đăng xuất' }))
    await screen.findByRole('heading', { name: 'Đăng nhập' })
    release()
    await new Promise((r) => setTimeout(r, 50))
    expect(uploads.map((u) => u.name)).toEqual(['a.pdf'])
  })
})

describe('theo dõi trạng thái', () => {
  it('còn tài liệu đang xử lý thì hỏi lại mỗi 3 giây, xong thì thôi', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    statuses = ['UPLOADED', 'PROCESSING', 'READY']
    await open()
    const row = () => screen.getByText('Đang chờ').closest('tr')!
    for (const shown of ['Đang xử lý', 'Sẵn sàng']) {
      await vi.advanceTimersByTimeAsync(3100)
      await waitFor(() => expect(within(row()).getByText(shown)).toBeTruthy())
    }
    await vi.advanceTimersByTimeAsync(9000)
    expect(lists).toBe(3)
  })
})

describe('bổ sung theo SRS', () => {
  it('không có kết quả lọc thì có nút xóa bộ lọc', async () => {
    api.defaults.adapter = async (config) =>
      config.url === '/documents'
        ? ({
            status: 200,
            data: { items: [], page: 0, size: 12, totalItems: 0, totalPages: 0 },
            config,
            headers: {},
            statusText: '',
          } as AxiosResponse)
        : adapter(config)
    render(
      <MemoryRouter initialEntries={['/documents?status=FAILED&q=abc']}>
        <App />
      </MemoryRouter>,
    )
    fireEvent.click(await screen.findByRole('button', { name: 'Xóa bộ lọc' }))
    await screen.findByText('Bạn chưa có tài liệu nào.')
    expect((screen.getByLabelText('Tìm theo tiêu đề') as HTMLInputElement).value).toBe('')
  })

  it('đổi tên để trống thì báo lỗi, không gửi', async () => {
    await open()
    fireEvent.click(screen.getByRole('button', { name: 'Đổi tên' }))
    fireEvent.change(screen.getByLabelText('Tiêu đề'), { target: { value: '   ' } })
    fireEvent.click(screen.getByRole('button', { name: 'Lưu' }))
    await screen.findByText('Tiêu đề không được để trống')
    expect(screen.getByRole('dialog')).toBeTruthy()
  })

  it('nhận file Word đúng nội dung, chặn file đổi đuôi', async () => {
    open()
    await screen.findByLabelText('Chọn file PDF hoặc Word')
    const ole = new Uint8Array([0xd0, 0xcf, 0x11, 0xe0, 0xa1, 0xb1, 0x1a, 0xe1])
    choose(
      new File(['PK\u0003\u0004 x'], 'moi.DOCX'),
      new File([ole], 'cu.doc'),
      new File([ole], 'khoa.docx'),
      new File(['%PDF-1.4'], 'gia.docx'),
    )
    await within(await line('gia.docx')).findByText('Chỉ hỗ trợ file PDF hoặc Word')
    for (const name of ['moi.DOCX', 'cu.doc', 'khoa.docx']) {
      expect(within(await line(name)).queryByText('Chỉ hỗ trợ file PDF hoặc Word')).toBeNull()
    }
  })
})
