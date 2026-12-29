import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { MemoryRouter, useLocation } from 'react-router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { setLang } from '../i18n/i18n'
import { api } from '../api/client'
import App from '../App'

type Info = {
  slug: string
  title: string
  documentId: number | null
  status: string
  generatedAt: string | null
  hasContent: boolean
}
type Status = {
  running: boolean
  total: number
  done: number
  failed: number
  stopped: boolean
  updatedAt: string | null
  pendingDocuments: number
  pages: Info[]
}

let status: Status
let builds: number
let buildError: { status: number; code: string; message: string } | null
let afterBuild: Status | null

const index: Info = {
  slug: 'muc-luc',
  title: 'Mục lục wiki',
  documentId: null,
  status: 'READY',
  generatedAt: '2026-12-20T10:00:00Z',
  hasContent: true,
}
const contract: Info = {
  slug: 'hop-dong-3',
  title: 'Hợp đồng',
  documentId: 3,
  status: 'READY',
  generatedAt: '2026-12-20T10:00:00Z',
  hasContent: true,
}
const broken: Info = {
  slug: 'bang-gia-4',
  title: 'Bảng giá',
  documentId: 4,
  status: 'FAILED',
  generatedAt: '2026-12-19T10:00:00Z',
  hasContent: true,
}

const CONTENT: Record<string, string> = {
  'muc-luc': '# Mục lục wiki\n\n- [Hợp đồng](/wiki/hop-dong-3) — Thuê nhà\n- [Bảng giá](/wiki/bang-gia-4)',
  'hop-dong-3':
    '# Hợp đồng\n\n> Tài liệu gốc: [Hợp đồng](/documents/3) · 5 trang\n\n## Tổng quan\nGiá thuê (trang [2](/documents/3?page=2)). Xem [ngoài](https://evil.example).\n\n[← Mục lục](/wiki/muc-luc)',
  'bang-gia-4': '# Bảng giá\n\n## Tổng quan\nBản cũ.',
}

const adapter: AxiosAdapter = async (config) => {
  const reply = (data: unknown, status = 200) =>
    ({ status, data, config, headers: {}, statusText: '' }) as AxiosResponse
  if (config.url === '/auth/refresh') return reply({ accessToken: 't' })
  if (config.url === '/auth/me') return reply({ id: 1, email: 'a@b.c', fullName: 'An', hasAvatar: false })
  if (config.url === '/wiki') return reply(status)
  if (config.url === '/wiki/build') {
    builds++
    if (buildError) throw new AxiosError('lỗi', undefined, config, null, reply(buildError, buildError.status))
    status = { ...status, running: true, total: 2, done: 0, failed: 0 }
    const next = afterBuild
    if (next) setTimeout(() => (status = next), 0)
    return reply(status, 202)
  }
  const page = config.url?.match(/^\/wiki\/pages\/(.+)$/)?.[1]
  if (page) {
    const info = status.pages.find((p) => p.slug === page)
    if (!info) throw new AxiosError('lỗi', undefined, config, null, reply({ message: 'Không tìm thấy' }, 404))
    return reply({
      slug: page,
      title: info.title,
      documentId: info.documentId,
      status: info.status,
      generatedAt: info.generatedAt,
      content: CONTENT[page],
    })
  }
  return reply({})
}

beforeEach(() => {
  builds = 0
  buildError = null
  afterBuild = null
  status = {
    running: false,
    total: 0,
    done: 0,
    failed: 0,
    stopped: false,
    updatedAt: '2026-12-20T10:00:00Z',
    pendingDocuments: 1,
    pages: [index, contract, broken],
  }
  api.defaults.adapter = adapter
})
afterEach(() => {
  cleanup()
  setLang('vi')
})

function Where() {
  const { pathname, search } = useLocation()
  return <output aria-label="địa chỉ">{pathname + search}</output>
}

it('tên trang mục lục theo ngôn ngữ giao diện, không theo máy chủ', async () => {
  setLang('en')
  open('/wiki')
  expect(await screen.findByRole('link', { name: 'Wiki index' })).toBeTruthy()
  await waitFor(() => expect(document.title).toContain('Wiki index'))
})

const open = (url: string) =>
  render(
    <MemoryRouter initialEntries={[url]}>
      <App />
      <Where />
    </MemoryRouter>,
  )

describe('Wiki', () => {
  it('mở mục lục, bấm sang trang khác và tới tài liệu gốc đúng trang', async () => {
    open('/wiki')
    expect(await screen.findByRole('heading', { name: 'Mục lục wiki', level: 1 })).toBeTruthy()
    expect(screen.getByText(/1 tài liệu chưa có trong wiki/)).toBeTruthy()

    fireEvent.click(screen.getAllByRole('link', { name: 'Hợp đồng' }).find((l) => l.closest('article'))!)
    expect(await screen.findByRole('heading', { name: 'Hợp đồng', level: 1 })).toBeTruthy()
    expect(screen.getByLabelText('địa chỉ').textContent).toBe('/wiki/hop-dong-3')
    // liên kết ngoài không thành thẻ a
    expect(screen.queryByRole('link', { name: 'ngoài' })).toBeNull()
    expect(screen.getByText('ngoài')).toBeTruthy()

    fireEvent.click(screen.getByRole('link', { name: '2' }))
    await waitFor(() => expect(screen.getByLabelText('địa chỉ').textContent).toBe('/documents/3?page=2'))
  })

  it('trang lỗi lần trước vẫn hiện bản cũ kèm cảnh báo', async () => {
    open('/wiki/bang-gia-4')
    expect(await screen.findByText('Bản cũ.')).toBeTruthy()
    expect(screen.getByText(/đang hiện bản cũ/)).toBeTruthy()
  })

  it('cập nhật wiki hiện tiến độ rồi tải lại khi xong', async () => {
    afterBuild = { ...status, running: false, total: 2, done: 2, failed: 0, pendingDocuments: 0 }
    open('/wiki')
    fireEvent.click(await screen.findByRole('button', { name: 'Cập nhật wiki' }))
    expect(await screen.findByText(/Đang cập nhật 0\/2/)).toBeTruthy()
    await waitFor(() => expect(screen.queryByText(/Đang cập nhật/)).toBeNull(), { timeout: 5000 })
    expect(screen.queryByText(/chưa có trong wiki/)).toBeNull()
    expect(builds).toBe(1)
  })

  it('dừng sớm vì AI bận thì báo rõ', async () => {
    afterBuild = { ...status, running: false, total: 3, done: 2, failed: 2, stopped: true, pendingDocuments: 3 }
    open('/wiki')
    fireEvent.click(await screen.findByRole('button', { name: 'Cập nhật wiki' }))
    expect(await screen.findByText(/AI đang bận/, undefined, { timeout: 5000 })).toBeTruthy()
  })

  it('lỗi khi bấm cập nhật hiện thông báo của máy chủ', async () => {
    buildError = { status: 409, code: 'WIKI_NO_DOCUMENTS', message: 'Chưa có tài liệu nào sẵn sàng để tạo wiki.' }
    open('/wiki')
    fireEvent.click(await screen.findByRole('button', { name: 'Cập nhật wiki' }))
    expect(await screen.findByText('Chưa có tài liệu nào sẵn sàng để tạo wiki.')).toBeTruthy()
  })

  it('chưa có trang nào thì mời cập nhật', async () => {
    status = { ...status, pages: [], updatedAt: null, pendingDocuments: 2 }
    open('/wiki')
    expect(await screen.findByText('Wiki chưa có trang nào')).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Cập nhật wiki' })).toBeTruthy()
  })

  it('trang không tồn tại thì báo không tìm thấy', async () => {
    open('/wiki/khong-co-9')
    expect(await screen.findByText('Không tìm thấy trang wiki này.')).toBeTruthy()
  })
})
