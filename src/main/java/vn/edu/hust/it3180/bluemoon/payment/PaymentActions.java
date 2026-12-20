package vn.edu.hust.it3180.bluemoon.payment;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import javax.sql.DataSource;

import org.springframework.stereotype.Service;
import vn.edu.hust.it3180.bluemoon.billing.BillingSql;

/**
 * TV06 · Thao tác ghi trên phiếu thu theo bảng chuyển trạng thái trong docs/tv06-thu-phi.md.
 * Mỗi thao tác khóa dòng phiếu (SELECT ... FOR UPDATE) trong một giao dịch, nên hai lần bấm
 * cùng lúc vẫn chỉ tạo tối đa một bản ghi hợp lệ.
 */
@Service
public class PaymentActions {
    static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    private final DataSource dataSource;

    public PaymentActions(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public enum ConfirmResult { DA_GHI_NHAN, DA_THU_TRUOC_DO }

    /** Xác nhận thu đủ theo số phải thu hiện hành (QD-07). Xác nhận lặp không ghi thêm. */
    public ConfirmResult confirm(long slipId, LocalDate paidOn, long operatorId) throws SQLException {
        LocalDate today = LocalDate.now(VIETNAM);
        if (paidOn == null) throw new IllegalArgumentException("Chọn ngày thu.");
        if (paidOn.isAfter(today)) throw new IllegalArgumentException("Ngày thu không được sau hôm nay.");
        return inTransaction(connection -> {
            Locked slip = lock(connection, slipId);
            switch (slip.status) {
                case "DA_THU" -> {
                    return ConfirmResult.DA_THU_TRUOC_DO;
                }
                case "DA_HUY" -> throw new IllegalStateException("Phiếu đã hủy, không thể thu.");
                default -> { }
            }
            var paid = paid(connection, slipId);
            var remaining = slip.currentAmount.subtract(paid);
            if (remaining.signum() <= 0) {
                throw new IllegalStateException("Số tiền trên phiếu không khớp với lịch sử thu.");
            }
            if (paid.signum() > 0) {
                new BillingSql(connection).execute("""
                        INSERT INTO giao_dich_nop_tien
                            (phieu_thu_id, so_tien, phuong_thuc, trang_thai, tao_luc, xu_ly_boi, xu_ly_luc, ngay_thu)
                        VALUES (?, ?, 'NOI_BO', 'DA_DUYET', UTC_TIMESTAMP(3), ?, UTC_TIMESTAMP(3), ?)
                        """, slipId, remaining, operatorId, paidOn);
            } else {
                new BillingSql(connection).execute("""
                        INSERT INTO thanh_toan_phieu (phieu_thu_id, so_tien_thuc_nhan, ngay_thu, xac_nhan_boi_id, ghi_luc)
                        VALUES (?, ?, ?, ?, UTC_TIMESTAMP(3))
                        """, slipId, remaining, paidOn, operatorId);
            }
            settle(connection, slipId);
            return ConfirmResult.DA_GHI_NHAN;
        });
    }

    /**
     * Sửa phiếu chưa thu (QD-06): giữ so_tien_goc, ghi lịch sử trước/sau và lý do.
     * Sai hộ, loại phí hoặc kỳ thì phải hủy phiếu thay vì sửa.
     */
    public void edit(long slipId, BigDecimal newAmount, LocalDate newDue, String newNote, String reason,
                     long operatorId) throws SQLException {
        String why = requireReason(reason);
        validateAmount(newAmount);
        if (newDue == null) throw new IllegalArgumentException("Chọn hạn nộp.");
        String note = newNote == null || newNote.isBlank() ? null : newNote.strip();
        if (note != null && note.length() > 255) throw new IllegalArgumentException("Ghi chú dài tối đa 255 ký tự.");
        inTransaction(connection -> {
            Locked slip = lock(connection, slipId);
            requireOpen(slip, "sửa");
            if (newAmount.compareTo(paid(connection, slipId)) <= 0) {
                throw new IllegalArgumentException("Số phải thu mới phải lớn hơn số tiền đã nhận.");
            }
            if (slip.currentAmount.compareTo(newAmount) == 0 && slip.dueDate.equals(newDue)
                    && java.util.Objects.equals(slip.note, note)) {
                throw new IllegalArgumentException("Không có thay đổi nào để lưu.");
            }
            try (var log = connection.prepareStatement("""
                    INSERT INTO dieu_chinh_phieu (phieu_thu_id, thuc_hien_boi_id, loai, ly_do, truoc, sau, ghi_luc)
                    VALUES (?, ?, 'CHINH_SUA', ?,
                            JSON_OBJECT('so_tien_hien_hanh', ?, 'han_nop', ?, 'ghi_chu', ?),
                            JSON_OBJECT('so_tien_hien_hanh', ?, 'han_nop', ?, 'ghi_chu', ?),
                            UTC_TIMESTAMP(3))
                    """)) {
                log.setLong(1, slipId);
                log.setLong(2, operatorId);
                log.setString(3, why);
                log.setBigDecimal(4, slip.currentAmount);
                log.setString(5, slip.dueDate.toString());
                log.setString(6, slip.note);
                log.setBigDecimal(7, newAmount);
                log.setString(8, newDue.toString());
                log.setString(9, note);
                log.executeUpdate();
            }
            try (var change = connection.prepareStatement("""
                    UPDATE phieu_thu SET so_tien_hien_hanh = ?, han_nop = ?, ghi_chu = ?
                    WHERE id = ? AND trang_thai = 'CHUA_THU'
                    """)) {
                change.setBigDecimal(1, newAmount);
                change.setDate(2, Date.valueOf(newDue));
                change.setString(3, note);
                change.setLong(4, slipId);
                change.executeUpdate();
            }
            return null;
        });
    }

    /** Hủy phiếu chưa thu. Phiếu hủy giữ khóa kỳ, vẫn tra được và không tính vào số phải thu. */
    public void cancel(long slipId, String reason, long operatorId) throws SQLException {
        String why = requireReason(reason);
        inTransaction(connection -> {
            Locked slip = lock(connection, slipId);
            requireOpen(slip, "hủy");
            if (paid(connection, slipId).signum() > 0) {
                throw new IllegalStateException("Phiếu đã thu một phần, không thể hủy.");
            }
            try (var log = connection.prepareStatement("""
                    INSERT INTO dieu_chinh_phieu (phieu_thu_id, thuc_hien_boi_id, loai, ly_do, truoc, sau, ghi_luc)
                    VALUES (?, ?, 'HUY', ?, JSON_OBJECT('trang_thai', 'CHUA_THU'),
                            JSON_OBJECT('trang_thai', 'DA_HUY'), UTC_TIMESTAMP(3))
                    """)) {
                log.setLong(1, slipId);
                log.setLong(2, operatorId);
                log.setString(3, why);
                log.executeUpdate();
            }
            update(connection, "UPDATE phieu_thu SET trang_thai = 'DA_HUY' WHERE id = ? AND trang_thai = 'CHUA_THU'",
                    slipId);
            return null;
        });
    }

    /** Phát hiện sai sau khi thu: chỉ ghi sai lệch để đối soát, giữ nguyên tiền, trạng thái và giao dịch gốc. */
    public void flagDiscrepancy(long slipId, String reason, long operatorId) throws SQLException {
        String why = requireReason(reason);
        inTransaction(connection -> {
            Locked slip = lock(connection, slipId);
            if (!"DA_THU".equals(slip.status)) {
                throw new IllegalStateException("Chỉ ghi nhận sai lệch cho phiếu đã thu. Phiếu chưa thu hãy sửa hoặc hủy.");
            }
            try (var log = connection.prepareStatement("""
                    INSERT INTO dieu_chinh_phieu (phieu_thu_id, thuc_hien_boi_id, loai, ly_do, ghi_luc)
                    VALUES (?, ?, 'DOI_SOAT', ?, UTC_TIMESTAMP(3))
                    """)) {
                log.setLong(1, slipId);
                log.setLong(2, operatorId);
                log.setString(3, why);
                log.executeUpdate();
            }
            return null;
        });
    }

    static void validateAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) throw new IllegalArgumentException("Số tiền phải lớn hơn 0.");
        if (amount.stripTrailingZeros().scale() > 0) throw new IllegalArgumentException("Số tiền tính theo đồng, không có phần lẻ.");
        if (amount.compareTo(new BigDecimal("9999999999999999")) > 0) throw new IllegalArgumentException("Số tiền quá lớn.");
    }

    static String requireReason(String reason) {
        if (reason == null || reason.isBlank()) throw new IllegalArgumentException("Nhập lý do điều chỉnh.");
        String why = reason.strip();
        if (why.length() > 255) throw new IllegalArgumentException("Lý do dài tối đa 255 ký tự.");
        return why;
    }

    private static void requireOpen(Locked slip, String action) {
        switch (slip.status) {
            case "DA_THU" -> throw new IllegalStateException(
                    "Phiếu đã thu, không thể " + action + ". Dùng \"Ghi nhận sai lệch\" để đối soát.");
            case "DA_HUY" -> throw new IllegalStateException("Phiếu đã hủy, không thể " + action + ".");
            default -> { }
        }
    }

    record Locked(String status, BigDecimal currentAmount, LocalDate dueDate, String note, String group) { }

    private static Locked lock(Connection connection, long slipId) throws SQLException {
        return lock(connection, slipId, null);
    }

    static Locked lock(Connection connection, long slipId, Long householdId) throws SQLException {
        try (var select = connection.prepareStatement("""
                SELECT p.trang_thai, p.so_tien_hien_hanh, p.han_nop, p.ghi_chu, l.nhom
                FROM phieu_thu p JOIN loai_khoan_thu l ON l.id = p.loai_khoan_thu_id
                WHERE p.id = ? AND (? IS NULL OR p.ho_khau_id = ?)
                FOR UPDATE OF p
                """)) {
            select.setLong(1, slipId);
            select.setObject(2, householdId, java.sql.Types.BIGINT);
            select.setObject(3, householdId, java.sql.Types.BIGINT);
            try (var row = select.executeQuery()) {
                if (!row.next()) throw new SlipNotFoundException(slipId);
                return new Locked(row.getString(1), row.getBigDecimal(2), row.getDate(3).toLocalDate(),
                        row.getString(4), row.getString(5));
            }
        }
    }

    static BigDecimal paid(Connection connection, long slipId) throws SQLException {
        var amounts = new BillingSql(connection).rows(
                "SELECT so_tien_thuc_nhan FROM tong_thanh_toan_phieu WHERE phieu_thu_id = ?",
                row -> row.getBigDecimal(1), slipId);
        return amounts.isEmpty() ? BigDecimal.ZERO : amounts.get(0);
    }

    static void settle(Connection connection, long slipId) throws SQLException {
        update(connection, "UPDATE phieu_thu SET trang_thai = 'DA_THU' WHERE id = ? AND trang_thai = 'CHUA_THU'",
                slipId);
    }

    private static void update(Connection connection, String sql, long id) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            if (statement.executeUpdate() != 1) throw new IllegalStateException("Phiếu vừa được người khác cập nhật.");
        }
    }

    @FunctionalInterface
    private interface Work<T> {
        T run(Connection connection) throws SQLException;
    }

    private <T> T inTransaction(Work<T> work) throws SQLException {
        return BillingSql.transaction(dataSource, db -> work.run(db.connection()));
    }

    public static final class SlipNotFoundException extends IllegalArgumentException {
        public SlipNotFoundException(long id) {
            super("Không tìm thấy phiếu số " + id + ".");
        }
    }
}
