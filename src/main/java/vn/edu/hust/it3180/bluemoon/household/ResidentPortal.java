package vn.edu.hust.it3180.bluemoon.household;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

import org.springframework.stereotype.Service;
import vn.edu.hust.it3180.bluemoon.billing.BillingSql;
import vn.edu.hust.it3180.bluemoon.payment.PaymentDeclarations;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips.ResidentFilter;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips.ResidentSlip;

@Service
public class ResidentPortal {
    private final DataSource source;
    private final PaymentSlips slips;

    public ResidentPortal(DataSource source, PaymentSlips slips) {
        this.source = source;
        this.slips = slips;
    }

    public Optional<HouseholdView> household(long accountId, LocalDate asOf) throws SQLException {
        return read(accountId, asOf, (db, household) -> Optional.of(new HouseholdView(
                household.code(), apartmentCode(db, household.id(), asOf), members(db, household.id(), asOf))));
    }

    public Optional<SlipList> slips(long accountId, LocalDate asOf, ResidentFilter filter) throws SQLException {
        return read(accountId, asOf, (db, household) -> Optional.of(new SlipList(
                household.code(), slips.searchForHousehold(db, household.id(), filter, asOf))));
    }

    public record ParkingCard(String plate, Long cardId, boolean locked, LocalDate start, LocalDate end) {}

    public List<ParkingCard> parkingCards(long accountId, LocalDate day) throws SQLException {
        return read(accountId, day, (db, household) -> Optional.of(new BillingSql(db).rows("""
                SELECT p.bien_so,c.id,c.khoa_luc IS NOT NULL,d.tu_ngay,d.den_ngay
                FROM dang_ky_gui_xe d JOIN phuong_tien p ON p.id=d.phuong_tien_id
                LEFT JOIN the_gui_xe c ON c.dang_ky_hien_tai=d.id
                WHERE d.ho_khau_id=? AND (d.den_ngay IS NULL OR d.den_ngay>=?)
                ORDER BY d.tu_ngay DESC,d.id DESC
                """, r -> new ParkingCard(r.getString(1), r.getObject(2, Long.class), r.getBoolean(3),
                        r.getObject(4, LocalDate.class), r.getObject(5, LocalDate.class)), household.id(), day)))
                .orElseGet(List::of);
    }

    public Optional<SlipDetail> slip(long accountId, LocalDate asOf, long slipId) throws SQLException {
        return read(accountId, asOf, (db, household) -> {
            var slip = slips.findForHousehold(db, household.id(), slipId, asOf);
            return slip.isEmpty() ? Optional.empty()
                    : Optional.of(new SlipDetail(slip.get(), PaymentDeclarations.history(db, slipId), household.code()));
        });
    }

    public Optional<List<ResidentSlip>> recentDueSlips(long accountId, LocalDate day, int limit) throws SQLException {
        return read(accountId, day, (db, household) ->
                Optional.of(slips.recentDueForHousehold(db, household.id(), day, limit)));
    }

    private <T> Optional<T> read(long accountId, LocalDate asOf, HouseholdRead<T> work) throws SQLException {
        try (var connection = source.getConnection()) {
            // Tra quyền theo cùng ảnh chụp dữ liệu với hộ hoặc phiếu trong yêu cầu này.
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setReadOnly(true);
            connection.setAutoCommit(false);
            try {
                var household = currentHousehold(connection, accountId, asOf, false);
                var result = household.isEmpty() ? Optional.<T>empty() : work.read(connection, household.get());
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    public static Optional<Scope> currentHousehold(Connection db, long accountId, LocalDate asOf, boolean lock)
            throws SQLException {
        try (var query = db.prepareStatement("""
                SELECT h.id, h.ma_ho, a.nhan_khau_id, v.vai_tro
                FROM tai_khoan a
                JOIN thanh_vien_ho v ON v.nhan_khau_id = a.nhan_khau_id
                JOIN ho_khau h ON h.id = v.ho_khau_id
                WHERE a.id = ? AND a.quyen = 'RESIDENT' AND a.trang_thai = 'HOAT_DONG'
                  AND v.tu_ngay <= ? AND (v.den_ngay IS NULL OR v.den_ngay > ?)
                LIMIT 2
                """ + (lock ? " FOR SHARE" : ""))) {
            query.setLong(1, accountId);
            query.setObject(2, asOf);
            query.setObject(3, asOf);
            try (var rows = query.executeQuery()) {
                if (!rows.next() || !"CHU_HO".equals(rows.getString(4))) return Optional.empty();
                var match = new Scope(rows.getLong(1), rows.getString(2), rows.getLong(3));
                return rows.next() ? Optional.empty() : Optional.of(match);
            }
        }
    }

    private static String apartmentCode(Connection db, long householdId, LocalDate asOf) throws SQLException {
        try (var query = db.prepareStatement("""
                SELECT MIN(c.ma_can)
                FROM khoang_o o JOIN can_ho c ON c.id = o.can_ho_id
                WHERE o.ho_khau_id = ? AND o.tu_ngay <= ? AND (o.den_ngay IS NULL OR o.den_ngay > ?)
                HAVING COUNT(*) = 1
                """)) {
            query.setLong(1, householdId);
            query.setObject(2, asOf);
            query.setObject(3, asOf);
            try (var rows = query.executeQuery()) {
                return rows.next() ? rows.getString(1) : null;
            }
        }
    }

    private static List<Member> members(Connection db, long householdId, LocalDate asOf) throws SQLException {
        try (var query = db.prepareStatement("""
                SELECT n.ho_ten, v.vai_tro, v.quan_he
                FROM thanh_vien_ho v JOIN nhan_khau n ON n.id = v.nhan_khau_id
                WHERE v.ho_khau_id = ? AND v.tu_ngay <= ? AND (v.den_ngay IS NULL OR v.den_ngay > ?)
                ORDER BY (v.vai_tro = 'CHU_HO') DESC, n.ho_ten, v.id
                """)) {
            query.setLong(1, householdId);
            query.setObject(2, asOf);
            query.setObject(3, asOf);
            try (var rows = query.executeQuery()) {
                var members = new ArrayList<Member>();
                while (rows.next()) {
                    members.add(new Member(rows.getString(1), rows.getString(2).equals("CHU_HO"), rows.getString(3)));
                }
                return members;
            }
        }
    }

    private interface HouseholdRead<T> { Optional<T> read(Connection db, Scope scope) throws SQLException; }

    public record Scope(long id, String code, long residentId) {}

    public record HouseholdView(String code, String apartmentCode, List<Member> members) {
        public String headName() {
            return members.stream().filter(Member::head).map(Member::name).findFirst().orElse(null);
        }
    }

    public record Member(String name, boolean head, String relationship) {}

    public record SlipList(String householdCode, List<ResidentSlip> slips) {}

    public record SlipDetail(ResidentSlip slip, List<PaymentDeclarations.Entry> entries, String householdCode) {}
}
