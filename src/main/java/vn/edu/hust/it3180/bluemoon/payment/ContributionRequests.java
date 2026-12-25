package vn.edu.hust.it3180.bluemoon.payment;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.stereotype.Service;
import vn.edu.hust.it3180.bluemoon.billing.BillingSql;
import vn.edu.hust.it3180.bluemoon.household.ResidentPortal;
import vn.edu.hust.it3180.bluemoon.payment.PaymentDeclarations.Method;
import vn.edu.hust.it3180.bluemoon.payment.PaymentDeclarations.Status;
import vn.edu.hust.it3180.bluemoon.resident.ResidentNotifications;

@Service
public class ContributionRequests {
    private final DataSource source;
    private static final String AVAILABLE = """
            SELECT d.ky_thu_id,k.ma_dot,d.ten_dot,d.muc_goi_y,d.ngay_ket_thuc
            FROM dot_dong_gop d JOIN ky_thu k ON k.id=d.ky_thu_id
            JOIN loai_khoan_thu l ON l.id=d.loai_khoan_thu_id
            WHERE l.nhom='TU_NGUYEN' AND d.trang_thai='MO' AND ? BETWEEN d.ngay_mo AND d.ngay_ket_thuc
              AND NOT EXISTS (SELECT 1 FROM dong_gop WHERE ho_khau_id=? AND dot_id=d.ky_thu_id)
              AND NOT EXISTS (SELECT 1 FROM yeu_cau_gop_quy WHERE ho_khau_id=? AND dang_cho=d.ky_thu_id)
            """;
    private static final String ENTRIES = """
            SELECT y.id,h.ma_ho,k.ma_dot,y.so_tien,y.phuong_thuc,y.ma_tham_chieu,y.noi_dung,
                   y.trang_thai,y.ly_do,y.dong_gop_id,g.ngay_thu
            FROM yeu_cau_gop_quy y JOIN ky_thu k ON k.id=y.dot_id
            JOIN ho_khau h ON h.id=y.ho_khau_id LEFT JOIN dong_gop g ON g.id=y.dong_gop_id
            """;

    public ContributionRequests(DataSource source) { this.source = source; }

    public record Batch(long id, String code, String name, BigDecimal suggested, LocalDate end) {}
    public record Entry(long id, String home, String code, BigDecimal amount, Method method, String reference,
                        String content, Status status, String reason, Long receipt, LocalDate receivedOn) {}
    public record Page(List<Batch> batches, List<Entry> history) {}
    public record Draft(long id, long batch, BigDecimal amount, String reference) {}

    private static Entry entry(ResultSet r) throws SQLException {
        return new Entry(r.getLong(1), r.getString(2), r.getString(3), r.getBigDecimal(4),
                Method.valueOf(r.getString(5)), r.getString(6), r.getString(7), Status.valueOf(r.getString(8)),
                r.getString(9), r.getObject(10, Long.class), r.getObject(11, LocalDate.class));
    }

    private static long household(BillingSql db, long actor, LocalDate day) throws SQLException {
        return ResidentPortal.currentHousehold(db.connection(), actor, day, true)
                .orElseThrow(() -> new IllegalStateException("Chưa xác định được hộ hiện tại.")).id();
    }

    public Page page(long actor, LocalDate day) throws SQLException {
        return BillingSql.transaction(source, db -> {
            long home = household(db, actor, day);
            var batches = db.rows(AVAILABLE + " ORDER BY d.ngay_ket_thuc, k.ma_dot",
                    r -> new Batch(r.getLong(1), r.getString(2), r.getString(3), r.getBigDecimal(4),
                            r.getObject(5, LocalDate.class)), day, home, home);
            var history = db.rows(ENTRIES + """
                    WHERE y.ho_khau_id=? AND y.nguoi_khai_id=? AND y.trang_thai<>'NHAP' ORDER BY y.id DESC
                    """, ContributionRequests::entry, home, actor);
            return new Page(batches, history);
        });
    }

    public List<Entry> queue() throws SQLException {
        try (var connection = source.getConnection()) {
            return new BillingSql(connection).rows(ENTRIES + " WHERE y.trang_thai='CHO_DUYET' ORDER BY y.id",
                    ContributionRequests::entry);
        }
    }

    public Optional<Draft> draft(long actor, LocalDate day, long id) throws SQLException {
        return BillingSql.transaction(source, db -> db.rows("""
                SELECT id,dot_id,so_tien,ma_tham_chieu FROM yeu_cau_gop_quy
                WHERE id=? AND ho_khau_id=? AND nguoi_khai_id=? AND trang_thai='NHAP'
                """, r -> new Draft(r.getLong(1), r.getLong(2), r.getBigDecimal(3), r.getString(4)),
                id, household(db, actor, day), actor).stream().findFirst());
    }

    // A transfer starts as a draft. Only a confirmed draft or a cash declaration enters the queue.
    public Optional<Long> submit(long actor, LocalDate day, long batch, BigDecimal amount, String method,
                                 String reference, String content) throws SQLException {
        PaymentActions.validateAmount(amount);
        Method type = Method.forResident(method);
        if (reference != null && type != Method.CHUYEN_KHOAN) {
            throw new IllegalArgumentException("Mã QR chỉ dùng cho chuyển khoản.");
        }
        return BillingSql.transaction(source, db -> {
            long home = household(db, actor, day);
            if (db.rows(AVAILABLE + " AND d.ky_thu_id=? FOR UPDATE OF d",
                    r -> r.getLong(1), day, home, home, batch).isEmpty()) {
                throw new IllegalStateException("Đợt đã đóng, hộ đã góp hoặc có yêu cầu chờ duyệt.");
            }
            if (type == Method.CHUYEN_KHOAN && reference != null) {
                String text = content == null ? "" : content.strip();
                if (text.isEmpty() || text.length() > 255) throw new IllegalArgumentException("Nhập nội dung chuyển khoản, tối đa 255 ký tự.");
                long id = db.rows("""
                        SELECT id FROM yeu_cau_gop_quy WHERE ho_khau_id=? AND nguoi_khai_id=? AND dot_id=?
                          AND ma_tham_chieu=? AND so_tien=? AND trang_thai='NHAP' FOR UPDATE
                        """, r -> r.getLong(1), home, actor, batch, reference, amount).stream().findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("Yêu cầu chuyển khoản không hợp lệ."));
                db.execute("UPDATE yeu_cau_gop_quy SET trang_thai='CHO_DUYET',noi_dung=? WHERE id=?", text, id);
                return Optional.empty();
            }
            boolean transfer = type == Method.CHUYEN_KHOAN;
            String code = transfer ? "QG" + UUID.randomUUID().toString().replace("-", "").substring(0, 20) : null;
            long id = db.insert("""
                    INSERT INTO yeu_cau_gop_quy(ho_khau_id,dot_id,nguoi_khai_id,so_tien,phuong_thuc,ma_tham_chieu,trang_thai)
                    VALUES (?,?,?,?,?,?,?)
                    """, home, batch, actor, amount, type.name(), code, transfer ? "NHAP" : "CHO_DUYET");
            return transfer ? Optional.of(id) : Optional.empty();
        });
    }

    public boolean withdraw(long actor, LocalDate day, long id) throws SQLException {
        return BillingSql.transaction(source, db -> {
            long home = household(db, actor, day);
            try (var statement = db.connection().prepareStatement("""
                    UPDATE yeu_cau_gop_quy SET trang_thai='DA_HUY',xu_ly_boi=?,xu_ly_luc=UTC_TIMESTAMP(3)
                    WHERE id=? AND ho_khau_id=? AND nguoi_khai_id=? AND trang_thai='CHO_DUYET'
                    """)) {
                statement.setLong(1, actor);
                statement.setLong(2, id);
                statement.setLong(3, home);
                statement.setLong(4, actor);
                return statement.executeUpdate() == 1;
            }
        });
    }

    public boolean review(long id, long manager, LocalDate day, boolean approve, String reason) throws SQLException {
        return BillingSql.transaction(source, db -> {
            PaymentDeclarations.requireManager(db, manager);
            record Pending(long actor, long home, long batch, BigDecimal amount) {}
            var rows = db.rows("""
                    SELECT nguoi_khai_id,ho_khau_id,dot_id,so_tien FROM yeu_cau_gop_quy
                    WHERE id=? AND trang_thai='CHO_DUYET' FOR UPDATE
                    """, r -> new Pending(r.getLong(1), r.getLong(2), r.getLong(3), r.getBigDecimal(4)), id);
            if (rows.isEmpty()) return false;
            var item = rows.get(0);
            Long receipt = null;
            if (approve) {
                if (db.rows("""
                        SELECT ky_thu_id FROM dot_dong_gop WHERE ky_thu_id=? AND trang_thai='MO'
                          AND ? BETWEEN ngay_mo AND ngay_ket_thuc FOR SHARE
                        """, r -> r.getLong(1), item.batch(), day).isEmpty()) {
                    throw new IllegalStateException("Đợt đã đóng hoặc ngoài thời gian nhận đóng góp. Hãy kiểm tra trước khi từ chối yêu cầu.");
                }
                receipt = db.insert("""
                        INSERT INTO dong_gop(ho_khau_id,dot_id,so_tien,ngay_thu,ghi_boi_id,ghi_luc)
                        VALUES (?,?,?,?,?,UTC_TIMESTAMP(3))
                        """, item.home(), item.batch(), item.amount(), day, manager);
            } else if (reason == null || reason.isBlank() || reason.strip().length() > 255) {
                throw new IllegalArgumentException("Nhập lý do từ chối, tối đa 255 ký tự.");
            }
            db.execute("""
                    UPDATE yeu_cau_gop_quy SET trang_thai=?,xu_ly_boi=?,xu_ly_luc=UTC_TIMESTAMP(3),ly_do=?,dong_gop_id=?
                    WHERE id=?
                    """, approve ? "DA_DUYET" : "TU_CHOI", manager, approve ? null : reason.strip(), receipt, id);
            ResidentNotifications.publish(db, item.actor(), item.home(), "GOP_QUY", id, 1,
                    "Góp quỹ GQ-" + id + (approve ? " đã được duyệt." : " bị từ chối. Xem lý do trong lịch sử góp quỹ."));
            return true;
        });
    }
}
