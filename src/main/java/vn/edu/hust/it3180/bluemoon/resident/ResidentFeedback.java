package vn.edu.hust.it3180.bluemoon.resident;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import javax.sql.DataSource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hust.it3180.bluemoon.billing.BillingSql;
import vn.edu.hust.it3180.bluemoon.household.ResidentPortal;
import vn.edu.hust.it3180.bluemoon.maintenance.MaintenanceService.JobStatus;

@Service
public class ResidentFeedback {
    public enum Kind {
        CU_TRU("Cư trú"), GUI_XE("Gửi xe"), KHOAN_THU("Khoản thu"), KY_THUAT("Kỹ thuật / Dịch vụ"), KHAC("Khác");

        private final String label;
        Kind(String label) { this.label = label; }
        public String label() { return label; }
    }
    public enum State { MOI, DANG_XU_LY, DA_XU_LY }

    private final DataSource source;
    private static final String SELECT = """
            SELECT f.id,h.ma_ho,f.loai,f.noi_dung,f.trang_thai,f.phan_hoi,f.xu_ly_luc,f.tao_luc,
                   c.id,c.trang_thai,c.ket_qua,c.ly_do_huy,t.ho_ten
            FROM phan_anh_cu_dan f JOIN ho_khau h ON h.id=f.ho_khau_id
            LEFT JOIN cong_viec_bao_tri c ON c.id=(SELECT MAX(j.id) FROM cong_viec_bao_tri j WHERE j.phan_anh_id=f.id)
            LEFT JOIN tai_khoan t ON t.id=c.ky_thuat_vien_id
            """;

    public ResidentFeedback(DataSource source) {
        this.source = source;
    }

    public long submit(long account, LocalDate day, Kind kind, String content) throws SQLException {
        String message = validText(content, true);
        return BillingSql.transaction(source, db -> {
            var scope = ResidentPortal.currentHousehold(db.connection(), account, day, true)
                    .orElseThrow(() -> new IllegalStateException("Chưa xác định được hộ hiện tại."));
            return db.insert("""
                    INSERT INTO phan_anh_cu_dan(tai_khoan_id,ho_khau_id,loai,noi_dung) VALUES (?,?,?,?)
                    """, account, scope.id(), kind.name(), message);
        });
    }

    public List<Item> forResident(long account, LocalDate day, Long id) throws SQLException {
        return BillingSql.transaction(source, db -> {
            var scope = ResidentPortal.currentHousehold(db.connection(), account, day, true);
            if (scope.isEmpty()) return List.of();
            return rows(db, " WHERE f.tai_khoan_id=? AND f.ho_khau_id=? AND (? IS NULL OR f.id=?) ORDER BY f.id DESC",
                    account, scope.get().id(), id, id);
        });
    }

    public Item forAssignment(long id) throws SQLException {
        try (var connection = source.getConnection()) {
            return rows(new BillingSql(connection), " WHERE f.id=?", id).stream().findFirst()
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phản ánh."));
        }
    }

    public List<Item> queue() throws SQLException {
        try (var connection = source.getConnection()) {
            return rows(new BillingSql(connection), " ORDER BY f.id DESC");
        }
    }

    public void respond(long id, long operator, State state, String response, Kind category) throws SQLException {
        String message = validText(response, false);
        if (state == State.MOI) throw new IllegalArgumentException("Chọn trạng thái xử lý.");
        BillingSql.transaction(source, db -> {
            record Current(long account, long household, State state, String message, int version, Kind kind) {}
            var old = db.rows("""
                    SELECT tai_khoan_id,ho_khau_id,trang_thai,phan_hoi,phien_ban,loai
                    FROM phan_anh_cu_dan WHERE id=? FOR UPDATE
                    """, r -> new Current(r.getLong(1), r.getLong(2), State.valueOf(r.getString(3)), r.getString(4),
                    r.getInt(5), Kind.valueOf(r.getString(6))), id)
                    .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phản ánh."));
            if (old.state() == State.DA_XU_LY && state != State.DA_XU_LY)
                throw new IllegalStateException("Phản ánh đã xử lý.");
            if (state == State.DA_XU_LY && !db.rows(
                    "SELECT id FROM cong_viec_bao_tri WHERE phan_anh_dang_mo=?", r -> r.getLong(1), id).isEmpty())
                throw new IllegalStateException("Hoàn thành hoặc hủy công việc trước khi đóng phản ánh.");
            String nextMessage = message == null ? old.message() : message;
            if (state == State.DA_XU_LY && nextMessage == null && !db.rows(
                    "SELECT id FROM cong_viec_bao_tri WHERE phan_anh_id=? LIMIT 1", r -> r.getLong(1), id).isEmpty())
                throw new IllegalArgumentException("Hãy nhập phản hồi cho cư dân trước khi đóng yêu cầu dịch vụ.");
            boolean changedMessage = !Objects.equals(old.message(), nextMessage);
            Kind nextKind = category == null ? old.kind() : category;
            boolean closed = state == State.DA_XU_LY && old.state() != State.DA_XU_LY;
            if (old.state() == state && !changedMessage && old.kind() == nextKind) return null;
            boolean notifyResident = changedMessage || closed;
            int version = old.version() + (notifyResident ? 1 : 0);
            db.execute("""
                    UPDATE phan_anh_cu_dan SET loai=?,trang_thai=?,phan_hoi=?,phien_ban=?,xu_ly_boi=?,xu_ly_luc=UTC_TIMESTAMP(3)
                    WHERE id=?
                    """, nextKind, state, nextMessage, version, operator, id);
            if (notifyResident) ResidentNotifications.publish(db, old.account(), old.household(),
                    "PHAN_ANH", id, version, "Phản ánh PA-" + id + (closed ? " đã được xử lý." : " có phản hồi."));
            return null;
        });
    }

    private static String validText(String text, boolean required) {
        String clean = text == null ? "" : text.strip();
        if ((required && clean.isEmpty()) || clean.length() > 2000)
            throw new IllegalArgumentException("Nhập nội dung từ 1 đến 2.000 ký tự.");
        return clean.isEmpty() ? null : clean;
    }

    private static List<Item> rows(BillingSql db, String clause, Object... params) throws SQLException {
        return db.rows(SELECT + clause, r -> new Item(r.getLong(1), r.getString(2), Kind.valueOf(r.getString(3)),
                r.getString(4), State.valueOf(r.getString(5)), r.getString(6), r.getObject(7, LocalDateTime.class),
                r.getObject(8, LocalDateTime.class), r.getObject(9, Long.class),
                r.getString(10) == null ? null : JobStatus.valueOf(r.getString(10)), r.getString(11),
                r.getString(12), r.getString(13)), params);
    }

    public record Item(long id, String household, Kind kind, String text, State state, String response,
                       LocalDateTime reviewedAt, LocalDateTime createdAt, Long jobId, JobStatus jobStatus,
                       String result, String cancellation, String technician) {
        public boolean openJob() { return jobStatus != null && !jobStatus.terminal(); }
        public boolean canAssign() { return state != State.DA_XU_LY && !openJob(); }
    }
}
