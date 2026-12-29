import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { type AxiosAdapter, type AxiosResponse } from 'axios'
import { afterEach, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { PdfViewer } from './PdfViewer'

// Document chưa bao giờ báo tải xong nên chưa biết số trang
vi.mock('./pdf', () => ({ Document: () => null, Page: () => null }))
afterEach(cleanup)

it('nhập số trang khi chưa biết tổng số trang thì không nhảy đi đâu', async () => {
  const adapter: AxiosAdapter = async (config) =>
    ({ status: 200, data: new Blob(['x']), config, headers: {}, statusText: '' }) as AxiosResponse
  api.defaults.adapter = adapter
  const onPage = vi.fn()
  render(<PdfViewer documentId={1} page={2} onPage={onPage} />)
  const input = await screen.findByLabelText('Trang đang xem')
  fireEvent.change(input, { target: { value: '3' } })
  fireEvent.submit(input.closest('form')!)
  expect(onPage).not.toHaveBeenCalled()
})
