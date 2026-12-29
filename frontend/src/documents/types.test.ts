import { expect, it } from 'vitest'
import { megabytes } from './types'

it('dung lượng đã dùng: tệp nhỏ hiện KB thay vì "0 MB"', () => {
  expect(megabytes(0)).toBe('0 MB')
  expect(megabytes(6 * 1024)).toBe('6 KB')
  expect(megabytes(120 * 1024 * 1024)).toBe('120 MB')
  expect(megabytes(1.25 * 1024 * 1024)).toBe('1.3 MB')
})
