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
}
