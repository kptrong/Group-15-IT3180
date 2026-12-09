package vn.edu.hust.it3180.bluemoon.billing;

import java.sql.SQLException;
import java.time.YearMonth;

final class MonthlyPeriods {
    private MonthlyPeriods() { }

    static void validate(YearMonth month) {
        if (month == null || month.getYear() < 1000 || month.getYear() > 9999) {
            throw new IllegalArgumentException("Chọn kỳ tháng với năm từ 1000 đến 9999.");
        }
    }

    // Call inside the same transaction as the operation that uses the period.
    static long ensureLocked(BillingSql db, YearMonth month) throws SQLException {
        db.execute("""
                INSERT INTO ky_thu (loai_ky, nam, thang) VALUES ('THANG', ?, ?)
                ON DUPLICATE KEY UPDATE id = id
                """, month.getYear(), month.getMonthValue());
        return db.rows("""
                SELECT id FROM ky_thu WHERE loai_ky = 'THANG' AND nam = ? AND thang = ? FOR UPDATE
                """, row -> row.getLong(1), month.getYear(), month.getMonthValue()).get(0);
    }
}
