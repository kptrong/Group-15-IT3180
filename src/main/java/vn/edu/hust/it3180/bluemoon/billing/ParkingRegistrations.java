package vn.edu.hust.it3180.bluemoon.billing;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Locale;
import javax.sql.DataSource;

import org.springframework.stereotype.Service;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;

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
                    SELECT d.id, p.bien_so, h.ma_ho, x.ten, d.tu_ngay, d.den_ngay, c.id, c.khoa_luc
                    FROM dang_ky_gui_xe d
                    JOIN phuong_tien p ON p.id = d.phuong_tien_id
                    JOIN ho_khau h ON h.id = d.ho_khau_id
                    JOIN loai_xe x ON x.id = d.loai_xe_id
                    LEFT JOIN the_gui_xe c ON c.dang_ky_hien_tai=d.id
                    WHERE LOCATE(?, p.bien_so) > 0
                      AND (? IS NULL OR d.ho_khau_id = ?)
                      AND (? IS NULL OR d.loai_xe_id = ?)
                      AND (? IS NULL OR (d.tu_ngay <= ? AND (d.den_ngay IS NULL OR d.den_ngay >= ?)))
                    ORDER BY d.tu_ngay DESC, d.id DESC
                    """, row -> new Registration(row.getLong(1), row.getString(2), row.getString(3), row.getString(4),
                            row.getObject(5, LocalDate.class), row.getObject(6, LocalDate.class),
                            row.getObject(7, Long.class), row.getTimestamp(8) != null),
                    plate, household, household, type, type, start, end, start);
        }
    }

    public String register(String rawPlate, Long household, Long type, LocalDate start, LocalDate end)
            throws SQLException {
        return BillingSql.transaction(source, db -> {
            register(db, rawPlate, household, type, start, end);
            return plate(rawPlate);
        });
    }

    long register(BillingSql db, String rawPlate, Long household, Long type, LocalDate start, LocalDate end)
            throws SQLException {
        String plate = plate(rawPlate);
        requireDay(start, "ngày bắt đầu gửi");
        if (end != null) requireEnd(start, end);
        if (household == null) throw new IllegalArgumentException("Hãy chọn hộ.");
        if (type == null) throw new IllegalArgumentException("Hãy chọn loại xe.");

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
        return db.insert("""
                INSERT INTO dang_ky_gui_xe(phuong_tien_id, ho_khau_id, loai_xe_id, tu_ngay, den_ngay)
                VALUES (?, ?, ?, ?, ?)
                """, vehicle, household, type, start, end);
    }

    public enum CardAction { CAP, KHOA, CAP_LAI }

    public record Card(long id, String issuedBy, LocalDateTime issuedAt, String lockedBy, LocalDateTime lockedAt,
                       String reason, LocalDateTime replacedAt) {}
    public record CardHistory(String plate, String household, LocalDate start, LocalDate end, List<Card> cards) {
        public Card latest() { return cards.isEmpty() ? null : cards.get(0); }
        public boolean expired(LocalDate day) { return end != null && day.isAfter(end); }
    }

    public CardHistory history(long registration) throws SQLException {
        return BillingSql.transaction(source, db -> {
            record Vehicle(String plate, String household, LocalDate start, LocalDate end) {}
            var vehicle = db.rows("""
                    SELECT p.bien_so,h.ma_ho,d.tu_ngay,d.den_ngay FROM dang_ky_gui_xe d
                    JOIN phuong_tien p ON p.id=d.phuong_tien_id JOIN ho_khau h ON h.id=d.ho_khau_id
                    WHERE d.id=? FOR SHARE
                    """, r -> new Vehicle(r.getString(1), r.getString(2), r.getObject(3, LocalDate.class),
                    r.getObject(4, LocalDate.class)), registration).stream().findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy đăng ký gửi xe."));
            var cards = db.rows("""
                    SELECT c.id,a.ho_ten,c.cap_luc,b.ho_ten,c.khoa_luc,c.ly_do_khoa,c.thay_the_luc
                    FROM the_gui_xe c JOIN tai_khoan a ON a.id=c.cap_boi LEFT JOIN tai_khoan b ON b.id=c.khoa_boi
                    WHERE c.dang_ky_id=? ORDER BY c.id DESC
                    """, r -> new Card(r.getLong(1), r.getString(2), r.getObject(3, LocalDateTime.class),
                    r.getString(4), r.getObject(5, LocalDateTime.class), r.getString(6), r.getObject(7, LocalDateTime.class)),
                    registration);
            return new CardHistory(vehicle.plate, vehicle.household, vehicle.start, vehicle.end, cards);
        });
    }

    public void changeCard(long registration, long expectedCard, CardAction action, String reason,
                           AccountIdentity actor) throws SQLException {
        if (actor == null || (actor.role() != AccountIdentity.Role.CAP_TAI_KHOAN
                && actor.role() != AccountIdentity.Role.NGHIEP_VU)) throw new SecurityException("Không có quyền quản lý thẻ.");
        String note = reason == null ? "" : reason.strip();
        if (action == CardAction.KHOA && (note.isBlank() || note.length() > 255))
            throw new IllegalArgumentException("Nhập lý do khóa thẻ từ 1 đến 255 ký tự.");
        BillingSql.transaction(source, db -> {
            if (db.rows("SELECT id FROM tai_khoan WHERE id=? AND quyen=? AND trang_thai='HOAT_DONG' FOR SHARE",
                    r -> r.getLong(1), actor.id(), actor.role()).isEmpty())
                throw new IllegalArgumentException("Tài khoản quản lý đã thay đổi. Hãy đăng nhập lại.");
            // Serialize issue, lock, replacement and the last day of this registration.
            var end = db.rows("SELECT den_ngay FROM dang_ky_gui_xe WHERE id=? FOR UPDATE",
                    r -> java.util.Optional.ofNullable(r.getObject(1, LocalDate.class)), registration).stream()
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("Không tìm thấy đăng ký gửi xe."));
            if (end.isPresent() && end.get().isBefore(HouseholdService.today()))
                throw new IllegalArgumentException("Đăng ký đã hết hạn.");
            record Current(long id, boolean locked) {}
            var card = db.rows("SELECT id,khoa_luc IS NOT NULL FROM the_gui_xe WHERE dang_ky_hien_tai=? FOR UPDATE",
                    r -> new Current(r.getLong(1), r.getBoolean(2)), registration)
                    .stream().findFirst().orElse(new Current(0, false));
            if (expectedCard != card.id) throw new IllegalArgumentException("Thẻ đã thay đổi. Hãy kiểm tra lại.");
            switch (action) {
                case CAP -> {
                    if (card.id != 0) throw new IllegalArgumentException("Đăng ký đã được cấp thẻ.");
                }
                case KHOA -> {
                    if (card.id == 0 || card.locked) throw new IllegalArgumentException("Chỉ khóa thẻ đang được cấp.");
                    db.execute("UPDATE the_gui_xe SET khoa_luc=UTC_TIMESTAMP(3),khoa_boi=?,ly_do_khoa=? WHERE id=?",
                            actor.id(), note, card.id);
                    return null;
                }
                case CAP_LAI -> {
                    if (!card.locked) throw new IllegalArgumentException("Khóa thẻ cũ trước khi cấp lại.");
                    db.execute("UPDATE the_gui_xe SET thay_the_luc=UTC_TIMESTAMP(3) WHERE id=?", card.id);
                }
            }
            db.insert("INSERT INTO the_gui_xe(dang_ky_id,cap_boi,cap_luc) VALUES (?,?,UTC_TIMESTAMP(3))",
                    registration, actor.id());
            return null;
        });
    }

    public String stop(long id, LocalDate end) throws SQLException {
        requireDay(end, "ngày cuối còn gửi");
        return BillingSql.transaction(source, db -> {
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

    static String plate(String raw) {
        String clean = raw == null ? "" : raw.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        if (!clean.matches("[A-Z0-9][A-Z0-9.-]{0,23}"))
            throw new IllegalArgumentException("Biển số phải dài từ 1 đến 24 ký tự, gồm chữ, số, dấu chấm hoặc gạch ngang.");
        return clean;
    }

    static void requireDay(LocalDate day, String label) {
        if (day == null || day.getYear() < 1000 || day.getYear() > 9999)
            throw new IllegalArgumentException("Hãy nhập " + label + " hợp lệ.");
    }

    private static void requireEnd(LocalDate start, LocalDate end) {
        requireDay(end, "ngày cuối còn gửi");
        if (end.isBefore(start)) throw new IllegalArgumentException("Ngày cuối còn gửi phải từ ngày bắt đầu trở đi.");
    }

    public record VehicleType(long id, String code, String name) {}

    public record Registration(long id, String plate, String householdCode, String typeName,
                               LocalDate start, LocalDate end, Long cardId, boolean locked) {}
}
