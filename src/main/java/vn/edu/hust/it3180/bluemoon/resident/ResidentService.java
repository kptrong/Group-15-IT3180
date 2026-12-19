package vn.edu.hust.it3180.bluemoon.resident;

import java.sql.Connection;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.sql.DataSource;

import org.springframework.stereotype.Service;

@Service
public class ResidentService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final DataSource dataSource;

    public ResidentService(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public List<Resident> search(String query) throws SQLException {
        String normalized = clean(query);
        Long idMatch = parsePositiveId(normalized);
        String likePattern = "%" + escapeLike(normalized) + "%";
        String identityPattern = "%" + escapeLike(normalizeIdentity(query)) + "%";
        String sql = """
                SELECT id, ho_ten, so_dinh_danh, ngay_sinh, dien_thoai, ghi_chu
                FROM nhan_khau
                WHERE (? = ''
                       OR id = ?
                       OR ho_ten LIKE ? ESCAPE '!'
                       OR UPPER(so_dinh_danh) LIKE ? ESCAPE '!'
                       OR dien_thoai LIKE ? ESCAPE '!')
                ORDER BY (id = ?) DESC, id DESC
                LIMIT 200
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setString(1, normalized);
            setOptionalId(statement, 2, idMatch);
            statement.setString(3, likePattern);
            statement.setString(4, identityPattern);
            statement.setString(5, likePattern);
            setOptionalId(statement, 6, idMatch);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<Resident>();
                while (rows.next()) {
                    result.add(readResident(rows));
                }
                return result;
            }
        }
    }

    public List<ResidentCandidate> lookupForHousehold(String query, Long householdId) throws SQLException {
        String normalized = clean(query);
        Long idMatch = parsePositiveId(normalized);
        String likePattern = "%" + escapeLike(normalized) + "%";
        String identityPattern = "%" + escapeLike(normalizeIdentity(query)) + "%";
        LocalDate today = LocalDate.now(BUSINESS_ZONE);

        String sql = """
                SELECT n.id, n.ho_ten, n.so_dinh_danh, n.ngay_sinh, n.dien_thoai, n.ghi_chu,
                       NOT EXISTS (
                           SELECT 1 FROM thanh_vien_ho tv
                           WHERE tv.nhan_khau_id = n.id
                             AND tv.tu_ngay <= ?
                             AND (tv.den_ngay IS NULL OR tv.den_ngay > ?)
                             AND (? IS NULL OR tv.ho_khau_id <> ?)
                       ) AS du_dieu_kien
                FROM nhan_khau n
                WHERE (? = ''
                       OR n.id = ?
                       OR n.ho_ten LIKE ? ESCAPE '!'
                       OR UPPER(n.so_dinh_danh) LIKE ? ESCAPE '!'
                       OR n.dien_thoai LIKE ? ESCAPE '!')
                ORDER BY (n.id = ?) DESC, n.ho_ten, n.id
                LIMIT 100
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setDate(1, Date.valueOf(today));
            statement.setDate(2, Date.valueOf(today));
            setOptionalId(statement, 3, householdId);
            setOptionalId(statement, 4, householdId);
            statement.setString(5, normalized);
            setOptionalId(statement, 6, idMatch);
            statement.setString(7, likePattern);
            statement.setString(8, identityPattern);
            statement.setString(9, likePattern);
            setOptionalId(statement, 10, idMatch);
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
                if (!rows.next()) {
                    throw new IllegalArgumentException("Không tìm thấy nhân khẩu.");
                }
                return readResident(rows);
            }
        }
    }

    public long createWithInitialChange(String name, String identity, LocalDate birthDate,
                                        String phone, String note, long actorId) throws SQLException {
        ValidatedResident validated = validate(null, name, identity, birthDate, phone, note);
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                if (validated.identityNumber() != null
                        && identityExists(connection, validated.identityNumber(), null)) {
                    throw FieldValidationException.singleField(
                            "identityNumber", "Số định danh đã được sử dụng trên một nhân khẩu khác.");
                }
                long id = insertResident(connection, validated);
                insertChange(connection, id, null, "CHUYEN_DEN", LocalDate.now(BUSINESS_ZONE),
                        "Tạo hồ sơ nhân khẩu", actorId);
                connection.commit();
                return id;
            } catch (SQLException failure) {
                connection.rollback();
                if (failure.getErrorCode() == 1062) {
                    throw FieldValidationException.singleField(
                            "identityNumber", "Số định danh đã được sử dụng trên một nhân khẩu khác.");
                }
                throw failure;
            } catch (RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    public long save(Long id, String name, String identity, LocalDate birthDate, String phone, String note)
            throws SQLException {
        ValidatedResident validated = validate(id, name, identity, birthDate, phone, note);
        try (var connection = dataSource.getConnection()) {
            if (validated.identityNumber() != null
                    && identityExists(connection, validated.identityNumber(), id)) {
                throw FieldValidationException.singleField(
                        "identityNumber", "Số định danh đã được sử dụng trên một nhân khẩu khác.");
            }
            if (id == null) {
                return insertResident(connection, validated);
            }
            String sql = """
                    UPDATE nhan_khau
                    SET ho_ten = ?, so_dinh_danh = ?, ngay_sinh = ?, dien_thoai = ?, ghi_chu = ?
                    WHERE id = ?
                    """;
            try (var statement = connection.prepareStatement(sql)) {
                bindResidentColumns(statement, validated);
                statement.setLong(6, id);
                if (statement.executeUpdate() == 0) {
                    throw new IllegalArgumentException("Không tìm thấy nhân khẩu cần cập nhật.");
                }
                return id;
            }
        } catch (SQLException failure) {
            if (failure.getErrorCode() == 1062) {
                throw FieldValidationException.singleField(
                        "identityNumber", "Số định danh đã được sử dụng trên một nhân khẩu khác.");
            }
            throw failure;
        }
    }

    public List<StayRecord> stays(long residentId) throws SQLException {
        String sql = """
                SELECT t.id, t.ho_khau_id, h.ma_ho, t.loai, t.tu_ngay, t.den_ngay, t.ly_do
                FROM tam_tru_tam_vang t
                LEFT JOIN ho_khau h ON h.id = t.ho_khau_id
                WHERE t.nhan_khau_id = ? ORDER BY t.tu_ngay DESC, t.id DESC
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, residentId);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<StayRecord>();
                while (rows.next()) {
                    result.add(readStayRecord(rows));
                }
                return result;
            }
        }
    }

    public List<Household> households() throws SQLException {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("SELECT id, ma_ho FROM ho_khau ORDER BY ma_ho");
             var rows = statement.executeQuery()) {
            var result = new ArrayList<Household>();
            while (rows.next()) {
                result.add(new Household(rows.getLong("id"), rows.getString("ma_ho")));
            }
            return result;
        }
    }

    public void closeStay(long residentId, long stayId, LocalDate endDate) throws SQLException {
        if (endDate == null) {
            throw new IllegalArgumentException("Ngày kết thúc là bắt buộc.");
        }
        String sql = """
                UPDATE tam_tru_tam_vang SET den_ngay = ?
                WHERE id = ? AND nhan_khau_id = ? AND den_ngay IS NULL AND tu_ngay < ?
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setDate(1, Date.valueOf(endDate));
            statement.setLong(2, stayId);
            statement.setLong(3, residentId);
            statement.setDate(4, Date.valueOf(endDate));
            if (statement.executeUpdate() != 1) {
                throw new IllegalArgumentException("Không thể kết thúc hồ sơ ở ngày này.");
            }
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
                while (rows.next()) {
                    result.add(new ChangeRecord(rows.getLong("id"), rows.getLong("ho_khau_id"),
                            rows.getString("loai"), rows.getDate("ngay_hieu_luc").toLocalDate(),
                            rows.getString("ly_do"), rows.getString("nguoi_ghi")));
                }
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
                while (rows.next()) {
                    result.add(new Membership(rows.getLong("ho_khau_id"), rows.getString("ma_ho"),
                            rows.getString("vai_tro"), rows.getString("quan_he"), rows.getDate("tu_ngay").toLocalDate(),
                            rows.getDate("den_ngay") == null ? null : rows.getDate("den_ngay").toLocalDate()));
                }
                return result;
            }
        }
    }

    public HistorySnapshot historyAt(long residentId, LocalDate date) throws SQLException {
        if (date == null) {
            throw new IllegalArgumentException("Chọn ngày cần tra cứu.");
        }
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
                while (rows.next()) {
                    memberRows.add(new Membership(rows.getLong("ho_khau_id"), rows.getString("ma_ho"),
                            rows.getString("vai_tro"), rows.getString("quan_he"), rows.getDate("tu_ngay").toLocalDate(),
                            rows.getDate("den_ngay") == null ? null : rows.getDate("den_ngay").toLocalDate()));
                }
            }
        }
        String staySql = """
                SELECT t.id, t.ho_khau_id, h.ma_ho, t.loai, t.tu_ngay, t.den_ngay, t.ly_do
                FROM tam_tru_tam_vang t
                LEFT JOIN ho_khau h ON h.id = t.ho_khau_id
                WHERE t.nhan_khau_id = ? AND t.tu_ngay <= ? AND (t.den_ngay IS NULL OR t.den_ngay > ?)
                ORDER BY t.tu_ngay DESC
                """;
        var stayRows = new ArrayList<StayRecord>();
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(staySql)) {
            statement.setLong(1, residentId);
            statement.setDate(2, Date.valueOf(date));
            statement.setDate(3, Date.valueOf(date));
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    stayRows.add(readStayRecord(rows));
                }
            }
        }
        String residenceSql = """
                SELECT DISTINCT h.id AS ho_khau_id, h.ma_ho, c.ma_can, ko.tu_ngay, ko.den_ngay
                FROM thanh_vien_ho tv
                JOIN ho_khau h ON h.id = tv.ho_khau_id
                JOIN khoang_o ko ON ko.ho_khau_id = h.id
                JOIN can_ho c ON c.id = ko.can_ho_id
                WHERE tv.nhan_khau_id = ?
                  AND tv.tu_ngay <= ? AND (tv.den_ngay IS NULL OR tv.den_ngay > ?)
                  AND ko.tu_ngay <= ? AND (ko.den_ngay IS NULL OR ko.den_ngay > ?)
                ORDER BY h.ma_ho, c.ma_can
                """;
        var residenceRows = new ArrayList<ResidenceAtDate>();
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(residenceSql)) {
            statement.setLong(1, residentId);
            statement.setDate(2, Date.valueOf(date));
            statement.setDate(3, Date.valueOf(date));
            statement.setDate(4, Date.valueOf(date));
            statement.setDate(5, Date.valueOf(date));
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    residenceRows.add(new ResidenceAtDate(rows.getLong("ho_khau_id"), rows.getString("ma_ho"),
                            rows.getString("ma_can"), rows.getDate("tu_ngay").toLocalDate(),
                            rows.getDate("den_ngay") == null ? null : rows.getDate("den_ngay").toLocalDate()));
                }
            }
        }
        return new HistorySnapshot(date, List.copyOf(memberRows), List.copyOf(stayRows), List.copyOf(residenceRows));
    }

    public ResidentDashboardSummary dashboardSummary(LocalDate date) throws SQLException {
        if (date == null) {
            throw new IllegalArgumentException("Chọn ngày cần tổng hợp.");
        }
        long residentCount = scalar("SELECT COUNT(*) FROM nhan_khau");
        long activeMemberCount = scalar("""
                SELECT COUNT(*) FROM thanh_vien_ho
                WHERE tu_ngay <= ? AND (den_ngay IS NULL OR den_ngay > ?)
                """, date, date);
        long activeHeadCount = scalar("""
                SELECT COUNT(*) FROM thanh_vien_ho
                WHERE vai_tro = 'CHU_HO' AND tu_ngay <= ? AND (den_ngay IS NULL OR den_ngay > ?)
                """, date, date);
        long occupiedResidentCount = scalar("""
                SELECT COUNT(DISTINCT tv.nhan_khau_id)
                FROM thanh_vien_ho tv
                JOIN khoang_o ko ON ko.ho_khau_id = tv.ho_khau_id
                WHERE tv.tu_ngay <= ? AND (tv.den_ngay IS NULL OR tv.den_ngay > ?)
                  AND ko.tu_ngay <= ? AND (ko.den_ngay IS NULL OR ko.den_ngay > ?)
                """, date, date, date, date);
        long temporaryResidenceCount = scalar("""
                SELECT COUNT(*) FROM tam_tru_tam_vang
                WHERE loai = 'TAM_TRU' AND tu_ngay <= ? AND (den_ngay IS NULL OR den_ngay > ?)
                """, date, date);
        long temporaryAbsenceCount = scalar("""
                SELECT COUNT(*) FROM tam_tru_tam_vang
                WHERE loai = 'TAM_VANG' AND tu_ngay <= ? AND (den_ngay IS NULL OR den_ngay > ?)
                """, date, date);
        long residentsWithStayRecord = scalar("""
                SELECT COUNT(DISTINCT nhan_khau_id) FROM tam_tru_tam_vang
                WHERE tu_ngay <= ? AND (den_ngay IS NULL OR den_ngay > ?)
                """, date, date);
        return new ResidentDashboardSummary(date, residentCount, activeMemberCount, activeHeadCount,
                occupiedResidentCount, temporaryResidenceCount, temporaryAbsenceCount, residentsWithStayRecord);
    }

    private long scalar(String sql, LocalDate... dates) throws SQLException {
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < dates.length; i++) {
                statement.setDate(i + 1, Date.valueOf(dates[i]));
            }
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("Không lấy được số liệu tổng hợp cư trú.");
                }
                return rows.getLong(1);
            }
        }
    }

    public void addStay(long residentId, Long householdId, String type, LocalDate start, LocalDate end,
                        String reason, long actorId) throws SQLException {
        String cleanReason = validateStay(type, start, end, reason);
        String sql = """
                INSERT INTO tam_tru_tam_vang (nhan_khau_id, ho_khau_id, loai, tu_ngay, den_ngay, ly_do, ghi_boi_id, ghi_luc)
                VALUES (?, ?, ?, ?, ?, ?, ?, UTC_TIMESTAMP(3))
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, residentId);
            setOptionalId(statement, 2, householdId);
            statement.setString(3, type);
            statement.setDate(4, Date.valueOf(start));
            if (end == null) {
                statement.setNull(5, Types.DATE);
            } else {
                statement.setDate(5, Date.valueOf(end));
            }
            statement.setString(6, cleanReason);
            statement.setLong(7, actorId);
            statement.executeUpdate();
        }
    }

    public void addChange(long residentId, Long householdId, String type, LocalDate effective, String reason, long actorId)
            throws SQLException {
        try (var connection = dataSource.getConnection()) {
            insertChange(connection, residentId, householdId, type, effective, reason, actorId);
        }
    }

    private static void insertChange(Connection connection, long residentId, Long householdId, String type,
                                     LocalDate effective, String reason, long actorId) throws SQLException {
        String cleanReason = validateChange(type, effective, reason);
        String sql = """
                INSERT INTO bien_dong_nhan_khau (ho_khau_id, nhan_khau_id, loai, ngay_hieu_luc, ly_do, ghi_boi_id, ghi_luc)
                VALUES (?, ?, ?, ?, ?, ?, UTC_TIMESTAMP(3))
                """;
        try (var statement = connection.prepareStatement(sql)) {
            setOptionalId(statement, 1, householdId);
            statement.setLong(2, residentId);
            statement.setString(3, type);
            statement.setDate(4, Date.valueOf(effective));
            statement.setString(5, cleanReason);
            statement.setLong(6, actorId);
            statement.executeUpdate();
        }
    }

    static String validateStay(String type, LocalDate start, LocalDate end, String reason) {
        if (start == null || (end != null && !end.isAfter(start))) {
            throw new IllegalArgumentException("Ngày kết thúc phải sau ngày bắt đầu.");
        }
        if (!"TAM_TRU".equals(type) && !"TAM_VANG".equals(type)) {
            throw new IllegalArgumentException("Loại hồ sơ không hợp lệ.");
        }
        String cleanReason = required(reason, "Lý do");
        if (cleanReason.length() > 255) {
            throw new IllegalArgumentException("Lý do tối đa 255 ký tự.");
        }
        return cleanReason;
    }

    static String validateChange(String type, LocalDate effective, String reason) {
        if (effective == null) {
            throw new IllegalArgumentException("Ngày hiệu lực là bắt buộc.");
        }
        if (type == null || !List.of(
                "CHUYEN_DEN", "CHUYEN_DI", "CHUYEN_CAN", "THEM_THANH_VIEN", "ROI_HO", "DOI_CHU_HO").contains(type)) {
            throw new IllegalArgumentException("Loại biến động không hợp lệ.");
        }
        String cleanReason = blankToNull(reason);
        if (cleanReason != null && cleanReason.length() > 255) {
            throw new IllegalArgumentException("Lý do biến động tối đa 255 ký tự.");
        }
        return cleanReason;
    }

    private static long insertResident(Connection connection, ValidatedResident validated) throws SQLException {
        String sql = "INSERT INTO nhan_khau (ho_ten, so_dinh_danh, ngay_sinh, dien_thoai, ghi_chu) VALUES (?, ?, ?, ?, ?)";
        try (var statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindResidentColumns(statement, validated);
            statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Không lấy được ID nhân khẩu vừa tạo.");
                }
                return keys.getLong(1);
            }
        }
    }

    private static void bindResidentColumns(java.sql.PreparedStatement statement, ValidatedResident validated)
            throws SQLException {
        statement.setString(1, validated.name());
        statement.setString(2, validated.identityNumber());
        statement.setDate(3, validated.birthDate() == null ? null : Date.valueOf(validated.birthDate()));
        statement.setString(4, validated.phone());
        statement.setString(5, validated.note());
    }

    private static boolean identityExists(Connection connection, String identityNumber, Long excludeId)
            throws SQLException {
        String sql = excludeId == null
                ? "SELECT 1 FROM nhan_khau WHERE so_dinh_danh = ? LIMIT 1"
                : "SELECT 1 FROM nhan_khau WHERE so_dinh_danh = ? AND id <> ? LIMIT 1";
        try (var statement = connection.prepareStatement(sql)) {
            statement.setString(1, identityNumber);
            if (excludeId != null) {
                statement.setLong(2, excludeId);
            }
            try (var rows = statement.executeQuery()) {
                return rows.next();
            }
        }
    }

    static ValidatedResident validate(Long id, String name, String identity, LocalDate birthDate,
                                      String phone, String note) {
        Map<String, String> errors = new LinkedHashMap<>();

        String normalizedName = clean(name);
        if (normalizedName.isEmpty()) {
            errors.put("name", "Họ và tên là bắt buộc.");
        } else if (normalizedName.length() > 120) {
            errors.put("name", "Họ và tên tối đa 120 ký tự.");
        }

        String normalizedIdentity = normalizeIdentity(identity);
        if (!normalizedIdentity.isEmpty() && !normalizedIdentity.matches("[A-Z0-9-]{6,20}")) {
            errors.put("identityNumber", "Số định danh chỉ gồm chữ, số hoặc dấu gạch nối (6–20 ký tự).");
        }

        if (birthDate != null && birthDate.isAfter(LocalDate.now(BUSINESS_ZONE))) {
            errors.put("birthDate", "Ngày sinh không được lớn hơn ngày hiện tại.");
        }

        String normalizedPhone = blankToNull(phone);
        if (normalizedPhone != null && normalizedPhone.length() > 20) {
            errors.put("phone", "Số điện thoại tối đa 20 ký tự.");
        }

        String normalizedNote = blankToNull(note);
        if (normalizedNote != null && normalizedNote.length() > 255) {
            errors.put("note", "Ghi chú tối đa 255 ký tự.");
        }

        if (!errors.isEmpty()) {
            throw new FieldValidationException(errors);
        }
        return new ValidatedResident(
                normalizedName,
                normalizedIdentity.isEmpty() ? null : normalizedIdentity,
                birthDate,
                normalizedPhone,
                normalizedNote);
    }

    private static StayRecord readStayRecord(java.sql.ResultSet rows) throws SQLException {
        return new StayRecord(
                rows.getLong("id"),
                rows.getLong("ho_khau_id"),
                rows.getString("ma_ho"),
                rows.getString("loai"),
                rows.getDate("tu_ngay").toLocalDate(),
                rows.getDate("den_ngay") == null ? null : rows.getDate("den_ngay").toLocalDate(),
                rows.getString("ly_do"));
    }

    private static Resident readResident(java.sql.ResultSet rows) throws SQLException {
        return new Resident(rows.getLong("id"), rows.getString("ho_ten"), rows.getString("so_dinh_danh"),
                rows.getDate("ngay_sinh") == null ? null : rows.getDate("ngay_sinh").toLocalDate(),
                rows.getString("dien_thoai"), rows.getString("ghi_chu"));
    }

    private static String required(String value, String label) {
        String result = clean(value);
        if (result.isEmpty()) {
            throw new IllegalArgumentException(label + " là bắt buộc.");
        }
        return result;
    }

    private static String clean(String value) {
        return value == null ? "" : value.strip();
    }

    private static String normalizeIdentity(String value) {
        return clean(value).replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        String result = clean(value);
        return result.isEmpty() ? null : result;
    }

    private static void setOptionalId(java.sql.PreparedStatement statement, int index, Long value)
            throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.BIGINT);
        } else {
            statement.setLong(index, value);
        }
    }

    private static Long parsePositiveId(String input) {
        String candidate = input.startsWith("#") ? input.substring(1).strip() : input;
        if (candidate.isEmpty() || candidate.length() > 19) {
            return null;
        }
        for (int i = 0; i < candidate.length(); i++) {
            if (!Character.isDigit(candidate.charAt(i))) {
                return null;
            }
        }
        try {
            long id = Long.parseLong(candidate);
            return id > 0 ? id : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static String escapeLike(String value) {
        return value.replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
    }

    record ValidatedResident(String name, String identityNumber, LocalDate birthDate, String phone, String note) { }

    public static final class FieldValidationException extends IllegalArgumentException {
        private final Map<String, String> fieldErrors;

        public FieldValidationException(Map<String, String> fieldErrors) {
            super(String.join(" ", fieldErrors.values()));
            this.fieldErrors = Collections.unmodifiableMap(new LinkedHashMap<>(fieldErrors));
        }

        public static FieldValidationException singleField(String field, String message) {
            return new FieldValidationException(Map.of(field, message));
        }

        public Map<String, String> fieldErrors() {
            return fieldErrors;
        }
    }

    public record Resident(long id, String name, String identityNumber, LocalDate birthDate, String phone, String note) { }
    public record ResidentCandidate(Resident resident, String label, boolean eligibleForHousehold) { }
    public record HistorySnapshot(LocalDate date, List<Membership> memberships, List<StayRecord> stays,
                                  List<ResidenceAtDate> residences) { }
    public record ResidenceAtDate(long householdId, String householdCode, String apartmentCode,
                                  LocalDate start, LocalDate end) { }
    public record ResidentDashboardSummary(LocalDate asOf, long totalResidentProfiles, long activeHouseholdLinks,
                                          long activeHeads, long residentsInOccupiedHouseholds,
                                          long activeTemporaryResidenceRecords, long activeTemporaryAbsenceRecords,
                                          long residentsWithActiveResidenceRecord) { }
    public record StayRecord(long id, long householdId, String householdCode, String type,
                             LocalDate start, LocalDate end, String reason) {
        public StayRecord(long id, long householdId, String type, LocalDate start, LocalDate end, String reason) {
            this(id, householdId, null, type, start, end, reason);
        }
    }
    public record ChangeRecord(long id, long householdId, String type, LocalDate effectiveDate, String reason, String actor) { }
    public record Household(long id, String code) { }
    public record Membership(long householdId, String householdCode, String role, String relationship,
                             LocalDate start, LocalDate end) { }
}
