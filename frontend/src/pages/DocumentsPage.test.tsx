import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import App from '../App'

type Call = { key: string; params?: Record<string, unknown>; body?: unknown }
let calls: Call[]
let docs: ReturnType<typeof doc>[]
let failures: Record<string, { status: number; message: string }>
let holds: Record<string, Promise<void>>

const doc = (id: number, title: string, status = 'READY') => ({
  id,
  title,
  originalName: `${title}.pdf`,
  category: null as { id: number; name: string; color: string } | null,
  pageCount: 3,
  sizeBytes: 2 * 1024 * 1024,
  status,
  errorCode: null,
  errorMessage: status === 'FAILED' ? 'PDF này là bản scan' : null,
  createdAt: '2026-12-01T10:00:00Z',
  favorite: false,
  tags: [] as { id: number; name: string }[],
})

const adapter: AxiosAdapter = async (config) => {
  const key = `${config.method!.toUpperCase()} ${config.url}`
  const body = config.data ? JSON.parse(config.data as string) : undefined
  calls.push({ key, params: config.params, body })
  const reply = (data: unknown, status = 200) =>
    ({ status, data, config, headers: {}, statusText: '' }) as AxiosResponse
  await holds[key]
  const failure = failures[key]
  if (failure) {
    throw new AxiosError('lỗi', undefined, config, null, reply({ message: failure.message }, failure.status))
  }
  if (key === 'POST /auth/refresh') return reply({ accessToken: 't' })
  if (key === 'GET /auth/me') return reply({ id: 1, email: 'a@b.c', fullName: 'An', hasAvatar: false })
  if (key === 'GET /categories') {
    return reply({ items: [{ id: 7, name: 'Công việc', color: '#4F46E5', documentCount: 0 }], uncategorizedCount: 1 })
  }
  if (key === 'GET /tags') {
    return reply({
      items: [
        { id: 5, name: 'Java', documentCount: 1 },
        { id: 6, name: 'SQL', documentCount: 2 },
      ],
    })
  }
  if (key === 'GET /documents') {
    const { page = 0, size = 12 } = config.params as { page?: number; size?: number }
    const items = docs.slice(page * size, page * size + size)
    return reply({ items, page, size, totalItems: docs.length, totalPages: Math.ceil(docs.length / size) })
  }
  if (config.method === 'delete') docs = docs.filter((d) => config.url !== `/documents/${d.id}`)
  const changed = config.method === 'patch' && docs.find((d) => config.url === `/documents/${d.id}`)
  if (changed) {
    const { tags, ...rest } = body as { tags?: string[] }
    return reply({ ...changed, ...rest, tags: tags?.map((name, i) => ({ id: i + 1, name })) ?? changed.tags })
  }
  return reply({}, 200)
}

beforeEach(() => {
  calls = []
  failures = {}
  holds = {}
  docs = [doc(1, 'Hợp đồng'), doc(2, 'Bản scan', 'FAILED')]
  api.defaults.adapter = adapter
})
afterEach(cleanup)

const open = async (path = '/documents') => {
  render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  )
  await screen.findByRole('heading', { level: 1, name: 'Tài liệu của tôi' })
}

const row = async (title: string) => (await screen.findByText(title)).closest('tr')!
const listParams = () => calls.filter((c) => c.key === 'GET /documents').at(-1)!.params
const select = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } })

describe('Tài liệu của tôi', () => {
  it('hiện danh sách kèm trạng thái và lý do lỗi', async () => {
    await open()
    expect(within(await row('Hợp đồng')).getByText('Sẵn sàng')).toBeTruthy()
    expect(within(await row('Bản scan')).getByText('PDF này là bản scan')).toBeTruthy()
    expect(screen.getByText('Hiển thị 1–2 trên 2 tài liệu')).toBeTruthy()
    expect(listParams()).toEqual({ page: 0, size: 12, sort: 'createdAt,desc' })
  })

  it('tìm, lọc, sắp xếp gửi đúng tham số và đọc được từ URL', async () => {
    docs = Array.from({ length: 13 }, (_, i) => doc(i + 1, `Tài liệu ${i + 1}`))
    await open('/documents?status=FAILED&page=1')
    await screen.findByText('Tài liệu 13')
    await waitFor(() => expect(listParams()).toMatchObject({ status: 'FAILED', page: 1 }))
    select('Danh mục', 'none')
    select('Sắp xếp', 'title,asc')
    fireEvent.change(screen.getByLabelText('Tìm theo tiêu đề'), { target: { value: 'hợp' } })
    await waitFor(() =>
      expect(listParams()).toEqual({
        page: 0,
        size: 12,
        sort: 'title,asc',
        status: 'FAILED',
        categoryId: 'none',
        q: 'hợp',
      }),
    )
    // gõ liền tay chỉ gọi một lần sau khi ngừng
    expect(calls.filter((c) => c.params?.q).length).toBe(1)
  })

  it('chưa có tài liệu và không khớp bộ lọc hiện hai câu khác nhau', async () => {
    docs = []
    await open()
    await screen.findByText('Bạn chưa có tài liệu nào.')
    select('Trạng thái', 'READY')
    await screen.findByText('Không có tài liệu khớp bộ lọc.')
  })

  it('lỗi tải danh sách thì có nút thử lại', async () => {
    failures['GET /documents'] = { status: 500, message: 'Lỗi hệ thống' }
    await open()
    await screen.findByText('Lỗi hệ thống')
    failures = {}
    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }))
    await screen.findByText('Hợp đồng')
  })

  it('đổi tên rồi tải lại danh sách và báo thành công', async () => {
    await open()
    fireEvent.click(within(await row('Hợp đồng')).getByRole('button', { name: 'Đổi tên' }))
    const dialog = screen.getByRole('dialog')
    fireEvent.change(within(dialog).getByLabelText('Tiêu đề'), { target: { value: 'Hợp đồng 2026' } })
    fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu' }))
    await screen.findByText('Đã đổi tên tài liệu.')
    expect(calls.find((c) => c.key === 'PATCH /documents/1')!.body).toEqual({ title: 'Hợp đồng 2026' })
    expect(screen.queryByRole('dialog')).toBeNull()
  })

  it('đổi danh mục gửi categoryId, chọn chưa phân loại gửi null', async () => {
    docs[0].category = { id: 7, name: 'Công việc', color: '#4F46E5' }
    await open()
    fireEvent.click(within(await row('Hợp đồng')).getByRole('button', { name: 'Đổi danh mục' }))
    fireEvent.change(within(screen.getByRole('dialog')).getByLabelText('Danh mục mới'), { target: { value: '' } })
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Lưu' }))
    await screen.findByText('Đã đổi danh mục.')
    expect(calls.find((c) => c.key === 'PATCH /documents/1')!.body).toEqual({ categoryId: null })
  })

  it('lọc theo tag và yêu thích, xóa bộ lọc thì bỏ cả hai', async () => {
    await open()
    await screen.findByRole('option', { name: 'Java (1)' })
    select('Tag', '5')
    fireEvent.click(screen.getByRole('button', { name: 'Yêu thích' }))
    await waitFor(() => expect(listParams()).toMatchObject({ tagId: '5', favorite: 'true', page: 0 }))
    expect(screen.getByRole('button', { name: 'Yêu thích' }).getAttribute('aria-pressed')).toBe('true')

    docs = []
    fireEvent.change(screen.getByLabelText('Tìm theo tiêu đề'), { target: { value: 'x' } })
    fireEvent.click(await screen.findByRole('button', { name: 'Xóa bộ lọc' }))
    await waitFor(() => expect(listParams()).toEqual({ page: 0, size: 12, sort: 'createdAt,desc' }))
  })

  it('gõ tiếp đúng lúc URL vừa đổi thì không mất chữ', async () => {
    await open()
    await row('Hợp đồng')
    const box = screen.getByLabelText<HTMLInputElement>('Tìm theo tiêu đề')
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] })
    try {
      fireEvent.change(box, { target: { value: 'ab' } })
      vi.runOnlyPendingTimers() // hết thời gian chờ: URL đang đổi thành "ab" nhưng chưa vẽ lại
      fireEvent.change(box, { target: { value: 'abc' } })
    } finally {
      vi.useRealTimers()
    }
    await waitFor(() => expect(calls.some((c) => (c.params as { q?: string })?.q === 'ab')).toBe(true))
    expect(box.value).toBe('abc')
  })

  it('bấm tag trên dòng thì lọc theo tag đó', async () => {
    docs[0].tags = [{ id: 6, name: 'SQL' }]
    await open()
    fireEvent.click(within(await row('Hợp đồng')).getByRole('button', { name: 'Lọc theo tag SQL' }))
    await waitFor(() => expect(listParams()).toMatchObject({ tagId: '6' }))
  })

  it('bấm sao đổi trạng thái yêu thích, bấm đúp chỉ gửi một lần', async () => {
    await open()
    const star = within(await row('Hợp đồng')).getByRole('button', { name: 'Đánh dấu yêu thích' })
    fireEvent.click(star)
    fireEvent.click(star)
    await screen.findByText('Đã thêm vào yêu thích.')
    const sent = calls.filter((c) => c.key === 'PATCH /documents/1')
    expect(sent.map((c) => c.body)).toEqual([{ favorite: true }])
  })

  it('bấm sao lần hai khi danh sách chưa tải lại xong thì đảo lại', async () => {
    await open()
    const line = within(await row('Hợp đồng'))
    let release = () => {}
    holds['GET /documents'] = new Promise((resolve) => (release = resolve))
    fireEvent.click(line.getByRole('button', { name: 'Đánh dấu yêu thích' }))
    await screen.findByText('Đã thêm vào yêu thích.')
    fireEvent.click(line.getByRole('button', { name: 'Bỏ yêu thích' }))
    await screen.findByText('Đã bỏ khỏi yêu thích.')
    release()
    const sent = calls.filter((c) => c.key === 'PATCH /documents/1')
    expect(sent.map((c) => c.body)).toEqual([{ favorite: true }, { favorite: false }])
  })

  it('tag đang lọc không còn trong danh sách thì ô lọc không ghi "Mọi tag"', async () => {
    await open('/documents?tagId=99')
    await screen.findByRole('option', { name: 'SQL (2)' })
    const box = screen.getByLabelText<HTMLSelectElement>('Tag')
    expect(box.value).toBe('99')
    expect(box.selectedOptions[0].text).toBe('Tag đang lọc')
  })

  it('bấm thêm tag có sẵn thì con trỏ về ô nhập', async () => {
    await open()
    await screen.findByRole('option', { name: 'SQL (2)' })
    fireEvent.click(within(await row('Hợp đồng')).getByRole('button', { name: 'Gắn tag' }))
    fireEvent.click(screen.getByRole('button', { name: 'Thêm tag SQL' }))
    expect(document.activeElement).toBe(screen.getByLabelText('Tag', { selector: 'input' }))
  })

  it('gắn tag xong mở lại ngay thì thấy tag vừa lưu dù danh sách chưa tải lại', async () => {
    await open()
    const line = within(await row('Hợp đồng'))
    let release = () => {}
    holds['GET /documents'] = new Promise((resolve) => (release = resolve))
    fireEvent.click(line.getByRole('button', { name: 'Gắn tag' }))
    const input = () => screen.getByLabelText<HTMLInputElement>('Tag', { selector: 'input' })
    fireEvent.change(input(), { target: { value: 'Java' } })
    fireEvent.click(screen.getByRole('button', { name: 'Lưu' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
    fireEvent.click(line.getByRole('button', { name: 'Gắn tag' }))
    expect(input().value).toBe('Java')
    release()
  })

  it('sửa ô tag thì bỏ dòng lỗi cũ; tên dạng dấu rời đếm như dấu liền', async () => {
    await open()
    fireEvent.click(within(await row('Hợp đồng')).getByRole('button', { name: 'Gắn tag' }))
    const input = screen.getByLabelText('Tag', { selector: 'input' })
    fireEvent.change(input, { target: { value: 'x'.repeat(31) } })
    fireEvent.click(screen.getByRole('button', { name: 'Lưu' }))
    await screen.findByText('Mỗi tag dài tối đa 30 ký tự.')
    fireEvent.change(input, { target: { value: 'ế'.repeat(30).normalize('NFD') } })
    expect(screen.queryByText('Mỗi tag dài tối đa 30 ký tự.')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Lưu' }))
    await screen.findByText('Đã cập nhật tag.')
    expect(calls.find((c) => c.key === 'PATCH /documents/1')!.body).toEqual({ tags: ['ế'.repeat(30).normalize('NFC')] })
  })

  it('gắn tag: gõ cách nhau bằng dấu phẩy hoặc chọn tag có sẵn', async () => {
    docs[0].tags = [{ id: 5, name: 'Java' }]
    await open()
    await screen.findByRole('option', { name: 'SQL (2)' })
    fireEvent.click(within(await row('Hợp đồng')).getByRole('button', { name: 'Gắn tag' }))
    const dialog = screen.getByRole('dialog', { name: 'Gắn tag' })
    const input = within(dialog).getByLabelText<HTMLInputElement>('Tag')
    expect(input.value).toBe('Java')
    expect(within(dialog).queryByRole('button', { name: 'Thêm tag Java' })).toBeNull() // đã có rồi
    fireEvent.click(within(dialog).getByRole('button', { name: 'Thêm tag SQL' }))
    expect(input.value).toBe('Java, SQL')
    fireEvent.change(input, { target: { value: 'Java, SQL, , thi cuối kỳ ' } })
    fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu' }))
    await screen.findByText('Đã cập nhật tag.')
    expect(calls.find((c) => c.key === 'PATCH /documents/1')!.body).toEqual({ tags: ['Java', 'SQL', 'thi cuối kỳ'] })
    // bộ lọc phải có tag vừa tạo
    await waitFor(() => expect(calls.filter((c) => c.key === 'GET /tags')).toHaveLength(2))
  })

  it('quá 10 tag hoặc tag quá dài thì báo ngay, không gửi', async () => {
    await open()
    fireEvent.click(within(await row('Hợp đồng')).getByRole('button', { name: 'Gắn tag' }))
    const save = (value: string) => {
      fireEvent.change(screen.getByLabelText('Tag', { selector: 'input' }), { target: { value } })
      fireEvent.click(screen.getByRole('button', { name: 'Lưu' }))
    }
    save(Array.from({ length: 11 }, (_, i) => `t${i}`).join(','))
    await screen.findByText('Mỗi tài liệu có tối đa 10 tag.')
    save('x'.repeat(31))
    await screen.findByText('Mỗi tag dài tối đa 30 ký tự.')
    expect(calls.some((c) => c.key.startsWith('PATCH'))).toBe(false)
  })

  it('xóa phải xác nhận', async () => {
    await open()
    fireEvent.click(within(await row('Hợp đồng')).getByRole('button', { name: 'Xóa' }))
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Hủy' }))
    expect(calls.some((c) => c.key.startsWith('DELETE'))).toBe(false)

    fireEvent.click(within(await row('Hợp đồng')).getByRole('button', { name: 'Xóa' }))
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Xóa tài liệu' }))
    await screen.findByText('Đã xóa tài liệu.')
    await waitFor(() => expect(screen.queryByText('Hợp đồng')).toBeNull())
  })

  it('xóa dòng cuối của trang thì lùi về trang trước', async () => {
    docs = Array.from({ length: 13 }, (_, i) => doc(i + 1, `Tài liệu ${i + 1}`))
    await open('/documents?page=1')
    fireEvent.click(within(await row('Tài liệu 13')).getByRole('button', { name: 'Xóa' }))
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Xóa tài liệu' }))
    await screen.findByText('Tài liệu 12')
  })

  it('xử lý lại lỗi thì hiện thông báo của máy chủ', async () => {
    failures['POST /documents/2/reprocess'] = { status: 429, message: 'Đã xử lý lại quá nhiều lần' }
    await open()
    fireEvent.click(within(await row('Bản scan')).getByRole('button', { name: 'Xử lý lại' }))
    await screen.findByText('Đã xử lý lại quá nhiều lần')
  })

  it('chuyển hộp thoại sang tài liệu khác thì không mang theo tên cũ', async () => {
    await open()
    fireEvent.click(within(await row('Hợp đồng')).getByRole('button', { name: 'Đổi tên' }))
    fireEvent.click(within(await row('Bản scan')).getByRole('button', { name: 'Đổi tên' }))
    expect((within(screen.getByRole('dialog')).getByLabelText('Tiêu đề') as HTMLInputElement).value).toBe('Bản scan')
  })

  it('lưu về muộn không đóng hộp thoại đang mở của tài liệu khác', async () => {
    let release = () => {}
    holds['PATCH /documents/1'] = new Promise<void>((r) => (release = r))
    await open()
    fireEvent.click(within(await row('Hợp đồng')).getByRole('button', { name: 'Đổi tên' }))
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Lưu' }))
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Hủy' }))
    fireEvent.click(within(await row('Bản scan')).getByRole('button', { name: 'Đổi tên' }))
    release()
    await screen.findByText('Đã đổi tên tài liệu.')
    expect(screen.getByRole('dialog')).toBeTruthy()
  })

  it('tham số rác trên URL bị bỏ qua thay vì làm kẹt màn lỗi', async () => {
    await open('/documents?sort=owner&status=XYZ&categoryId=abc&page=1.5')
    await screen.findByText('Hợp đồng')
    expect(listParams()).toEqual({ page: 0, size: 12, sort: 'createdAt,desc' })
  })

  it('bấm đúp Xử lý lại chỉ gửi một lần', async () => {
    let release = () => {}
    holds['POST /documents/2/reprocess'] = new Promise<void>((r) => (release = r))
    await open()
    const button = within(await row('Bản scan')).getByRole('button', { name: 'Xử lý lại' })
    fireEvent.click(button)
    fireEvent.click(button)
    release()
    await screen.findByText('Đang xử lý lại tài liệu.')
    expect(calls.filter((c) => c.key === 'POST /documents/2/reprocess')).toHaveLength(1)
  })
})
