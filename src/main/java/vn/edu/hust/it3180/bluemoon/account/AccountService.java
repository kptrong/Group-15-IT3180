package vn.edu.hust.it3180.bluemoon.account;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.sql.DataSource;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

public final class AccountService {
    private static final Pattern USERNAME = Pattern.compile("[a-z0-9][a-z0-9._-]{2,63}");
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcAccounts accounts;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(12);
    private final String unusedHash = passwords.encode(UUID.randomUUID().toString());

    public AccountService(DataSource dataSource) {
        this.accounts = new JdbcAccounts(dataSource);
    }

    public Optional<AccountIdentity> authenticate(String username, String password) throws SQLException {
        String normalized = normalize(username);
        if (!USERNAME.matcher(normalized).matches() || !isValidPasswordInput(password)) {
            return Optional.empty();
        }

        Optional<JdbcAccounts.StoredAccount> stored = accounts.find(normalized);
        String hash = stored.map(JdbcAccounts.StoredAccount::passwordHash).orElse(unusedHash);
        if (!passwords.matches(password, hash)) {
            return Optional.empty();
        }

        return stored.filter(account -> account.status() == JdbcAccounts.Status.HOAT_DONG)
                .map(JdbcAccounts.StoredAccount::identity);
    }

    public Profile profile(AccountIdentity account) throws SQLException {
        return accounts.profile(account.id()).orElseThrow(AccountService::inactiveAccount);
    }

    public void updateProfile(AccountIdentity account, String displayName, String email, String phone)
            throws SQLException {
        String name = clean(displayName, 120);
        String contactEmail = clean(email, 254);
        String contactPhone = clean(phone, 20);
        if (name == null) {
            throw new IllegalArgumentException("Nhập họ tên.");
        }
        if (contactEmail != null && !EMAIL.matcher(contactEmail).matches()) {
            throw new IllegalArgumentException("Nhập email hợp lệ.");
        }
        if (!accounts.updateProfile(account.id(), name, contactEmail, contactPhone)) {
            // An update can report zero affected rows if the profile already has these values.
            profile(account);
        }
    }

    public void changePassword(AccountIdentity account, String currentPassword, String newPassword,
                               String confirmation) throws SQLException {
        if (!Objects.equals(newPassword, confirmation)) {
            throw new IllegalArgumentException("Mật khẩu mới và xác nhận chưa khớp.");
        }
        String previousHash = accounts.activePasswordHash(account.id()).orElseThrow(AccountService::inactiveAccount);
        if (!isValidPasswordInput(currentPassword) || !passwords.matches(currentPassword, previousHash)) {
            throw new IllegalArgumentException("Mật khẩu hiện tại không đúng.");
        }
        if (!accounts.changePassword(account.id(), previousHash, hashNewPassword(newPassword))) {
            throw new IllegalArgumentException("Tài khoản vừa thay đổi. Hãy thử lại.");
        }
    }

    private static SecurityException inactiveAccount() {
        return new SecurityException("Tài khoản không còn hoạt động.");
    }

    public boolean bootstrapFromEnvironment() throws SQLException {
        String username = System.getenv("BLUEMOON_ADMIN_USER");
        String password = System.getenv("BLUEMOON_ADMIN_PASSWORD");
        if (username == null && password == null) {
            return false;
        }
        if (username == null || password == null) {
            throw new IllegalStateException("Provide both BLUEMOON_ADMIN_USER and BLUEMOON_ADMIN_PASSWORD");
        }

        String displayName = System.getenv().getOrDefault("BLUEMOON_ADMIN_NAME", "Quản trị BlueMoon").strip();
        if (displayName.isEmpty() || displayName.length() > 120) {
            throw new IllegalArgumentException("BLUEMOON_ADMIN_NAME phải có từ 1 đến 120 ký tự.");
        }

        return accounts.createFirstAdmin(requireUsername(username), displayName, hashNewPassword(password));
    }

    public enum RequestGroup { BAN_QUAN_LY, CU_DAN, KY_THUAT_VIEN }

    public record Employee(long id, String username, String name, AccountIdentity.Role role, String status) {}

    public List<Employee> employees(AccountIdentity admin) throws SQLException {
        return accounts.employees(admin.id());
    }

    public void setLocked(AccountIdentity admin, long employeeId, boolean locked) throws SQLException {
        accounts.setLocked(admin.id(), employeeId, locked);
    }

    public void classify(AccountIdentity admin, long requestId, RequestGroup group) throws SQLException {
        accounts.classify(admin.id(), requestId, group);
    }

    public void requestAccount(String identityNumber, String displayName, String email, String phone, RequestGroup group) throws SQLException {
        String name = clean(displayName, 120);
        String contactEmail = clean(email, 254);
        String contactPhone = clean(phone, 20);
        if (name == null || (contactEmail == null && contactPhone == null)) {
            throw new IllegalArgumentException("Nhập họ tên và ít nhất một thông tin liên hệ.");
        }
        String number = identityNumber == null ? "" : identityNumber.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        if ((group != RequestGroup.BAN_QUAN_LY || !number.isEmpty()) && !number.matches("[A-Z0-9-]{6,20}")) {
            throw new IllegalArgumentException("Số định danh phải có 6–20 ký tự gồm chữ, số hoặc dấu gạch nối.");
        }
        accounts.requestAccount(number.isEmpty() ? null : number, name, contactEmail, contactPhone, group);
    }

    public List<PendingRequest> pendingRequests(AccountIdentity reviewer) throws SQLException {
        return accounts.pendingRequests(reviewer.id());
    }

    public String approve(AccountIdentity reviewer, long requestId, String username) throws SQLException {
        return approve(reviewer, requestId, username, null, null, AccountIdentity.Role.NGHIEP_VU);
    }

    public String approveTechnician(AccountIdentity reviewer, long requestId, String username) throws SQLException {
        return approve(reviewer, requestId, username, null, null, AccountIdentity.Role.KY_THUAT_VIEN);
    }

    public String approveResident(AccountIdentity reviewer, long requestId, String username, long membershipId, LocalDate asOf)
            throws SQLException {
        return approve(reviewer, requestId, username, membershipId, Objects.requireNonNull(asOf), AccountIdentity.Role.RESIDENT);
    }

    public List<ResidentCandidate> residentCandidates(AccountIdentity reviewer, String query, LocalDate asOf)
            throws SQLException {
        return accounts.residentCandidates(reviewer.id(), clean(query, 120), asOf);
    }

    private String approve(AccountIdentity reviewer, long requestId, String username, Long membershipId, LocalDate asOf, AccountIdentity.Role role)
            throws SQLException {
        String login = requireUsername(username);
        byte[] randomBytes = new byte[24];
        RANDOM.nextBytes(randomBytes);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        accounts.approve(reviewer.id(), requestId, login, passwords.encode(code), membershipId, asOf, role.name());
        return code;
    }

    public void reject(AccountIdentity reviewer, long requestId, String reason) throws SQLException {
        String rejection = clean(reason, 255);
        if (rejection == null) {
            throw new IllegalArgumentException("Nhập lý do từ chối.");
        }
        accounts.reject(reviewer.id(), requestId, rejection);
    }

    public boolean activate(String username, String code, String newPassword) throws SQLException {
        String normalized = requireUsername(username);
        if (!isValidPasswordInput(code)) {
            return false;
        }
        var account = accounts.find(normalized);
        String expected = account.map(JdbcAccounts.StoredAccount::passwordHash).orElse(unusedHash);
        if (!passwords.matches(code, expected) || account.isEmpty()
                || account.get().status() != JdbcAccounts.Status.CHO_KICH_HOAT) {
            return false;
        }
        if (code.equals(newPassword)) {
            throw new IllegalArgumentException("Chọn mật khẩu khác mã kích hoạt.");
        }

        return accounts.activate(account.get().identity().id(), expected, hashNewPassword(newPassword));
    }

    public record PendingRequest(long id, String identityNumber, String displayName, String email, String phone, String group) {
    }

    public record ResidentCandidate(long id, String name, String householdCode, long membershipId) {
    }

    public record Profile(String username, String displayName, String email, String phone) {
    }

    private String hashNewPassword(String password) {
        if (!isValidPasswordInput(password) || password.codePointCount(0, password.length()) < 12) {
            throw new IllegalArgumentException("Mật khẩu phải có ít nhất 12 ký tự và tối đa 72 byte UTF-8.");
        }
        return passwords.encode(password);
    }

    private static boolean isValidPasswordInput(String password) {
        return password != null && !password.isBlank() && password.length() <= 72
                && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    private static String requireUsername(String username) {
        String normalized = normalize(username);
        if (!USERNAME.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Tên đăng nhập phải có 3–64 ký tự, dùng chữ không dấu, số, dấu chấm, gạch dưới hoặc gạch nối và bắt đầu bằng chữ hoặc số.");
        }
        return normalized;
    }

    private static String normalize(String username) {
        return username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
    }

    private static String clean(String input, int maxLength) {
        if (input == null || input.isBlank()) {
            return null;
        }
        String cleaned = input.strip();
        if (cleaned.length() > maxLength) {
            throw new IllegalArgumentException("Thông tin nhập vượt quá độ dài cho phép.");
        }
        return cleaned;
    }
}
