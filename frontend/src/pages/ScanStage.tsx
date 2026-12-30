import { Pause, Play } from 'lucide-react'
import { useState } from 'react'
import { type Message, msg, useT } from '../i18n/i18n'

type Sheet = { file: Message; page: number; title?: Message; parts: [heading: Message, text: Message][] }

const CONTRACT = msg('Hợp đồng thuê nhà.docx')
const DATABASE = msg('Nhập môn cơ sở dữ liệu.pdf')

/** Trích (có lược bớt) từ hai tài liệu mẫu trong deploy/demo, đúng số trang thật. Tờ đầu là tờ nằm dưới vạch khi mở trang. */
const SHEETS: Sheet[] = [
  {
    file: CONTRACT,
    page: 2,
    parts: [
      [
        msg('Điều 4. Chi phí khác'),
        msg(
          'Bên B tự trả tiền điện theo giá nhà nước, tiền nước 25.000 đồng mỗi mét khối, phí quản lý 450.000 đồng mỗi tháng.',
        ),
      ],
      [
        msg('Điều 5. Sửa chữa'),
        msg(
          'Bên A sửa các hư hỏng về kết cấu, đường ống và thiết bị do hao mòn tự nhiên trong vòng 7 ngày kể từ khi được báo.',
        ),
      ],
      [
        msg('Điều 6. Chấm dứt hợp đồng'),
        msg(
          'Bên nào muốn chấm dứt trước hạn phải báo bằng văn bản ít nhất 30 ngày. Bên B báo không đủ thời gian thì mất tiền cọc.',
        ),
      ],
    ],
  },
  {
    file: DATABASE,
    page: 1,
    title: msg('Nhập môn cơ sở dữ liệu quan hệ'),
    parts: [
      [
        msg('1. Bảng, dòng và khóa'),
        msg('Cơ sở dữ liệu quan hệ lưu dữ liệu trong các bảng. Mỗi dòng là một bản ghi, mỗi cột là một thuộc tính.'),
      ],
      [
        msg('2. Chuẩn hóa'),
        msg(
          'Dạng chuẩn 1 yêu cầu mỗi ô chỉ chứa một giá trị. Dạng chuẩn 2 yêu cầu mọi cột không khóa phụ thuộc vào toàn bộ khóa chính.',
        ),
      ],
    ],
  },
  {
    file: DATABASE,
    page: 2,
    parts: [
      [
        msg('3. Chỉ mục'),
        msg(
          'Chỉ mục B-tree giúp tìm một dòng mà không phải đọc cả bảng. Đổi lại, mỗi lần thêm, sửa, xóa phải cập nhật thêm chỉ mục nên ghi chậm hơn và tốn dung lượng. Với chỉ mục nhiều cột, thứ tự cột quan trọng: truy vấn phải dùng cột đứng đầu thì mới tận dụng được.',
        ),
      ],
    ],
  },
  {
    file: DATABASE,
    page: 3,
    parts: [
      [
        msg('4. Giao dịch'),
        msg(
          'Giao dịch gom nhiều câu lệnh thành một đơn vị, có bốn tính chất ACID: nguyên tử, nhất quán, cô lập và bền vững. Mức cô lập mặc định của InnoDB trong MySQL là REPEATABLE READ. Deadlock xảy ra khi hai giao dịch chờ khóa của nhau.',
        ),
      ],
    ],
  },
  {
    file: CONTRACT,
    page: 1,
    title: msg('HỢP ĐỒNG THUÊ NHÀ'),
    parts: [
      [msg('Điều 2. Thời hạn'), msg('Thời hạn thuê là 12 tháng, tính từ ngày 01/03/2027.')],
      [
        msg('Điều 3. Tiền thuê và đặt cọc'),
        msg(
          'Tiền thuê là 9.500.000 đồng mỗi tháng, trả trước ngày 05 hằng tháng bằng chuyển khoản. Bên B đặt cọc hai tháng tiền thuê, tức 19.000.000 đồng.',
        ),
      ],
    ],
  },
]

// Các lượt giống nhau: chạy hết một lượt thì quay về đầu mà không thấy chỗ nối
const LOOP = [0, 1, 2, 3].flatMap((round) =>
  SHEETS.map((sheet) => ({ ...sheet, key: `${round}-${sheet.file.key}-${sheet.page}` })),
)

function Track({ side }: { side: 'read' | 'paper' }) {
  const t = useT()
  return (
    <div className={`scan-half scan-${side}`}>
      <div className="scan-track">
        {LOOP.map(({ key, file, page, title, parts }) => (
          <div key={key}>
            <p className="scan-file">{t(file)}</p>
            <div className="scan-sheet">
              {title && <p className="scan-title">{t(title)}</p>}
              {parts.map(([heading, text]) => (
                <div key={heading.key} className="scan-part">
                  <p className="font-bold">{t(heading)}</p>
                  <p>{t(text)}</p>
                </div>
              ))}
              <p className="scan-page">{side === 'read' ? t('trang {pages}', { pages: page }) : page}</p>
            </div>
          </div>
        ))}
      </div>
    </div>
  )
}

/** Trang giấy đi qua vạch thì thành chữ kèm số trang. Hai lớp chồng khít nhau, mỗi lớp chỉ hiện một bên vạch. */
export function ScanStage() {
  const t = useT()
  const [paused, setPaused] = useState(false)
  const Icon = paused ? Play : Pause
  return (
    <section className="relative">
      <p className="sr-only">
        {t('Hình minh họa: trang PDF và Word đi qua một vạch quét, chữ trên trang được đọc ra kèm số trang.')}
      </p>
      <div className="scan" data-paused={paused || undefined} aria-hidden="true">
        <Track side="read" />
        <Track side="paper" />
        <div className="scan-line" />
      </div>
      <button
        type="button"
        onClick={() => setPaused(!paused)}
        className="absolute right-2 bottom-2 inline-flex cursor-pointer items-center gap-2 rounded-lg bg-surface px-3 py-2 text-sm font-semibold text-slate-700 shadow-sm hover:bg-slate-50 motion-reduce:hidden"
      >
        <Icon className="size-4" aria-hidden /> {paused ? t('Chạy tiếp') : t('Tạm dừng')}
      </button>
    </section>
  )
}
