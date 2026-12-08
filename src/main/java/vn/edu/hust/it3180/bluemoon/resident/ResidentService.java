package vn.edu.hust.it3180.bluemoon.resident;

import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

import org.springframework.stereotype.Service;

@Service
public class ResidentService {
    private final DataSource dataSource;

    public ResidentService(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public List<Resident> search(String query) throws SQLException {
        String normalized = clean(query);
        String sql = """
                SELECT id, ho_ten, so_dinh_danh, ngay_sinh, dien_thoai, ghi_chu
                FROM nhan_khau
                WHERE (? = '' OR ho_ten LIKE ? OR so_dinh_danh LIKE ? OR dien_thoai LIKE ?)
                ORDER BY ho_ten, id LIMIT 200
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            String pattern = "%" + normalized + "%";
            statement.setString(1, normalized);
            statement.setString(2, pattern);
            statement.setString(3, pattern);
            statement.setString(4, pattern);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<Resident>();
                while (rows.next()) result.add(readResident(rows));
                return result;
            }
        }
    }

    public List<ResidentCandidate> lookupForHousehold(String query, Long householdId) throws SQLException {
        String normalized = clean(query);
        String sql = """
                SELECT n.id, n.ho_ten, n.so_dinh_danh, n.ngay_sinh, n.dien_thoai, n.ghi_chu,
                       NOT EXISTS (
                           SELECT 1 FROM thanh_vien_ho tv
                           WHERE tv.nhan_khau_id = n.id AND tv.tu_ngay <= CURRENT_DATE()
                             AND (tv.den_ngay IS NULL OR tv.den_ngay > CURRENT_DATE())
                             AND (? IS NULL OR tv.ho_khau_id <> ?)
                       ) AS du_dieu_kien
                FROM nhan_khau n
                WHERE (? = '' OR n.ho_ten LIKE ? OR n.so_dinh_danh LIKE ? OR n.dien_thoai LIKE ?)
                ORDER BY n.ho_ten, n.id LIMIT 100
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            if (householdId == null) {
                statement.setNull(1, java.sql.Types.BIGINT);
                statement.setNull(2, java.sql.Types.BIGINT);
            } else {
                statement.setLong(1, householdId);
                statement.setLong(2, householdId);
            }
            String pattern = "%" + normalized + "%";
            statement.setString(3, normalized);
            statement.setString(4, pattern);
            statement.setString(5, pattern);
            statement.setString(6, pattern);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<ResidentCandidate>();
                while (rows.next()) {
                    Resident resident = readResident(rows);
                    String label = "#" + resident.id() + " · " + resident.name()
                            + (resident.identityNumber() == null ? "" : " · " + resident.identityNumber());
                    result.add(new ResidentCandidate(resident, label, rows.getBoolean("du_dieu_kien")));
                }
                return result;
            }
        }
    }

    public Resident find(long id) throws SQLException {
        String sql = "SELECT id, ho_ten, so_dinh_danh, ngay_sinh, dien_thoai, ghi_chu FROM nhan_khau WHERE id = ?";
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("Không tìm thấy nhân khẩu.");
                return readResident(rows);
            }
        }
    }

    public long save(Long id, String name, String identity, LocalDate birthDate, String phone, String note)
            throws SQLException {
        String normalizedName = required(name, "Họ tên");
        String normalizedIdentity = clean(identity).toUpperCase(java.util.Locale.ROOT);
        if (!normalizedIdentity.isEmpty() && !normalizedIdentity.matches("[A-Z0-9-]{6,20}")) {
            throw new IllegalArgumentException("Số định danh chỉ gồm chữ, số hoặc dấu gạch nối (6–20 ký tự).");
        }
        String sql = id == null
                ? "INSERT INTO nhan_khau (ho_ten, so_dinh_danh, ngay_sinh, dien_thoai, ghi_chu) VALUES (?, ?, ?, ?, ?)"
                : "UPDATE nhan_khau SET ho_ten = ?, so_dinh_danh = ?, ngay_sinh = ?, dien_thoai = ?, ghi_chu = ? WHERE id = ?";
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql,
                java.sql.Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, normalizedName);
            statement.setString(2, normalizedIdentity.isEmpty() ? null : normalizedIdentity);
            statement.setDate(3, birthDate == null ? null : Date.valueOf(birthDate));
            statement.setString(4, blankToNull(phone));
            statement.setString(5, blankToNull(note));
            if (id != null) statement.setLong(6, id);
            if (statement.executeUpdate() == 0) throw new IllegalArgumentException("Không tìm thấy nhân khẩu cần cập nhật.");
            if (id != null) return id;
            try (var keys = statement.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Không lấy được ID nhân khẩu vừa tạo.");
                return keys.getLong(1);
            }
        } catch (SQLException failure) {
            if (failure.getErrorCode() == 1062) throw new IllegalArgumentException("Số định danh đã được sử dụng.");
            throw failure;
        }
    }

    public List<StayRecord> stays(long residentId) throws SQLException {
        String sql = """
                SELECT id, ho_khau_id, loai, tu_ngay, den_ngay, ly_do FROM tam_tru_tam_vang
                WHERE nhan_khau_id = ? ORDER BY tu_ngay DESC, id DESC
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, residentId);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<StayRecord>();
                while (rows.next()) result.add(new StayRecord(rows.getLong("id"), rows.getLong("ho_khau_id"),
                        rows.getString("loai"), rows.getDate("tu_ngay").toLocalDate(),
                        rows.getDate("den_ngay") == null ? null : rows.getDate("den_ngay").toLocalDate(),
                        rows.getString("ly_do")));
                return result;
            }
        }
    }

    public List<Household> households() throws SQLException {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("SELECT id, ma_ho FROM ho_khau ORDER BY ma_ho");
             var rows = statement.executeQuery()) {
            var result = new ArrayList<Household>();
            while (rows.next()) result.add(new Household(rows.getLong("id"), rows.getString("ma_ho")));
            return result;
        }
    }

    public void closeStay(long stayId, LocalDate endDate) throws SQLException {
        if (endDate == null) throw new IllegalArgumentException("Ngày kết thúc là bắt buộc.");
        String sql = "UPDATE tam_tru_tam_vang SET den_ngay = ? WHERE id = ? AND den_ngay IS NULL AND tu_ngay < ?";
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setDate(1, Date.valueOf(endDate));
            statement.setLong(2, stayId);
            statement.setDate(3, Date.valueOf(endDate));
            if (statement.executeUpdate() != 1) throw new IllegalArgumentException("Không thể kết thúc hồ sơ ở ngày này.");
        }
    }

    public List<ChangeRecord> changes(long residentId) throws SQLException {
        String sql = """
                SELECT b.id, b.ho_khau_id, b.loai, b.ngay_hieu_luc, b.ly_do, t.ho_ten AS nguoi_ghi
                FROM bien_dong_nhan_khau b JOIN tai_khoan t ON t.id = b.ghi_boi_id
                WHERE b.nhan_khau_id = ? ORDER BY b.ngay_hieu_luc DESC, b.id DESC
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, residentId);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<ChangeRecord>();
                while (rows.next()) result.add(new ChangeRecord(rows.getLong("id"), rows.getLong("ho_khau_id"),
                        rows.getString("loai"), rows.getDate("ngay_hieu_luc").toLocalDate(),
                        rows.getString("ly_do"), rows.getString("nguoi_ghi")));
                return result;
            }
        }
    }

    public List<Membership> memberships(long residentId) throws SQLException {
        String sql = """
                SELECT tv.ho_khau_id, h.ma_ho, tv.vai_tro, tv.quan_he, tv.tu_ngay, tv.den_ngay
                FROM thanh_vien_ho tv JOIN ho_khau h ON h.id = tv.ho_khau_id
                WHERE tv.nhan_khau_id = ? ORDER BY tv.tu_ngay DESC
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, residentId);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<Membership>();
                while (rows.next()) result.add(new Membership(rows.getLong("ho_khau_id"), rows.getString("ma_ho"),
                        rows.getString("vai_tro"), rows.getString("quan_he"), rows.getDate("tu_ngay").toLocalDate(),
                        rows.getDate("den_ngay") == null ? null : rows.getDate("den_ngay").toLocalDate()));
                return result;
            }
        }
    }

    public HistorySnapshot historyAt(long residentId, LocalDate date) throws SQLException {
        if (date == null) throw new IllegalArgumentException("Chọn ngày cần tra cứu.");
        String membershipSql = """
                SELECT tv.ho_khau_id, h.ma_ho, tv.vai_tro, tv.quan_he, tv.tu_ngay, tv.den_ngay
                FROM thanh_vien_ho tv JOIN ho_khau h ON h.id = tv.ho_khau_id
                WHERE tv.nhan_khau_id = ? AND tv.tu_ngay <= ? AND (tv.den_ngay IS NULL OR tv.den_ngay > ?)
                ORDER BY tv.tu_ngay DESC
                """;
        var memberRows = new ArrayList<Membership>();
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(membershipSql)) {
            statement.setLong(1, residentId);
            statement.setDate(2, Date.valueOf(date));
            statement.setDate(3, Date.valueOf(date));
            try (var rows = statement.executeQuery()) {
                while (rows.next()) memberRows.add(new Membership(rows.getLong("ho_khau_id"), rows.getString("ma_ho"),
                        rows.getString("vai_tro"), rows.getString("quan_he"), rows.getDate("tu_ngay").toLocalDate(),
                        rows.getDate("den_ngay") == null ? null : rows.getDate("den_ngay").toLocalDate()));
            }
        }
        String staySql = """
                SELECT id, ho_khau_id, loai, tu_ngay, den_ngay, ly_do FROM tam_tru_tam_vang
                WHERE nhan_khau_id = ? AND tu_ngay <= ? AND (den_ngay IS NULL OR den_ngay > ?)
                ORDER BY tu_ngay DESC
                """;
        var stayRows = new ArrayList<StayRecord>();
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(staySql)) {
            statement.setLong(1, residentId);
            statement.setDate(2, Date.valueOf(date));
            statement.setDate(3, Date.valueOf(date));
            try (var rows = statement.executeQuery()) {
                while (rows.next()) stayRows.add(new StayRecord(rows.getLong("id"), rows.getLong("ho_khau_id"),
                        rows.getString("loai"), rows.getDate("tu_ngay").toLocalDate(),
                        rows.getDate("den_ngay") == null ? null : rows.getDate("den_ngay").toLocalDate(), rows.getString("ly_do")));
            }
        }
        return new HistorySnapshot(date, List.copyOf(memberRows), List.copyOf(stayRows));
    }

    public void addStay(long residentId, Long householdId, String type, LocalDate start, LocalDate end,
                        String reason, long actorId) throws SQLException {
        if (start == null || (end != null && !end.isAfter(start))) {
            throw new IllegalArgumentException("Ngày kết thúc phải sau ngày bắt đầu.");
        }
        if (!type.equals("TAM_TRU") && !type.equals("TAM_VANG")) throw new IllegalArgumentException("Loại hồ sơ không hợp lệ.");
        String cleanReason = required(reason, "Lý do");
        if (cleanReason.length() > 255) throw new IllegalArgumentException("Lý do tối đa 255 ký tự.");
        String sql = """
                INSERT INTO tam_tru_tam_vang (nhan_khau_id, ho_khau_id, loai, tu_ngay, den_ngay, ly_do, ghi_boi_id, ghi_luc)
                VALUES (?, ?, ?, ?, ?, ?, ?, UTC_TIMESTAMP(3))
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, residentId);
            if (householdId == null) statement.setNull(2, java.sql.Types.BIGINT); else statement.setLong(2, householdId);
            statement.setString(3, type);
            statement.setDate(4, Date.valueOf(start));
            if (end == null) statement.setNull(5, java.sql.Types.DATE); else statement.setDate(5, Date.valueOf(end));
            statement.setString(6, cleanReason);
            statement.setLong(7, actorId);
            statement.executeUpdate();
        }
    }

    public void addChange(long residentId, Long householdId, String type, LocalDate effective, String reason, long actorId)
            throws SQLException {
        if (effective == null) throw new IllegalArgumentException("Ngày hiệu lực là bắt buộc.");
        if (!List.of("CHUYEN_DEN", "CHUYEN_DI", "CHUYEN_CAN", "THEM_THANH_VIEN", "ROI_HO", "DOI_CHU_HO").contains(type))
            throw new IllegalArgumentException("Loại biến động không hợp lệ.");
        String sql = """
                INSERT INTO bien_dong_nhan_khau (ho_khau_id, nhan_khau_id, loai, ngay_hieu_luc, ly_do, ghi_boi_id, ghi_luc)
                VALUES (?, ?, ?, ?, ?, ?, UTC_TIMESTAMP(3))
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            if (householdId == null) statement.setNull(1, java.sql.Types.BIGINT); else statement.setLong(1, householdId);
            statement.setLong(2, residentId);
            statement.setString(3, type);
            statement.setDate(4, Date.valueOf(effective));
            statement.setString(5, blankToNull(reason));
            statement.setLong(6, actorId);
            statement.executeUpdate();
        }
    }

    private static Resident readResident(java.sql.ResultSet rows) throws SQLException {
        return new Resident(rows.getLong("id"), rows.getString("ho_ten"), rows.getString("so_dinh_danh"),
                rows.getDate("ngay_sinh") == null ? null : rows.getDate("ngay_sinh").toLocalDate(),
                rows.getString("dien_thoai"), rows.getString("ghi_chu"));
    }

    private static String required(String value, String label) {
        String result = clean(value);
        if (result.isEmpty()) throw new IllegalArgumentException(label + " là bắt buộc.");
        return result;
    }

    private static String clean(String value) { return value == null ? "" : value.strip(); }
    private static String blankToNull(String value) { String result = clean(value); return result.isEmpty() ? null : result; }

    public record Resident(long id, String name, String identityNumber, LocalDate birthDate, String phone, String note) { }
    public record ResidentCandidate(Resident resident, String label, boolean eligibleForHousehold) { }
    public record HistorySnapshot(LocalDate date, List<Membership> memberships, List<StayRecord> stays) { }
    public record StayRecord(long id, long householdId, String type, LocalDate start, LocalDate end, String reason) { }
    public record ChangeRecord(long id, long householdId, String type, LocalDate effectiveDate, String reason, String actor) { }
    public record Household(long id, String code) { }
    public record Membership(long householdId, String householdCode, String role, String relationship,
                             LocalDate start, LocalDate end) { }
}
