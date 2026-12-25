package vn.edu.hust.it3180.bluemoon.resident;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.stereotype.Service;
import vn.edu.hust.it3180.bluemoon.billing.BillingSql;
import vn.edu.hust.it3180.bluemoon.household.ResidentPortal;

@Service
public class ResidentNotifications {
    private final DataSource source;

    public ResidentNotifications(DataSource source) {
        this.source = source;
    }

    public static void publish(BillingSql db, long account, long household, String kind, long id, int version,
                               String text) throws SQLException {
        db.execute("""
                INSERT INTO thong_bao_cu_dan(tai_khoan_id,ho_khau_id,loai,nguon_id,phien_ban,noi_dung)
                VALUES (?,?,?,?,?,?) ON DUPLICATE KEY UPDATE id=id
                """, account, household, kind, id, version, text);
    }

    public long unread(long account, LocalDate day) throws SQLException {
        return BillingSql.transaction(source, db -> {
            var scope = ResidentPortal.currentHousehold(db.connection(), account, day, true);
            if (scope.isEmpty()) return 0L;
            return db.rows("""
                    SELECT COUNT(*) FROM thong_bao_cu_dan
                    WHERE tai_khoan_id=? AND ho_khau_id=? AND da_doc_luc IS NULL
                    """, r -> r.getLong(1), account, scope.get().id()).get(0);
        });
    }

    public List<Notice> list(long account, LocalDate day) throws SQLException {
        return BillingSql.transaction(source, db -> {
            var scope = ResidentPortal.currentHousehold(db.connection(), account, day, true);
            if (scope.isEmpty()) return List.of();
            return db.rows("""
                    SELECT id,loai,nguon_id,noi_dung,tao_luc,da_doc_luc
                    FROM thong_bao_cu_dan
                    WHERE tai_khoan_id=? AND ho_khau_id=? ORDER BY id DESC
                    """, r -> new Notice(r.getLong(1), r.getString(2), r.getLong(3), r.getString(4),
                    r.getObject(5, LocalDateTime.class), r.getObject(6, LocalDateTime.class) != null),
                    account, scope.get().id());
        });
    }

    public boolean markRead(long account, LocalDate day, long id) throws SQLException {
        return BillingSql.transaction(source, db -> {
            var scope = ResidentPortal.currentHousehold(db.connection(), account, day, true);
            if (scope.isEmpty()) return false;
            if (db.rows("SELECT id FROM thong_bao_cu_dan WHERE id=? AND tai_khoan_id=? AND ho_khau_id=? FOR UPDATE",
                    r -> r.getLong(1), id, account, scope.get().id()).isEmpty()) return false;
            db.execute("UPDATE thong_bao_cu_dan SET da_doc_luc=UTC_TIMESTAMP(3) WHERE id=? AND da_doc_luc IS NULL", id);
            return true;
        });
    }

    public record Notice(long id, String kind, long target, String text, LocalDateTime createdAt, boolean read) {}
}
