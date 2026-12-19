package vn.edu.hust.it3180.bluemoon.billing;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.YearMonth;
import javax.sql.DataSource;
import java.util.List;

import org.springframework.stereotype.Service;

@Service
public class ProviderNotices {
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

        try (var connection = source.getConnection()) {
            connection.setAutoCommit(false);
            try {
                var db = new BillingSql(connection);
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

                var homes = db.rows("SELECT id FROM ho_khau WHERE ma_ho = ?",
                        row -> row.getLong(1), householdCode.trim());
                Long homeId = homes.isEmpty() ? null : homes.get(0);
                String status = homeId == null ? "CHO_DOI_CHIEU" : "DA_CHON";

                long noticeId = db.insert("""
                        INSERT INTO thong_bao_thu_ho
                            (nha_cung_cap_id, loai_khoan_thu_id, ky_thu_id,
                             ma_thong_bao, phien_ban, nhan_luc)
                        VALUES (?, ?, ?, ?, 1, UTC_TIMESTAMP(3))
                        """, ids.providerId(), ids.serviceId(), ids.periodId(), noticeCode.trim());

                long lineId = db.insert("""
                        INSERT INTO dong_thong_bao_thu_ho
                            (thong_bao_id, so_dong, ma_doi_chieu, ho_khau_id,
                             so_tien_nguon, trang_thai)
                        VALUES (?, 1, ?, ?, ?, ?)
                        """, noticeId, householdCode.trim(), homeId, amount, status);

                connection.commit();
                return lineId;
            } catch (SQLException ex) {
                connection.rollback();
                if (ex.getErrorCode() == 1062) {
                    throw new IllegalArgumentException(
                            "Thông báo phiên bản 1 đã tồn tại cho nhà cung cấp, dịch vụ và kỳ này.", ex);
                }
                throw ex;
            } catch (RuntimeException ex) {
                connection.rollback();
                throw ex;
            }
        }
    }
    public record NoticeRow(
        long lineId, String noticeCode, int version, String serviceCode,
        String period, String referenceCode, String householdCode,
        BigDecimal amount, String status) {}

    public List<NoticeRow> listNotices() throws SQLException {
        try (var connection = source.getConnection()) {
            var db = new BillingSql(connection);
            return db.rows("""
                    SELECT d.id, t.ma_thong_bao, t.phien_ban, l.ma_loai,
                        k.nam, k.thang, d.ma_doi_chieu, h.ma_ho,
                        d.so_tien_nguon, d.trang_thai
                    FROM dong_thong_bao_thu_ho d
                    JOIN thong_bao_thu_ho t ON t.id = d.thong_bao_id
                    JOIN loai_khoan_thu l ON l.id = t.loai_khoan_thu_id
                    JOIN ky_thu k ON k.id = t.ky_thu_id
                    LEFT JOIN ho_khau h ON h.id = d.ho_khau_id
                    ORDER BY t.nhan_luc DESC, d.id DESC
                    """, row -> new NoticeRow(
                    row.getLong("id"),
                    row.getString("ma_thong_bao"),
                    row.getInt("phien_ban"),
                    row.getString("ma_loai"),
                    YearMonth.of(row.getInt("nam"), row.getInt("thang")).toString(),
                    row.getString("ma_doi_chieu"),
                    row.getString("ma_ho"),
                    row.getBigDecimal("so_tien_nguon"),
                    row.getString("trang_thai")));
        }
    }
    private record SourceIds(long providerId, long serviceId, long periodId) {}
}