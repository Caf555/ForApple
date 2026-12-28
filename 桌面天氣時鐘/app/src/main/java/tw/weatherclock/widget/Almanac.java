package tw.weatherclock.widget;

/** 農曆與二十四節氣，全部在手機裡計算，不需要網路。以臺灣時間為準。 */
final class Almanac {
    private static final String[] MONTH = {"正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "十一", "十二"};
    private static final String[] TERM = {"春分", "清明", "穀雨", "立夏", "小滿", "芒種", "夏至", "小暑", "大暑", "立秋", "處暑", "白露",
            "秋分", "寒露", "霜降", "立冬", "小雪", "大雪", "冬至", "小寒", "大寒", "立春", "雨水", "驚蟄"};
    private static final long DAY = 86400000L, OFFSET = 8 * 3600000L;

    /**
     * 農曆 2026 到 2050 年，每年一個數字：第 0 位起依序是每個月（含閏月）是否 30 天，第 13 位以上是閏幾月。
     * 不用 Android 內建的農曆，因為它把 2027 年春節算成 2 月 7 日（正確是 2 月 6 日）。
     */
    private static final int[] YEARS = {0x725, 0x64b, 0xac97, 0xcab, 0x55a, 0x6ad6, 0xb69, 0x17752, 0xb52, 0xb25, 0xda4b, 0xa4b, 0x4ab, 0xa55b, 0x5ad, 0xb6a, 0x5b52,
            0xd92, 0xfd25, 0xd25, 0xa55, 0xb4ad, 0x4b6, 0x5b5, 0x6daa};
    private static final long FIRST = 20501;          // 2026-02-17（農曆 2026 年正月初一）是 1970 年起的第幾天

    /** 例如「十一月十九」；超出表格範圍回傳空字串 */
    static String lunar(long now) {
        long left = (now + OFFSET) / DAY - FIRST;
        if (left < 0) return "";
        for (int y : YEARS) {
            int leap = y >> 13;
            for (int i = 0; i < (leap > 0 ? 13 : 12); i++) {
                int size = 29 + (y >> i & 1);
                if (left >= size) { left -= size; continue; }
                int d = (int) left + 1;
                String n = d == 10 ? "初十" : d == 20 ? "二十" : d == 30 ? "三十" : new String[]{"初", "十", "廿"}[d / 10] + "一二三四五六七八九".charAt(d % 10 - 1);
                return (leap > 0 && i == leap ? "閏" : "") + MONTH[leap > 0 && i >= leap ? i - 1 : i] + "月" + n;
            }
        }
        return "";
    }

    /** 今天是節氣就回傳名稱，不是就回傳空字串 */
    static String term(long now) {
        long start = (now + OFFSET) / DAY * DAY - OFFSET;
        int a = (int) (sun(start) / 15), b = (int) (sun(start + DAY) / 15);
        return a == b ? "" : TERM[b];
    }

    /** 太陽視黃經（度），誤差約 0.01 度，相當於十幾分鐘 */
    private static double sun(long ms) {
        double t = (ms / 86400000.0 + 2440587.5 + 70 / 86400.0 - 2451545) / 36525;
        double m = Math.toRadians(357.52911 + 35999.05029 * t - .0001537 * t * t), o = Math.toRadians(125.04 - 1934.136 * t);
        double l = 280.46646 + 36000.76983 * t + .0003032 * t * t + (1.914602 - .004817 * t) * Math.sin(m) + (.019993 - .000101 * t) * Math.sin(2 * m)
                + .000289 * Math.sin(3 * m) - .00569 - .00478 * Math.sin(o);
        return ((l % 360) + 360) % 360;
    }
}
