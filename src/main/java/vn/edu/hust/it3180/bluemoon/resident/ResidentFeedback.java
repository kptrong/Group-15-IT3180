package vn.edu.hust.it3180.bluemoon.resident;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import javax.sql.DataSource;
import org.springframework.stereotype.Service;
import vn.edu.hust.it3180.bluemoon.billing.BillingSql;
import vn.edu.hust.it3180.bluemoon.household.ResidentPortal;

@Service
public class ResidentFeedback {
    public enum Kind { CU_TRU, GUI_XE, KHOAN_THU, KHAC }
    public enum State { MOI, DANG_XU_LY, DA_XU_LY }

    private final DataSource source;
    private static final String SELECT = """
            SELECT f.id,h.ma_ho,f.loai,f.noi_dung,f.trang_thai,f.phan_hoi,f.xu_ly_luc,f.tao_luc
            FROM phan_anh_cu_dan f JOIN ho_khau h ON h.id=f.ho_khau_id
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

    public List<Item> queue() throws SQLException {
        try (var connection = source.getConnection()) {
            return rows(new BillingSql(connection), " ORDER BY f.id DESC");
        }
    }

    public void respond(long id, long operator, State state, String response) throws SQLException {
        String message = validText(response, false);
        if (state == State.MOI) throw new IllegalArgumentException("Chọn trạng thái xử lý.");
        BillingSql.transaction(source, db -> {
            record Current(long account, long household, String state, String message, int version) {}
            var old = db.rows("""
                    SELECT tai_khoan_id,ho_khau_id,trang_thai,phan_hoi,phien_ban FROM phan_anh_cu_dan WHERE id=? FOR UPDATE
                    """, r -> new Current(r.getLong(1), r.getLong(2), r.getString(3), r.getString(4), r.getInt(5)), id)
                    .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phản ánh."));
            String nextMessage = message == null ? old.message() : message;
            boolean changedMessage = !Objects.equals(old.message(), nextMessage);
            if (old.state().equals(state.name()) && !changedMessage) return null;
            if (old.state().equals(State.DA_XU_LY.name()) && state != State.DA_XU_LY)
                throw new IllegalStateException("Phản ánh đã xử lý.");
            int version = old.version() + (changedMessage ? 1 : 0);
            db.execute("""
                    UPDATE phan_anh_cu_dan SET trang_thai=?,phan_hoi=?,phien_ban=?,xu_ly_boi=?,xu_ly_luc=UTC_TIMESTAMP(3)
                    WHERE id=?
                    """, state.name(), nextMessage, version, operator, id);
            if (changedMessage) ResidentNotifications.publish(db, old.account(), old.household(),
                    "PHAN_ANH", id, version, "Phản ánh PA-" + id + " có phản hồi.");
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
                r.getObject(8, LocalDateTime.class)), params);
    }

    public record Item(long id, String household, Kind kind, String text, State state, String response,
                       LocalDateTime reviewedAt, LocalDateTime createdAt) {}
}
