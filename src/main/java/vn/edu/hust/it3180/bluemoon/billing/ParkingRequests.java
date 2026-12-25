package vn.edu.hust.it3180.bluemoon.billing;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.stereotype.Service;
import vn.edu.hust.it3180.bluemoon.household.ResidentPortal;
import vn.edu.hust.it3180.bluemoon.resident.ResidentNotifications;

@Service
public class ParkingRequests {
    private final DataSource source;
    private final ParkingRegistrations parking;
    private static final String SELECT = """
            SELECT q.id, h.ma_ho, q.bien_so, x.ten, q.ngay_mong_muon, q.trang_thai,
                   q.xu_ly_luc, q.ly_do, d.tu_ngay, n.ho_ten
            FROM yeu_cau_gui_xe q JOIN ho_khau h ON h.id=q.ho_khau_id
            JOIN loai_xe x ON x.id=q.loai_xe_id
            JOIN nhan_khau n ON n.id=q.nhan_khau_id
            LEFT JOIN dang_ky_gui_xe d ON d.id=q.dang_ky_id
            """;

    public ParkingRequests(DataSource source, ParkingRegistrations parking) {
        this.source = source;
        this.parking = parking;
    }

    public List<Request> forResident(long account, LocalDate day, int limit, Long id) throws SQLException {
        return BillingSql.transaction(source, db -> {
            var scope = ResidentPortal.currentHousehold(db.connection(), account, day, true);
            if (scope.isEmpty()) return List.of();
            return list(db, " WHERE q.ho_khau_id=? AND (? IS NULL OR q.id=?) ORDER BY q.id DESC LIMIT ?",
                    scope.get().id(), id, id, limit);
        });
    }

    public List<Request> pending() throws SQLException {
        try (var connection = source.getConnection()) {
            return list(new BillingSql(connection), " WHERE q.trang_thai='CHO_DUYET' ORDER BY q.id");
        }
    }

    public long submit(long account, LocalDate day, String rawPlate, long type, LocalDate requestedDate) throws SQLException {
        String plate = ParkingRegistrations.plate(rawPlate);
        ParkingRegistrations.requireDay(requestedDate, "ngày mong muốn gửi");
        return BillingSql.transaction(source, db -> {
            var scope = ResidentPortal.currentHousehold(db.connection(), account, day, true)
                    .orElseThrow(() -> new IllegalStateException(
                            "Chưa xác định được hộ hiện tại. Vui lòng liên hệ Ban quản lý để kiểm tra thông tin."));
            if (db.rows("SELECT id FROM loai_xe WHERE id=? FOR SHARE", r -> r.getLong(1), type).isEmpty())
                throw new IllegalArgumentException("Loại xe không hợp lệ.");
            return db.insert("""
                    INSERT INTO yeu_cau_gui_xe(tai_khoan_id, ho_khau_id, nhan_khau_id, loai_xe_id, bien_so, ngay_mong_muon)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, account, scope.id(), scope.residentId(), type, plate, requestedDate);
        });
    }

    public void review(long id, long operator, LocalDate day, LocalDate start, String rejection) throws SQLException {
        if (rejection != null && (rejection.isBlank() || rejection.strip().length() > 255))
            throw new IllegalArgumentException("Nhập lý do từ chối từ 1 đến 255 ký tự.");
        BillingSql.transaction(source, db -> {
            record Pending(long account, long household, long resident, long type, String plate) {}
            var pending = db.rows("""
                    SELECT tai_khoan_id, ho_khau_id, nhan_khau_id, loai_xe_id, bien_so FROM yeu_cau_gui_xe
                    WHERE id=? AND trang_thai='CHO_DUYET' FOR UPDATE
                    """, r -> new Pending(r.getLong(1), r.getLong(2), r.getLong(3), r.getLong(4), r.getString(5)), id)
                    .stream().findFirst().orElseThrow(() -> new IllegalStateException("Yêu cầu đã xử lý hoặc không tồn tại."));
            Long registration = null;
            if (rejection == null) {
                var scope = ResidentPortal.currentHousehold(db.connection(), pending.account(), day, true);
                if (scope.isEmpty() || scope.get().id() != pending.household()
                        || scope.get().residentId() != pending.resident())
                    throw new IllegalStateException(
                            "Người gửi không còn thuộc hộ của yêu cầu hoặc liên kết nhân khẩu đã thay đổi. "
                                    + "Hãy kiểm tra hồ sơ cư trú trước khi duyệt.");
                registration = parking.register(db, pending.plate(), pending.household(), pending.type(), start, null);
            }
            db.execute("""
                    UPDATE yeu_cau_gui_xe SET trang_thai=?, dang_ky_id=?, ly_do=?, xu_ly_boi=?, xu_ly_luc=UTC_TIMESTAMP(3)
                    WHERE id=?
                    """, rejection == null ? "DA_DUYET" : "TU_CHOI", registration,
                    rejection == null ? null : rejection.strip(), operator, id);
            ResidentNotifications.publish(db, pending.account(), pending.household(), "GUI_XE", id, 1,
                    "Yêu cầu GX-" + id + (rejection == null ? " đã được duyệt." : " đã bị từ chối."));
            return null;
        });
    }

    private static List<Request> list(BillingSql db, String suffix, Object... parameters) throws SQLException {
        return db.rows(SELECT + suffix, r -> new Request(r.getLong(1), r.getString(2), r.getString(3), r.getString(4),
                r.getObject(5, LocalDate.class), r.getString(6), r.getObject(7, LocalDateTime.class),
                r.getString(8), r.getObject(9, LocalDate.class), r.getString(10)), parameters);
    }

    public record Request(long id, String household, String plate, String type, LocalDate requested, String status,
                          LocalDateTime reviewedAt, String reason, LocalDate start, String senderName) {}
}
