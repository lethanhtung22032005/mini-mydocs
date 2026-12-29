import { describe, expect, it } from 'vitest'
import { highlightItem, normalize } from './sourceHighlight'

const excerpt = normalize('Bên thuê có quyền chấm dứt hợp đồng trước hạn nếu bên cho thuê vi phạm.')

describe('tô sáng đoạn nguồn trong text layer', () => {
  it('đoạn chữ nằm trong đoạn trích thì được tô', () => {
    expect(highlightItem('chấm dứt hợp đồng', excerpt)).toBe('<mark>chấm dứt hợp đồng</mark>')
  })

  it('chữ ngoài đoạn trích giữ nguyên', () => {
    expect(highlightItem('Điều 5. Thanh toán', excerpt)).toBe('Điều 5. Thanh toán')
  })

  it('bỏ qua hoa thường, dấu cách thừa và chữ bị tách rời (file Word đổi sang PDF)', () => {
    expect(highlightItem('CHẤ M  dứ t', excerpt)).toBe('<mark>CHẤ M  dứ t</mark>')
  })

  it('đoạn quá ngắn không tô để khỏi tô nhầm khắp trang', () => {
    expect(highlightItem('có', excerpt)).toBe('có')
    expect(highlightItem('  ', excerpt)).toBe('  ')
  })

  it('thoát ký tự HTML vì kết quả được gán vào innerHTML', () => {
    expect(highlightItem('<img src=x onerror=1> & "a"', excerpt)).toBe(
      '&lt;img src=x onerror=1&gt; &amp; &quot;a&quot;',
    )
    expect(highlightItem('có quyền <b>', normalize('có quyền <b> x'))).toBe('<mark>có quyền &lt;b&gt;</mark>')
  })

  it('chuẩn hóa Unicode: chữ có dấu tổ hợp vẫn khớp', () => {
    expect(highlightItem('chấm dứt'.normalize('NFD'), excerpt)).toBe(`<mark>${'chấm dứt'.normalize('NFD')}</mark>`)
  })

  it('dòng chứa đầu hoặc cuối đoạn trích: chỉ tô phần thuộc đoạn trích', () => {
    const source = normalize('Phí gửi xe máy là 120.000 đồng mỗi xe. Điều 5. Sửa chữa nhà <ở>')
    expect(highlightItem('450.000 đồng mỗi tháng. Phí gửi xe máy là 120.000', source)).toBe(
      '450.000 đồng mỗi tháng. <mark>Phí gửi xe máy là 120.000</mark>',
    )
    expect(highlightItem('Sửa chữa nhà <ở> do bên A chịu', source)).toBe(
      '<mark>Sửa chữa nhà &lt;ở&gt;</mark> do bên A chịu',
    )
  })

  it('đoạn trích nằm gọn trong một dòng dài', () => {
    expect(highlightItem('Điều 1. Thời hạn 12 tháng kể từ', normalize('Thời hạn 12 tháng'))).toBe(
      'Điều 1. <mark>Thời hạn 12 tháng</mark> kể từ',
    )
  })

  it('tô một phần dòng dùng dấu tổ hợp không cắt rời dấu', () => {
    const line = 'mỗi tháng. Bên thuê có quyền'.normalize('NFD')
    expect(highlightItem(line, excerpt)).toBe(
      `${'mỗi tháng. '.normalize('NFD')}<mark>${'Bên thuê có quyền'.normalize('NFD')}</mark>`,
    )
  })

  it('phần chung ở rìa quá ngắn thì không tô', () => {
    expect(highlightItem('Điều 3 do bên', excerpt)).toBe('Điều 3 do bên')
  })
})
