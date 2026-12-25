package vn.edu.hust.it3180.bluemoon.payment;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.sql.DataSource;

import org.springframework.stereotype.Service;

/**
 * TV06 · Tra cứu phiếu thu theo hộ, kỳ tháng và tình trạng.
 * Tình trạng QUA_HAN được suy ra khi đọc (QD-08), không lưu vào phiếu.
 */
@Service
public class PaymentSlips {
    public static final int LIMIT = 500;

    private static final String DISPLAY_STATUS = """
            EXISTS (SELECT 1 FROM giao_dich_nop_tien g WHERE g.phieu_thu_id = p.id
                    AND g.trang_thai = 'CHO_DUYET') AS dang_cho,
            CASE WHEN p.trang_thai = 'CHUA_THU' AND l.nhom = 'BAT_BUOC' AND p.han_nop < ?
                 THEN 'QUA_HAN' ELSE p.trang_thai END AS tinh_trang
            """;
    private static final String SEARCH = """
            SELECT * FROM (
                SELECT p.id, h.ma_ho, l.ma_loai, l.ten AS ten_loai, l.nhom, l.cach_tinh,
                       k.loai_ky, k.nam, k.thang, k.ma_dot,
                       p.so_tien_goc, p.so_tien_hien_hanh, p.han_nop, p.trang_thai, p.ghi_chu,
                       CAST(p.can_cu_goc AS CHAR) AS can_cu,
                       t.so_tien_thuc_nhan, t.ngay_thu, t.ghi_luc AS thu_luc, a.ho_ten AS nguoi_thu,
            """ + DISPLAY_STATUS + """
                FROM phieu_thu p
                JOIN ho_khau h ON h.id = p.ho_khau_id
                JOIN loai_khoan_thu l ON l.id = p.loai_khoan_thu_id
                JOIN ky_thu k ON k.id = p.ky_thu_id
                LEFT JOIN tong_thanh_toan_phieu t ON t.phieu_thu_id = p.id
                LEFT JOIN tai_khoan a ON a.id = t.xac_nhan_boi_id
                WHERE (? IS NULL OR p.id = ?)
                  AND (? IS NULL OR h.ma_ho = ?)
                  AND (? IS NULL OR (k.loai_ky = 'THANG' AND k.nam = ? AND k.thang = ?))
                  AND (? IS NULL OR l.ma_loai = ?)
                  AND (? = FALSE OR (p.trang_thai = 'CHUA_THU' AND l.nhom = 'BAT_BUOC'))
                  AND (? = FALSE OR (p.trang_thai = 'CHUA_THU' AND l.nhom IN ('BAT_BUOC','THU_HO')
                                     AND p.so_tien_hien_hanh > COALESCE(t.so_tien_thuc_nhan, 0)))
                  AND (? = FALSE OR (p.trang_thai <> 'DA_HUY' AND t.so_tien_thuc_nhan > 0))
            ) x
            WHERE (? IS NULL OR x.tinh_trang = ?)
            ORDER BY x.nam DESC, x.thang DESC, x.ma_ho, x.ma_loai, x.id
            LIMIT ?
            """;

    private static final String RESIDENT_SEARCH = """
            SELECT * FROM (
                SELECT p.id, l.ten AS ten_loai, l.nhom, k.loai_ky, k.nam, k.thang, k.ma_dot,
                       CASE WHEN p.trang_thai <> 'DA_HUY' THEN p.so_tien_hien_hanh END AS so_tien_hien_hanh,
                       p.han_nop, t.so_tien_thuc_nhan,
            """ + DISPLAY_STATUS + """
                FROM phieu_thu p
                JOIN loai_khoan_thu l ON l.id = p.loai_khoan_thu_id
                JOIN ky_thu k ON k.id = p.ky_thu_id
                LEFT JOIN tong_thanh_toan_phieu t ON t.phieu_thu_id = p.id
                WHERE p.ho_khau_id = ?
                  AND (? IS NULL OR p.id = ?)
                  AND (? IS NULL OR (k.loai_ky = ? AND k.nam = ? AND (? IS NULL OR k.thang = ?)))
            ) x
            WHERE (? IS NULL OR x.tinh_trang = ?)
              AND (? = FALSE OR x.tinh_trang IN ('CHUA_THU','QUA_HAN'))
            ORDER BY x.nam DESC, x.thang DESC, x.id DESC
            LIMIT ?
            """;

    private final DataSource dataSource;

    public PaymentSlips(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public record HouseholdTotal(String code, String apartment, BigDecimal due, BigDecimal received) {
        public BigDecimal percent() {
            if (due.signum() == 0) return null;
            var result = received.movePointRight(2).divide(due, 2, java.math.RoundingMode.HALF_UP);
            return received.compareTo(due) < 0 ? result.min(new BigDecimal("99.99")) : result;
        }
        public String progressClass() {
            if (due.signum() == 0) return "empty";
            if (received.signum() == 0) return "unpaid";
            return received.compareTo(due) >= 0 ? "complete" : "partial";
        }
    }

    // Aggregate before joining the point-in-time apartment. No detail-page LIMIT on these totals.
    public List<HouseholdTotal> households(YearMonth month, String query) throws SQLException {
        String sql = """
                SELECT h.ma_ho, a.ma_can, COALESCE(f.due,0), COALESCE(f.received,0)
                FROM ho_khau h
                LEFT JOIN (
                    SELECT o.ho_khau_id, MIN(c.ma_can) AS ma_can
                    FROM khoang_o o JOIN can_ho c ON c.id=o.can_ho_id
                    WHERE o.tu_ngay<=? AND (o.den_ngay IS NULL OR o.den_ngay>?)
                    GROUP BY o.ho_khau_id
                ) a ON a.ho_khau_id=h.id
                LEFT JOIN (
                    SELECT p.ho_khau_id, SUM(p.so_tien_hien_hanh) AS due,
                           SUM(COALESCE(t.so_tien_thuc_nhan,0)) AS received
                    FROM phieu_thu p JOIN ky_thu k ON k.id=p.ky_thu_id
                    JOIN loai_khoan_thu l ON l.id=p.loai_khoan_thu_id
                    LEFT JOIN tong_thanh_toan_phieu t ON t.phieu_thu_id=p.id
                    WHERE k.loai_ky='THANG' AND k.nam=? AND k.thang=? AND p.trang_thai<>'DA_HUY'
                        AND l.nhom IN ('BAT_BUOC','THU_HO')
                    GROUP BY p.ho_khau_id
                ) f ON f.ho_khau_id=h.id
                WHERE (a.ho_khau_id IS NOT NULL OR f.ho_khau_id IS NOT NULL)
                    AND LOCATE(?, UPPER(h.ma_ho))>0 ORDER BY h.ma_ho
                """;
        try (var connection = dataSource.getConnection()) {
            return new vn.edu.hust.it3180.bluemoon.billing.BillingSql(connection).rows(sql,
                    r -> new HouseholdTotal(r.getString(1), r.getString(2), r.getBigDecimal(3), r.getBigDecimal(4)),
                    month.atDay(1), month.atDay(1), month.getYear(), month.getMonthValue(),
                    query == null ? "" : query.strip().toUpperCase(Locale.ROOT));
        }
    }

    public record Population(int households, int residents) {}

    /** Cùng mốc đầu tháng với danh sách hộ, tính cả hộ chưa có phiếu. */
    public Population populationAt(LocalDate day) throws SQLException {
        String sql = """
                SELECT COUNT(DISTINCT o.ho_khau_id), COUNT(DISTINCT v.nhan_khau_id)
                FROM khoang_o o LEFT JOIN thanh_vien_ho v ON v.ho_khau_id = o.ho_khau_id
                    AND v.tu_ngay <= ? AND (v.den_ngay IS NULL OR v.den_ngay > ?)
                WHERE o.tu_ngay <= ? AND (o.den_ngay IS NULL OR o.den_ngay > ?)
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            for (int i = 1; i <= 4; i++) statement.setObject(i, day);
            try (var rows = statement.executeQuery()) {
                rows.next();
                return new Population(rows.getInt(1), rows.getInt(2));
            }
        }
    }

    public List<Slip> search(Filter filter, LocalDate asOf) throws SQLException {
        return query(null, filter, asOf);
    }

    public Optional<Slip> find(long id, LocalDate asOf) throws SQLException {
        return query(id, Filter.none(), asOf).stream().findFirst();
    }

    public List<ResidentSlip> searchForHousehold(Connection connection, long householdId,
                                                 ResidentFilter filter, LocalDate asOf) throws SQLException {
        return residentQuery(connection, householdId, null, filter, asOf, false, Integer.MAX_VALUE);
    }

    public Optional<ResidentSlip> findForHousehold(Connection connection, long householdId,
                                                  long slipId, LocalDate asOf) throws SQLException {
        return residentQuery(connection, householdId, slipId, new ResidentFilter(null, null, null), asOf, false, 1)
                .stream().findFirst();
    }

    public List<ResidentSlip> recentDueForHousehold(Connection connection, long householdId, LocalDate day, int limit)
            throws SQLException {
        return residentQuery(connection, householdId, null, new ResidentFilter(null, null, null), day, true, limit);
    }

    private static List<ResidentSlip> residentQuery(Connection connection, long householdId, Long slipId,
                                                    ResidentFilter filter, LocalDate asOf, boolean dueOnly, int limit)
            throws SQLException {
        try (var statement = connection.prepareStatement(RESIDENT_SEARCH)) {
            statement.setObject(1, asOf);
            statement.setLong(2, householdId);
            statement.setObject(3, slipId, Types.BIGINT);
            statement.setObject(4, slipId, Types.BIGINT);
            statement.setObject(5, filter.year(), Types.INTEGER);
            statement.setString(6, filter.month() == null ? "NAM" : "THANG");
            statement.setObject(7, filter.year(), Types.INTEGER);
            statement.setObject(8, filter.month(), Types.INTEGER);
            statement.setObject(9, filter.month(), Types.INTEGER);
            String state = filter.status() == null ? null : filter.status().name();
            setNullable(statement, 10, state);
            setNullable(statement, 11, state);
            statement.setBoolean(12, dueOnly);
            statement.setInt(13, limit);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<ResidentSlip>();
                while (rows.next()) {
                    result.add(new ResidentSlip(rows.getLong("id"), rows.getString("ten_loai"), rows.getString("nhom"),
                            periodLabel(rows),
                            rows.getBigDecimal("so_tien_hien_hanh"), rows.getBigDecimal("so_tien_thuc_nhan"),
                            rows.getObject("han_nop", LocalDate.class), Status.valueOf(rows.getString("tinh_trang")), rows.getBoolean("dang_cho")));
                }
                return result;
            }
        }
    }

    private List<Slip> query(Long id, Filter filter, LocalDate asOf) throws SQLException {
        try (var connection = dataSource.getConnection()) {
            return query(connection, id, filter, asOf);
        }
    }

    private static List<Slip> query(Connection connection, Long id, Filter filter, LocalDate asOf) throws SQLException {
        try (var statement = connection.prepareStatement(SEARCH)) {
            int i = 1;
            statement.setDate(i++, Date.valueOf(asOf));
            if (id == null) {
                statement.setNull(i++, Types.BIGINT);
                statement.setNull(i++, Types.BIGINT);
            } else {
                statement.setLong(i++, id);
                statement.setLong(i++, id);
            }
            setNullable(statement, i++, filter.householdCode());
            setNullable(statement, i++, filter.householdCode());
            if (filter.month() == null) {
                statement.setNull(i++, Types.INTEGER);
                statement.setNull(i++, Types.INTEGER);
                statement.setNull(i++, Types.INTEGER);
            } else {
                statement.setInt(i++, filter.month().getYear());
                statement.setInt(i++, filter.month().getYear());
                statement.setInt(i++, filter.month().getMonthValue());
            }
            setNullable(statement, i++, filter.typeCode());
            setNullable(statement, i++, filter.typeCode());
            statement.setBoolean(i++, filter.mandatoryOutstanding());
            statement.setBoolean(i++, filter.allOutstanding());
            statement.setBoolean(i++, filter.received());
            String status = filter.status() == null ? null : filter.status().name();
            setNullable(statement, i++, status);
            setNullable(statement, i++, status);
            statement.setInt(i, LIMIT);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<Slip>();
                while (rows.next()) result.add(read(rows));
                return result;
            }
        }
    }

    /** Loại khoản thu có thể có phiếu (bắt buộc và thu hộ), để chọn trong bộ lọc. */
    public List<FeeType> feeTypes() throws SQLException {
        String sql = "SELECT ma_loai, ten FROM loai_khoan_thu WHERE nhom <> 'TU_NGUYEN' ORDER BY ma_loai";
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql);
             var rows = statement.executeQuery()) {
            var result = new ArrayList<FeeType>();
            while (rows.next()) result.add(new FeeType(rows.getString(1), rows.getString(2)));
            return result;
        }
    }

    public record FeeType(String code, String name) {
    }

    public List<PaymentDeclarations.Entry> paymentHistory(long slipId) throws SQLException {
        try (var connection = dataSource.getConnection()) {
            return PaymentDeclarations.history(connection, slipId);
        }
    }

    /** Lịch sử điều chỉnh của một phiếu, cũ trước mới sau. */
    public List<Adjustment> history(long slipId) throws SQLException {
        String sql = """
                SELECT d.id, d.loai, d.ly_do, CAST(d.truoc AS CHAR) AS truoc, CAST(d.sau AS CHAR) AS sau,
                       d.ghi_luc, a.ho_ten
                FROM dieu_chinh_phieu d JOIN tai_khoan a ON a.id = d.thuc_hien_boi_id
                WHERE d.phieu_thu_id = ? ORDER BY d.ghi_luc, d.id
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, slipId);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<Adjustment>();
                while (rows.next()) {
                    result.add(new Adjustment(rows.getLong("id"), rows.getString("loai"), rows.getString("ly_do"),
                            rows.getString("truoc"), rows.getString("sau"),
                            rows.getTimestamp("ghi_luc").toLocalDateTime(), rows.getString("ho_ten")));
                }
                return result;
            }
        }
    }

    /**
     * Tổng đối soát kỳ tháng tính trực tiếp bằng SQL, độc lập với danh sách.
     * Màn hình Thống kê cũng dùng kết quả này. Đã thu lấy từ các lần thu hợp lệ, còn phải thu chỉ gồm BAT_BUOC.
     */
    public Reconciliation reconcile(YearMonth month, LocalDate asOf) throws SQLException {
        try (var connection = dataSource.getConnection()) {
            return reconcile(connection, month, asOf);
        }
    }

    public MonthComparison compareMonth(YearMonth month, LocalDate asOf) throws SQLException {
        try (var connection = dataSource.getConnection()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            try {
                // Read totals and slip rows from the same snapshot even if someone confirms a payment concurrently.
                var totals = reconcile(connection, month, asOf);
                Summary listed = totals.count() > LIMIT ? null
                        : summarize(query(connection, null, new Filter(null, month, null), asOf));
                connection.commit();
                return new MonthComparison(totals, listed);
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    private static Reconciliation reconcile(Connection connection, YearMonth month, LocalDate asOf)
            throws SQLException {
        String sql = """
                SELECT COUNT(*) AS so_phieu,
                       COALESCE(SUM(CASE WHEN p.trang_thai <> 'DA_HUY' THEN t.so_tien_thuc_nhan END), 0) AS da_thu,
                       COALESCE(SUM(CASE WHEN p.trang_thai = 'CHUA_THU' AND l.nhom = 'BAT_BUOC'
                                         THEN GREATEST(p.so_tien_hien_hanh - COALESCE(t.so_tien_thuc_nhan, 0), 0) END), 0) AS con_phai_thu,
                       COALESCE(SUM(CASE WHEN p.trang_thai = 'CHUA_THU' AND l.nhom = 'BAT_BUOC' AND p.han_nop < ?
                                         THEN GREATEST(p.so_tien_hien_hanh - COALESCE(t.so_tien_thuc_nhan, 0), 0) END), 0) AS qua_han,
                       COALESCE(SUM(CASE WHEN p.trang_thai = 'CHUA_THU' AND l.nhom = 'THU_HO'
                                         THEN GREATEST(p.so_tien_hien_hanh - COALESCE(t.so_tien_thuc_nhan, 0), 0) END), 0) AS thu_ho_chua_thu,
                       COALESCE(SUM(CASE WHEN p.trang_thai <> 'DA_HUY' AND l.nhom = 'THU_HO'
                                         THEN t.so_tien_thuc_nhan END), 0) AS thu_ho_da_thu,
                       COALESCE(SUM(CASE WHEN p.trang_thai = 'CHUA_THU' AND l.nhom = 'BAT_BUOC'
                                             AND l.cach_tinh = 'GUI_XE'
                                         THEN GREATEST(p.so_tien_hien_hanh - COALESCE(t.so_tien_thuc_nhan, 0), 0) END), 0) AS gui_xe_chua_thu,
                       COALESCE(SUM(p.trang_thai = 'DA_THU'), 0) AS so_da_thu,
                       COALESCE(SUM(p.trang_thai = 'CHUA_THU'), 0) AS so_chua_thu,
                       COALESCE(SUM(p.trang_thai = 'CHUA_THU' AND l.nhom = 'BAT_BUOC' AND p.han_nop < ?), 0) AS so_qua_han,
                       COALESCE(SUM(p.trang_thai = 'DA_HUY'), 0) AS so_huy,
                       COALESCE(SUM(p.trang_thai = 'DA_THU'
                           AND COALESCE(t.so_tien_thuc_nhan, 0) < p.so_tien_hien_hanh), 0) AS thieu_thanh_toan,
                       COALESCE(SUM(t.phieu_thu_id IS NOT NULL AND (p.trang_thai = 'DA_HUY'
                           OR t.so_tien_thuc_nhan > p.so_tien_hien_hanh
                           OR (p.trang_thai = 'CHUA_THU' AND t.so_tien_thuc_nhan = p.so_tien_hien_hanh))), 0) AS thanh_toan_lech
                FROM phieu_thu p
                JOIN ky_thu k ON k.id = p.ky_thu_id
                JOIN loai_khoan_thu l ON l.id = p.loai_khoan_thu_id
                LEFT JOIN tong_thanh_toan_phieu t ON t.phieu_thu_id = p.id
                WHERE k.loai_ky = 'THANG' AND k.nam = ? AND k.thang = ?
                """;
        try (var statement = connection.prepareStatement(sql)) {
            statement.setDate(1, Date.valueOf(asOf));
            statement.setDate(2, Date.valueOf(asOf));
            statement.setInt(3, month.getYear());
            statement.setInt(4, month.getMonthValue());
            try (var rows = statement.executeQuery()) {
                rows.next();
                return new Reconciliation(month, rows.getInt("so_phieu"), rows.getBigDecimal("da_thu"),
                        rows.getBigDecimal("con_phai_thu"), rows.getBigDecimal("qua_han"),
                        rows.getBigDecimal("thu_ho_chua_thu"), rows.getBigDecimal("thu_ho_da_thu"),
                        rows.getBigDecimal("gui_xe_chua_thu"), rows.getInt("so_da_thu"), rows.getInt("so_chua_thu"),
                        rows.getInt("so_qua_han"), rows.getInt("so_huy"), rows.getInt("thieu_thanh_toan"),
                        rows.getInt("thanh_toan_lech"));
            }
        }
    }

    private static void setNullable(java.sql.PreparedStatement statement, int index, String value)
            throws SQLException {
        if (value == null) statement.setNull(index, Types.VARCHAR);
        else statement.setString(index, value);
    }

    private static String periodLabel(ResultSet rows) throws SQLException {
        return switch (rows.getString("loai_ky")) {
            case "THANG" -> String.format("%02d/%d", rows.getInt("thang"), rows.getInt("nam"));
            case "NAM" -> String.valueOf(rows.getInt("nam"));
            default -> rows.getString("ma_dot");
        };
    }

    private static Slip read(ResultSet rows) throws SQLException {
        Date paidOn = rows.getDate("ngay_thu");
        java.sql.Timestamp paidAt = rows.getTimestamp("thu_luc");
        return new Slip(rows.getLong("id"), rows.getString("ma_ho"), rows.getString("ma_loai"),
                rows.getString("ten_loai"), rows.getString("nhom"), rows.getString("cach_tinh"), periodLabel(rows),
                rows.getBigDecimal("so_tien_goc"), rows.getBigDecimal("so_tien_hien_hanh"),
                rows.getDate("han_nop").toLocalDate(), Status.valueOf(rows.getString("tinh_trang")),
                rows.getString("ghi_chu"), rows.getBigDecimal("so_tien_thuc_nhan"),
                paidOn == null ? null : paidOn.toLocalDate(), paidAt == null ? null : paidAt.toLocalDateTime(),
                rows.getString("nguoi_thu"), rows.getString("can_cu"), rows.getBoolean("dang_cho"));
    }

    /** Tổng của đúng danh sách đang hiển thị, để đối chiếu với TV07. */
    public static Summary summarize(List<Slip> slips) {
        BigDecimal collected = BigDecimal.ZERO;
        BigDecimal outstanding = BigDecimal.ZERO;
        BigDecimal onBehalfOutstanding = BigDecimal.ZERO;
        BigDecimal onBehalfCollected = BigDecimal.ZERO;
        BigDecimal parkingOutstanding = BigDecimal.ZERO;
        int cancelled = 0;
        for (Slip slip : slips) {
            if (slip.status() == Status.DA_HUY) {
                cancelled++;
                continue;
            }
            boolean onBehalf = "THU_HO".equals(slip.group());
            if (slip.paidAmount() != null) {
                collected = collected.add(slip.paidAmount());
                if (onBehalf) onBehalfCollected = onBehalfCollected.add(slip.paidAmount());
            }
            if (slip.open()) {
                var balance = slip.remainingAmount();
                if ("BAT_BUOC".equals(slip.group())) {
                    outstanding = outstanding.add(balance);
                    if ("GUI_XE".equals(slip.method())) parkingOutstanding = parkingOutstanding.add(balance);
                } else if (onBehalf) {
                    onBehalfOutstanding = onBehalfOutstanding.add(balance);
                }
            }
        }
        return new Summary(slips.size(), collected, outstanding, onBehalfOutstanding, onBehalfCollected,
                parkingOutstanding, cancelled);
    }

    public enum Status {
        CHUA_THU("Chưa thu"),
        QUA_HAN("Quá hạn"),
        DA_THU("Đã thu"),
        DA_HUY("Đã hủy");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public record ResidentFilter(Integer year, Integer month, Status status) {
        public static ResidentFilter parse(String period, String status) {
            String selectedPeriod = period == null ? "" : period.strip();
            Integer year = null;
            Integer month = null;
            if (!selectedPeriod.isEmpty()) {
                if (selectedPeriod.matches("[1-9][0-9]{3}")) {
                    year = Integer.valueOf(selectedPeriod);
                } else if (selectedPeriod.matches("[1-9][0-9]{3}-(0[1-9]|1[0-2])")) {
                    var parsed = YearMonth.parse(selectedPeriod);
                    year = parsed.getYear();
                    month = parsed.getMonthValue();
                } else {
                    throw new IllegalArgumentException("Nhập kỳ theo định dạng YYYY-MM hoặc năm YYYY.");
                }
            }
            String selectedStatus = status == null ? "" : status.strip();
            try {
                return new ResidentFilter(year, month, selectedStatus.isEmpty() ? null : Status.valueOf(selectedStatus));
            } catch (IllegalArgumentException invalid) {
                throw new IllegalArgumentException("Tình trạng phiếu không hợp lệ.");
            }
        }
    }

    private static BigDecimal balance(BigDecimal expected, BigDecimal paid) {
        return expected.subtract(paid == null ? BigDecimal.ZERO : paid).max(BigDecimal.ZERO);
    }

    public record ResidentSlip(long id, String typeName, String group, String period, BigDecimal currentAmount,
                               BigDecimal paidAmount, LocalDate dueDate, Status status, boolean pending) {
        public BigDecimal remainingAmount() {
            return currentAmount == null || status == Status.DA_THU ? BigDecimal.ZERO : balance(currentAmount, paidAmount);
        }

        public boolean canDeclare() {
            return !pending && ("BAT_BUOC".equals(group) || "THU_HO".equals(group)) && remainingAmount().signum() > 0;
        }
    }

    /**
     * Bộ lọc danh sách phiếu. Giá trị trống nghĩa là không lọc theo tiêu chí đó.
     * Mã hộ được chuẩn hóa bỏ khoảng trắng hai đầu và chữ hoa (QD-02).
     * CON_PHAI_THU lọc phí bắt buộc theo trạng thái lưu CHUA_THU, gồm cả phiếu quá hạn.
     * Mã loại khoản thu (UC-03) được chuẩn hóa chữ hoa như mã TV04 lưu.
     */
    public record Filter(String householdCode, YearMonth month, Status status, boolean mandatoryOutstanding,
                         String typeCode, boolean received, boolean allOutstanding) {
        public Filter(String householdCode, YearMonth month, Status status, boolean mandatoryOutstanding,
                      String typeCode, boolean received) {
            this(householdCode, month, status, mandatoryOutstanding, typeCode, received, false);
        }

        public Filter(String householdCode, YearMonth month, Status status) {
            this(householdCode, month, status, false, null, false);
        }

        public Filter(String householdCode, YearMonth month, Status status, boolean mandatoryOutstanding) {
            this(householdCode, month, status, mandatoryOutstanding, null, false);
        }

        public static Filter parse(String household, String month, String status) {
            return parse(household, month, status, null);
        }

        public static Filter parse(String household, String month, String status, String type) {
            String typeCode = type == null || type.isBlank() ? null : type.strip().toUpperCase(Locale.ROOT);
            if (typeCode != null && typeCode.length() > 32) {
                throw new IllegalArgumentException("Mã loại khoản thu dài tối đa 32 ký tự.");
            }
            String code = household == null || household.isBlank()
                    ? null : household.strip().toUpperCase(Locale.ROOT);
            if (code != null && code.length() > 32) {
                throw new IllegalArgumentException("Mã hộ dài tối đa 32 ký tự.");
            }
            YearMonth period = null;
            if (month != null && !month.isBlank()) {
                try {
                    period = YearMonth.parse(month.strip());
                } catch (DateTimeParseException invalid) {
                    throw new IllegalArgumentException("Chọn kỳ theo định dạng YYYY-MM.");
                }
                if (period.getYear() < 1000 || period.getYear() > 9999) {
                    throw new IllegalArgumentException("Chọn kỳ theo định dạng YYYY-MM.");
                }
            }
            Status state = null;
            String selected = status == null ? "" : status.strip();
            if ("CON_PHAI_THU".equals(selected)) {
                return new Filter(code, period, null, true, typeCode, false);
            }
            if ("TONG_CON_PHAI_THU".equals(selected)) {
                return new Filter(code, period, null, false, typeCode, false, true);
            }
            if ("CO_TIEN_THU".equals(selected)) {
                return new Filter(code, period, null, false, typeCode, true);
            }
            if (!selected.isEmpty()) {
                try {
                    state = Status.valueOf(selected);
                } catch (IllegalArgumentException invalid) {
                    throw new IllegalArgumentException("Tình trạng phiếu không hợp lệ.");
                }
            }
            return new Filter(code, period, state, false, typeCode, false);
        }

        public static Filter none() {
            return new Filter(null, null, null);
        }
    }

    public record Slip(long id, String householdCode, String typeCode, String typeName, String group, String method,
                       String period, BigDecimal originalAmount, BigDecimal currentAmount, LocalDate dueDate,
                       Status status, String note, BigDecimal paidAmount, LocalDate paidOn,
                       java.time.LocalDateTime recordedAt, String collector, String basis, boolean pending) {
        public boolean open() {
            return status == Status.CHUA_THU || status == Status.QUA_HAN;
        }

        public BigDecimal remainingAmount() {
            return open() ? balance(currentAmount, paidAmount) : BigDecimal.ZERO;
        }
    }

    public record Adjustment(long id, String type, String reason, String before, String after,
                             java.time.LocalDateTime at, String operator) {
        public String typeLabel() {
            return switch (type) {
                case "CHINH_SUA" -> "Chỉnh sửa";
                case "HUY" -> "Hủy phiếu";
                default -> "Ghi nhận sai lệch";
            };
        }
    }

    /** Kết quả đối soát kỳ. consistent() = không có phiếu DA_THU thiếu thanh toán hoặc thanh toán gắn phiếu chưa thu. */
    public record Reconciliation(YearMonth month, int count, BigDecimal collected, BigDecimal outstanding,
                                 BigDecimal overdue, BigDecimal onBehalfOutstanding, BigDecimal onBehalfCollected,
                                 BigDecimal parkingOutstanding, int paidCount, int openCount,
                                 int overdueCount, int cancelledCount, int paidWithoutPayment,
                                 int paymentOnUnpaidSlip) {
        public BigDecimal totalOutstanding() {
            return outstanding.add(onBehalfOutstanding);
        }

        public BigDecimal totalDue() {
            return collected.add(totalOutstanding());
        }

        public BigDecimal collectionRate() {
            if (totalDue().signum() == 0) return null;
            BigDecimal percent = collected.movePointRight(2).divide(totalDue(), 0, java.math.RoundingMode.HALF_UP);
            // Chỉ hiển thị 100% khi không còn dư nợ.
            return totalOutstanding().signum() > 0 ? percent.min(BigDecimal.valueOf(99)) : percent;
        }

        public boolean consistent() {
            return paidWithoutPayment == 0 && paymentOnUnpaidSlip == 0;
        }

        public boolean matches(Summary listed) {
            return listed.count() == count && listed.collected().compareTo(collected) == 0
                    && listed.outstanding().compareTo(outstanding) == 0
                    && listed.onBehalfOutstanding().compareTo(onBehalfOutstanding) == 0
                    && listed.onBehalfCollected().compareTo(onBehalfCollected) == 0
                    && listed.parkingOutstanding().compareTo(parkingOutstanding) == 0
                    && listed.cancelled() == cancelledCount;
        }
    }

    /** outstanding: phí bắt buộc chưa thu. Thu hộ được tổng hợp riêng. */
    public record Summary(int count, BigDecimal collected, BigDecimal outstanding, BigDecimal onBehalfOutstanding,
                          BigDecimal onBehalfCollected, BigDecimal parkingOutstanding, int cancelled) {
    }

    public record MonthComparison(Reconciliation totals, Summary listed) {
    }
}
