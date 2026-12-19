package vn.edu.hust.it3180.bluemoon.billing;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

import org.springframework.stereotype.Service;

@Service
public class ProviderNotices {
    private static final String NOTICE_ROWS = """
            SELECT d.id, t.ma_thong_bao, t.phien_ban, l.ma_loai,
                k.nam, k.thang, d.ma_doi_chieu, h.ma_ho, d.so_tien_nguon, d.trang_thai
            FROM dong_thong_bao_thu_ho d
            JOIN thong_bao_thu_ho t ON t.id = d.thong_bao_id
            JOIN loai_khoan_thu l ON l.id = t.loai_khoan_thu_id
            JOIN ky_thu k ON k.id = t.ky_thu_id
            LEFT JOIN ho_khau h ON h.id = d.ho_khau_id
            """;

    private final DataSource source;

    public ProviderNotices(DataSource source) {
        this.source = source;
    }

    public long save(String providerCode, String serviceCode, YearMonth period,
                     String noticeCode, String householdCode, BigDecimal amount)
            throws SQLException {

        if (period == null || providerCode == null || providerCode.isBlank()
                || serviceCode == null || serviceCode.isBlank()) {
            throw new IllegalArgumentException("Cần chọn nhà cung cấp, dịch vụ và kỳ thu.");
        }
        if (noticeCode == null || noticeCode.isBlank() || noticeCode.trim().length() > 64) {
            throw new IllegalArgumentException("Mã thông báo cần có từ 1 đến 64 ký tự.");
        }
        if (householdCode == null || householdCode.isBlank()
                || householdCode.trim().length() > 100) {
            throw new IllegalArgumentException("Mã đối chiếu hộ cần có từ 1 đến 100 ký tự.");
        }
        if (amount == null || amount.signum() < 0
                || amount.stripTrailingZeros().scale() > 0
                || amount.compareTo(new BigDecimal("9999999999999999")) > 0) {
            throw new IllegalArgumentException("Số tiền phải là số nguyên từ 0 đến 16 chữ số.");
        }

        try {
            return transaction(db -> {
                var firstDay = period.atDay(1);

                var sources = db.rows("""
                        SELECT n.id, l.id, k.id
                        FROM nha_cung_cap n
                        JOIN loai_khoan_thu l ON l.ma_loai = ?
                        JOIN ky_thu k ON k.loai_ky = 'THANG'
                                     AND k.nam = ? AND k.thang = ?
                        WHERE n.ma_nha_cung_cap = ?
                          AND l.nhom = 'THU_HO' AND l.cach_tinh = 'THONG_BAO'
                          AND l.chu_ky = 'THANG'
                          AND l.tu_ngay <= ?
                          AND (l.den_ngay IS NULL OR ? < l.den_ngay)
                        """,
                        row -> new SourceIds(row.getLong(1), row.getLong(2), row.getLong(3)),
                        serviceCode.trim(), period.getYear(), period.getMonthValue(),
                        providerCode.trim(), firstDay, firstDay);

                if (sources.isEmpty()) {
                    throw new IllegalArgumentException(
                            "Kiểm tra lại nhà cung cấp, kỳ tháng và dịch vụ hiệu lực đầu kỳ.");
                }
                var ids = sources.get(0);

                lockPeriod(db, ids.periodId());
                var homes = db.rows("SELECT id FROM ho_khau WHERE ma_ho = ? FOR UPDATE",
                        row -> row.getLong(1), householdCode.trim());
                Long homeId = homes.isEmpty() ? null : homes.get(0);
                String status = homeId == null ? "CHO_DOI_CHIEU" : "DA_CHON";
                long noticeId = db.insert("""
                        INSERT INTO thong_bao_thu_ho
                            (nha_cung_cap_id, loai_khoan_thu_id, ky_thu_id,
                             ma_thong_bao, phien_ban, nhan_luc)
                        VALUES (?, ?, ?, ?, 1, UTC_TIMESTAMP(3))
                        """, ids.providerId(), ids.serviceId(), ids.periodId(), noticeCode.trim());
                if (homeId != null) {
                    requireUnclaimed(db, homeId, ids.serviceId(), ids.periodId());
                }

                return db.insert("""
                        INSERT INTO dong_thong_bao_thu_ho
                            (thong_bao_id, so_dong, ma_doi_chieu, ho_khau_id,
                             so_tien_nguon, trang_thai)
                        VALUES (?, 1, ?, ?, ?, ?)
                        """, noticeId, householdCode.trim(), homeId, amount, status);

            });
        } catch (SQLException ex) {
            if (ex.getErrorCode() == 1062) {
                throw new IllegalArgumentException(
                        "Thông báo phiên bản 1 đã tồn tại cho nhà cung cấp, dịch vụ và kỳ này.", ex);
            }
            throw ex;
        }
    }

    public String matchHousehold(long lineId, long householdId) throws SQLException {
        return transaction(db -> {
            var scopes = db.rows("""
                    SELECT t.loai_khoan_thu_id, t.ky_thu_id
                    FROM dong_thong_bao_thu_ho d JOIN thong_bao_thu_ho t ON t.id = d.thong_bao_id
                    WHERE d.id = ?
                    """, row -> new NoticeScope(row.getLong(1), row.getLong(2)), lineId);
            if (scopes.isEmpty()) throw new IllegalArgumentException("Không tìm thấy dòng thông báo.");
            var scope = scopes.get(0);
            lockPeriod(db, scope.periodId());

            var households = db.rows("SELECT ma_ho FROM ho_khau WHERE id = ? FOR UPDATE",
                    row -> row.getString(1), householdId);
            if (households.isEmpty()) throw new IllegalArgumentException("Không tìm thấy hộ đã chọn.");
            var pending = db.rows("""
                    SELECT so_tien_nguon FROM dong_thong_bao_thu_ho
                    WHERE id = ? AND trang_thai = 'CHO_DOI_CHIEU' AND ho_khau_id IS NULL FOR UPDATE
                    """, row -> row.getBigDecimal(1), lineId);
            if (pending.isEmpty()) throw new IllegalArgumentException("Dòng thông báo không còn chờ đối chiếu.");
            if (pending.get(0) == null) throw new IllegalArgumentException("Dòng thông báo thiếu số tiền nguồn.");
            requireUnclaimed(db, householdId, scope.serviceId(), scope.periodId());

            db.execute("""
                    UPDATE dong_thong_bao_thu_ho SET ho_khau_id = ?, trang_thai = 'DA_CHON' WHERE id = ?
                    """, householdId, lineId);
            return households.get(0);
        });
    }

    private static void lockPeriod(BillingSql db, long periodId) throws SQLException {
        // Billing also locks the period before it reads notice lines or writes slips.
        if (db.rows("SELECT id FROM ky_thu WHERE id = ? FOR UPDATE", row -> row.getLong(1), periodId).isEmpty()) {
            throw new IllegalArgumentException("Không tìm thấy kỳ thu của thông báo.");
        }
    }

    private static void requireUnclaimed(BillingSql db, long householdId, long serviceId, long periodId)
            throws SQLException {
        var selected = db.rows("""
                SELECT d.id, t.ma_thong_bao
                FROM dong_thong_bao_thu_ho d JOIN thong_bao_thu_ho t ON t.id = d.thong_bao_id
                WHERE d.ho_khau_id = ? AND t.loai_khoan_thu_id = ? AND t.ky_thu_id = ? AND d.trang_thai = 'DA_CHON'
                ORDER BY d.id LIMIT 1
                """, row -> "#" + row.getLong(1) + " (" + row.getString(2) + ")", householdId, serviceId, periodId);
        if (!selected.isEmpty()) {
            throw new IllegalArgumentException("Hộ đã có dòng được chọn cho dịch vụ và kỳ này: " + selected.get(0) + ".");
        }
    }

    private <T> T transaction(Work<T> work) throws SQLException {
        try (var connection = source.getConnection()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            connection.setAutoCommit(false);
            try {
                T result = work.run(new BillingSql(connection));
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException ex) {
                connection.rollback();
                throw ex;
            }
        }
    }

    private interface Work<T> { T run(BillingSql db) throws SQLException; }

    public record NoticeRow(
        long lineId, String noticeCode, int version, String serviceCode,
        String period, String referenceCode, String householdCode,
        BigDecimal amount, String status) {}

    public List<NoticeRow> listNotices() throws SQLException {
        try (var connection = source.getConnection()) {
            return new BillingSql(connection).rows(NOTICE_ROWS + " ORDER BY t.nhan_luc DESC, d.id DESC",
                    ProviderNotices::readNotice);
        }
    }

    public Optional<NoticeRow> findLine(long lineId) throws SQLException {
        try (var connection = source.getConnection()) {
            return new BillingSql(connection).rows(NOTICE_ROWS + " WHERE d.id = ?", ProviderNotices::readNotice, lineId)
                    .stream().findFirst();
        }
    }

    private static NoticeRow readNotice(ResultSet row) throws SQLException {
        return new NoticeRow(row.getLong("id"), row.getString("ma_thong_bao"), row.getInt("phien_ban"),
                row.getString("ma_loai"), YearMonth.of(row.getInt("nam"), row.getInt("thang")).toString(),
                row.getString("ma_doi_chieu"), row.getString("ma_ho"), row.getBigDecimal("so_tien_nguon"),
                row.getString("trang_thai"));
    }

    private record SourceIds(long providerId, long serviceId, long periodId) {}
    private record NoticeScope(long serviceId, long periodId) {}
}
