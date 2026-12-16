package vn.edu.hust.it3180.bluemoon.payment;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.sql.DataSource;

import org.springframework.stereotype.Service;

/**
 * TV06 · Ghi nhận đóng góp tự nguyện theo đợt do TV04 mở.
 * Chỉ tạo bản ghi khi hộ thực sự góp, nên hộ chưa góp không phát sinh công nợ hay quá hạn.
 */
@Service
public class Contributions {
    private final DataSource dataSource;

    public Contributions(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public enum RecordResult { DA_GHI_NHAN, DA_CO_TRUOC_DO }

    public List<Batch> batches() throws SQLException {
        String sql = """
                SELECT d.ky_thu_id, k.ma_dot, d.ten_dot, l.ten AS quy, d.ngay_mo, d.ngay_ket_thuc, d.muc_goi_y,
                       d.trang_thai, COUNT(g.id) AS so_luot, COUNT(DISTINCT g.ho_khau_id) AS so_ho,
                       COALESCE(SUM(g.so_tien), 0) AS tong
                FROM dot_dong_gop d
                JOIN ky_thu k ON k.id = d.ky_thu_id
                JOIN loai_khoan_thu l ON l.id = d.loai_khoan_thu_id
                LEFT JOIN dong_gop g ON g.dot_id = d.ky_thu_id
                GROUP BY d.ky_thu_id, k.ma_dot, d.ten_dot, l.ten, d.ngay_mo, d.ngay_ket_thuc, d.muc_goi_y, d.trang_thai
                ORDER BY d.trang_thai = 'MO' DESC, d.ngay_mo DESC, d.ky_thu_id DESC
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql);
             var rows = statement.executeQuery()) {
            var result = new ArrayList<Batch>();
            while (rows.next()) {
                result.add(new Batch(rows.getLong("ky_thu_id"), rows.getString("ma_dot"), rows.getString("ten_dot"),
                        rows.getString("quy"), rows.getDate("ngay_mo").toLocalDate(),
                        rows.getDate("ngay_ket_thuc").toLocalDate(), rows.getBigDecimal("muc_goi_y"),
                        "MO".equals(rows.getString("trang_thai")), rows.getInt("so_luot"), rows.getInt("so_ho"),
                        rows.getBigDecimal("tong")));
            }
            return result;
        }
    }

    public List<Entry> entries(long batchId) throws SQLException {
        String sql = """
                SELECT g.id, h.ma_ho, g.so_tien, g.ngay_thu, g.ghi_luc, a.ho_ten
                FROM dong_gop g
                JOIN ho_khau h ON h.id = g.ho_khau_id
                JOIN tai_khoan a ON a.id = g.ghi_boi_id
                WHERE g.dot_id = ? ORDER BY g.ngay_thu, g.id
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, batchId);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<Entry>();
                while (rows.next()) {
                    result.add(new Entry(rows.getLong("id"), rows.getString("ma_ho"), rows.getBigDecimal("so_tien"),
                            rows.getDate("ngay_thu").toLocalDate(), rows.getTimestamp("ghi_luc").toLocalDateTime(),
                            rows.getString("ho_ten")));
                }
                return result;
            }
        }
    }

    /** Ghi một khoản thực góp cho hộ–đợt. Gửi lặp không tạo bản ghi thứ hai. */
    public RecordResult record(String householdCode, long batchId, BigDecimal amount, LocalDate receivedOn,
                               long operatorId) throws SQLException {
        if (householdCode == null || householdCode.isBlank()) throw new IllegalArgumentException("Nhập mã hộ.");
        String code = householdCode.strip().toUpperCase(Locale.ROOT);
        PaymentActions.validateAmount(amount);
        if (receivedOn == null) throw new IllegalArgumentException("Chọn ngày nhận.");
        if (receivedOn.isAfter(LocalDate.now(PaymentActions.VIETNAM))) {
            throw new IllegalArgumentException("Ngày nhận không được sau hôm nay.");
        }
        try (var connection = dataSource.getConnection()) {
            // The pair check must see contributions committed while waiting for the batch lock.
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            connection.setAutoCommit(false);
            try {
                long household;
                try (var find = connection.prepareStatement("SELECT id FROM ho_khau WHERE ma_ho = ?")) {
                    find.setString(1, code);
                    try (var row = find.executeQuery()) {
                        if (!row.next()) throw new IllegalArgumentException("Không có hộ mã " + code + ".");
                        household = row.getLong(1);
                    }
                }
                try (var batch = connection.prepareStatement(
                        "SELECT trang_thai, ngay_mo, ngay_ket_thuc FROM dot_dong_gop WHERE ky_thu_id = ? FOR UPDATE")) {
                    batch.setLong(1, batchId);
                    try (var row = batch.executeQuery()) {
                        if (!row.next()) throw new IllegalArgumentException("Không tìm thấy đợt đóng góp.");
                        if (!"MO".equals(row.getString(1))) throw new IllegalStateException("Đợt đã đóng, không ghi nhận thêm.");
                        LocalDate open = row.getDate(2).toLocalDate();
                        LocalDate close = row.getDate(3).toLocalDate();
                        if (receivedOn.isBefore(open) || receivedOn.isAfter(close)) {
                            throw new IllegalArgumentException("Ngày nhận phải nằm trong thời gian của đợt (" + open
                                    + " đến " + close + ").");
                        }
                    }
                }
                try (var exists = connection.prepareStatement(
                        "SELECT 1 FROM dong_gop WHERE ho_khau_id = ? AND dot_id = ?")) {
                    exists.setLong(1, household);
                    exists.setLong(2, batchId);
                    try (var row = exists.executeQuery()) {
                        if (row.next()) {
                            connection.rollback();
                            return RecordResult.DA_CO_TRUOC_DO;
                        }
                    }
                }
                try (var insert = connection.prepareStatement("""
                        INSERT INTO dong_gop (ho_khau_id, dot_id, so_tien, ngay_thu, ghi_boi_id, ghi_luc)
                        VALUES (?, ?, ?, ?, ?, UTC_TIMESTAMP(3))
                        """)) {
                    insert.setLong(1, household);
                    insert.setLong(2, batchId);
                    insert.setBigDecimal(3, amount);
                    insert.setDate(4, Date.valueOf(receivedOn));
                    insert.setLong(5, operatorId);
                    insert.executeUpdate();
                }
                connection.commit();
                return RecordResult.DA_GHI_NHAN;
            } catch (RuntimeException | SQLException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    /** Quỹ tự nguyện (loại khoản TU_NGUYEN) để chọn khi thống kê. */
    public List<Fund> funds() throws SQLException {
        String sql = "SELECT ma_loai, ten FROM loai_khoan_thu WHERE nhom = 'TU_NGUYEN' ORDER BY ma_loai";
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql);
             var rows = statement.executeQuery()) {
            var result = new ArrayList<Fund>();
            while (rows.next()) result.add(new Fund(rows.getString(1), rows.getString(2)));
            return result;
        }
    }

    /**
     * Thống kê thực nhận theo mục 4.2: lọc quỹ, một hoặc nhiều đợt, khoảng ngày thu và hộ.
     * Tổng, số lượt và số hộ không trùng được cộng từ đúng danh sách chi tiết trả về.
     * Hộ chưa tham gia là hộ đang ở tại mốc đối chiếu mà không có khoản góp nào trong phạm vi lọc;
     * danh sách này chỉ phản ánh mức tham gia, không phải công nợ (QD-08).
     */
    public Stats stats(StatsFilter filter, LocalDate today) throws SQLException {
        var where = new StringBuilder("""
                 WHERE (? IS NULL OR l.ma_loai = ?)
                   AND (? IS NULL OR g.ngay_thu >= ?)
                   AND (? IS NULL OR g.ngay_thu <= ?)
                """);
        if (!filter.batchIds().isEmpty()) {
            where.append("   AND g.dot_id IN (")
                    .append(String.join(", ", java.util.Collections.nCopies(filter.batchIds().size(), "?")))
                    .append(")\n");
        }
        String details = """
                SELECT h.ma_ho, k.ma_dot, l.ma_loai, g.so_tien, g.ngay_thu, a.ho_ten
                FROM dong_gop g
                JOIN ho_khau h ON h.id = g.ho_khau_id
                JOIN dot_dong_gop d ON d.ky_thu_id = g.dot_id
                JOIN ky_thu k ON k.id = d.ky_thu_id
                JOIN loai_khoan_thu l ON l.id = d.loai_khoan_thu_id
                JOIN tai_khoan a ON a.id = g.ghi_boi_id
                """ + where + """
                   AND (? IS NULL OR h.ma_ho = ?)
                ORDER BY g.ngay_thu, k.ma_dot, h.ma_ho, g.id
                """;
        LocalDate asOf = filter.to() != null && filter.to().isBefore(today) ? filter.to() : today;
        String missing = """
                SELECT DISTINCT h.ma_ho
                FROM ho_khau h
                JOIN khoang_o o ON o.ho_khau_id = h.id AND o.tu_ngay <= ? AND (o.den_ngay IS NULL OR o.den_ngay > ?)
                WHERE (? IS NULL OR h.ma_ho = ?)
                  AND NOT EXISTS (
                      SELECT 1 FROM dong_gop g
                      JOIN dot_dong_gop d ON d.ky_thu_id = g.dot_id
                      JOIN loai_khoan_thu l ON l.id = d.loai_khoan_thu_id
                """ + where + """
                         AND g.ho_khau_id = h.id)
                ORDER BY h.ma_ho
                """;
        try (var connection = dataSource.getConnection()) {
            var entries = new ArrayList<StatEntry>();
            try (var statement = connection.prepareStatement(details)) {
                int i = bindScope(statement, 1, filter);
                statement.setString(i++, filter.householdCode());
                statement.setString(i, filter.householdCode());
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) {
                        entries.add(new StatEntry(rows.getString(1), rows.getString(2), rows.getString(3),
                                rows.getBigDecimal(4), rows.getDate(5).toLocalDate(), rows.getString(6)));
                    }
                }
            }
            var notJoined = new ArrayList<String>();
            try (var statement = connection.prepareStatement(missing)) {
                statement.setDate(1, Date.valueOf(asOf));
                statement.setDate(2, Date.valueOf(asOf));
                statement.setString(3, filter.householdCode());
                statement.setString(4, filter.householdCode());
                bindScope(statement, 5, filter);
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) notJoined.add(rows.getString(1));
                }
            }
            return Stats.of(entries, notJoined, asOf);
        }
    }

    private static int bindScope(java.sql.PreparedStatement statement, int i, StatsFilter filter) throws SQLException {
        statement.setString(i++, filter.fundCode());
        statement.setString(i++, filter.fundCode());
        Date from = filter.from() == null ? null : Date.valueOf(filter.from());
        Date to = filter.to() == null ? null : Date.valueOf(filter.to());
        statement.setDate(i++, from);
        statement.setDate(i++, from);
        statement.setDate(i++, to);
        statement.setDate(i++, to);
        for (long id : filter.batchIds()) statement.setLong(i++, id);
        return i;
    }

    public record Fund(String code, String name) { }

    /** Phạm vi thống kê. Trường trống nghĩa là không lọc theo tiêu chí đó. */
    public record StatsFilter(String fundCode, List<Long> batchIds, LocalDate from, LocalDate to,
                              String householdCode) {
        public StatsFilter {
            batchIds = batchIds == null ? List.of() : List.copyOf(new java.util.LinkedHashSet<>(batchIds));
        }

        public static StatsFilter parse(String fund, List<Long> batches, LocalDate from, LocalDate to,
                                        String household) {
            if (from != null && to != null && from.isAfter(to)) {
                throw new IllegalArgumentException("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc.");
            }
            String fundCode = fund == null || fund.isBlank() ? null : fund.strip().toUpperCase(Locale.ROOT);
            String code = household == null || household.isBlank() ? null : household.strip().toUpperCase(Locale.ROOT);
            if ((fundCode != null && fundCode.length() > 32) || (code != null && code.length() > 32)) {
                throw new IllegalArgumentException("Mã quỹ và mã hộ dài tối đa 32 ký tự.");
            }
            return new StatsFilter(fundCode, batches, from, to, code);
        }
    }

    public record StatEntry(String householdCode, String batchCode, String fundCode, BigDecimal amount,
                            LocalDate receivedOn, String recordedBy) { }

    public record Stats(BigDecimal total, int entries, int households, List<StatEntry> details,
                        List<String> notJoined, LocalDate asOf) {
        static Stats of(List<StatEntry> details, List<String> notJoined, LocalDate asOf) {
            BigDecimal total = BigDecimal.ZERO;
            var households = new java.util.HashSet<String>();
            for (StatEntry entry : details) {
                total = total.add(entry.amount());
                households.add(entry.householdCode());
            }
            return new Stats(total, details.size(), households.size(), List.copyOf(details), List.copyOf(notJoined),
                    asOf);
        }
    }

    public record Batch(long id, String code, String name, String fund, LocalDate opensOn, LocalDate closesOn,
                        BigDecimal suggested, boolean open, int entries, int households, BigDecimal total) { }

    public record Entry(long id, String householdCode, BigDecimal amount, LocalDate receivedOn,
                        java.time.LocalDateTime recordedAt, String recordedBy) { }
}
