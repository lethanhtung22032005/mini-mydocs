import { BookOpen } from 'lucide-react'
import { Link } from 'react-router'
import { useTitle } from '../components/useTitle'
import { ScanStage } from './ScanStage'

const SOURCE_CODE = 'https://github.com/lethanhtung22032005/mini-mydocs'

const FEATURES = [
  ['Tóm tắt', 'Rút ý chính của cả tài liệu hoặc một khoảng trang, kèm số trang để mở lại đúng chỗ.'],
  ['Hỏi đáp có nguồn', 'Hỏi một tài liệu, một danh mục hoặc cả thư viện. Bấm vào nguồn để mở đúng trang.'],
  ['Tìm theo ý nghĩa', 'Gõ điều bạn nhớ mang máng, không cần đúng từng chữ trong tài liệu.'],
  ['Wiki', 'Mỗi tài liệu thành một trang ghi chú, có mục lục chung, tải về được dưới dạng Markdown.'],
] as const

/** Trang chủ cho người chưa đăng nhập (FR-UI-06). */
export function LandingPage() {
  useTitle('Hỏi đáp với tài liệu của bạn')
  return (
    <div className="min-h-screen bg-white">
      <header className="mx-auto flex max-w-6xl items-center justify-between gap-3 px-4 py-4 sm:px-6">
        <p className="flex items-center gap-2 font-bold sm:text-lg">
          <BookOpen className="text-primary" aria-hidden /> Mini MyDocs
        </p>
        <nav aria-label="Tài khoản" className="flex items-center gap-1 text-sm sm:gap-3 sm:text-base">
          <Link to="/login" className="px-2 py-2.5 font-semibold text-slate-700 hover:text-primary">
            Đăng nhập
          </Link>
          <Link to="/register" className="btn-primary">
            Đăng ký
          </Link>
        </nav>
      </header>

      <main>
        <section className="mx-auto grid max-w-6xl gap-6 px-4 pt-8 pb-10 sm:px-6 lg:grid-cols-[3fr_2fr] lg:items-end lg:gap-12 lg:pt-14 lg:pb-12">
          <h1 className="text-4xl leading-[1.12] font-bold tracking-tight text-balance sm:text-5xl">
            <span className="block">Hỏi tài liệu của bạn.</span>{' '}
            <span className="block">Biết câu trả lời nằm ở trang nào.</span>
          </h1>
          <div>
            <p className="text-lg text-slate-600">
              Tải PDF hoặc Word lên. Mini MyDocs đọc từng trang, tóm tắt và trả lời câu hỏi kèm nguồn để bạn tự kiểm
              tra.
            </p>
            <div className="mt-5 flex flex-wrap gap-3">
              <Link to="/register" className="btn-primary">
                Dùng thử
              </Link>
              <a href={SOURCE_CODE} target="_blank" rel="noreferrer" className="btn-secondary">
                Xem mã nguồn
              </a>
            </div>
          </div>
        </section>

        <ScanStage />

        <section className="mx-auto max-w-6xl px-4 py-16 sm:px-6 lg:py-24">
          <h2 className="text-3xl font-bold tracking-tight">Mỗi câu trả lời đều chỉ về trang gốc</h2>
          <p className="mt-2 text-slate-600">Ví dụ với bản hợp đồng thuê nhà mẫu ở trên.</p>
          <div className="mt-8 grid gap-8 lg:grid-cols-2 lg:gap-12">
            <div className="space-y-4">
              <p className="ml-auto w-fit max-w-[85%] rounded-2xl rounded-br-sm bg-primary px-4 py-3 text-white">
                Muốn chấm dứt hợp đồng trước hạn thì phải làm gì?
              </p>
              <div className="max-w-[95%] rounded-2xl rounded-bl-sm bg-slate-100 px-4 py-3">
                <p>
                  Bạn phải báo bằng văn bản ít nhất 30 ngày. Nếu bên thuê báo không đủ thời gian thì mất tiền cọc. [1]
                </p>
                <p className="mt-3 w-fit rounded-lg bg-white px-3 py-1.5 text-sm font-semibold text-primary">
                  [1] Hợp đồng thuê nhà, trang 2
                </p>
              </div>
            </div>
            <figure className="self-start border-l-4 border-primary pl-6">
              <blockquote className="scan-serif text-lg leading-relaxed">
                <p className="font-bold">Điều 6. Chấm dứt hợp đồng</p>
                <p>
                  <mark className="bg-yellow-200">
                    Bên nào muốn chấm dứt trước hạn phải báo bằng văn bản ít nhất 30 ngày. Bên B báo không đủ thời gian
                    thì mất tiền cọc.
                  </mark>{' '}
                  Bên A báo không đủ thời gian thì trả lại tiền cọc và bồi thường thêm một tháng tiền thuê.
                </p>
              </blockquote>
              <figcaption className="mt-3 text-sm text-slate-600">Đoạn gốc ở trang 2 được tô sáng</figcaption>
            </figure>
          </div>
        </section>

        <section className="bg-slate-50">
          <div className="mx-auto grid max-w-6xl gap-8 px-4 py-16 sm:px-6 lg:grid-cols-[2fr_3fr] lg:gap-12 lg:py-24">
            <h2 className="text-3xl font-bold tracking-tight text-balance">Đọc ít hơn, tìm lại nhanh hơn</h2>
            <dl className="divide-y divide-slate-200">
              {FEATURES.map(([name, text]) => (
                <div key={name} className="grid gap-1 py-5 first:pt-0 last:pb-0 sm:grid-cols-[11rem_1fr] sm:gap-6">
                  <dt className="font-bold">{name}</dt>
                  <dd className="text-slate-600">{text}</dd>
                </div>
              ))}
            </dl>
          </div>
        </section>
      </main>

      <footer className="mx-auto grid max-w-6xl gap-6 px-4 py-10 text-sm text-slate-600 sm:px-6 lg:grid-cols-[1fr_auto]">
        <div className="max-w-2xl space-y-1">
          <p>Nhận PDF có lớp chữ, .docx và .doc, mỗi tệp tối đa 20 MB và 300 trang. Chưa đọc được ảnh và PDF scan.</p>
          <p>
            Chữ trong tài liệu được gửi tới Google Gemini ngay khi tài liệu được xử lý, và khi bạn tóm tắt, hỏi đáp, tìm
            kiếm hoặc tạo wiki. Tệp gốc thì không.
          </p>
        </div>
        <a href={SOURCE_CODE} target="_blank" rel="noreferrer" className="font-semibold text-primary">
          Mã nguồn trên GitHub
        </a>
      </footer>
    </div>
  )
}
