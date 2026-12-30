import { expect, it } from 'vitest'
import css from '../index.css?raw'

/** Đọc các biến `--color-x: light-dark(#sáng, #tối)` hoặc `--color-x: #cả-hai`. */
const colors = new Map(
  [...css.matchAll(/--color-([\w-]+):\s*(?:light-dark\(\s*(#\w{6}),\s*(#\w{6})\s*\)|(#\w{6}))/g)].map(
    ([, name, light, dark, both]) => [name, [light ?? both, dark ?? both]],
  ),
)
const luminance = (hex: string) => {
  const [r, g, b] = [1, 3, 5].map((i) => {
    const c = parseInt(hex.slice(i, i + 2), 16) / 255
    return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4
  })
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}
const contrast = (a: string, b: string) => {
  const [x, y] = [luminance(a), luminance(b)].sort((m, n) => n - m)
  return (x + 0.05) / (y + 0.05)
}

const PAIRS: [text: string, background: string][] = [
  ...['slate-500', 'slate-600', 'slate-700', 'slate-900', 'link'].flatMap((text) =>
    ['surface', 'canvas', 'slate-50'].map((bg): [string, string] => [text, bg]),
  ),
  ...['docs', 'chat', 'wiki', 'cats', 'sum', 'study', 'ok', 'bad'].flatMap((name): [string, string][] => [
    [name, `${name}-soft`],
    [name, 'surface'],
    ['slate-900', `${name}-soft`],
  ]),
  ['slate-700', 'slate-100'],
  ['slate-700', 'indigo-50'],
  ['link', 'indigo-50'],
  ['link', 'indigo-100'],
  ['red-700', 'surface'],
  ['red-800', 'red-50'],
  ['red-800', 'red-100'],
  ['amber-800', 'amber-50'],
  ['amber-800', 'amber-100'],
  ['amber-900', 'amber-50'],
  ['emerald-700', 'surface'],
  ['emerald-900', 'emerald-50'],
  ['on-chat', 'chat'],
]

it.each(PAIRS)('chữ %s trên nền %s đọc được ở cả sáng và tối', (text, background) => {
  const [a, b] = [colors.get(text), colors.get(background)]
  expect(a, `thiếu màu ${text}`).toBeTruthy()
  expect(b, `thiếu màu ${background}`).toBeTruthy()
  expect(contrast(a![0], b![0]), 'sáng').toBeGreaterThanOrEqual(4.5)
  expect(contrast(a![1], b![1]), 'tối').toBeGreaterThanOrEqual(4.5)
})

it('chữ trắng trên nền màu chính và phần đầu trang giới thiệu đọc được', () => {
  for (const name of ['primary', 'primary-hover', 'hero'])
    for (const c of colors.get(name)!) expect(contrast('#ffffff', c)).toBeGreaterThanOrEqual(4.5)
})

it('chữ không dùng slate-400 (chỉ đạt 2,6:1 ở chế độ sáng), màu này chỉ dành cho icon', () => {
  const sources = import.meta.glob<string>('../**/*.tsx', { query: '?raw', import: 'default', eager: true })
  const wrong = Object.entries(sources).flatMap(([file, code]) =>
    file.includes('.test.')
      ? []
      : [...code.matchAll(/<([\w.]+)[^<>]*text-slate-400/g)].filter(([, tag]) => /^[a-z]/.test(tag)).map(() => file),
  )
  expect(wrong).toEqual([])
})
