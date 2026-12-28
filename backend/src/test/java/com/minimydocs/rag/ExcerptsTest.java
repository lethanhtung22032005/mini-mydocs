package com.minimydocs.rag;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ExcerptsTest {
    static final String HOP_DONG = """
            Điều 4. Chi phí khác Bên B tự trả tiền điện theo giá nhà nước, tiền nước 25.000 đồng mỗi mét khối, phí quản lý \
            450.000 đồng mỗi tháng. Phí gửi xe máy là 120.000 đồng mỗi xe mỗi tháng. Điều 5. Sửa chữa Bên A sửa các hư hỏng \
            về kết cấu, đường ống và thiết bị do hao mòn tự nhiên trong vòng 7 ngày kể từ khi được báo. Bên B trả chi phí \
            nếu hư hỏng do mình gây ra. Điều 6. Chấm dứt hợp đồng Bên nào muốn chấm dứt trước hạn phải báo bằng văn bản ít \
            nhất 30 ngày. Bên B báo không đủ thời gian thì mất tiền cọc. Bên A báo không đủ thời gian thì trả lại tiền cọc \
            và bồi thường thêm một tháng tiền thuê.""";

    @Test
    void layPhanKhopCauHoiChuKhongPhaiPhanDau() {
        var trich = Excerpts.best(HOP_DONG, "Muốn chấm dứt hợp đồng trước hạn phải báo bao lâu, có mất tiền cọc không?", 300);
        assertThat(trich).contains("ít nhất 30 ngày", "mất tiền cọc");
        assertThat(HOP_DONG).contains(trich); // nguyên văn, không ghép chữ
        assertThat(trich.codePointCount(0, trich.length())).isLessThanOrEqualTo(300);
    }

    @Test
    void doanNganGiuNguyen() {
        assertThat(Excerpts.best("Ngắn thôi.", "gì cũng được", 300)).isEqualTo("Ngắn thôi.");
    }

    @Test
    void khongTuNaoKhopThiLayPhanDau() {
        assertThat(Excerpts.best(HOP_DONG, "xyz ???", 300)).isEqualTo(HOP_DONG.substring(0, 300));
    }

    @Test
    void cauDaiKhongDauChamVanTimDuoc() {
        var dai = "chữ thường lặp lại ".repeat(60) + "mật mã kho báu nằm ở đây " + "phần đuôi khác ".repeat(40);
        assertThat(Excerpts.best(dai, "kho báu nằm ở đâu", 300)).contains("kho báu nằm ở");
    }

    @Test
    void khongCatDoiKyTuNgoaiBmp() {
        var trich = Excerpts.best("😀".repeat(400), "gì", 300);
        assertThat(trich).isEqualTo("😀".repeat(300));
    }

    @Test
    void cauDaiVanLayTuDauCau() {
        var cau = "Trường hợp bên thuê không phải bồi thường là khi có thiên tai, dịch bệnh hoặc lệnh của cơ quan nhà nước "
                + "khiến bên thuê không thể tiếp tục sử dụng nhà cho mục đích kinh doanh.";
        var trich = Excerpts.best("Điều khoản chung. ".repeat(30) + cau + " Lời kết.".repeat(60), "mục đích kinh doanh", 300);
        assertThat(trich).startsWith("Trường hợp bên thuê");
    }

    @Test
    void khopOCuoiDoanThiLayThemNguCanhPhiaTruoc() {
        var dau = "Tiền điện tính theo giá nhà nước. ".repeat(38);
        var trich = Excerpts.best(dau + "Tiền cọc là 6 triệu đồng.", "Tiền cọc bao nhiêu?", 300);
        assertThat(trich).startsWith("Tiền điện").endsWith("Tiền cọc là 6 triệu đồng.");
        assertThat(trich.length()).isBetween(250, 300);
    }

    @Test
    void tiengNhatKhongCoDauCach() {
        var cau = "解約する場合は30日前までに書面で通知しなければなりません。";
        var trich = Excerpts.best("家賃は毎月五日までに支払います。".repeat(26) + cau + "水道料金は別に計算します。".repeat(30),
                "解約する場合は何日前に通知しますか", 300);
        assertThat(trich).startsWith(cau);
    }

    @Test
    void giuSoDieuVaDauMoNgoac() {
        var dau = "Quy định chung ở đây. ".repeat(20);
        var duoi = " Lời kết thúc.".repeat(40);
        assertThat(Excerpts.best(dau + "Điều 5. Sửa chữa nhà do bên A chịu." + duoi, "sửa chữa nhà", 300)).startsWith("Điều 5. Sửa");
        assertThat(Excerpts.best(dau + "(Sửa chữa nhà do bên A chịu.)" + duoi, "sửa chữa nhà", 300)).startsWith("(Sửa");
    }

    @Test
    void cauHoiDangNfdVanKhop() {
        var nfd = java.text.Normalizer.normalize("tiền cọc", java.text.Normalizer.Form.NFD);
        assertThat(Excerpts.best("Quy định chung ở đây. ".repeat(30) + "Tiền cọc hai tháng.", nfd, 300)).contains("Tiền cọc");
    }

    /** Mọi đầu vào: nguyên văn, không quá giới hạn, không xé cặp surrogate. */
    @Test
    void luonLaMotPhanCuaDoan() {
        var random = new java.util.Random(7);
        var manh = new String[] {"a", "Điều 5. ", "tiền cọc ", "。", "解約", "😀", "𠮷", ". ", "\n", "(", "-5% ", "e\u0301", "  "};
        for (int i = 0; i < 5000; i++) {
            var text = new StringBuilder();
            for (int k = random.nextInt(60); k >= 0; k--) text.append(manh[random.nextInt(manh.length)]);
            var trich = Excerpts.best(text.toString(), "tiền cọc 解約 𠮷 5", 40);
            assertThat(text.toString()).contains(trich);
            assertThat(trich.codePointCount(0, trich.length())).isLessThanOrEqualTo(40);
            assertThat(trich.codePoints().noneMatch(c -> c >= 0xD800 && c <= 0xDFFF)).isTrue();
        }
    }
}
