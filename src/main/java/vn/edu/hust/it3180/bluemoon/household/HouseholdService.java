package vn.edu.hust.it3180.bluemoon.household;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.sql.DataSource;

import org.springframework.stereotype.Service;

@Service
public class HouseholdService {
    private final DataSource dataSource;

    public HouseholdService(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    }

    public List<Apartment> apartments() throws SQLException {
        try (var connection = dataSource.getConnection()) {
            return rows(connection, "SELECT id, ma_can, tang, vi_tri FROM can_ho ORDER BY ma_can",
                    HouseholdService::apartment);
        }
    }

    public List<Household> households() throws SQLException {
        try (var connection = dataSource.getConnection()) {
            return rows(connection, "SELECT id, ma_ho, ghi_chu FROM ho_khau ORDER BY ma_ho",
                    HouseholdService::household);
        }
    }

    public List<BillingResidence> billingResidences(LocalDate asOf) throws SQLException {
        requireDate(asOf);
        try (var connection = dataSource.getConnection()) {
            return billingResidences(connection, asOf, null);
        }
    }

    public Optional<HouseholdAtDate> lookupByCode(String householdCode, LocalDate asOf) throws SQLException {
        String normalized = code(householdCode, "Mã hộ");
        requireDate(asOf);
        return readHistory(connection -> {
            var matches = rows(connection, "SELECT id FROM ho_khau WHERE ma_ho = ?", row -> row.getLong("id"),
                    normalized);
            if (matches.isEmpty()) {
                return Optional.empty();
            }
            long id = matches.get(0);
            var residence = billingResidences(connection, asOf, id).stream().findFirst().orElse(null);
            return Optional.of(new HouseholdAtDate(id, normalized, asOf, residence));
        });
    }

    private static List<BillingResidence> billingResidences(Connection connection, LocalDate asOf, Long householdId)
            throws SQLException {
        return rows(connection, """
                    SELECT h.id AS household_id, h.ma_ho, c.id AS apartment_id, c.ma_can,
                           o.id AS occupancy_id, o.tu_ngay, o.den_ngay, a.dien_tich_m2,
                           (SELECT COUNT(*) FROM thanh_vien_ho tv
                            WHERE tv.ho_khau_id = h.id AND tv.tu_ngay <= m.ngay
                              AND (tv.den_ngay IS NULL OR tv.den_ngay > m.ngay)) AS member_count
                    FROM (SELECT CAST(? AS DATE) AS ngay) m
                    JOIN khoang_o o ON o.tu_ngay <= m.ngay AND (o.den_ngay IS NULL OR o.den_ngay > m.ngay)
                    JOIN ho_khau h ON h.id = o.ho_khau_id
                    JOIN can_ho c ON c.id = o.can_ho_id
                    LEFT JOIN dien_tich_can_ho a ON a.can_ho_id = c.id AND a.tu_ngay <= m.ngay
                        AND (a.den_ngay IS NULL OR a.den_ngay > m.ngay)
                    WHERE h.id = COALESCE(?, h.id)
                    ORDER BY h.ma_ho
                    """, row -> new BillingResidence(row.getLong("household_id"), row.getString("ma_ho"),
                    row.getLong("apartment_id"), row.getString("ma_can"), row.getLong("occupancy_id"),
                    date(row, "tu_ngay"), date(row, "den_ngay"), row.getBigDecimal("dien_tich_m2"),
                    row.getLong("member_count")), asOf, householdId);
    }

    public HouseholdDetail householdDetail(long id, LocalDate asOf) throws SQLException {
        return readHistory(connection -> {
            var household = first(rows(connection, "SELECT id, ma_ho, ghi_chu FROM ho_khau WHERE id = ?",
                    HouseholdService::household, id), "Không tìm thấy hộ khẩu.");
            var occupancy = occupancyHistory(connection, "o.ho_khau_id", id);
            var members = rows(connection, """
                    SELECT tv.id, nk.id AS resident_id, nk.ho_ten, tv.vai_tro, tv.quan_he, tv.tu_ngay, tv.den_ngay
                    FROM thanh_vien_ho tv JOIN nhan_khau nk ON nk.id = tv.nhan_khau_id
                    WHERE tv.ho_khau_id = ? ORDER BY tv.tu_ngay DESC, tv.id DESC
                    """, row -> new Member(row.getLong("id"), row.getLong("resident_id"), row.getString("ho_ten"),
                    row.getString("vai_tro").equals("CHU_HO"), row.getString("quan_he"),
                    date(row, "tu_ngay"), date(row, "den_ngay")), id);
            var residence = billingResidences(connection, asOf, id).stream().findFirst().orElse(null);
            return new HouseholdDetail(household, occupancy, members, residence);
        });
    }

    public ApartmentDetail apartmentDetail(long id) throws SQLException {
        return readHistory(connection -> {
            var apartment = first(rows(connection, "SELECT id, ma_can, tang, vi_tri FROM can_ho WHERE id = ?",
                    HouseholdService::apartment, id), "Không tìm thấy căn hộ.");
            var areas = rows(connection, """
                    SELECT dien_tich_m2, tu_ngay, den_ngay FROM dien_tich_can_ho
                    WHERE can_ho_id = ? ORDER BY tu_ngay DESC
                    """, row -> new Area(row.getBigDecimal("dien_tich_m2"), date(row, "tu_ngay"),
                    date(row, "den_ngay")), id);
            return new ApartmentDetail(apartment, areas, occupancyHistory(connection, "o.can_ho_id", id));
        });
    }

    private static List<Occupancy> occupancyHistory(Connection connection, String column, long id)
            throws SQLException {
        return rows(connection, """
                SELECT o.id, o.can_ho_id, o.ho_khau_id, c.ma_can, h.ma_ho, o.tu_ngay, o.den_ngay
                FROM khoang_o o JOIN can_ho c ON c.id = o.can_ho_id JOIN ho_khau h ON h.id = o.ho_khau_id
                WHERE %s = ? ORDER BY o.tu_ngay DESC
                """.formatted(column), row -> new Occupancy(row.getLong("id"), row.getLong("can_ho_id"),
                row.getLong("ho_khau_id"), row.getString("ma_can"), row.getString("ma_ho"),
                date(row, "tu_ngay"), date(row, "den_ngay")), id);
    }

    public long createApartment(String code, Short floor, String location, BigDecimal area, LocalDate start)
            throws SQLException {
        String normalized = code(code, "Mã căn");
        if (floor != null && floor <= 0) {
            throw new IllegalArgumentException("Số tầng phải lớn hơn 0.");
        }
        String address = optional(location, 120, "Vị trí");
        BigDecimal size = area(area);
        requireDate(start);
        return transaction(connection -> {
            long id = insertWithCode(connection, """
                    INSERT INTO can_ho (ma_can, tang, vi_tri) VALUES (?, ?, ?)
                    """, "Mã căn đã tồn tại.", normalized, floor, address);
            insertArea(connection, id, size, start, null);
            return id;
        });
    }

    public long createHousehold(String code, long apartmentId, Long headId, LocalDate start, String note,
                                long actorId) throws SQLException {
        String normalized = code(code, "Mã hộ");
        String details = optional(note, 255, "Ghi chú");
        if (headId == null) {
            throw new IllegalArgumentException("Hãy chọn chủ hộ từ danh sách nhân khẩu.");
        }
        requireDate(start);
        return transaction(connection -> {
            long id = insertWithCode(connection, """
                    INSERT INTO ho_khau (ma_ho, ghi_chu, tao_luc) VALUES (?, ?, UTC_TIMESTAMP(3))
                    """, "Mã hộ đã tồn tại.", normalized, details);
            lockApartment(connection, apartmentId);
            requireFreeApartment(connection, apartmentId, start);
            lockResident(connection, headId);
            requireFreeResident(connection, headId, start);
            insertMember(connection, id, headId, true, null, start);
            insertOccupancy(connection, id, apartmentId, start);
            log(connection, id, headId, "CHUYEN_DEN", start, actorId);
            return id;
        });
    }

    public void renameApartment(long apartmentId, String newCode) throws SQLException {
        String normalized = code(newCode, "Mã căn");
        transaction(connection -> {
            lockApartment(connection, apartmentId);
            updateCode(connection, "UPDATE can_ho SET ma_can = ? WHERE id = ?",
                    "Mã căn đã tồn tại.", normalized, apartmentId);
            return null;
        });
    }

    /** Deletes an unused apartment along with its area history after verifying no occupancy exists. */
    public void deleteApartment(long apartmentId) throws SQLException {
        transaction(connection -> {
            lockApartment(connection, apartmentId);
            if (exists(connection, "SELECT id FROM khoang_o WHERE can_ho_id = ? LIMIT 1", apartmentId)) {
                throw new IllegalArgumentException("Không thể xóa căn hộ đã có lịch sử cư trú.");
            }
            update(connection, "DELETE FROM dien_tich_can_ho WHERE can_ho_id = ?", apartmentId);
            update(connection, "DELETE FROM can_ho WHERE id = ?", apartmentId);
            return null;
        });
    }

    public void renameHousehold(long householdId, String newCode) throws SQLException {
        String normalized = code(newCode, "Mã hộ");
        transaction(connection -> {
            lockHousehold(connection, householdId);
            updateCode(connection, "UPDATE ho_khau SET ma_ho = ? WHERE id = ?",
                    "Mã hộ đã tồn tại.", normalized, householdId);
            return null;
        });
    }

    public void changeArea(long apartmentId, BigDecimal area, LocalDate start) throws SQLException {
        BigDecimal size = area(area);
        requireDate(start);
        transaction(connection -> {
            lockApartment(connection, apartmentId);
            var periods = rows(connection, """
                    SELECT id, tu_ngay, den_ngay FROM dien_tich_can_ho
                    WHERE can_ho_id = ? ORDER BY tu_ngay DESC LIMIT 1
                    """, HouseholdService::period, apartmentId);
            if (!periods.isEmpty()) {
                var latest = periods.get(0);
                if (start.isBefore(latest.start())) {
                    LocalDate firstStart = rows(connection, """
                            SELECT tu_ngay FROM dien_tich_can_ho
                            WHERE can_ho_id = ? ORDER BY tu_ngay LIMIT 1
                            """, row -> row.getObject(1, LocalDate.class), apartmentId).get(0);
                    if (!start.isBefore(firstStart)) {
                        throw new IllegalArgumentException("Mốc bổ sung phải trước ngày áp dụng đầu tiên đã ghi.");
                    }
                    insertArea(connection, apartmentId, size, start, firstStart);
                    return null;
                }
                requireAfter(start, latest.start());
                if (latest.end() == null) {
                    update(connection, "UPDATE dien_tich_can_ho SET den_ngay = ? WHERE id = ?", start, latest.id());
                } else if (start.isBefore(latest.end())) {
                    throw new IllegalArgumentException("Ngày áp dụng trùng với khoảng diện tích đã ghi.");
                }
            }
            insertArea(connection, apartmentId, size, start, null);
            return null;
        });
    }

    public void move(long householdId, Long destination, LocalDate date, long actorId) throws SQLException {
        requireDate(date);
        transaction(connection -> {
            lockHousehold(connection, householdId);
            // Every occupancy writer locks the household and then the affected apartments by ascending ID.
            var history = rows(connection, """
                    SELECT id, can_ho_id, tu_ngay, den_ngay FROM khoang_o
                    WHERE ho_khau_id = ? ORDER BY tu_ngay DESC LIMIT 1
                    """, row -> new LatestOccupancy(row.getLong("can_ho_id"), period(row)), householdId);
            var latest = history.isEmpty() ? null : history.get(0);
            var active = latest != null && latest.period().end() == null ? latest : null;
            if (destination == null && active == null) {
                throw new IllegalArgumentException("Hộ không có khoảng ở đang mở để kết thúc.");
            }
            if (active != null) {
                requireAfter(date, active.period().start());
                if (destination != null && destination == active.apartmentId()) {
                    throw new IllegalArgumentException("Hộ đã ở căn được chọn.");
                }
            } else if (latest != null && date.isBefore(latest.period().end())) {
                throw new IllegalArgumentException("Ngày chuyển đến trùng với khoảng ở đã ghi.");
            }
            if (active != null && destination != null) {
                lockApartment(connection, Math.min(active.apartmentId(), destination));
                lockApartment(connection, Math.max(active.apartmentId(), destination));
            } else {
                lockApartment(connection, active != null ? active.apartmentId() : destination);
            }
            if (destination != null) {
                requireFreeApartment(connection, destination, date);
                requireHeadCoverage(connection, householdId, date);
            }
            if (active != null) {
                update(connection, "UPDATE khoang_o SET den_ngay = ? WHERE id = ?", date, active.period().id());
            }
            if (destination != null) {
                insertOccupancy(connection, householdId, destination, date);
            } else {
                endMembershipsOnDeparture(connection, householdId, date);
            }
            String change = destination == null ? "CHUYEN_DI" : active == null ? "CHUYEN_DEN" : "CHUYEN_CAN";
            log(connection, householdId, null, change, date, actorId);
            return null;
        });
    }

    private static void endMembershipsOnDeparture(Connection connection, long householdId, LocalDate date)
            throws SQLException {
        var memberships = rows(connection, """
                SELECT id, nhan_khau_id, vai_tro, quan_he, tu_ngay, den_ngay FROM thanh_vien_ho
                WHERE ho_khau_id = ? AND (den_ngay IS NULL OR den_ngay > ?)
                ORDER BY nhan_khau_id, id
                """, HouseholdService::membership, householdId, date);
        for (var member : memberships) {
            if (!member.start().isBefore(date)) {
                throw new IllegalArgumentException("Ngày rời hẳn phải sau ngày bắt đầu của các liên kết thành viên còn hiệu lực hoặc đã lên lịch.");
            }
            lockResident(connection, member.residentId());
            closeMember(connection, member.id(), date);
        }
    }

    public void addMember(long householdId, long residentId, String relationship, LocalDate start, long actorId)
            throws SQLException {
        String relation = optional(relationship, 40, "Quan hệ");
        requireDate(start);
        transaction(connection -> {
            lockHousehold(connection, householdId);
            lockResident(connection, residentId);
            requireFreeResident(connection, residentId, start);
            insertMember(connection, householdId, residentId, false, relation, start);
            log(connection, householdId, residentId, "THEM_THANH_VIEN", start, actorId);
            return null;
        });
    }

    public void removeMember(long householdId, long memberId, LocalDate end, long actorId) throws SQLException {
        requireDate(end);
        transaction(connection -> {
            lockHousehold(connection, householdId);
            var member = membership(connection, householdId, memberId);
            lockResident(connection, member.residentId());
            if (member.head() || member.end() != null) {
                throw new IllegalArgumentException("Chỉ có thể kết thúc liên kết thành viên đang mở. Hãy đổi chủ hộ trước nếu cần.");
            }
            requireAfter(end, member.start());
            closeMember(connection, member.id(), end);
            log(connection, householdId, member.residentId(), "ROI_HO", end, actorId);
            return null;
        });
    }

    public void changeHead(long householdId, long memberId, LocalDate start, long actorId) throws SQLException {
        requireDate(start);
        transaction(connection -> {
            lockHousehold(connection, householdId);
            var next = membership(connection, householdId, memberId);
            if (next.head() || next.end() != null || start.isBefore(next.start())) {
                throw new IllegalArgumentException("Chủ hộ mới phải là thành viên có liên kết mở hiệu lực tại ngày đổi.");
            }
            var old = first(rows(connection, """
                    SELECT id, nhan_khau_id, vai_tro, quan_he, tu_ngay, den_ngay FROM thanh_vien_ho
                    WHERE ho_khau_id = ? AND vai_tro = 'CHU_HO' AND den_ngay IS NULL
                    """, HouseholdService::membership, householdId), "Không tìm thấy liên kết chủ hộ đang mở.");
            if (start.isBefore(old.start())) {
                throw new IllegalArgumentException("Ngày đổi không được trước ngày bắt đầu của chủ hộ đang mở.");
            }
            requireHeadCoverage(connection, householdId, start);
            lockResident(connection, Math.min(old.residentId(), next.residentId()));
            lockResident(connection, Math.max(old.residentId(), next.residentId()));
            switchRole(connection, householdId, old, false, start);
            switchRole(connection, householdId, next, true, start);
            log(connection, householdId, next.residentId(), "DOI_CHU_HO", start, actorId);
            return null;
        });
    }

    private static void switchRole(Connection connection, long householdId, Membership member, boolean head,
                                   LocalDate date) throws SQLException {
        if (date.equals(member.start())) {
            update(connection, "UPDATE thanh_vien_ho SET vai_tro = ? WHERE id = ?",
                    head ? "CHU_HO" : "THANH_VIEN", member.id());
        } else {
            closeMember(connection, member.id(), date);
            insertMember(connection, householdId, member.residentId(), head, member.relationship(), date);
        }
    }

    private static void closeMember(Connection connection, long id, LocalDate date) throws SQLException {
        update(connection, "UPDATE thanh_vien_ho SET den_ngay = ? WHERE id = ?", date, id);
    }

    private static void requireHeadCoverage(Connection connection, long householdId, LocalDate start)
            throws SQLException {
        var periods = rows(connection, """
                SELECT id, tu_ngay, den_ngay FROM thanh_vien_ho
                WHERE ho_khau_id = ? AND vai_tro = 'CHU_HO' AND (den_ngay IS NULL OR den_ngay > ?)
                ORDER BY tu_ngay
                """, HouseholdService::period, householdId, start);
        LocalDate next = start;
        for (var period : periods) {
            if (next == null || (next.equals(start) ? period.start().isAfter(next) : !period.start().equals(next))) {
                throw new IllegalArgumentException("Khoảng cư trú phải có đúng một chủ hộ ở mỗi ngày hiệu lực.");
            }
            next = period.end();
        }
        if (next != null) {
            throw new IllegalArgumentException("Khoảng cư trú phải có đúng một chủ hộ ở mỗi ngày hiệu lực.");
        }
    }

    private static void requireFreeApartment(Connection connection, long id, LocalDate start) throws SQLException {
        if (exists(connection, """
                SELECT id FROM khoang_o WHERE can_ho_id = ? AND (den_ngay IS NULL OR den_ngay > ?)
                LIMIT 1
                """, id, start)) {
            throw new IllegalArgumentException("Căn hộ đã có khoảng cư trú trùng với ngày hiệu lực này.");
        }
    }

    private static void requireFreeResident(Connection connection, long id, LocalDate start) throws SQLException {
        if (exists(connection, """
                SELECT id FROM thanh_vien_ho WHERE nhan_khau_id = ? AND (den_ngay IS NULL OR den_ngay > ?)
                LIMIT 1
                """, id, start)) {
            throw new IllegalArgumentException("Nhân khẩu đã có liên kết hộ chồng lấn.");
        }
    }

    private static void lockHousehold(Connection connection, long id) throws SQLException {
        if (!exists(connection, "SELECT id FROM ho_khau WHERE id = ? FOR UPDATE", id)) {
            throw new IllegalArgumentException("Không tìm thấy hộ khẩu.");
        }
    }

    private static void lockApartment(Connection connection, long id) throws SQLException {
        if (!exists(connection, "SELECT id FROM can_ho WHERE id = ? FOR UPDATE", id)) {
            throw new IllegalArgumentException("Không tìm thấy căn hộ đã chọn.");
        }
    }

    private static void lockResident(Connection connection, long id) throws SQLException {
        if (!exists(connection, "SELECT id FROM nhan_khau WHERE id = ? FOR UPDATE", id)) {
            throw new IllegalArgumentException("Không tìm thấy nhân khẩu đã chọn.");
        }
    }

    private static Membership membership(Connection connection, long householdId, long id) throws SQLException {
        return first(rows(connection, """
                SELECT id, nhan_khau_id, vai_tro, quan_he, tu_ngay, den_ngay
                FROM thanh_vien_ho WHERE ho_khau_id = ? AND id = ?
                """, HouseholdService::membership, householdId, id), "Không tìm thấy liên kết thành viên của hộ.");
    }

    private static Membership membership(ResultSet row) throws SQLException {
        return new Membership(row.getLong("id"), row.getLong("nhan_khau_id"), row.getString("vai_tro").equals("CHU_HO"),
                row.getString("quan_he"), date(row, "tu_ngay"), date(row, "den_ngay"));
    }

    private static Household household(ResultSet row) throws SQLException {
        return new Household(row.getLong("id"), row.getString("ma_ho"), row.getString("ghi_chu"));
    }

    private static Apartment apartment(ResultSet row) throws SQLException {
        return new Apartment(row.getLong("id"), row.getString("ma_can"), row.getObject("tang", Short.class),
                row.getString("vi_tri"));
    }

    private static Period period(ResultSet row) throws SQLException {
        return new Period(row.getLong("id"), date(row, "tu_ngay"), date(row, "den_ngay"));
    }

    private static LocalDate date(ResultSet row, String column) throws SQLException {
        return row.getObject(column, LocalDate.class);
    }

    private static void insertMember(Connection connection, long householdId, long residentId, boolean head,
                                     String relationship, LocalDate start) throws SQLException {
        update(connection, """
                INSERT INTO thanh_vien_ho (ho_khau_id, nhan_khau_id, vai_tro, quan_he, tu_ngay)
                VALUES (?, ?, ?, ?, ?)
                """, householdId, residentId, head ? "CHU_HO" : "THANH_VIEN", relationship, start);
    }

    private static void insertOccupancy(Connection connection, long householdId, long apartmentId, LocalDate start)
            throws SQLException {
        update(connection, "INSERT INTO khoang_o (ho_khau_id, can_ho_id, tu_ngay) VALUES (?, ?, ?)",
                householdId, apartmentId, start);
    }

    private static void insertArea(Connection connection, long apartmentId, BigDecimal area, LocalDate start,
                                   LocalDate end) throws SQLException {
        update(connection, """
                INSERT INTO dien_tich_can_ho (can_ho_id, dien_tich_m2, tu_ngay, den_ngay) VALUES (?, ?, ?, ?)
                """, apartmentId, area, start, end);
    }

    private static void log(Connection connection, long householdId, Long person, String type, LocalDate date,
                            long actor) throws SQLException {
        update(connection, """
                INSERT INTO bien_dong_nhan_khau (ho_khau_id, nhan_khau_id, loai, ngay_hieu_luc, ghi_boi_id, ghi_luc)
                VALUES (?, ?, ?, ?, ?, UTC_TIMESTAMP(3))
                """, householdId, person, type, date, actor);
    }

    private static long insertWithCode(Connection connection, String sql, String duplicate, Object... values)
            throws SQLException {
        try (var statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(statement, values);
            statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Missing generated ID");
                }
                return keys.getLong(1);
            }
        } catch (SQLException error) {
            if (error.getErrorCode() == 1062) {
                throw new IllegalArgumentException(duplicate, error);
            }
            throw error;
        }
    }

    private static boolean exists(Connection connection, String sql, Object... values) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            bind(statement, values);
            try (var result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private static void updateCode(Connection connection, String sql, String duplicate, String code, long id)
            throws SQLException {
        try {
            update(connection, sql, code, id);
        } catch (SQLException error) {
            if (error.getErrorCode() == 1062) {
                throw new IllegalArgumentException(duplicate, error);
            }
            throw error;
        }
    }

    private static void update(Connection connection, String sql, Object... values) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            bind(statement, values);
            statement.executeUpdate();
        }
    }

    private static <T> List<T> rows(Connection connection, String sql, RowMapper<T> mapper, Object... values)
            throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            bind(statement, values);
            try (var result = statement.executeQuery()) {
                var list = new ArrayList<T>();
                while (result.next()) {
                    list.add(mapper.map(result));
                }
                return list;
            }
        }
    }

    private static void bind(PreparedStatement statement, Object[] values) throws SQLException {
        for (int i = 0; i < values.length; i++) {
            statement.setObject(i + 1, values[i]);
        }
    }

    private static <T> T first(List<T> values, String error) {
        if (values.isEmpty()) {
            throw new IllegalArgumentException(error);
        }
        return values.get(0);
    }

    private <T> T transaction(Work<T> work) throws SQLException {
        try (var connection = dataSource.getConnection()) {
            // Read current periods after taking the parent row locks, even if the transaction read other periods first.
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            connection.setAutoCommit(false);
            try {
                T result = work.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        }
    }

    private <T> T readHistory(Work<T> work) throws SQLException {
        try (var connection = dataSource.getConnection()) {
            connection.setReadOnly(true);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            T result = work.run(connection);
            connection.commit();
            return result;
        }
    }

    private static String code(String value, String label) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty() || normalized.codePointCount(0, normalized.length()) > 32) {
            throw new IllegalArgumentException(label + " phải có từ 1 đến 32 ký tự.");
        }
        return normalized;
    }

    private static String optional(String value, int maxLength, String label) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.codePointCount(0, normalized.length()) > maxLength) {
            throw new IllegalArgumentException(label + " chỉ được tối đa " + maxLength + " ký tự.");
        }
        return normalized.isEmpty() ? null : normalized;
    }

    private static BigDecimal area(BigDecimal value) {
        BigDecimal normalized = value == null ? BigDecimal.ZERO : value.stripTrailingZeros();
        if (normalized.signum() <= 0 || normalized.scale() > 2
                || normalized.compareTo(new BigDecimal("99999999.99")) > 0) {
            throw new IllegalArgumentException("Diện tích phải từ 0,01 đến 99.999.999,99 m², tối đa hai chữ số thập phân.");
        }
        return normalized.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static void requireDate(LocalDate date) {
        if (date == null || date.getYear() < 1000 || date.getYear() > 9999) {
            throw new IllegalArgumentException("Hãy chọn ngày hợp lệ.");
        }
    }

    private static void requireAfter(LocalDate end, LocalDate start) {
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("Ngày mới phải sau ngày bắt đầu của khoảng hiện tại.");
        }
    }

    private static boolean active(LocalDate date, LocalDate start, LocalDate end) {
        return !date.isBefore(start) && (end == null || date.isBefore(end));
    }

    public record Household(long id, String code, String note) { }
    public record HouseholdAtDate(long householdId, String householdCode, LocalDate asOf, BillingResidence residence) { }
    public record Apartment(long id, String code, Short floor, String location) { }
    public record BillingResidence(long householdId, String householdCode, long apartmentId, String apartmentCode,
                                   long occupancyId, LocalDate start, LocalDate end, BigDecimal area, long memberCount) { }
    public record Area(BigDecimal size, LocalDate start, LocalDate end) {
        public boolean activeAt(LocalDate date) { return active(date, start, end); }
    }
    public record Occupancy(long id, long apartmentId, long householdId, String apartmentCode, String householdCode,
                            LocalDate start, LocalDate end) {
        public boolean activeAt(LocalDate date) { return active(date, start, end); }
    }
    public record Member(long id, long residentId, String name, boolean head, String relationship, LocalDate start,
                         LocalDate end) {
        public boolean activeAt(LocalDate date) { return active(date, start, end); }
    }
    public record HouseholdDetail(Household household, List<Occupancy> occupancy, List<Member> members,
                                  BillingResidence residence) { }
    public record ApartmentDetail(Apartment apartment, List<Area> areas, List<Occupancy> occupancy) { }

    private record Period(long id, LocalDate start, LocalDate end) { }
    private record LatestOccupancy(long apartmentId, Period period) { }
    private record Membership(long id, long residentId, boolean head, String relationship, LocalDate start,
                              LocalDate end) { }

    @FunctionalInterface
    private interface RowMapper<T> {
        T map(ResultSet row) throws SQLException;
    }

    @FunctionalInterface
    private interface Work<T> {
        T run(Connection connection) throws SQLException;
    }
}
