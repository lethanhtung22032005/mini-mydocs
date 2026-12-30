import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, expect, it } from 'vitest'
import { LandingPage } from './LandingPage'

beforeEach(() => {
  render(
    <MemoryRouter>
      <LandingPage />
    </MemoryRouter>,
  )
})
afterEach(cleanup)

it('nút Tạm dừng làm đứng hiệu ứng, bấm lại thì chạy tiếp', () => {
  const stage = document.querySelector('.scan')!
  expect(stage.hasAttribute('data-paused')).toBe(false)
  fireEvent.click(screen.getByRole('button', { name: 'Tạm dừng' }))
  expect(stage.hasAttribute('data-paused')).toBe(true)
  fireEvent.click(screen.getByRole('button', { name: 'Chạy tiếp' }))
  expect(stage.hasAttribute('data-paused')).toBe(false)
})

it('trình đọc màn hình bỏ qua các trang đang chạy, chỉ nghe một câu mô tả', () => {
  expect(document.querySelector('.scan')!.getAttribute('aria-hidden')).toBe('true')
  expect(screen.getByText(/Hình minh họa: trang PDF và Word đi qua một vạch quét/)).toBeTruthy()
})

it('nói rõ loại tệp nhận được và giới hạn của bản scan', () => {
  expect(screen.getByText(/Nhận PDF, \.docx và \.doc/).textContent).toContain('20 MB')
  expect(screen.getByText(/PDF scan được nhận dạng chữ, tối đa 50 trang/)).toBeTruthy()
})

it('nói rõ chữ trong tài liệu được gửi tới Gemini ngay khi xử lý, không chỉ khi hỏi', () => {
  expect(screen.getByText(/gửi tới Google Gemini/).textContent).toContain('ngay khi tài liệu được xử lý')
})

it('đủ bốn lượt trang giấy để màn hình siêu rộng không hở ở cuối vòng', () => {
  expect(document.querySelectorAll('.scan-paper .scan-sheet').length).toBe(20)
})
