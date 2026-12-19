package vn.edu.hust.it3180.bluemoon.billing;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Locale;
import javax.sql.DataSource;

import org.springframework.stereotype.Service;

@Service
public class ParkingRegistrations {
    private final DataSource source;

    public ParkingRegistrations(DataSource source) {
        this.source = source;
    }

    public List<VehicleType> types() throws SQLException {
        try (var connection = source.getConnection()) {
            return new BillingSql(connection).rows("SELECT id, ma_loai, ten FROM loai_xe ORDER BY ten",
                    row -> new VehicleType(row.getLong(1), row.getString(2), row.getString(3)));
        }
    }

    public List<Registration> search(String rawPlate, Long household, Long type, YearMonth month) throws SQLException {
        String plate = rawPlate == null || rawPlate.isBlank() ? "" : plate(rawPlate);
        LocalDate start = month == null ? null : month.atDay(1);
        LocalDate end = month == null ? null : month.atEndOfMonth();
        try (var connection = source.getConnection()) {
            return new BillingSql(connection).rows("""
                    SELECT d.id, p.bien_so, h.ma_ho, x.ten, d.tu_ngay, d.den_ngay
                    FROM dang_ky_gui_xe d
                    JOIN phuong_tien p ON p.id = d.phuong_tien_id
                    JOIN ho_khau h ON h.id = d.ho_khau_id
                    JOIN loai_xe x ON x.id = d.loai_xe_id
                    WHERE LOCATE(?, p.bien_so) > 0
                      AND (? IS NULL OR d.ho_khau_id = ?)
                      AND (? IS NULL OR d.loai_xe_id = ?)
                      AND (? IS NULL OR (d.tu_ngay <= ? AND (d.den_ngay IS NULL OR d.den_ngay >= ?)))
                    ORDER BY d.tu_ngay DESC, d.id DESC
                    """, row -> new Registration(row.getLong(1), row.getString(2), row.getString(3), row.getString(4),
                            row.getObject(5, LocalDate.class), row.getObject(6, LocalDate.class)),
                    plate, household, household, type, type, start, end, start);
        }
    }

    public String register(String rawPlate, Long household, Long type, LocalDate start, LocalDate end)
            throws SQLException {
        String plate = plate(rawPlate);
        requireDay(start, "ngày bắt đầu gửi");
        if (end != null) requireEnd(start, end);
        if (household == null) throw new IllegalArgumentException("Hãy chọn hộ.");
        if (type == null) throw new IllegalArgumentException("Hãy chọn loại xe.");

        return transaction(db -> {
            if (db.rows("SELECT id FROM ho_khau WHERE id = ? FOR SHARE", row -> row.getLong(1), household).isEmpty())
                throw new IllegalArgumentException("Không tìm thấy hộ đã chọn.");
            if (db.rows("SELECT id FROM loai_xe WHERE id = ? FOR SHARE", row -> row.getLong(1), type).isEmpty())
                throw new IllegalArgumentException("Không tìm thấy loại xe đã chọn.");
            // The unique plate serializes both first registrations and later changes to this vehicle.
            db.execute("INSERT INTO phuong_tien(bien_so) VALUES (?) ON DUPLICATE KEY UPDATE bien_so = bien_so", plate);
            long vehicle = db.rows("SELECT id FROM phuong_tien WHERE bien_so = ? FOR UPDATE",
                    row -> row.getLong(1), plate).get(0);
            var overlaps = db.rows("""
                    SELECT id FROM dang_ky_gui_xe
                    WHERE phuong_tien_id = ? AND (den_ngay IS NULL OR den_ngay >= ?)
                      AND (? IS NULL OR tu_ngay <= ?)
                    LIMIT 1
                    """, row -> row.getLong(1), vehicle, start, end, end);
            if (!overlaps.isEmpty())
                throw new IllegalArgumentException("Khoảng gửi xe chồng với đăng ký #" + overlaps.get(0)
                        + ". Ngày bắt đầu mới phải sau ngày cuối còn gửi của đăng ký trước.");
            db.execute("""
                    INSERT INTO dang_ky_gui_xe(phuong_tien_id, ho_khau_id, loai_xe_id, tu_ngay, den_ngay)
                    VALUES (?, ?, ?, ?, ?)
                    """, vehicle, household, type, start, end);
            return plate;
        });
    }

    public String stop(long id, LocalDate end) throws SQLException {
        requireDay(end, "ngày cuối còn gửi");
        return transaction(db -> {
            var vehicles = db.rows("SELECT phuong_tien_id FROM dang_ky_gui_xe WHERE id = ?", row -> row.getLong(1), id);
            if (vehicles.isEmpty()) throw new IllegalArgumentException("Không tìm thấy đăng ký gửi xe.");
            String plate = db.rows("SELECT bien_so FROM phuong_tien WHERE id = ? FOR UPDATE",
                    row -> row.getString(1), vehicles.get(0)).get(0);
            var open = db.rows("SELECT tu_ngay FROM dang_ky_gui_xe WHERE id = ? AND den_ngay IS NULL FOR UPDATE",
                    row -> row.getObject(1, LocalDate.class), id);
            if (open.isEmpty()) throw new IllegalArgumentException("Đăng ký đã có ngày cuối còn gửi.");
            requireEnd(open.get(0), end);
            db.execute("UPDATE dang_ky_gui_xe SET den_ngay = ? WHERE id = ?", end, id);
            return plate;
        });
    }

    private <T> T transaction(Work<T> work) throws SQLException {
        try (var connection = source.getConnection()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            connection.setAutoCommit(false);
            try {
                T result = work.run(new BillingSql(connection));
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    private static String plate(String raw) {
        String clean = raw == null ? "" : raw.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        if (!clean.matches("[A-Z0-9][A-Z0-9.-]{0,23}"))
            throw new IllegalArgumentException("Biển số phải dài từ 1 đến 24 ký tự, gồm chữ, số, dấu chấm hoặc gạch ngang.");
        return clean;
    }

    private static void requireDay(LocalDate day, String label) {
        if (day == null || day.getYear() < 1000 || day.getYear() > 9999)
            throw new IllegalArgumentException("Hãy nhập " + label + " hợp lệ.");
    }

    private static void requireEnd(LocalDate start, LocalDate end) {
        requireDay(end, "ngày cuối còn gửi");
        if (end.isBefore(start)) throw new IllegalArgumentException("Ngày cuối còn gửi phải từ ngày bắt đầu trở đi.");
    }

    private interface Work<T> { T run(BillingSql db) throws SQLException; }

    public record VehicleType(long id, String code, String name) {}

    public record Registration(long id, String plate, String householdCode, String typeName,
                               LocalDate start, LocalDate end) {}
}
