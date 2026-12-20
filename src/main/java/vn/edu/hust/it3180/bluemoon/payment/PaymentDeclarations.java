package vn.edu.hust.it3180.bluemoon.payment;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import javax.sql.DataSource;

import org.springframework.stereotype.Service;
import vn.edu.hust.it3180.bluemoon.billing.BillingSql;
import vn.edu.hust.it3180.bluemoon.household.ResidentPortal;

@Service
public class PaymentDeclarations {
    private static final String ENTRIES = """
            SELECT g.id, g.phieu_thu_id, h.ma_ho, l.ten, g.so_tien, g.phuong_thuc, g.ghi_chu,
                   g.trang_thai, g.tao_luc, g.ngay_thu, g.ly_do,
                   CASE WHEN p.trang_thai = 'CHUA_THU'
                        THEN GREATEST(p.so_tien_hien_hanh - COALESCE(t.so_tien_thuc_nhan, 0), 0)
                        ELSE 0 END AS con_thieu
            FROM giao_dich_nop_tien g
            JOIN phieu_thu p ON p.id = g.phieu_thu_id
            JOIN ho_khau h ON h.id = p.ho_khau_id
            JOIN loai_khoan_thu l ON l.id = p.loai_khoan_thu_id
            LEFT JOIN tong_thanh_toan_phieu t ON t.phieu_thu_id = p.id
            """;

    private final DataSource source;

    public PaymentDeclarations(DataSource source) {
        this.source = source;
    }

    public long submit(long accountId, LocalDate day, long slipId, BigDecimal amount, String method, String note)
            throws SQLException {
        PaymentActions.validateAmount(amount);
        Method selected = Method.forResident(method);
        String message = note == null || note.isBlank() ? null : note.strip();
        if (message != null && message.length() > 255) {
            throw new IllegalArgumentException("Ghi chú dài tối đa 255 ký tự.");
        }
        return BillingSql.transaction(source, db -> {
            long householdId = ResidentPortal.currentHousehold(db.connection(), accountId, day, true)
                    .orElseThrow(() -> new PaymentActions.SlipNotFoundException(slipId)).id();
            var slip = PaymentActions.lock(db.connection(), slipId, householdId);
            checkBalance(db.connection(), slipId, slip, amount);
            return db.insert("""
                    INSERT INTO giao_dich_nop_tien (phieu_thu_id, nguoi_khai_id, so_tien, phuong_thuc, ghi_chu, tao_luc)
                    VALUES (?, ?, ?, ?, ?, UTC_TIMESTAMP(3))
                    """, slipId, accountId, amount, selected.name(), message);
        });
    }

    public boolean review(long id, long operatorId, LocalDate day, boolean approve, String reason) throws SQLException {
        return BillingSql.transaction(source, db -> {
            long slipId = db.rows("SELECT phieu_thu_id FROM giao_dich_nop_tien WHERE id = ?",
                            row -> row.getLong(1), id).stream().findFirst()
                    .orElseThrow(DeclarationNotFoundException::new);
            // All changes to a slip balance take the slip lock first, including internal collection.
            var slip = PaymentActions.lock(db.connection(), slipId, null);
            var pending = db.rows("""
                    SELECT so_tien FROM giao_dich_nop_tien
                    WHERE id = ? AND trang_thai = 'CHO_DUYET' FOR UPDATE
                    """, row -> row.getBigDecimal(1), id);
            if (pending.isEmpty()) return false;
            var amount = pending.get(0);
            if (approve) {
                var remaining = checkBalance(db.connection(), slipId, slip, amount);
                db.execute("""
                        UPDATE giao_dich_nop_tien
                        SET trang_thai = 'DA_DUYET', xu_ly_boi = ?, xu_ly_luc = UTC_TIMESTAMP(3), ngay_thu = ?
                        WHERE id = ?
                        """, operatorId, day, id);
                if (amount.compareTo(remaining) == 0) PaymentActions.settle(db.connection(), slipId);
            } else {
                String why = reason == null ? "" : reason.strip();
                if (why.isEmpty() || why.length() > 255) {
                    throw new IllegalArgumentException("Nhập lý do từ chối, tối đa 255 ký tự.");
                }
                db.execute("""
                        UPDATE giao_dich_nop_tien
                        SET trang_thai = 'TU_CHOI', xu_ly_boi = ?, xu_ly_luc = UTC_TIMESTAMP(3), ly_do = ?
                        WHERE id = ?
                        """, operatorId, why, id);
            }
            return true;
        });
    }

    private static BigDecimal checkBalance(Connection connection, long slipId, PaymentActions.Locked slip,
                                           BigDecimal amount) throws SQLException {
        if (!"BAT_BUOC".equals(slip.group())) {
            throw new IllegalArgumentException("Chỉ khai nộp tiền cho phiếu phí bắt buộc.");
        }
        if (!"CHUA_THU".equals(slip.status())) {
            throw new IllegalStateException("Phiếu đã thu đủ hoặc đã hủy.");
        }
        var remaining = slip.currentAmount().subtract(PaymentActions.paid(connection, slipId));
        if (amount.compareTo(remaining) > 0) {
            throw new IllegalArgumentException("Số tiền lớn hơn số còn phải thu.");
        }
        return remaining;
    }

    public List<Entry> reviewQueue() throws SQLException {
        try (var connection = source.getConnection()) {
            return new BillingSql(connection).rows(ENTRIES + """
                    WHERE g.trang_thai = 'CHO_DUYET' ORDER BY g.id LIMIT 100
                    """, PaymentDeclarations::read);
        }
    }

    public static List<Entry> history(Connection connection, long slipId) throws SQLException {
        var db = new BillingSql(connection);
        var items = db.rows(ENTRIES + " WHERE g.phieu_thu_id = ? ORDER BY g.id DESC",
                PaymentDeclarations::read, slipId);
        items.addAll(db.rows("""
                SELECT 0, phieu_thu_id, NULL, NULL, so_tien_thuc_nhan, 'NOI_BO', NULL, 'DA_DUYET',
                       ghi_luc, ngay_thu, NULL, 0
                FROM thanh_toan_phieu WHERE phieu_thu_id = ?
                """, PaymentDeclarations::read, slipId));
        return items;
    }

    private static Entry read(ResultSet row) throws SQLException {
        return new Entry(row.getLong(1), row.getLong(2), row.getString(3), row.getString(4), row.getBigDecimal(5),
                Method.valueOf(row.getString(6)), row.getString(7), Status.valueOf(row.getString(8)),
                row.getObject(9, LocalDateTime.class), row.getObject(10, LocalDate.class), row.getString(11),
                row.getBigDecimal(12));
    }

    public enum Method {
        TIEN_MAT("Tiền mặt"), CHUYEN_KHOAN("Chuyển khoản"), NOI_BO("Thu trực tiếp");

        private final String label;

        Method(String label) { this.label = label; }

        public String label() { return label; }

        private static Method forResident(String value) {
            return switch (value == null ? "" : value) {
                case "TIEN_MAT" -> TIEN_MAT;
                case "CHUYEN_KHOAN" -> CHUYEN_KHOAN;
                default -> throw new IllegalArgumentException("Chọn tiền mặt hoặc chuyển khoản.");
            };
        }
    }

    public enum Status {
        CHO_DUYET("Chờ duyệt"), DA_DUYET("Đã thu"), TU_CHOI("Từ chối");

        private final String label;

        Status(String label) { this.label = label; }

        public String label() { return label; }
    }

    public record Entry(long id, long slipId, String household, String fee, BigDecimal amount, Method method,
                        String note, Status status, LocalDateTime created, LocalDate paidOn, String reason,
                        BigDecimal remaining) {
        public String reference() { return id == 0 ? "PT-" + slipId : "NT-" + id; }
    }

    public static final class DeclarationNotFoundException extends IllegalArgumentException {
        DeclarationNotFoundException() { super("Không tìm thấy giao dịch."); }
    }
}
