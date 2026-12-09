package vn.edu.hust.it3180.bluemoon.billing;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.sql.DataSource;

import org.springframework.stereotype.Service;

@Service
public class ChargeSetup {
    private static final String AREA_FEES = """
            SELECT id, ma_loai, ten, tu_ngay, den_ngay FROM loai_khoan_thu
            WHERE nhom = 'BAT_BUOC' AND chu_ky = 'THANG' AND cach_tinh = 'DIEN_TICH'
              AND ma_loai IN (?, ?)
            ORDER BY ma_loai
            """;

    private final DataSource source;

    public ChargeSetup(DataSource source) {
        this.source = source;
    }

    public List<RateOption> rates() throws SQLException {
        try (var connection = source.getConnection()) {
            var db = new BillingSql(connection);
            var options = new ArrayList<RateOption>();
            for (var type : AreaFee.values()) {
                var fees = areaFees(db, type, false);
                if (fees.isEmpty()) {
                    options.add(new RateOption(type.code, type.label, List.of()));
                }
                for (var fee : fees) {
                    options.add(new RateOption(fee.code, fee.name, loadRates(db, fee.id)));
                }
            }
            return options;
        }
    }

    public void addRate(String code, BigDecimal rate, LocalDate start) throws SQLException {
        AreaFee type = AreaFee.fromCode(code);
        validateDate(start, "ngày hiệu lực");
        validateAmount(rate, 13, 4, "Đơn giá");

        transaction(db -> {
            var fees = areaFees(db, type, true);
            if (fees.isEmpty() && type.code.equals(code)) {
                db.execute("""
                        INSERT INTO loai_khoan_thu (ma_loai, ten, nhom, chu_ky, cach_tinh, tu_ngay)
                        VALUES (?, ?, 'BAT_BUOC', 'THANG', 'DIEN_TICH', ?)
                        ON DUPLICATE KEY UPDATE id = id
                        """, type.code, type.label, start);
                fees = areaFees(db, type, true);
            }
            var fee = fees.stream().filter(row -> row.code.equals(code)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Loại phí không còn khả dụng. Hãy chọn lại."));
            if (!fee.activeOn(start)) {
                throw new IllegalArgumentException("Ngày hiệu lực phải nằm trong thời gian áp dụng của loại phí.");
            }

            Rate previous = null;
            Rate next = null;
            var history = loadRates(db, fee.id);
            for (int i = 0; i < history.size(); i++) {
                var row = history.get(i);
                if (i > 0) {
                    var earlier = history.get(i - 1);
                    if (earlier.end == null || earlier.end.isAfter(row.start)) {
                        throw new IllegalArgumentException("Lịch sử đơn giá có khoảng chồng lấn. Cần đối chiếu trước khi thêm.");
                    }
                }
                if (row.start.equals(start)) {
                    throw new IllegalArgumentException("Đã có đơn giá bắt đầu vào ngày này.");
                }
                if (row.start.isBefore(start)) previous = row;
                else if (next == null) next = row;
            }

            LocalDate end = fee.end;
            if (next != null && (end == null || next.start.isBefore(end))) end = next.start;
            if (previous != null && (previous.end == null || previous.end.isAfter(start))) {
                if (previous.end != null && (end == null || previous.end.isBefore(end))) end = previous.end;
                db.execute("UPDATE don_gia_phi SET den_ngay = ? WHERE id = ?", start, previous.id);
            }
            db.insert("""
                    INSERT INTO don_gia_phi (loai_khoan_thu_id, don_gia, tu_ngay, den_ngay) VALUES (?, ?, ?, ?)
                    """, fee.id, rate, start, end);
            return null;
        });
    }

    public List<Period> periods(YearMonth filter) throws SQLException {
        String sql = "SELECT id, nam, thang FROM ky_thu WHERE loai_ky = 'THANG'";
        BillingSql.Mapper<Period> read = row -> new Period(row.getLong(1), YearMonth.of(row.getInt(2), row.getInt(3)));
        try (var connection = source.getConnection()) {
            var db = new BillingSql(connection);
            if (filter == null) return db.rows(sql + " ORDER BY nam DESC, thang DESC", read);
            MonthlyPeriods.validate(filter);
            return db.rows(sql + " AND nam = ? AND thang = ?", read, filter.getYear(), filter.getMonthValue());
        }
    }

    public Period ensurePeriod(YearMonth month) throws SQLException {
        MonthlyPeriods.validate(month);
        return transaction(db -> new Period(MonthlyPeriods.ensureLocked(db, month), month));
    }

    public List<Fund> funds() throws SQLException {
        try (var connection = source.getConnection()) {
            return new BillingSql(connection).rows("""
                    SELECT ma_loai, ten FROM loai_khoan_thu
                    WHERE nhom = 'TU_NGUYEN' AND chu_ky = 'DOT' AND cach_tinh = 'THUC_GOP'
                    ORDER BY ten, ma_loai
                    """, row -> new Fund(row.getString(1), row.getString(2)));
        }
    }

    public List<Campaign> campaigns() throws SQLException {
        try (var connection = source.getConnection()) {
            return new BillingSql(connection).rows("""
                    SELECT k.ma_dot, l.ten, d.ten_dot, d.muc_dich, d.ngay_mo, d.ngay_ket_thuc,
                           d.muc_goi_y, d.trang_thai
                    FROM dot_dong_gop d JOIN ky_thu k ON k.id = d.ky_thu_id
                    JOIN loai_khoan_thu l ON l.id = d.loai_khoan_thu_id
                    WHERE k.loai_ky = 'DOT' AND l.nhom = 'TU_NGUYEN'
                    ORDER BY d.ngay_mo DESC, k.id DESC
                    """, row -> new Campaign(row.getString(1), row.getString(2), row.getString(3), row.getString(4),
                    row.getObject(5, LocalDate.class), row.getObject(6, LocalDate.class), row.getBigDecimal(7),
                    row.getString(8).equals("MO")));
        }
    }

    public void openCampaign(String fundCode, String fundName, String batchCode, String batchName, String purpose,
                             LocalDate start, LocalDate end, BigDecimal suggested, long operator) throws SQLException {
        String fundKey = code(fundCode, "Mã quỹ", 32);
        String batchKey = code(batchCode, "Mã đợt", 40);
        String name = text(batchName, "Tên đợt", 120, true);
        String description = text(purpose, "Mục đích", 255, false);
        String newFundName = text(fundName, "Tên quỹ", 120, false);
        validateDate(start, "ngày mở đợt");
        validateDate(end, "ngày kết thúc đợt");
        if (end.isBefore(start)) throw new IllegalArgumentException("Ngày kết thúc phải từ ngày mở đợt trở đi.");
        if (suggested != null) validateAmount(suggested, 16, 0, "Mức gợi ý");

        transaction(db -> {
            var funds = fundByCode(db, fundKey);
            if (funds.isEmpty()) {
                if (newFundName == null) throw new IllegalArgumentException("Nhập tên để tạo quỹ mới.");
                db.execute("""
                        INSERT INTO loai_khoan_thu (ma_loai, ten, nhom, chu_ky, cach_tinh, tu_ngay)
                        VALUES (?, ?, 'TU_NGUYEN', 'DOT', 'THUC_GOP', ?)
                        ON DUPLICATE KEY UPDATE id = id
                        """, fundKey, newFundName, start);
                funds = fundByCode(db, fundKey);
            }
            if (funds.isEmpty()) throw new IllegalArgumentException("Mã quỹ đã được dùng cho loại khoản thu khác.");
            var fund = funds.get(0);
            if (!fund.activeOn(start) || !fund.activeOn(end)) {
                throw new IllegalArgumentException("Đợt phải nằm trong thời gian áp dụng của quỹ.");
            }

            long period;
            try {
                period = db.insert("INSERT INTO ky_thu (loai_ky, ma_dot) VALUES ('DOT', ?)", batchKey);
            } catch (SQLException failure) {
                if (failure.getErrorCode() == 1062) throw new IllegalArgumentException("Mã đợt đã tồn tại.");
                throw failure;
            }
            db.execute("""
                    INSERT INTO dot_dong_gop (ky_thu_id, loai_khoan_thu_id, ten_dot, muc_dich, ngay_mo,
                                              ngay_ket_thuc, muc_goi_y, trang_thai, tao_boi_id, tao_luc)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'MO', ?, UTC_TIMESTAMP(3))
                    """, period, fund.id, name, description, start, end, suggested, operator);
            return null;
        });
    }

    private static List<Fee> areaFees(BillingSql db, AreaFee type, boolean lock) throws SQLException {
        return db.rows(AREA_FEES + (lock ? " FOR UPDATE" : ""), ChargeSetup::readFee, type.code, type.demoCode);
    }

    private static List<Fee> fundByCode(BillingSql db, String key) throws SQLException {
        return db.rows("""
                SELECT id, ma_loai, ten, tu_ngay, den_ngay FROM loai_khoan_thu
                WHERE ma_loai = ? AND nhom = 'TU_NGUYEN' AND chu_ky = 'DOT' AND cach_tinh = 'THUC_GOP'
                FOR UPDATE
                """, ChargeSetup::readFee, key);
    }

    private static Fee readFee(ResultSet row) throws SQLException {
        return new Fee(row.getLong(1), row.getString(2), row.getString(3), row.getObject(4, LocalDate.class),
                row.getObject(5, LocalDate.class));
    }

    private static List<Rate> loadRates(BillingSql db, long id) throws SQLException {
        return db.rows("""
                SELECT id, don_gia, tu_ngay, den_ngay FROM don_gia_phi
                WHERE loai_khoan_thu_id = ? ORDER BY tu_ngay
                """, row -> new Rate(row.getLong(1), row.getBigDecimal(2), row.getObject(3, LocalDate.class),
                row.getObject(4, LocalDate.class)), id);
    }

    private static void validateAmount(BigDecimal value, int wholeDigits, int fractionDigits, String label) {
        if (value == null || value.signum() <= 0 || value.compareTo(BigDecimal.TEN.pow(wholeDigits)) >= 0
                || value.stripTrailingZeros().scale() > fractionDigits) {
            throw new IllegalArgumentException(label + " phải dương, tối đa " + wholeDigits + " chữ số phần nguyên và "
                    + fractionDigits + " chữ số thập phân.");
        }
    }

    private static void validateDate(LocalDate date, String label) {
        if (date == null || date.getYear() < 1000 || date.getYear() > 9999) {
            throw new IllegalArgumentException("Chọn " + label + " hợp lệ (năm từ 1000 đến 9999).");
        }
    }

    private static String code(String raw, String label, int maxLength) {
        String value = text(raw, label, maxLength, true).toUpperCase(Locale.ROOT);
        if (value.length() > maxLength || !value.matches("[A-Z0-9][A-Z0-9_-]*")) {
            throw new IllegalArgumentException(label + " phải dùng chữ không dấu, số, gạch nối hoặc gạch dưới.");
        }
        return value;
    }

    private static String text(String raw, String label, int maxLength, boolean required) {
        String value = raw == null ? "" : raw.strip();
        if (required && value.isEmpty()) throw new IllegalArgumentException("Nhập " + label.toLowerCase(Locale.ROOT) + ".");
        if (value.length() > maxLength) {
            throw new IllegalArgumentException(label + " dài tối đa " + maxLength + " ký tự.");
        }
        return value.isEmpty() ? null : value;
    }

    private <T> T transaction(Work<T> work) throws SQLException {
        try (var connection = source.getConnection()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            connection.setAutoCommit(false);
            try {
                T value = work.run(new BillingSql(connection));
                connection.commit();
                return value;
            } catch (RuntimeException | SQLException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    private interface Work<T> { T run(BillingSql db) throws SQLException; }

    private enum AreaFee {
        MANAGEMENT("QL", "TV04_QL", "Phí quản lý"), SERVICE("DV", "TV04_DV", "Phí dịch vụ");

        private final String code;
        private final String demoCode;
        private final String label;

        AreaFee(String code, String demoCode, String label) {
            this.code = code;
            this.demoCode = demoCode;
            this.label = label;
        }

        static AreaFee fromCode(String code) {
            for (var type : values()) {
                if (type.code.equals(code) || type.demoCode.equals(code)) return type;
            }
            throw new IllegalArgumentException("Chọn phí quản lý hoặc phí dịch vụ.");
        }
    }

    private record Fee(long id, String code, String name, LocalDate start, LocalDate end) {
        boolean activeOn(LocalDate day) {
            return MonthlyCharges.isActiveAt(start, end, day);
        }
    }

    public record Rate(long id, BigDecimal amount, LocalDate start, LocalDate end) { }
    public record RateOption(String code, String name, List<Rate> history) { }
    public record Fund(String code, String name) { }
    public record Period(long id, YearMonth month) {
        public LocalDate dueDate() { return month.atEndOfMonth(); }
    }
    public record Campaign(String code, String fund, String name, String purpose, LocalDate start, LocalDate end,
                           BigDecimal suggested, boolean open) { }
}
