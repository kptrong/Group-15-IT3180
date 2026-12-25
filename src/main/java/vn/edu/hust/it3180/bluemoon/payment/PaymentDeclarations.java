package vn.edu.hust.it3180.bluemoon.payment;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;

import org.springframework.stereotype.Service;
import vn.edu.hust.it3180.bluemoon.billing.BillingSql;
import vn.edu.hust.it3180.bluemoon.household.ResidentPortal;
import vn.edu.hust.it3180.bluemoon.resident.ResidentNotifications;

@Service
public class PaymentDeclarations {
    // V9 retains the original bank columns. An all-zero BIN identifies demo records.
    private static final String DEMO_BIN = "000000";
    private static final String DEMO_BANK = "BlueMoon Bank";
    private static final String DEMO_ACCOUNT = "BLUE-MOON";
    private static final String DEMO_HOLDER = "Ban quản lý BlueMoon";

    private static final String ENTRIES = """
            SELECT g.id, g.phieu_thu_id, h.ma_ho, l.ten, g.so_tien, g.phuong_thuc, g.ghi_chu,
                   g.trang_thai, g.tao_luc, g.ngay_thu, g.ly_do,
                   CASE WHEN p.trang_thai = 'CHUA_THU'
                        THEN GREATEST(p.so_tien_hien_hanh - COALESCE(t.so_tien_thuc_nhan, 0), 0)
                        ELSE 0 END AS con_thieu, g.ma_vietqr, q.bin_ngan_hang, g.noi_dung_chuyen_khoan, g.nguoi_khai_id
            FROM giao_dich_nop_tien g
            JOIN phieu_thu p ON p.id = g.phieu_thu_id
            JOIN ho_khau h ON h.id = p.ho_khau_id
            JOIN loai_khoan_thu l ON l.id = p.loai_khoan_thu_id
            LEFT JOIN tong_thanh_toan_phieu t ON t.phieu_thu_id = p.id
            LEFT JOIN yeu_cau_vietqr q ON q.ma_tham_chieu = g.ma_vietqr
            """;

    private final DataSource source;

    public PaymentDeclarations(DataSource source) {
        this.source = source;
    }

    public long submit(long accountId, LocalDate day, long slipId, BigDecimal amount, String method, String note)
            throws SQLException {
        return submit(accountId, day, slipId, amount, method, note, null);
    }

    public long submit(long accountId, LocalDate day, long slipId, BigDecimal amount, String method, String note,
                       String reference) throws SQLException {
        return submit(accountId, day, slipId, amount, method, note, reference, null);
    }

    public long submit(long accountId, LocalDate day, long slipId, BigDecimal amount, String method, String note,
                       String reference, String transferContent) throws SQLException {
        PaymentActions.validateAmount(amount);
        Method selected = Method.forResident(method);
        if (selected == Method.CHUYEN_KHOAN && reference == null) {
            throw new IllegalArgumentException("Hãy tạo mã QR mô phỏng trước khi gửi.");
        }
        if (reference != null && selected != Method.CHUYEN_KHOAN) {
            throw new IllegalArgumentException("Mã QR chỉ dùng cho chuyển khoản.");
        }
        String message = note == null || note.isBlank() ? null : note.strip();
        if (message != null && message.length() > 255) {
            throw new IllegalArgumentException("Ghi chú dài tối đa 255 ký tự.");
        }
        String content = transferContent == null || transferContent.isBlank()
                ? null : transferContent.strip();
        if (reference != null && content == null) {
            throw new IllegalArgumentException("Nhập nội dung chuyển khoản.");
        }
        if (content != null && content.length() > 255) {
            throw new IllegalArgumentException("Nội dung chuyển khoản tối đa 255 ký tự.");
        }
        return BillingSql.transaction(source, db -> {
            var slip = lockResidentSlip(db, accountId, day, slipId);
            if (reference != null) {
                var draft = findDraft(db, accountId, slipId, reference)
                        .orElseThrow(() -> new TransferNotFoundException());
                if (draft.amount().compareTo(amount) != 0) {
                    throw new IllegalArgumentException("Số tiền không khớp với mã QR. Hãy tạo mã mới để đổi số tiền.");
                }
                var existing = db.rows("SELECT id FROM giao_dich_nop_tien WHERE ma_vietqr = ?",
                        row -> row.getLong(1), reference);
                if (!existing.isEmpty()) return existing.get(0);
            }
            PaymentActions.requireNoPending(db.connection(), slipId);
            checkBalance(db.connection(), slipId, slip, amount);
            return db.insert("""
                    INSERT INTO giao_dich_nop_tien
                        (phieu_thu_id, nguoi_khai_id, so_tien, phuong_thuc, ghi_chu, ma_vietqr,
                         noi_dung_chuyen_khoan, tao_luc)
                    VALUES (?, ?, ?, ?, ?, ?, ?, UTC_TIMESTAMP(3))
                    """, slipId, accountId, amount, selected.name(), message, reference, content);
        });
    }

    public String prepareTransfer(long accountId, LocalDate day, long slipId, BigDecimal amount)
            throws SQLException {
        PaymentActions.validateAmount(amount);
        if (amount.toBigIntegerExact().toString().length() > 13) {
            throw new IllegalArgumentException("Mã QR hỗ trợ số tiền tối đa 13 chữ số.");
        }
        return BillingSql.transaction(source, db -> {
            var slip = lockResidentSlip(db, accountId, day, slipId);
            PaymentActions.requireNoPending(db.connection(), slipId);
            checkBalance(db.connection(), slipId, slip, amount);
            String reference = "BM" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase(Locale.ROOT);
            db.execute("""
                    INSERT INTO yeu_cau_vietqr
                        (ma_tham_chieu, phieu_thu_id, nguoi_khai_id, so_tien,
                         bin_ngan_hang, ten_ngan_hang, so_tai_khoan, chu_tai_khoan)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, reference, slipId, accountId, amount, DEMO_BIN, DEMO_BANK, DEMO_ACCOUNT, DEMO_HOLDER);
            return reference;
        });
    }

    public TransferDraft transferDraft(long accountId, LocalDate day, long slipId, String reference) throws SQLException {
        return BillingSql.transaction(source, db -> {
            var slip = lockResidentSlip(db, accountId, day, slipId);
            var draft = findDraft(db, accountId, slipId, reference).orElseThrow(TransferNotFoundException::new);
            if (draft.submitted()) return draft;
            PaymentActions.requireNoPending(db.connection(), slipId);
            checkBalance(db.connection(), slipId, slip, draft.amount());
            return draft;
        });
    }

    private static Optional<TransferDraft> findDraft(BillingSql db, long accountId, long slipId, String reference)
            throws SQLException {
        if (!reference.matches("BM[0-9A-F]{20}")) return Optional.empty();
        return db.rows("""
                SELECT q.so_tien, q.ten_ngan_hang, q.so_tai_khoan, q.chu_tai_khoan,
                       EXISTS (SELECT 1 FROM giao_dich_nop_tien g WHERE g.ma_vietqr = q.ma_tham_chieu)
                FROM yeu_cau_vietqr q
                WHERE q.ma_tham_chieu = ? AND q.phieu_thu_id = ? AND q.nguoi_khai_id = ? AND q.bin_ngan_hang = ?
                """, row -> new TransferDraft(reference, row.getBigDecimal(1),
                row.getString(2), row.getString(3), row.getString(4), row.getBoolean(5)),
                reference, slipId, accountId, DEMO_BIN).stream().findFirst();
    }

    private static PaymentActions.Locked lockResidentSlip(BillingSql db, long accountId, LocalDate day, long slipId)
            throws SQLException {
        long householdId = ResidentPortal.currentHousehold(db.connection(), accountId, day, true)
                .orElseThrow(() -> new PaymentActions.SlipNotFoundException(slipId)).id();
        return PaymentActions.lock(db.connection(), slipId, householdId);
    }

    public boolean withdraw(long account, LocalDate day, long slipId, long id) throws SQLException {
        return BillingSql.transaction(source, db -> {
            lockResidentSlip(db, account, day, slipId);
            try (var statement = db.connection().prepareStatement("""
                    UPDATE giao_dich_nop_tien SET trang_thai='DA_HUY', xu_ly_boi=?, xu_ly_luc=UTC_TIMESTAMP(3)
                    WHERE id=? AND phieu_thu_id=? AND nguoi_khai_id=? AND trang_thai='CHO_DUYET'
                    """)) {
                statement.setLong(1, account);
                statement.setLong(2, id);
                statement.setLong(3, slipId);
                statement.setLong(4, account);
                return statement.executeUpdate() == 1;
            }
        });
    }

    static void requireManager(BillingSql db, long operator) throws SQLException {
        if (db.rows("""
                SELECT id FROM tai_khoan WHERE id=? AND quyen='NGHIEP_VU' AND trang_thai='HOAT_DONG' FOR SHARE
                """, r -> r.getLong(1), operator).isEmpty()) throw new SecurityException("Chỉ Ban quản lý được duyệt.");
    }

    public boolean review(long id, long operatorId, LocalDate day, boolean approve, String reason) throws SQLException {
        return BillingSql.transaction(source, db -> {
            requireManager(db, operatorId);
            long slipId = db.rows("SELECT phieu_thu_id FROM giao_dich_nop_tien WHERE id = ?",
                            row -> row.getLong(1), id).stream().findFirst()
                    .orElseThrow(DeclarationNotFoundException::new);
            // Lock the slip before the declaration, in the same order as withdrawal.
            var slip = PaymentActions.lock(db.connection(), slipId, null);
            record Pending(BigDecimal amount, long account, long home) {}
            var pending = db.rows("""
                    SELECT g.so_tien, g.nguoi_khai_id, p.ho_khau_id FROM giao_dich_nop_tien g
                    JOIN phieu_thu p ON p.id=g.phieu_thu_id
                    WHERE g.id = ? AND g.trang_thai = 'CHO_DUYET' AND g.nguoi_khai_id IS NOT NULL FOR UPDATE OF g
                    """, row -> new Pending(row.getBigDecimal(1), row.getLong(2), row.getLong(3)), id);
            if (pending.isEmpty()) return false;
            var entry = pending.get(0);
            var amount = entry.amount();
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
            ResidentNotifications.publish(db, entry.account(), entry.home(), "NOP_TIEN", id, 1,
                    "Yêu cầu NT-" + id + (approve ? " đã được duyệt." : " bị từ chối. Xem lý do trong lịch sử nộp tiền."));
            return true;
        });
    }

    private static BigDecimal checkBalance(Connection connection, long slipId, PaymentActions.Locked slip,
                                           BigDecimal amount) throws SQLException {
        if (!"BAT_BUOC".equals(slip.group()) && !"THU_HO".equals(slip.group())) {
            throw new IllegalArgumentException("Loại khoản thu không hợp lệ.");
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
                    WHERE g.trang_thai = 'CHO_DUYET' AND g.nguoi_khai_id IS NOT NULL ORDER BY g.id LIMIT 100
                    """, PaymentDeclarations::read);
        }
    }

    public static List<Entry> history(Connection connection, long slipId) throws SQLException {
        var db = new BillingSql(connection);
        var items = db.rows(ENTRIES + " WHERE g.phieu_thu_id = ? ORDER BY g.id DESC",
                PaymentDeclarations::read, slipId);
        items.addAll(db.rows("""
                SELECT 0, phieu_thu_id, NULL, NULL, so_tien_thuc_nhan, 'NOI_BO', NULL, 'DA_DUYET',
                       ghi_luc, ngay_thu, NULL, 0, NULL, NULL, NULL, NULL
                FROM thanh_toan_phieu WHERE phieu_thu_id = ?
                """, PaymentDeclarations::read, slipId));
        return items;
    }

    private static Entry read(ResultSet row) throws SQLException {
        return new Entry(row.getLong(1), row.getLong(2), row.getString(3), row.getString(4), row.getBigDecimal(5),
                Method.valueOf(row.getString(6)), row.getString(7), Status.valueOf(row.getString(8)),
                row.getObject(9, LocalDateTime.class), row.getObject(10, LocalDate.class), row.getString(11),
                row.getBigDecimal(12), row.getString(13), DEMO_BIN.equals(row.getString(14)), row.getString(15), row.getLong(16));
    }

    public enum Method {
        TIEN_MAT("Tiền mặt"), CHUYEN_KHOAN("Chuyển khoản"), NOI_BO("Thu trực tiếp");

        private final String label;

        Method(String label) { this.label = label; }

        public String label() { return label; }

        static Method forResident(String value) {
            return switch (value == null ? "" : value) {
                case "TIEN_MAT" -> TIEN_MAT;
                case "CHUYEN_KHOAN" -> CHUYEN_KHOAN;
                default -> throw new IllegalArgumentException("Chọn tiền mặt hoặc chuyển khoản.");
            };
        }
    }

    public enum Status {
        CHO_DUYET("Chờ duyệt"), DA_DUYET("Đã thu"), TU_CHOI("Từ chối"), DA_HUY("Đã hủy");

        private final String label;

        Status(String label) { this.label = label; }

        public String label() { return label; }
    }

    public record Entry(long id, long slipId, String household, String fee, BigDecimal amount, Method method,
                        String note, Status status, LocalDateTime created, LocalDate paidOn, String reason,
                        BigDecimal remaining, String transferReference, boolean simulatedTransfer,
                        String transferContent, long submitterId) {
        public String reference() { return id == 0 ? "PT-" + slipId : "NT-" + id; }
        public String methodLabel() { return simulatedTransfer ? "Chuyển khoản" : method.label(); }
    }

    public record TransferDraft(String reference, BigDecimal amount, String bankName, String bankAccount,
                                String accountHolder, boolean submitted) {}

    public static final class TransferNotFoundException extends IllegalArgumentException {
        TransferNotFoundException() { super("Không tìm thấy mã QR."); }
    }

    public static final class DeclarationNotFoundException extends IllegalArgumentException {
        DeclarationNotFoundException() { super("Không tìm thấy giao dịch."); }
    }
}
