import { cleanup, render, screen, waitFor } from '@testing-library/react'
import { type AxiosAdapter, type AxiosResponse } from 'axios'
import { useEffect, type ReactNode } from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { PdfViewer } from './PdfViewer'

type Renderer = (item: { str: string; itemIndex: number }) => string

vi.mock('./pdf', () => ({
  Document: (props: { children: ReactNode; onLoadSuccess: (d: { numPages: number }) => void }) => {
    const { onLoadSuccess } = props
    useEffect(() => onLoadSuccess({ numPages: 5 }), [onLoadSuccess])
    return <div>{props.children}</div>
  },
  Page: (props: { pageNumber: number; customTextRenderer?: Renderer }) => (
    <div data-testid="page">
      {props.customTextRenderer ? props.customTextRenderer({ str: 'chấm dứt hợp đồng', itemIndex: 0 }) : 'không tô'}
    </div>
  ),
}))

beforeEach(() => {
  const adapter: AxiosAdapter = async (config) =>
    ({ status: 200, data: new Blob(['x']), config, headers: {}, statusText: '' }) as AxiosResponse
  api.defaults.adapter = adapter
})
afterEach(cleanup)

const show = (page: number, highlight?: { page: number; text: string }) =>
  render(<PdfViewer documentId={1} page={page} onPage={() => {}} highlight={highlight} />)

describe('PdfViewer tô sáng nguồn', () => {
  it('trang của nguồn thì tô đoạn khớp', async () => {
    show(2, { page: 2, text: 'Bên thuê có quyền chấm dứt hợp đồng trước hạn' })
    await waitFor(() => expect(screen.getByTestId('page').textContent).toBe('<mark>chấm dứt hợp đồng</mark>'))
  })

  it('trang khác với trang của nguồn thì không tô', async () => {
    show(3, { page: 2, text: 'chấm dứt hợp đồng' })
    await waitFor(() => expect(screen.getByTestId('page').textContent).toBe('không tô'))
  })

  it('không có nguồn thì không tô', async () => {
    show(2)
    await waitFor(() => expect(screen.getByTestId('page').textContent).toBe('không tô'))
  })
})
