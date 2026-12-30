import { BookOpenText, MessageSquare, Search, Sparkles } from 'lucide-react'
import { Link } from 'react-router'
import { LogoLink } from '../components/Logo'
import { useTitle } from '../components/useTitle'
import { LanguageSwitch } from '../i18n/LanguageSwitch'
import { ThemeSwitch } from '../theme/ThemeSwitch'
import { ScanStage } from './ScanStage'
import { msg, useT } from '../i18n/i18n'

const SOURCE_CODE = 'https://github.com/lethanhtung22032005/mini-mydocs'

const FEATURES = [
  [
    Sparkles,
    'bg-sum-soft text-sum',
    msg('Tóm tắt'),
    msg('Rút ý chính của cả tài liệu hoặc một khoảng trang, kèm số trang để mở lại đúng chỗ.'),
  ],
  [
    MessageSquare,
    'bg-chat-soft text-chat',
    msg('Hỏi đáp có nguồn'),
    msg('Hỏi một tài liệu, một danh mục hoặc cả thư viện. Bấm vào nguồn để mở đúng trang.'),
  ],
  [
    Search,
    'bg-docs-soft text-docs',
    msg('Tìm theo ý nghĩa'),
    msg('Gõ điều bạn nhớ mang máng, không cần đúng từng chữ trong tài liệu.'),
  ],
  [
    BookOpenText,
    'bg-wiki-soft text-wiki',
    msg('Wiki'),
    msg('Mỗi tài liệu thành một trang ghi chú, có mục lục chung, tải về được dưới dạng Markdown.'),
  ],
] as const

/** Nút trắng trên phần đầu màu đậm, giống nhau ở cả sáng và tối. */
const onHero = 'rounded-lg bg-white px-4 py-2.5 font-semibold text-[#3b32c4] hover:bg-white/90'

/** Trang chủ cho người chưa đăng nhập (FR-UI-06). */
export function LandingPage() {
  const t = useT()
  useTitle(t('Hỏi đáp với tài liệu của bạn'))
  return (
    <div className="min-h-screen bg-surface">
      <header className="bg-hero text-white">
        <div className="mx-auto flex max-w-6xl items-center justify-between gap-3 px-4 py-4 sm:px-6">
          <LogoLink onColor intro className="h-5 sm:h-9" />
          <nav aria-label={t('Tài khoản')} className="flex items-center gap-1 text-sm sm:gap-3 sm:text-base">
            <Link to="/login" className="px-2 py-2.5 font-semibold whitespace-nowrap hover:underline max-[359px]:px-1">
              {t('Đăng nhập')}
            </Link>
            <Link to="/register" className={`${onHero} whitespace-nowrap max-[359px]:px-2`}>
              {t('Đăng ký')}
            </Link>
            <LanguageSwitch onColor className="hidden lg:flex" />
            <ThemeSwitch onColor className="hidden lg:flex" />
          </nav>
        </div>
      </header>

      <main>
        <section className="bg-hero text-white">
          <div className="mx-auto grid max-w-6xl gap-6 px-4 pt-8 pb-10 sm:px-6 lg:grid-cols-[3fr_2fr] lg:items-end lg:gap-12 lg:pt-14 lg:pb-12">
            <h1 className="text-4xl leading-[1.12] font-bold tracking-tight text-balance sm:text-5xl">
              <span className="block">{t('Hỏi tài liệu của bạn.')}</span>{' '}
              <span className="block">{t('Biết câu trả lời nằm ở trang nào.')}</span>
            </h1>
            <div>
              <p className="text-lg text-white/85">
                {t(
                  'Tải PDF hoặc Word lên. Mini MyDocs đọc từng trang, tóm tắt và trả lời câu hỏi kèm nguồn để bạn tự kiểm tra.',
                )}
              </p>
              <div className="mt-5 flex flex-wrap gap-3">
                <Link to="/register" className={onHero}>
                  {t('Dùng thử')}
                </Link>
                <a
                  href={SOURCE_CODE}
                  target="_blank"
                  rel="noreferrer"
                  className="rounded-lg border border-white/50 px-4 py-2.5 font-semibold hover:bg-white/10"
                >
                  {t('Xem mã nguồn')}
                </a>
              </div>
            </div>
          </div>
        </section>

        <ScanStage />

        <section className="mx-auto max-w-6xl px-4 py-16 sm:px-6 lg:py-24">
          <h2 className="text-3xl font-bold tracking-tight">{t('Mỗi câu trả lời đều chỉ về trang gốc')}</h2>
          <p className="mt-2 text-slate-600">{t('Ví dụ với bản hợp đồng thuê nhà mẫu ở trên.')}</p>
          <div className="mt-8 grid gap-8 lg:grid-cols-2 lg:gap-12">
            <div className="space-y-4">
              <p className="ml-auto w-fit max-w-[85%] rounded-2xl rounded-br-sm bg-chat px-4 py-3 text-on-chat">
                {t('Muốn chấm dứt hợp đồng trước hạn thì phải làm gì?')}
              </p>
              <div className="max-w-[95%] rounded-2xl rounded-bl-sm bg-slate-100 px-4 py-3">
                <p>
                  {t(
                    'Bạn phải báo bằng văn bản ít nhất 30 ngày. Nếu bên thuê báo không đủ thời gian thì mất tiền cọc. [1]',
                  )}
                </p>
                <p className="mt-3 w-fit rounded-lg bg-surface px-3 py-1.5 text-sm font-semibold text-link">
                  {t('[1] Hợp đồng thuê nhà, trang 2')}
                </p>
              </div>
            </div>
            <figure className="self-start border-l-4 border-primary pl-6">
              <blockquote className="scan-serif text-lg leading-relaxed">
                <p className="font-bold">{t('Điều 6. Chấm dứt hợp đồng')}</p>
                <p>
                  <mark className="bg-yellow-200 text-black">
                    {t(
                      'Bên nào muốn chấm dứt trước hạn phải báo bằng văn bản ít nhất 30 ngày. Bên B báo không đủ thời gian thì mất tiền cọc.',
                    )}
                  </mark>{' '}
                  {t('Bên A báo không đủ thời gian thì trả lại tiền cọc và bồi thường thêm một tháng tiền thuê.')}
                </p>
              </blockquote>
              <figcaption className="mt-3 text-sm text-slate-600">{t('Đoạn gốc ở trang 2 được tô sáng')}</figcaption>
            </figure>
          </div>
        </section>

        <section className="bg-canvas">
          <div className="mx-auto grid max-w-6xl gap-8 px-4 py-16 sm:px-6 lg:grid-cols-[2fr_3fr] lg:gap-12 lg:py-24">
            <h2 className="text-3xl font-bold tracking-tight text-balance">{t('Đọc ít hơn, tìm lại nhanh hơn')}</h2>
            <dl className="divide-y divide-slate-200">
              {FEATURES.map(([Icon, tone, name, text]) => (
                <div
                  key={name.key}
                  className="grid gap-1 py-5 first:pt-0 last:pb-0 sm:grid-cols-[15rem_1fr] sm:items-center sm:gap-6"
                >
                  <dt className="flex items-center gap-3 font-bold">
                    <span className={`grid size-10 shrink-0 place-items-center rounded-lg ${tone}`}>
                      <Icon className="size-5" aria-hidden />
                    </span>
                    {t(name)}
                  </dt>
                  <dd className="text-slate-600">{t(text)}</dd>
                </div>
              ))}
            </dl>
          </div>
        </section>
      </main>

      <footer className="mx-auto grid max-w-6xl gap-6 px-4 py-10 text-sm text-slate-600 sm:px-6 lg:grid-cols-[1fr_auto]">
        <div className="max-w-2xl space-y-1">
          <p>
            {t(
              'Nhận PDF, .docx và .doc, mỗi tệp tối đa 20 MB và 300 trang. PDF scan được nhận dạng chữ, tối đa 50 trang.',
            )}
          </p>
          <p>
            {t(
              'Chữ trong tài liệu được gửi tới Google Gemini ngay khi tài liệu được xử lý, và khi bạn tóm tắt, hỏi đáp, tìm kiếm, tạo wiki hoặc tạo thẻ ôn tập (kèm câu hỏi của các thẻ đã có). Tệp gốc thì không.',
            )}
          </p>
        </div>
        <a href={SOURCE_CODE} target="_blank" rel="noreferrer" className="font-semibold text-link">
          {t('Mã nguồn trên GitHub')}
        </a>
        <div className="flex flex-wrap gap-2 lg:hidden">
          <LanguageSwitch />
          <ThemeSwitch />
        </div>
      </footer>
    </div>
  )
}
