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

    /** Câu dài quá 300 ký tự: câu hỏi khớp phần đầu câu, còn đáp án nằm ở cuối. */
    @Test
    void uuTienTuCuaCauTraLoi() {
        var cau = "Trong trường hợp bên thuê muốn chấm dứt hợp đồng trước hạn thì bên thuê phải thông báo cho bên cho thuê bằng "
                + "văn bản có chữ ký của người đại diện hợp pháp, gửi qua đường bưu điện hoặc trao tận tay, đồng thời phải "
                + "thanh toán đủ các khoản còn nợ và bàn giao nhà nguyên trạng, và thời gian báo trước là 30 ngày.";
        var doan = "Quy định chung ở đây. ".repeat(20) + cau + " Lời kết thúc.".repeat(40);
        var hoi = "Bên thuê muốn chấm dứt hợp đồng trước hạn phải báo trước bao lâu?";
        assertThat(Excerpts.best(doan, hoi, "Thời gian báo trước là 30 ngày.", 300)).contains("thời gian báo trước là 30 ngày");
        // Diễn đạt lại cả câu: con số vẫn phải có mặt
        assertThat(Excerpts.best(doan, hoi, "Bên thuê phải thông báo bằng văn bản trước 30 ngày.", 300)).contains("30 ngày");
        assertThat(Excerpts.best(doan, hoi, "", 300)).startsWith("Trong trường hợp");
    }

    @Test
    void cuoiDoanSauCauRatDaiVanCoNguCanh() {
        var doan = "Đầu. " + "các bên thống nhất nội dung về việc sử dụng nhà ".repeat(30) + ". Cọc 6 triệu.";
        var trich = Excerpts.best(doan, "cọc 6 triệu", 300);
        assertThat(trich).endsWith("Cọc 6 triệu.");
        assertThat(trich.length()).isBetween(150, 300);
    }

    @Test
    void khongCatDoiSo() {
        for (int k = 0; k < 30; k++) {
            var doan = "x".repeat(k) + " chữ khác".repeat(10) + " đã lập 450.000 đồng kho báu" + " phần đuôi".repeat(60);
            assertThat(Excerpts.best(doan, "000 đồng kho báu", 60)).doesNotStartWith(".000").doesNotStartWith("000");
        }
    }

    @Test
    void khongBatDauBangDauDongNgoac() {
        var doan = "「家賃は毎月五日までに支払います。」".repeat(20) + "解約は書面で通知します。" + "水道料金は別です。".repeat(40);
        assertThat(Excerpts.best(doan, "解約は書面", 60)).startsWith("解約");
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
