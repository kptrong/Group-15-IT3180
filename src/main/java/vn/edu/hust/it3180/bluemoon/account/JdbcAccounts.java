package vn.edu.hust.it3180.bluemoon.account;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.sql.DataSource;
import vn.edu.hust.it3180.bluemoon.account.AccountService.RequestGroup;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity.Role;

final class JdbcAccounts {
    private final DataSource dataSource;

    JdbcAccounts(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    Optional<StoredAccount> find(String username) throws SQLException {
        String sql = """
                SELECT id, ten_dang_nhap, ho_ten, quyen, trang_thai, mat_khau_bam
                FROM tai_khoan WHERE ten_dang_nhap = ?
                """;
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            try (var result = statement.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }
                var identity = new AccountIdentity(result.getLong("id"), result.getString("ten_dang_nhap"),
                        result.getString("ho_ten"), AccountIdentity.Role.valueOf(result.getString("quyen")));
                return Optional.of(new StoredAccount(identity, Status.valueOf(result.getString("trang_thai")),
                        result.getString("mat_khau_bam")));
            }
        }
    }

    Optional<AccountService.Profile> profile(long accountId) throws SQLException {
        String sql = """
                SELECT ten_dang_nhap, ho_ten, email, dien_thoai
                FROM tai_khoan WHERE id = ? AND trang_thai = 'HOAT_DONG'
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, accountId);
            try (var result = statement.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }
                return Optional.of(new AccountService.Profile(result.getString("ten_dang_nhap"),
                        result.getString("ho_ten"), result.getString("email"), result.getString("dien_thoai")));
            }
        }
    }

    boolean updateProfile(long accountId, String name, String email, String phone) throws SQLException {
        String sql = """
                UPDATE tai_khoan SET ho_ten = ?, email = ?, dien_thoai = ?
                WHERE id = ? AND trang_thai = 'HOAT_DONG'
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);
            statement.setString(2, email);
            statement.setString(3, phone);
            statement.setLong(4, accountId);
            return statement.executeUpdate() == 1;
        }
    }

    Optional<String> activePasswordHash(long accountId) throws SQLException {
        String sql = "SELECT mat_khau_bam FROM tai_khoan WHERE id = ? AND trang_thai = 'HOAT_DONG'";
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, accountId);
            try (var result = statement.executeQuery()) {
                return result.next() ? Optional.of(result.getString("mat_khau_bam")) : Optional.empty();
            }
        }
    }

    boolean changePassword(long accountId, String previousHash, String passwordHash) throws SQLException {
        String sql = """
                UPDATE tai_khoan SET mat_khau_bam = ?, doi_mat_khau_luc = UTC_TIMESTAMP(3)
                WHERE id = ? AND trang_thai = 'HOAT_DONG' AND CAST(mat_khau_bam AS BINARY) = CAST(? AS BINARY)
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setString(1, passwordHash);
            statement.setLong(2, accountId);
            statement.setString(3, previousHash);
            return statement.executeUpdate() == 1;
        }
    }

    boolean createFirstAdmin(String username, String displayName, String passwordHash) throws SQLException {
        String sql = """
                INSERT INTO tai_khoan (ten_dang_nhap, ho_ten, mat_khau_bam, quyen, trang_thai,
                                       tao_luc, doi_mat_khau_luc)
                SELECT ?, ?, ?, 'CAP_TAI_KHOAN', 'HOAT_DONG', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)
                WHERE NOT EXISTS (SELECT 1 FROM tai_khoan)
                """;
        try (var connection = dataSource.getConnection()) {
            lockBootstrap(connection);
            try (var statement = connection.prepareStatement(sql)) {
                statement.setString(1, username);
                statement.setString(2, displayName);
                statement.setString(3, passwordHash);
                return statement.executeUpdate() == 1;
            } finally {
                try (var statement = connection.createStatement()) {
                    statement.execute("SELECT RELEASE_LOCK(CONCAT('bluemoon:admin:', SHA1(DATABASE())))");
                }
            }
        }
    }

    private static void lockBootstrap(Connection connection) throws SQLException {
        try (var statement = connection.createStatement();
             var result = statement.executeQuery("SELECT GET_LOCK(CONCAT('bluemoon:admin:', SHA1(DATABASE())), 10)")) {
            if (!result.next() || result.getInt(1) != 1) {
                throw new SQLException("Could not acquire BlueMoon first-account lock");
            }
        }
    }

    void requestAccount(String identityNumber, String displayName, String email, String phone, RequestGroup group)
            throws SQLException {
        String insert = """
                INSERT INTO yeu_cau_dang_ky (so_dinh_danh, ho_ten, email, dien_thoai, nhom, trang_thai, gui_luc)
                VALUES (?, ?, ?, ?, ?, 'CHO_DUYET', UTC_TIMESTAMP(3))
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(insert)) {
            statement.setString(1, identityNumber);
            statement.setString(2, displayName);
            statement.setString(3, email);
            statement.setString(4, phone);
            statement.setString(5, group.name());
            statement.executeUpdate();
        }
    }

    List<AccountService.PendingRequest> pendingRequests(long reviewerId) throws SQLException {
        String sql = """
                SELECT id, so_dinh_danh, ho_ten, email, dien_thoai, nhom
                FROM yeu_cau_dang_ky WHERE trang_thai = 'CHO_DUYET'
                    AND ((? AND (nhom IS NULL OR nhom IN ('NHAN_VIEN','BAN_QUAN_LY')))
                         OR (? AND nhom IN ('CU_DAN','KY_THUAT_VIEN'))) ORDER BY gui_luc, id
                """;
        try (var connection = dataSource.getConnection()) {
            var group = reviewerRole(connection, reviewerId);
            try (var statement = connection.prepareStatement(sql)) {
                statement.setBoolean(1, group == Role.CAP_TAI_KHOAN);
                statement.setBoolean(2, group == Role.NGHIEP_VU);
                try (var result = statement.executeQuery()) {
                    List<AccountService.PendingRequest> requests = new ArrayList<>();
                    while (result.next()) requests.add(readRequest(result));
                    return requests;
                }
            }
        }
    }

    List<AccountService.ResidentCandidate> residentCandidates(long reviewerId, String query, LocalDate asOf)
            throws SQLException {
        try (var connection = dataSource.getConnection()) {
            requireRole(connection, reviewerId, Role.NGHIEP_VU);
            if (query == null) return List.of();
            String sql = """
                    SELECT n.id, n.ho_ten, MIN(h.ma_ho) AS ma_ho, MIN(v.id) AS membership_id
                    FROM nhan_khau n
                    JOIN thanh_vien_ho v ON v.nhan_khau_id = n.id
                    JOIN ho_khau h ON h.id = v.ho_khau_id
                    WHERE v.tu_ngay <= ? AND (v.den_ngay IS NULL OR v.den_ngay > ?)
                      AND n.so_dinh_danh = ?
                      AND NOT EXISTS (SELECT 1 FROM tai_khoan a WHERE a.nhan_khau_id = n.id)
                    GROUP BY n.id, n.ho_ten
                    HAVING COUNT(*) = 1 AND MAX(v.vai_tro = 'CHU_HO') = 1
                    ORDER BY n.ho_ten, n.id LIMIT 30
                    """;
            try (var statement = connection.prepareStatement(sql)) {
                statement.setObject(1, asOf);
                statement.setObject(2, asOf);
                statement.setString(3, query);
                try (var result = statement.executeQuery()) {
                    var candidates = new ArrayList<AccountService.ResidentCandidate>();
                    while (result.next()) {
                        candidates.add(new AccountService.ResidentCandidate(
                                result.getLong("id"), result.getString("ho_ten"), result.getString("ma_ho"),
                                result.getLong("membership_id")));
                    }
                    return candidates;
                }
            }
        }
    }

    void approve(long reviewerId, long requestId, String username, String activationHash, Long membershipId, LocalDate asOf, String issuedRole)
            throws SQLException {
        review(reviewerId, requestId, "DA_DUYET", null, username, activationHash, membershipId, asOf, issuedRole);
    }

    void reject(long reviewerId, long requestId, String reason) throws SQLException {
        review(reviewerId, requestId, "TU_CHOI", reason, null, null, null, null, null);
    }

    boolean activate(long accountId, String previousHash, String passwordHash) throws SQLException {
        String sql = """
                UPDATE tai_khoan
                SET mat_khau_bam = ?, trang_thai = 'HOAT_DONG', doi_mat_khau_luc = UTC_TIMESTAMP(3)
                WHERE id = ? AND trang_thai = 'CHO_KICH_HOAT'
                    AND CAST(mat_khau_bam AS BINARY) = CAST(? AS BINARY)
                    AND tao_luc >= UTC_TIMESTAMP(3) - INTERVAL 24 HOUR
                """;
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement(sql)) {
            statement.setString(1, passwordHash);
            statement.setLong(2, accountId);
            statement.setString(3, previousHash);
            return statement.executeUpdate() == 1;
        }
    }

    private void review(long reviewerId, long requestId, String state, String reason, String username, String activationHash,
                        Long membershipId, LocalDate asOf, String issuedRole) throws SQLException {
        String select = """
                SELECT id, so_dinh_danh, ho_ten, email, dien_thoai, nhom
                FROM yeu_cau_dang_ky WHERE id = ? AND trang_thai = 'CHO_DUYET' FOR UPDATE
                """;
        String update = """
                UPDATE yeu_cau_dang_ky
                SET trang_thai = ?, duyet_boi_id = ?, duyet_luc = UTC_TIMESTAMP(3), ly_do = ?, ten_dang_nhap = COALESCE(?,ten_dang_nhap) WHERE id = ?
                """;
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                var group = reviewerRole(connection, reviewerId);
                AccountService.PendingRequest request;
                try (var statement = connection.prepareStatement(select)) {
                    statement.setLong(1, requestId);
                    try (var result = statement.executeQuery()) {
                        if (!result.next()) {
                            throw new IllegalStateException("Yêu cầu đã được xử lý hoặc không tồn tại.");
                        }
                        request = readRequest(result);
                    }
                }
                Role expected = switch (request.group() == null ? "" : request.group()) {
                    case "BAN_QUAN_LY" -> Role.NGHIEP_VU;
                    case "CU_DAN" -> Role.RESIDENT;
                    case "KY_THUAT_VIEN" -> Role.KY_THUAT_VIEN;
                    default -> null;
                };
                if ((group == Role.CAP_TAI_KHOAN) != (expected == Role.NGHIEP_VU || expected == null)) {
                    throw new SecurityException("Yêu cầu không thuộc nhóm tài khoản được phép duyệt.");
                }
                if (activationHash != null) {
                    if (expected == null || !expected.name().equals(issuedRole)
                            || (expected == Role.RESIDENT) != (membershipId != null)) {
                        throw new SecurityException("Không thể cấp vai trò này.");
                    }
                    if (expected != Role.NGHIEP_VU && request.identityNumber() == null) {
                        throw new IllegalStateException("Đơn cũ thiếu số định danh. Hãy từ chối để người đăng ký gửi lại.");
                    }
                    if (accountExists(connection, username)) throw new IllegalStateException("Tên đăng nhập đã được sử dụng.");
                    Long residentId = membershipId == null ? null
                            : requireAssignableResident(connection, membershipId, asOf, request.identityNumber());
                    createIssuedAccount(connection, request, username, activationHash, residentId, issuedRole);
                }
                try (var statement = connection.prepareStatement(update)) {
                    statement.setString(1, state);
                    statement.setLong(2, reviewerId);
                    statement.setString(3, reason);
                    statement.setString(4, username);
                    statement.setLong(5, requestId);
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException failure) {
                connection.rollback();
                if (failure.getErrorCode() == 1062) {
                    throw new IllegalStateException("Tên đăng nhập, yêu cầu hoặc nhân khẩu đã được cấp tài khoản.", failure);
                }
                throw failure;
            } catch (RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    private static void createIssuedAccount(Connection connection, AccountService.PendingRequest request, String username,
                                            String activationHash, Long residentId, String issuedRole) throws SQLException {
        String sql = """
                INSERT INTO tai_khoan (yeu_cau_id, ten_dang_nhap, ho_ten, email, dien_thoai, mat_khau_bam,
                                       quyen, trang_thai, tao_luc, nhan_khau_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'CHO_KICH_HOAT', UTC_TIMESTAMP(3), ?)
                """;
        try (var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, request.id());
            statement.setString(2, username);
            statement.setString(3, request.displayName());
            statement.setString(4, request.email());
            statement.setString(5, request.phone());
            statement.setString(6, activationHash);
            statement.setString(7, issuedRole);
            if (residentId == null) statement.setNull(8, Types.BIGINT);
            else statement.setLong(8, residentId);
            statement.executeUpdate();
        }
    }

    private static long requireAssignableResident(Connection connection, long membershipId, LocalDate asOf, String identityNumber)
            throws SQLException {
        long residentId;
        try (var statement = connection.prepareStatement("SELECT nhan_khau_id FROM thanh_vien_ho WHERE id = ?")) {
            statement.setLong(1, membershipId);
            try (var result = statement.executeQuery()) {
                if (!result.next()) throw new IllegalStateException("Không tìm thấy liên kết thành viên đã chọn.");
                residentId = result.getLong(1);
            }
        }
        // Các thao tác đổi thành viên cũng khóa hồ sơ nhân khẩu trước khi ghi.
        try (var statement = connection.prepareStatement("SELECT so_dinh_danh FROM nhan_khau WHERE id = ? FOR UPDATE")) {
            statement.setLong(1, residentId);
            try (var result = statement.executeQuery()) {
                if (!result.next() || !identityNumber.equals(result.getString(1)))
                    throw new IllegalStateException("Số định danh không khớp với chủ hộ.");
            }
        }
        try (var statement = connection.prepareStatement("""
                SELECT id, vai_tro FROM thanh_vien_ho
                WHERE nhan_khau_id = ? AND tu_ngay <= ? AND (den_ngay IS NULL OR den_ngay > ?)
                LIMIT 2 FOR SHARE
                """)) {
            statement.setLong(1, residentId);
            statement.setObject(2, asOf);
            statement.setObject(3, asOf);
            try (var result = statement.executeQuery()) {
                if (!result.next() || result.getLong(1) != membershipId || !"CHU_HO".equals(result.getString(2)) || result.next()) {
                    throw new IllegalStateException("Liên kết hộ đã thay đổi hoặc hết hiệu lực. Chỉ cấp tài khoản cho chủ hộ hiện tại.");
                }
            }
        }
        try (var statement = connection.prepareStatement(
                "SELECT id FROM tai_khoan WHERE nhan_khau_id = ? FOR SHARE")) {
            statement.setLong(1, residentId);
            try (var result = statement.executeQuery()) {
                if (result.next()) throw new IllegalStateException("Nhân khẩu đã được cấp tài khoản cư dân.");
            }
        }
        return residentId;
    }

    private static boolean accountExists(Connection connection, String username) throws SQLException {
        String sql = "SELECT id FROM tai_khoan WHERE ten_dang_nhap = ? FOR SHARE";
        try (var statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            try (var result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private static Role reviewerRole(Connection connection, long reviewerId) throws SQLException {
        String sql = """
                SELECT quyen FROM tai_khoan WHERE id = ? AND quyen IN ('CAP_TAI_KHOAN','NGHIEP_VU')
                    AND trang_thai = 'HOAT_DONG' FOR SHARE
                """;
        try (var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, reviewerId);
            try (var result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SecurityException("Tài khoản không có quyền cấp tài khoản.");
                }
                return Role.valueOf(result.getString(1));
            }
        }
    }

    private static void requireRole(Connection connection, long reviewer, Role expected) throws SQLException {
        if (reviewerRole(connection, reviewer) != expected) throw new SecurityException("Không đúng quyền duyệt.");
    }

    void classify(long admin, long requestId, RequestGroup group) throws SQLException {
        String sql = """
                UPDATE yeu_cau_dang_ky SET nhom = ? WHERE id = ? AND (nhom IS NULL OR nhom = 'NHAN_VIEN') AND trang_thai = 'CHO_DUYET'
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            requireRole(connection, admin, Role.CAP_TAI_KHOAN);
            statement.setString(1, group.name());
            statement.setLong(2, requestId);
            if (statement.executeUpdate() != 1) throw new IllegalStateException("Yêu cầu đã được phân loại hoặc xử lý.");
        }
    }

    List<AccountService.Employee> employees(long admin) throws SQLException {
        String sql = """
                SELECT id, ten_dang_nhap, ho_ten, quyen, trang_thai FROM tai_khoan
                WHERE id <> ? ORDER BY ho_ten, id
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            requireRole(connection, admin, Role.CAP_TAI_KHOAN);
            statement.setLong(1, admin);
            try (var rows = statement.executeQuery()) {
                var staff = new ArrayList<AccountService.Employee>();
                while (rows.next()) {
                    staff.add(new AccountService.Employee(rows.getLong(1), rows.getString(2), rows.getString(3),
                            Role.valueOf(rows.getString(4)), rows.getString(5)));
                }
                return staff;
            }
        }
    }

    void setLocked(long admin, long employeeId, boolean locked) throws SQLException {
        String sql = """
                UPDATE tai_khoan SET trang_thai = ? WHERE id = ?
                    AND id <> ? AND trang_thai = ?
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            requireRole(connection, admin, Role.CAP_TAI_KHOAN);
            statement.setString(1, locked ? "KHOA" : "HOAT_DONG");
            statement.setLong(2, employeeId);
            statement.setLong(3, admin);
            statement.setString(4, locked ? "HOAT_DONG" : "KHOA");
            if (statement.executeUpdate() != 1) throw new IllegalStateException("Không thể đổi trạng thái tài khoản này.");
        }
    }

    private static AccountService.PendingRequest readRequest(ResultSet result) throws SQLException {
        return new AccountService.PendingRequest(result.getLong("id"), result.getString("so_dinh_danh"),
                result.getString("ho_ten"), result.getString("email"), result.getString("dien_thoai"),
                result.getString("nhom"));
    }

    enum Status { CHO_KICH_HOAT, HOAT_DONG, KHOA }

    record StoredAccount(AccountIdentity identity, Status status, String passwordHash) {
    }
}
