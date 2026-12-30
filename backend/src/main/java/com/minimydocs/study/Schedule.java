package com.minimydocs.study;

/**
 * Lịch lặp lại ngắt quãng, rút gọn từ SM-2: nhớ tốt thì lần sau xa dần, quên thì học lại từ đầu và các lần sau gần hơn.
 *
 * @param ease hệ số giãn, tính theo phần trăm
 * @param intervalDays số ngày tới lần ôn sau; 0 là ôn lại trong hôm nay
 */
record Schedule(int ease, int intervalDays) {
    static final Schedule NEW = new Schedule(250, 0);
    private static final int MIN_EASE = 130;
    private static final int MAX_EASE = 350;
    static final int MAX_DAYS = 365;

    Schedule after(Grade grade) {
        // luôn xa hơn mức chấm kém hơn một bậc, kể cả khi hệ số đã xuống thấp nhất
        int hard = Math.max(intervalDays + 1, Math.round(intervalDays * 1.2f));
        int good = Math.max(hard + 1, Math.round(intervalDays * ease / 100f));
        int easy = Math.max(good + 2, Math.round(intervalDays * ease / 100f * 1.3f));
        return switch (grade) {
            case AGAIN -> of(ease - 20, 0);
            case HARD -> of(ease - 15, hard);
            case GOOD -> of(ease, good);
            case EASY -> of(ease + 15, easy);
        };
    }

    private static Schedule of(int ease, int days) {
        return new Schedule(Math.clamp(ease, MIN_EASE, MAX_EASE), Math.min(days, MAX_DAYS));
    }
}
