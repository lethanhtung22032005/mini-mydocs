import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import page from '../../index.html?raw'
import { ThemeSwitch } from './ThemeSwitch'

const root = document.documentElement

beforeEach(() => localStorage.clear())
afterEach(() => {
  // trả về mặc định qua giao diện, vì lựa chọn nằm ngoài component
  cleanup()
  vi.restoreAllMocks()
  render(<ThemeSwitch />)
  fireEvent.click(screen.getByRole('radio', { name: 'Theo máy' }))
  cleanup()
})

const checked = () =>
  screen
    .getAllByRole<HTMLInputElement>('radio')
    .find((r) => r.checked)
    ?.getAttribute('aria-label')

it('mặc định theo máy; chọn Tối thì cả trang đổi và được nhớ', () => {
  render(<ThemeSwitch />)
  expect(checked()).toBe('Theo máy')
  expect(root.dataset.theme).toBeUndefined()

  fireEvent.click(screen.getByRole('radio', { name: 'Tối' }))
  expect(root.dataset.theme).toBe('dark')
  expect(localStorage.getItem('mini-mydocs-theme')).toBe('dark')
  expect(checked()).toBe('Tối')

  fireEvent.click(screen.getByRole('radio', { name: 'Theo máy' }))
  expect(root.dataset.theme).toBeUndefined()
  expect(localStorage.getItem('mini-mydocs-theme')).toBeNull()
})

it('hai nút đổi giao diện trên cùng trang luôn khớp nhau', () => {
  render(
    <>
      <ThemeSwitch />
      <ThemeSwitch />
    </>,
  )
  fireEvent.click(screen.getAllByRole('radio', { name: 'Sáng' })[0])
  expect(screen.getAllByRole<HTMLInputElement>('radio', { name: 'Sáng' }).map((r) => r.checked)).toEqual([true, true])
})

it('đổi ở tab khác thì tab này đổi theo', () => {
  render(<ThemeSwitch />)
  localStorage.setItem('mini-mydocs-theme', 'dark')
  fireEvent(window, new StorageEvent('storage', { key: 'mini-mydocs-theme', newValue: 'dark' }))
  expect(root.dataset.theme).toBe('dark')
  expect(checked()).toBe('Tối')
})

it('đổi ở tab khác khi trang này chưa hiện nút (đang tải phiên) vẫn được nhận', () => {
  fireEvent(window, new StorageEvent('storage', { key: 'mini-mydocs-theme', newValue: 'dark' }))
  render(<ThemeSwitch />)
  expect(checked()).toBe('Tối')
})

it('tab khác xóa hết dữ liệu trang thì về theo máy', () => {
  render(<ThemeSwitch />)
  fireEvent.click(screen.getByRole('radio', { name: 'Tối' }))
  fireEvent(window, new StorageEvent('storage', { key: null, newValue: null }))
  expect(checked()).toBe('Theo máy')
})

it('trình duyệt chặn lưu trữ thì vẫn đổi được cho lần xem này', () => {
  vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
    throw new Error('chặn')
  })
  render(<ThemeSwitch />)
  fireEvent.click(screen.getByRole('radio', { name: 'Tối' }))
  expect(root.dataset.theme).toBe('dark')
})

it('index.html đặt lựa chọn đã nhớ trước khi vẽ, bỏ qua giá trị lạ', () => {
  const script = /<script>([\s\S]*?)<\/script>/.exec(page)![1]
  const run = () => new Function(script)()
  localStorage.setItem('mini-mydocs-theme', 'dark')
  run()
  expect(root.dataset.theme).toBe('dark')

  delete root.dataset.theme
  localStorage.setItem('mini-mydocs-theme', 'hồng')
  run()
  expect(root.dataset.theme).toBeUndefined()
})
