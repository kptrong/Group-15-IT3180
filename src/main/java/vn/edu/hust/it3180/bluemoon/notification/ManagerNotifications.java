package vn.edu.hust.it3180.bluemoon.notification;

import java.sql.SQLException;
import java.util.Set;
import javax.sql.DataSource;

import org.springframework.stereotype.Service;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.billing.BillingSql;

@Service
public class ManagerNotifications {
    private final DataSource source;

    public ManagerNotifications(DataSource source) { this.source = source; }

    public record Counts(long parking, long accounts, long payments, long technicians, long feedback) {
        public static final Counts EMPTY = new Counts(0, 0, 0, 0, 0);
        public long total() { return parking + accounts + payments + technicians + feedback; }
    }

    public Counts counts(AccountIdentity actor) throws SQLException {
        return BillingSql.transaction(source, db -> {
            requireManager(db, actor);
            // Count the whole queues; payment review only displays the first 100 declarations.
            return db.rows("""
                    SELECT
                      (SELECT COUNT(*) FROM yeu_cau_gui_xe WHERE trang_thai='CHO_DUYET'),
                      (SELECT COUNT(*) FROM yeu_cau_dang_ky WHERE trang_thai='CHO_DUYET'
                          AND nhom IN ('CU_DAN','KY_THUAT_VIEN')),
                      (SELECT COUNT(*) FROM giao_dich_nop_tien WHERE trang_thai='CHO_DUYET'
                          AND nguoi_khai_id IS NOT NULL)
                        + (SELECT COUNT(*) FROM yeu_cau_gop_quy WHERE trang_thai='CHO_DUYET'),
                      (SELECT COUNT(*) FROM lich_su_bao_tri h WHERE h.hanh_dong IN ('BAT_DAU','HOAN_THANH')
                          AND NOT EXISTS (SELECT 1 FROM phan_hoi_ky_thuat_da_doc d
                              WHERE d.lich_su_id=h.id AND d.tai_khoan_id=?)),
                      (SELECT COUNT(*) FROM phan_anh_cu_dan WHERE trang_thai IN ('MOI','DANG_XU_LY'))
                    """, r -> new Counts(r.getLong(1), r.getLong(2), r.getLong(3), r.getLong(4), r.getLong(5)),
                    actor.id()).get(0);
        });
    }

    public Set<Long> readResponseIds(AccountIdentity actor) throws SQLException {
        return BillingSql.transaction(source, db -> {
            requireManager(db, actor);
            return Set.copyOf(db.rows("SELECT lich_su_id FROM phan_hoi_ky_thuat_da_doc WHERE tai_khoan_id=?",
                    r -> r.getLong(1), actor.id()));
        });
    }

    public void markResponseRead(AccountIdentity actor, long eventId) throws SQLException {
        BillingSql.transaction(source, db -> {
            requireManager(db, actor);
            if (db.rows("SELECT id FROM lich_su_bao_tri WHERE id=? AND hanh_dong IN ('BAT_DAU','HOAN_THANH')",
                    r -> r.getLong(1), eventId).isEmpty()) {
                throw new IllegalArgumentException("Không tìm thấy phản hồi kỹ thuật viên.");
            }
            db.execute("""
                    INSERT INTO phan_hoi_ky_thuat_da_doc(tai_khoan_id,lich_su_id,doc_luc)
                    VALUES (?,?,UTC_TIMESTAMP(3)) ON DUPLICATE KEY UPDATE doc_luc=doc_luc
                    """, actor.id(), eventId);
            return null;
        });
    }

    private static void requireManager(BillingSql db, AccountIdentity actor) throws SQLException {
        if (actor == null || actor.role() != AccountIdentity.Role.NGHIEP_VU
                || db.rows("SELECT id FROM tai_khoan WHERE id=? AND quyen='NGHIEP_VU' AND trang_thai='HOAT_DONG'",
                r -> r.getLong(1), actor.id()).isEmpty()) {
            throw new SecurityException("Chỉ Ban quản lý đang hoạt động được xử lý thông báo.");
        }
    }
}
