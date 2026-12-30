package com.minimydocs.study;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ScheduleTest {

    private static int[] days(Schedule s) {
        var days = new int[4];
        for (var g : Grade.values()) days[g.ordinal()] = s.after(g).intervalDays();
        return days;
    }

    @Test
    void theMoi() {
        assertThat(days(Schedule.NEW)).containsExactly(0, 1, 2, 4);
    }

    @Test
    void nhoTotLienTiepThiGianDan() {
        var s = Schedule.NEW;
        var seen = new int[5];
        for (int i = 0; i < 5; i++) {
            s = s.after(Grade.GOOD);
            seen[i] = s.intervalDays();
        }
        assertThat(seen).containsExactly(2, 5, 13, 33, 83);
    }

    @Test
    void quenThiHocLaiVaCacLanSauGanHon() {
        var s = new Schedule(250, 33).after(Grade.AGAIN);
        assertThat(s).isEqualTo(new Schedule(230, 0));
        assertThat(new Schedule(130, 10).after(Grade.AGAIN).ease()).isEqualTo(130);
    }

    /** Chấm tốt hơn thì không bao giờ gặp lại sớm hơn, và không quá một năm. */
    @Test
    void mucChamLuonTangDanVaCoTran() {
        for (int ease = 130; ease <= 350; ease += 5) {
            for (int interval = 0; interval <= 365; interval++) {
                var d = days(new Schedule(ease, interval));
                assertThat(d).as("ease %d, interval %d", ease, interval).isSorted();
                assertThat(d[1]).isGreaterThanOrEqualTo(Math.min(interval + 1, 365));
                assertThat(d[3]).isLessThanOrEqualTo(365);
            }
        }
    }

    @Test
    void chuoiNgayHoc() {
        var today = LocalDate.of(2027, 3, 1);
        assertThat(StudyService.streak(Set.of(), today)).isZero();
        assertThat(StudyService.streak(Set.of(today), today)).isEqualTo(1);
        // hôm nay chưa học: chuỗi tới hôm qua vẫn giữ, vắt qua tháng
        assertThat(StudyService.streak(Set.of(today.minusDays(1), today.minusDays(2)), today)).isEqualTo(2);
        assertThat(StudyService.streak(Set.of(today, today.minusDays(2)), today)).isEqualTo(1);
        assertThat(StudyService.streak(Set.of(today.minusDays(2)), today)).isZero();
    }
}
