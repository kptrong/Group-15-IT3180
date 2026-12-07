package vn.edu.hust.it3180.bluemoon.reporting;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.YearMonth;
import javax.sql.DataSource;

public final class FeeReport {
    private static final String MONTH_TOTALS = """
            SELECT COALESCE(SUM(CASE WHEN p.trang_thai = 'DA_THU'
                                    THEN t.so_tien_thuc_nhan ELSE 0 END), 0) AS da_thu,
                   COALESCE(SUM(CASE WHEN p.trang_thai = 'CHUA_THU' AND l.nhom = 'BAT_BUOC'
                                    THEN p.so_tien_hien_hanh ELSE 0 END), 0) AS con_phai_thu
            FROM ky_thu k
            JOIN phieu_thu p ON p.ky_thu_id = k.id
            JOIN loai_khoan_thu l ON l.id = p.loai_khoan_thu_id
            LEFT JOIN thanh_toan_phieu t ON t.phieu_thu_id = p.id
            WHERE k.loai_ky = 'THANG' AND k.nam = ? AND k.thang = ?
            """;

    private final DataSource dataSource;

    public FeeReport(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public Totals forMonth(YearMonth month) throws SQLException {
        try (var connection = dataSource.getConnection();
             var query = connection.prepareStatement(MONTH_TOTALS)) {
            query.setInt(1, month.getYear());
            query.setInt(2, month.getMonthValue());
            try (var result = query.executeQuery()) {
                result.next();
                return new Totals(result.getBigDecimal("da_thu"), result.getBigDecimal("con_phai_thu"));
            }
        }
    }

    public record Totals(BigDecimal collected, BigDecimal outstanding) {}
}
