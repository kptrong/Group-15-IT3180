package vn.edu.hust.it3180.bluemoon.payment;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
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
            } catch (SQLIntegrityConstraintViolationException duplicate) {
                connection.rollback();
                return RecordResult.DA_CO_TRUOC_DO;
            } catch (RuntimeException | SQLException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    public record Batch(long id, String code, String name, String fund, LocalDate opensOn, LocalDate closesOn,
                        BigDecimal suggested, boolean open, int entries, int households, BigDecimal total) { }

    public record Entry(long id, String householdCode, BigDecimal amount, LocalDate receivedOn,
                        java.time.LocalDateTime recordedAt, String recordedBy) { }
}
