import { cleanup, render } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, expect, it } from 'vitest'
import { ThemeSwitch } from '../theme/ThemeSwitch'
import { AuthShell } from '../pages/AuthShell'
import { LandingPage } from '../pages/LandingPage'
import { setLang, type Lang } from './i18n'

afterEach(() => {
  cleanup()
  setLang('vi')
})

// "Tiếng Việt" trong ô chọn ngôn ngữ là tên ngôn ngữ, luôn viết bằng chính tiếng đó
const seen = (root: HTMLElement) =>
  (
    root.textContent +
    Array.from(root.querySelectorAll('[aria-label],[title],[placeholder]'))
      .map((el) => ['aria-label', 'title', 'placeholder'].map((a) => el.getAttribute(a) ?? '').join(' '))
      .join(' ')
  ).replaceAll('Tiếng Việt', '')

it.each<Lang>(['en', 'ja'])('trang giới thiệu và khung đăng nhập không còn chữ Việt khi chọn %s', (lang) => {
  setLang(lang)
  const { container } = render(
    <MemoryRouter>
      <LandingPage />
      <AuthShell title="x" subtitle="y">
        <ThemeSwitch />
      </AuthShell>
    </MemoryRouter>,
  )
  expect(seen(container)).not.toMatch(/[ăâđêôơưĂÂĐÊÔƠƯ\u1EA0-\u1EF9]/)
  expect(container.querySelectorAll('select[aria-label]').length).toBeGreaterThan(0)
})
