package vn.edu.hust.it3180.bluemoon.billing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import javax.sql.DataSource;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

@Service
public class MonthlyCharges {
    private static final String SOURCE_MANUAL = "THU_CONG";
    private static final String SOURCE_SCHEDULED = "LICH";

    private final DataSource source;
    private final ObjectMapper json;

    public MonthlyCharges(DataSource source, ObjectMapper json) {
        this.source = source;
        this.json = json;
    }

    public record Item(String household, String fee, Long id, String status, String detail,
                       BigDecimal amount, LocalDate dueDate, String slipStatus) {
        public Item(String household, String fee, Long id, String status, String detail) {
            this(household, fee, id, status, detail, null, null, null);
        }

        public String slipStatusLabel() {
            if (slipStatus == null) return "";
            return switch (slipStatus) {
                case "CHUA_THU" -> "Chưa thu";
                case "DA_THU" -> "Đã thu";
                case "DA_HUY" -> "Đã hủy";
                default -> slipStatus;
            };
        }
    }
    public record FeeConfig(long id, String code, String method, YearMonth month, LocalDate dueDate,
                            BigDecimal effectiveRate, String error) {
        public boolean ready() {
            return error == null;
        }
    }
    public record Result(long run, List<Item> items) {
        public long count(String status) {
            return items.stream().filter(i -> i.status.equals(status)).count();
        }

        public long needsAttention() {
            return count("THIEU_DU_LIEU") + count("LOI");
        }
    }

    public record RunSummary(long id, String period, LocalDateTime startedAt, String source, String status,
                             long created, long existing, long needsAttention) {}

    public record RunIssues(RunSummary run, List<Item> issues) {}

    private static final String RUN_SUMMARY = """
            SELECT l.id,
                   CASE k.loai_ky WHEN 'NAM' THEN CAST(k.nam AS CHAR)
                     ELSE CONCAT(k.nam, '-', LPAD(k.thang, 2, '0')) END AS period,
                   l.bat_dau_luc, l.nguon, l.trang_thai,
                   (SELECT COUNT(*) FROM ket_qua_sinh_phieu q WHERE q.lan_sinh_id=l.id AND q.ket_qua='TAO_MOI'),
                   (SELECT COUNT(*) FROM ket_qua_sinh_phieu q WHERE q.lan_sinh_id=l.id AND q.ket_qua='DA_CO'),
                   (SELECT COUNT(*) FROM ket_qua_sinh_phieu q WHERE q.lan_sinh_id=l.id
                       AND q.ket_qua IN ('THIEU_DU_LIEU', 'LOI'))
                     + (SELECT COUNT(*) FROM loi_thong_bao_lan_sinh n WHERE n.lan_sinh_id=l.id)
            FROM lan_sinh_phieu l JOIN ky_thu k ON k.id=l.ky_thu_id
            """;

    public List<RunSummary> history(String period) throws SQLException {
        if (!period.isEmpty() && !period.matches("[1-9][0-9]{3}(-(0[1-9]|1[0-2]))?")) {
            throw new IllegalArgumentException("Nhập kỳ dạng YYYY-MM hoặc năm dạng YYYY.");
        }
        try (var connection = source.getConnection()) {
            return new BillingSql(connection).rows(RUN_SUMMARY + """
                    WHERE k.loai_ky IN ('THANG','NAM')
                    HAVING (?='' OR period=?)
                    ORDER BY id DESC
                    """, MonthlyCharges::readRun, period, period);
        }
    }

    public Optional<RunIssues> historyDetails(long id) throws SQLException {
        try (var connection = source.getConnection()) {
            var db = new BillingSql(connection);
            var runs = db.rows(RUN_SUMMARY + " WHERE l.id=?", MonthlyCharges::readRun, id);
            if (runs.isEmpty()) return Optional.empty();
            var issues = db.rows("""
                    SELECT h.ma_ho AS ho, f.ma_loai AS ma_phi, q.ket_qua, q.chi_tiet
                    FROM ket_qua_sinh_phieu q JOIN ho_khau h ON h.id=q.ho_khau_id
                    JOIN loai_khoan_thu f ON f.id=q.loai_khoan_thu_id
                    WHERE q.lan_sinh_id=? AND q.ket_qua IN ('THIEU_DU_LIEU','LOI')
                    UNION ALL
                    SELECT 'Chưa đối chiếu', n.ma_loai, 'THIEU_DU_LIEU', n.chi_tiet
                    FROM loi_thong_bao_lan_sinh n WHERE n.lan_sinh_id=?
                    ORDER BY ho, ma_phi, chi_tiet
                    """, r -> new Item(r.getString(1), r.getString(2), null, r.getString(3), r.getString(4)), id, id);
            return Optional.of(new RunIssues(runs.get(0), issues));
        }
    }

    private static RunSummary readRun(java.sql.ResultSet row) throws SQLException {
        return new RunSummary(row.getLong(1), row.getString(2),
                row.getObject(3, LocalDateTime.class).plusHours(7), row.getString(4), row.getString(5),
                row.getLong(6), row.getLong(7), row.getLong(8));
    }
    private record Fee(long id, String code, String method) {}
    private record MonthlyFee(Fee fee, boolean hasRate) {}
    private record ExistingSlip(long feeId, Item item) {}
    private record Home(long id, String code) {}
    private record Stay(long id, String apartment) {}
    private record Vehicle(long registration, Long priceId, String plate, String type, BigDecimal price,
                           String start, String end, boolean otherHome) {}
    private record Bill(BigDecimal amount, Object basis, Long stay, Long notice, LocalDate due, List<Vehicle> cars) {}

    static String normalizeFeeCode(String feeCode) {
        return feeCode == null ? "" : feeCode.strip().toUpperCase(Locale.ROOT);
    }

    static BigDecimal areaAmount(BigDecimal area, BigDecimal rate) {
        if (area == null && rate == null)
            throw new IllegalArgumentException("Thiếu diện tích căn hộ và đơn giá theo diện tích.");
        if (area == null) throw new IllegalArgumentException("Thiếu diện tích căn hộ.");
        if (rate == null) throw new IllegalArgumentException("Thiếu đơn giá theo diện tích.");
        return area.multiply(rate).setScale(0, RoundingMode.HALF_UP);
    }

    static String missingAreaMessage(String apartment, LocalDate day) {
        return "Thiếu diện tích căn hộ " + apartment + " tại mốc " + day + ".";
    }

    static String missingRateMessage(String feeCode, String method, LocalDate day) {
        String kind = switch (method) {
            case "DIEN_TICH" -> "theo diện tích ";
            case "CO_DINH" -> "cố định ";
            case "THANH_VIEN" -> "theo thành viên ";
            default -> "";
        };
        return "Thiếu đơn giá " + kind + "hiệu lực cho loại phí " + feeCode
                + " tại mốc " + day + ".";
    }

    static BigDecimal fixedAmount(BigDecimal rate) {
        if (rate == null) throw new IllegalArgumentException("Thiếu đơn giá cố định.");
        return rate.setScale(0, RoundingMode.HALF_UP);
    }

    static BigDecimal memberAmount(int activeMembers, BigDecimal rate) {
        if (activeMembers <= 0) throw new IllegalArgumentException("Thiếu thành viên cư trú hiệu lực.");
        if (rate == null) throw new IllegalArgumentException("Thiếu đơn giá theo thành viên.");
        return rate.multiply(BigDecimal.valueOf(activeMembers)).setScale(0, RoundingMode.HALF_UP);
    }

    static boolean isActiveAt(LocalDate start, LocalDate end, LocalDate at) {
        return start != null && at != null && !start.isAfter(at) && (end == null || end.isAfter(at));
    }

    static boolean overlapsMonth(LocalDate start, LocalDate end, YearMonth month) {
        if (start == null || month == null) return false;
        return !start.isAfter(month.atEndOfMonth()) && (end == null || !end.isBefore(month.atDay(1)));
    }

    public List<FeeConfig> inspectMonthlyConfig(YearMonth month, String feeCode) throws SQLException {
        MonthlyPeriods.validate(month);
        String normalized = normalizeFeeCode(feeCode);
        LocalDate day = month.atDay(1), end = month.atEndOfMonth();
        try (var connection = source.getConnection()) {
            var db = new BillingSql(connection);
            var fees = monthlyFees(db, day, normalized);
            var configs = new ArrayList<FeeConfig>(fees.size());
            for (var fee : fees) {
                BigDecimal rate = null;
                String error = null;
                if (fee.method.equals("DIEN_TICH") || fee.method.equals("CO_DINH") || fee.method.equals("THANH_VIEN")) {
                    try {
                        rate = effectiveRate(db, fee.id, day,
                                "Đơn giá hiệu lực của loại phí " + fee.code + " bị chồng lấn tại mốc " + day + ".");
                        if (rate == null) error = missingRateMessage(fee.code, fee.method, day);
                    } catch (IllegalArgumentException overlap) {
                        error = overlap.getMessage();
                    }
                }
                configs.add(new FeeConfig(fee.id, fee.code, fee.method, month, end, rate, error));
            }
            return List.copyOf(configs);
        }
    }

    public Result generate(YearMonth month, String feeCode, long operator) throws SQLException {
        return generateMonthly(month, normalizeFeeCode(feeCode), operator, SOURCE_MANUAL);
    }

    public List<FeeChoice> generationFeeChoices(boolean annual) throws SQLException {
        try (var connection = source.getConnection()) {
            return new BillingSql(connection).rows("""
                    SELECT ma_loai, ten FROM loai_khoan_thu
                    WHERE chu_ky = ? AND cach_tinh <> 'NHAP_TAY'
                    ORDER BY ten, ma_loai
                    """, row -> new FeeChoice(row.getString(1), row.getString(2)), annual ? "NAM" : "THANG");
        }
    }

    public record FeeChoice(String code, String name) {}

    public List<Item> previewMonthly(YearMonth month, String feeCode) throws SQLException {
        MonthlyPeriods.validate(month);
        LocalDate day = month.atDay(1);
        try (var connection = source.getConnection()) {
            connection.setReadOnly(true);
            connection.setTransactionIsolation(java.sql.Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            try {
                var db = new BillingSql(connection);
                String code = normalizeFeeCode(feeCode);
                var fees = monthlyFees(db, day, code);
                requireMonthlyFees(fees, day, code);
                var periods = db.rows("""
                        SELECT id FROM ky_thu WHERE loai_ky='THANG' AND nam=? AND thang=?
                        """, row -> row.getLong(1), month.getYear(), month.getMonthValue());
                Long period = periods.isEmpty() ? null : periods.get(0);
                var items = new ArrayList<Item>();
                for (var fee : fees) {
                    generateFee(db, fee, AreaFee.find(fee.code), period, null, null, day, month.atEndOfMonth(), items);
                }
                return List.copyOf(items);
            } finally {
                connection.rollback();
            }
        }
    }

    public Result generateScheduled(YearMonth month) throws SQLException {
        return generateMonthly(month, "", null, SOURCE_SCHEDULED);
    }

    public Result generateAnnual(int year, String feeCode, long operator) throws SQLException {
        return generateAnnual(year, normalizeFeeCode(feeCode), operator, SOURCE_MANUAL);
    }

    public Result generateAnnualScheduled(int year) throws SQLException {
        return generateAnnual(year, "", null, SOURCE_SCHEDULED);
    }

    private Result generateMonthly(YearMonth month, String feeCode, Long operator, String sourceMode) throws SQLException {
        MonthlyPeriods.validate(month);
        LocalDate day = month.atDay(1), end = month.atEndOfMonth();
        try (var connection = source.getConnection()) {
            connection.setTransactionIsolation(java.sql.Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            var db = new BillingSql(connection);
            try {
                // The unique period row serializes generation for the same month, including retries.
                long period = MonthlyPeriods.ensureLocked(db, month);
                var fees = monthlyFees(db, day, feeCode);
                if (SOURCE_MANUAL.equals(sourceMode)) requireMonthlyFees(fees, day, feeCode);
                long run = db.insert("""
                        INSERT INTO lan_sinh_phieu(ky_thu_id,nguon,pham_vi,kich_hoat_boi_id,bat_dau_luc,trang_thai)
                        VALUES (?,?,?,?,UTC_TIMESTAMP(3),'DANG_CHAY')
                        """, period, sourceMode,
                        fees.size() == 1 && fees.get(0).method.equals("GUI_XE") ? "GUI_XE" : "TAT_CA", operator);
                var items = new ArrayList<Item>();
                for (var fee : fees) {
                    var areaFee = AreaFee.find(fee.code);
                    generateFee(db, fee, areaFee, period, run, operator, day, end, items);
                }
                var result = new Result(run, List.copyOf(items));
                db.execute("UPDATE lan_sinh_phieu SET trang_thai=?,ket_thuc_luc=UTC_TIMESTAMP(3) WHERE id=?",
                        result.needsAttention() > 0 ? "CO_LOI" : "HOAN_TAT", run);
                connection.commit();
                return result;
            } catch (RuntimeException | SQLException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    private Result generateAnnual(int year, String feeCode, Long operator, String sourceMode) throws SQLException {
        if (year < 1000 || year > 9999)
            throw new IllegalArgumentException("Năm phải từ 1000 đến 9999.");
        LocalDate day = LocalDate.of(year, 1, 1), end = LocalDate.of(year, 12, 31);
        try (var connection = source.getConnection()) {
            connection.setTransactionIsolation(java.sql.Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            var db = new BillingSql(connection);
            try {
                // Annual periods use thang = 0 per schema and serialize retries independently from monthly periods.
                db.execute("INSERT INTO ky_thu(loai_ky,nam,thang) VALUES ('NAM',?,0) ON DUPLICATE KEY UPDATE id=id", year);
                long period = db.rows("SELECT id FROM ky_thu WHERE loai_ky='NAM' AND nam=? AND thang=0 FOR UPDATE",
                        r -> r.getLong(1), year).get(0);
                var fees = db.rows("""
                        SELECT id,ma_loai,cach_tinh FROM loai_khoan_thu
                        WHERE chu_ky='NAM' AND cach_tinh IN ('DIEN_TICH','CO_DINH','THANH_VIEN')
                        AND tu_ngay<=? AND (den_ngay IS NULL OR den_ngay>?) AND (?='' OR ma_loai=?)
                        ORDER BY id
                        """, r -> new Fee(r.getLong(1), r.getString(2), r.getString(3)), day, day, feeCode, feeCode);
                if (fees.isEmpty() && !feeCode.isEmpty())
                    throw new IllegalArgumentException("Không có loại phí năm phù hợp có hiệu lực trong kỳ.");
                long run = db.insert("""
                        INSERT INTO lan_sinh_phieu(ky_thu_id,nguon,pham_vi,kich_hoat_boi_id,bat_dau_luc,trang_thai)
                        VALUES (?,?,'TAT_CA',?,UTC_TIMESTAMP(3),'DANG_CHAY')
                        """, period, sourceMode, operator);
                var items = new ArrayList<Item>();
                for (var fee : fees) {
                    generateFee(db, fee, null, period, run, operator, day, end, items);
                }
                var result = new Result(run, List.copyOf(items));
                db.execute("UPDATE lan_sinh_phieu SET trang_thai=?,ket_thuc_luc=UTC_TIMESTAMP(3) WHERE id=?",
                        result.count("THIEU_DU_LIEU") > 0 ? "CO_LOI" : "HOAN_TAT", run);
                connection.commit();
                return result;
            } catch (RuntimeException | SQLException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    private static void requireMonthlyFees(List<Fee> fees, LocalDate day, String code) {
        if (fees.isEmpty()) {
            String target = code.isEmpty() ? "phù hợp" : "'" + code + "'";
            throw new IllegalArgumentException(
                    "Không có loại phí tháng " + target + " có hiệu lực tại mốc " + day + ".");
        }
    }

    // A missing run ID means preview. A month without a period row has no saved slips or notices.
    private void generateFee(BillingSql db, Fee fee, AreaFee areaFee, Long period, Long run, Long operator,
                             LocalDate day, LocalDate end, List<Item> items) throws SQLException {
        String standardCode = areaFee == null ? fee.code : areaFee.code;
        String demoCode = areaFee == null ? fee.code : areaFee.demoCode;
        String candidates = switch (fee.method) {
            case "DIEN_TICH", "CO_DINH", "THANH_VIEN" ->
                    "SELECT ho_khau_id FROM khoang_o WHERE tu_ngay<=? AND (den_ngay IS NULL OR den_ngay>?)";
            case "GUI_XE" -> "SELECT ho_khau_id FROM dang_ky_gui_xe WHERE tu_ngay<=? AND (den_ngay IS NULL OR den_ngay>=?)";
            default -> """
                    SELECT d.ho_khau_id FROM dong_thong_bao_thu_ho d JOIN thong_bao_thu_ho t ON t.id=d.thong_bao_id
                    WHERE t.ky_thu_id=? AND t.loai_khoan_thu_id=? AND d.trang_thai<>'DA_THAY_THE'
                    """;
        };
        boolean notice = fee.method.equals("THONG_BAO");
        boolean parking = fee.method.equals("GUI_XE");
        var homes = db.rows("SELECT id,ma_ho FROM ho_khau WHERE id IN (" + candidates + """
                 UNION SELECT p.ho_khau_id FROM phieu_thu p JOIN loai_khoan_thu l ON l.id=p.loai_khoan_thu_id
                 WHERE p.ky_thu_id=? AND (l.ma_loai IN (?,?) OR (? AND l.cach_tinh='GUI_XE'))) ORDER BY id
                """, r -> new Home(r.getLong(1), r.getString(2)),
                 notice ? period : fee.method.equals("GUI_XE") ? end : day, notice ? fee.id : day,
                 period, standardCode, demoCode, parking);
        if (notice) {
            record NoticeIssue(long id, String detail) {}
            var unmatched = db.rows("""
                    SELECT d.id,t.ma_thong_bao,d.so_dong,d.ma_doi_chieu FROM dong_thong_bao_thu_ho d
                    JOIN thong_bao_thu_ho t ON t.id=d.thong_bao_id WHERE t.ky_thu_id=? AND t.loai_khoan_thu_id=?
                    AND d.ho_khau_id IS NULL AND d.trang_thai<>'DA_THAY_THE'
                    """, r -> new NoticeIssue(r.getLong(1),
                    "Thiếu ID hộ ở thông báo " + r.getString(2) + ", dòng " + r.getInt(3)
                            + ", mã " + Objects.toString(r.getString(4), "—")), period, fee.id);
            for (var issue : unmatched) {
                if (run != null) db.execute("""
                        INSERT INTO loi_thong_bao_lan_sinh(lan_sinh_id,dong_thong_bao_id,ma_loai,chi_tiet)
                        VALUES (?,?,?,?)
                        """, run, issue.id, fee.code, issue.detail);
                items.add(new Item("Chưa đối chiếu", fee.code, null, "THIEU_DU_LIEU", issue.detail));
            }
        }
        for (var home : homes) {
            var existing = db.rows("""
                    SELECT p.id,l.id,l.ma_loai,p.can_cu_goc,p.so_tien_hien_hanh,p.han_nop,p.trang_thai
                    FROM phieu_thu p JOIN loai_khoan_thu l ON l.id=p.loai_khoan_thu_id
                    WHERE p.ho_khau_id=? AND p.ky_thu_id=? AND (l.ma_loai IN (?,?) OR (? AND l.cach_tinh='GUI_XE'))
                    ORDER BY p.id
                    """, r -> new ExistingSlip(r.getLong(2), new Item(home.code, r.getString(3), r.getLong(1),
                    "DA_CO", r.getString(4), r.getBigDecimal(5), r.getObject(6, LocalDate.class), r.getString(7))),
                    home.id, period, standardCode, demoCode, parking);
            Item item;
            long resultFeeId = fee.id;
            if (existing.size() > 1) {
                var references = existing.stream()
                        .map(slip -> "#" + slip.item.id + " (" + slip.item.fee + ")").toList();
                item = new Item(home.code, standardCode, null, "LOI",
                        "Hộ đã có nhiều phiếu cho cùng khoản phí trong kỳ: " + String.join(", ", references)
                                + ".");
            } else if (!existing.isEmpty()) {
                var slip = existing.get(0);
                item = slip.item;
                resultFeeId = slip.feeId;
            } else {
                try {
                    Bill bill = switch (fee.method) {
                        case "DIEN_TICH" -> area(db, fee, home, day, end);
                        case "CO_DINH" -> fixed(db, fee, home, day, end);
                        case "THANH_VIEN" -> byMembers(db, fee, home, day, end);
                        case "GUI_XE" -> parking(db, home, day, end);
                        default -> utility(db, fee, home, period, end);
                    };
                    if (bill.amount.signum() == 0 && fee.method.equals("THONG_BAO"))
                        item = new Item(home.code, fee.code, null, "MIEN", "Số tiền thông báo bằng 0 đồng.");
                    else {
                        if (bill.amount.signum() <= 0 || bill.amount.precision() > 16)
                            throw new IllegalArgumentException("Số tiền ngoài phạm vi phiếu thu.");
                        String basis = encode(bill.basis);
                        Long id = run == null ? null : db.insert("""
                                INSERT INTO phieu_thu(ho_khau_id,loai_khoan_thu_id,ky_thu_id,khoang_o_id,
                                dong_thong_bao_id,ngay_xet,so_tien_goc,so_tien_hien_hanh,can_cu_goc,han_nop,
                                trang_thai,tao_boi_id,tao_luc) VALUES (?,?,?,?,?,?,?,?,?,?,'CHUA_THU',?,UTC_TIMESTAMP(3))
                                """, home.id, fee.id, period, bill.stay, bill.notice, day, bill.amount, bill.amount,
                                basis, bill.due, operator);
                        if (id != null) for (var car : bill.cars)
                            db.execute("""
                                    INSERT INTO chi_tiet_phi_gui_xe(phieu_thu_id,dang_ky_gui_xe_id,don_gia_gui_xe_id,
                                    bien_so_goc,ma_loai_xe_goc,gia_goc) VALUES (?,?,?,?,?,?)
                                    """, id, car.registration, car.priceId, car.plate, car.type, car.price);
                        item = new Item(home.code, fee.code, id, id == null ? "DU_KIEN" : "TAO_MOI",
                                basis, bill.amount, bill.due, id == null ? null : "CHUA_THU");
                    }
                } catch (IllegalArgumentException invalid) {
                    item = new Item(home.code, fee.code, null, "THIEU_DU_LIEU", invalid.getMessage());
                }
            }
            if (run != null) db.execute("""
                    INSERT INTO ket_qua_sinh_phieu(lan_sinh_id,ho_khau_id,loai_khoan_thu_id,phieu_thu_id,
                    ket_qua,chi_tiet,ghi_luc) VALUES (?,?,?,?,?,?,UTC_TIMESTAMP(3))
                    """, run, home.id, resultFeeId, item.id, item.status, item.id == null ? item.detail : null);
            items.add(item);
        }
    }

    private static List<Fee> monthlyFees(BillingSql db, LocalDate day, String feeCode) throws SQLException {
        var requested = AreaFee.find(feeCode);
        var options = db.rows("""
                SELECT l.id,l.ma_loai,l.cach_tinh,EXISTS (
                    SELECT 1 FROM don_gia_phi g WHERE g.loai_khoan_thu_id=l.id
                    AND g.tu_ngay<=? AND (g.den_ngay IS NULL OR g.den_ngay>?)
                ) AS co_gia
                FROM loai_khoan_thu l
                WHERE l.chu_ky='THANG' AND l.cach_tinh IN ('DIEN_TICH','CO_DINH','THANH_VIEN','GUI_XE','THONG_BAO')
                AND l.tu_ngay<=? AND (l.den_ngay IS NULL OR l.den_ngay>?) AND (?='' OR l.ma_loai IN (?,?))
                ORDER BY l.id
                """, r -> new MonthlyFee(new Fee(r.getLong(1), r.getString(2), r.getString(3)), r.getBoolean(4)),
                day, day, day, day, feeCode, requested == null ? feeCode : requested.code,
                requested == null ? feeCode : requested.demoCode);
        var selected = new LinkedHashMap<String, MonthlyFee>();
        boolean parkingSelected = false;
        for (var option : options) {
            // All parking codes bill the same registrations. SQL orders eligible codes by ID.
            if (option.fee.method.equals("GUI_XE")) {
                if (parkingSelected) continue;
                parkingSelected = true;
            }
            var areaFee = AreaFee.find(option.fee.code);
            String code = areaFee == null ? option.fee.code : areaFee.code;
            selected.merge(code, option, (previous, candidate) -> {
                if (candidate.hasRate != previous.hasRate) return candidate.hasRate ? candidate : previous;
                return candidate.fee.code.equals(code) ? candidate : previous;
            });
        }
        return selected.values().stream().map(MonthlyFee::fee).toList();
    }

    private Bill area(BillingSql db, Fee fee, Home home, LocalDate day, LocalDate end) throws SQLException {
        record Area(long stay, String apartment, BigDecimal size) {}
        var areas = db.rows("""
                SELECT k.id,c.ma_can,a.dien_tich_m2 FROM khoang_o k JOIN can_ho c ON c.id=k.can_ho_id
                LEFT JOIN dien_tich_can_ho a ON a.can_ho_id=c.id AND a.tu_ngay<=? AND (a.den_ngay IS NULL OR a.den_ngay>?)
                WHERE k.ho_khau_id=? AND k.tu_ngay<=? AND (k.den_ngay IS NULL OR k.den_ngay>?)
                """, r -> new Area(r.getLong(1), r.getString(2), r.getBigDecimal(3)), day, day, home.id, day, day);
        if (areas.isEmpty())
            throw new IllegalArgumentException("Thiếu thông tin cư trú hoặc căn hộ tại mốc " + day + ".");
        if (areas.size() > 1)
            throw new IllegalArgumentException("Cư trú hoặc diện tích chồng lấn tại mốc " + day + ".");
        var area = areas.get(0);
        BigDecimal rate = effectiveRate(db, fee.id, day, "Đơn giá theo diện tích chồng lấn tại mốc " + day + ".");
        if (area.size == null && rate == null) {
            throw new IllegalArgumentException("Thiếu diện tích căn hộ " + area.apartment + " và đơn giá hiệu lực cho loại phí "
                    + fee.code + " tại mốc " + day + ".");
        }
        if (area.size == null) throw new IllegalArgumentException(missingAreaMessage(area.apartment, day));
        if (rate == null) throw new IllegalArgumentException(missingRateMessage(fee.code, fee.method, day));
        BigDecimal amount = areaAmount(area.size, rate);
        return new Bill(amount, Map.of("cach_tinh", fee.method, "ma_can", area.apartment,
                "dien_tich_m2", area.size, "don_gia_vnd_m2", rate, "so_tien", amount), area.stay, null, end, List.of());
    }

    private Bill fixed(BillingSql db, Fee fee, Home home, LocalDate day, LocalDate end) throws SQLException {
        Stay stay = activeStay(db, home.id, day);
        BigDecimal rate = effectiveRate(db, fee.id, day, "Đơn giá cố định chồng lấn tại mốc " + day + ".");
        if (rate == null) throw new IllegalArgumentException(missingRateMessage(fee.code, fee.method, day));
        BigDecimal amount = fixedAmount(rate);
        return new Bill(amount, Map.of("cach_tinh", fee.method, "ma_can", stay.apartment,
                "don_gia_vnd", rate, "so_tien", amount), stay.id, null, end, List.of());
    }

    private Bill byMembers(BillingSql db, Fee fee, Home home, LocalDate day, LocalDate end) throws SQLException {
        Stay stay = activeStay(db, home.id, day);
        int members = db.rows("""
                SELECT COUNT(DISTINCT nhan_khau_id) FROM thanh_vien_ho
                WHERE ho_khau_id=? AND tu_ngay<=? AND (den_ngay IS NULL OR den_ngay>?)
                """, r -> r.getInt(1), home.id, day, day).get(0);
        BigDecimal rate = effectiveRate(db, fee.id, day, "Đơn giá theo thành viên chồng lấn tại mốc " + day + ".");
        if (members <= 0 && rate == null) {
            throw new IllegalArgumentException("Thiếu thành viên cư trú hiệu lực và đơn giá theo thành viên cho loại phí "
                    + fee.code + " tại mốc " + day + ".");
        }
        if (members <= 0)
            throw new IllegalArgumentException("Thiếu thành viên cư trú hiệu lực tại mốc " + day + ".");
        if (rate == null) throw new IllegalArgumentException(missingRateMessage(fee.code, fee.method, day));
        BigDecimal amount = memberAmount(members, rate);
        return new Bill(amount, Map.of("cach_tinh", fee.method, "ma_can", stay.apartment,
                "so_thanh_vien", members, "don_gia_vnd_nguoi", rate, "so_tien", amount), stay.id, null, end, List.of());
    }

    private Stay activeStay(BillingSql db, long householdId, LocalDate day) throws SQLException {
        var stays = db.rows("""
                SELECT k.id,c.ma_can FROM khoang_o k JOIN can_ho c ON c.id=k.can_ho_id
                WHERE k.ho_khau_id=? AND k.tu_ngay<=? AND (k.den_ngay IS NULL OR k.den_ngay>?)
                """, r -> new Stay(r.getLong(1), r.getString(2)), householdId, day, day);
        if (stays.isEmpty()) throw new IllegalArgumentException("Thiếu thông tin cư trú tại mốc xét.");
        if (stays.size() > 1) throw new IllegalArgumentException("Cư trú chồng lấn tại mốc xét.");
        return stays.get(0);
    }

    private BigDecimal effectiveRate(BillingSql db, long feeId, LocalDate day, String overlapMessage) throws SQLException {
        var rates = db.rows("""
                SELECT don_gia FROM don_gia_phi WHERE loai_khoan_thu_id=? AND tu_ngay<=? AND (den_ngay IS NULL OR den_ngay>?)
                """, r -> r.getBigDecimal(1), feeId, day, day);
        if (rates.size() > 1) throw new IllegalArgumentException(overlapMessage);
        return rates.isEmpty() ? null : rates.get(0);
    }

    private Bill parking(BillingSql db, Home home, LocalDate day, LocalDate end) throws SQLException {
        var registrations = db.rows("""
                SELECT d.id,g.id,p.bien_so,x.ma_loai,g.gia_thang,d.tu_ngay,d.den_ngay,
                  EXISTS (SELECT 1 FROM dang_ky_gui_xe k WHERE k.phuong_tien_id=d.phuong_tien_id
                    AND k.ho_khau_id<>d.ho_khau_id AND k.tu_ngay<=? AND (k.den_ngay IS NULL OR k.den_ngay>=?))
                FROM dang_ky_gui_xe d JOIN phuong_tien p ON p.id=d.phuong_tien_id JOIN loai_xe x ON x.id=d.loai_xe_id
                LEFT JOIN don_gia_gui_xe g ON g.loai_xe_id=x.id AND g.tu_ngay<=? AND (g.den_ngay IS NULL OR g.den_ngay>?)
                WHERE d.ho_khau_id=? AND d.tu_ngay<=? AND (d.den_ngay IS NULL OR d.den_ngay>=?)
                ORDER BY p.id,d.tu_ngay,d.id
                """, r -> new Vehicle(r.getLong(1), r.getObject(2,Long.class), r.getString(3), r.getString(4),
                r.getBigDecimal(5), r.getString(6), r.getString(7), r.getBoolean(8)), end, day, day, day, home.id, end, day);
        var vehicles = new LinkedHashMap<String, Vehicle>();
        for (var v : registrations) {
            if (v.price == null) throw new IllegalArgumentException("Thiếu đơn giá xe " + v.plate + " (" + v.type + ").");
            var first = vehicles.putIfAbsent(v.plate, v);
            if (v.otherHome || (first != null && !first.priceId.equals(v.priceId)))
                throw new IllegalArgumentException("Cần đối chiếu hộ, loại hoặc đơn giá xe " + v.plate + " trong tháng.");
        }
        var cars = List.copyOf(vehicles.values());
        BigDecimal amount = cars.stream().map(Vehicle::price).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Bill(amount, Map.of("cach_tinh","GUI_XE","tu_ngay",day.toString(),"den_ngay",end.toString(),
                "xe",cars,"so_tien",amount), null, null, end, cars);
    }

    private Bill utility(BillingSql db, Fee fee, Home home, long period, LocalDate end) throws SQLException {
        record Line(long id, String ref, int version, BigDecimal amount, LocalDate due, String status) {}
        var lines = db.rows("""
                SELECT d.id,t.ma_thong_bao,t.phien_ban,d.so_tien_nguon,d.han_nop_nguon,d.trang_thai
                FROM dong_thong_bao_thu_ho d JOIN thong_bao_thu_ho t ON t.id=d.thong_bao_id
                WHERE d.ho_khau_id=? AND t.loai_khoan_thu_id=? AND t.ky_thu_id=? AND d.trang_thai<>'DA_THAY_THE'
                """, r -> new Line(r.getLong(1), r.getString(2), r.getInt(3), r.getBigDecimal(4),
                r.getObject(5,LocalDate.class), r.getString(6)), home.id, fee.id, period);
        if (lines.isEmpty()) throw new IllegalArgumentException("Thiếu dòng thông báo thu hộ cho hộ này.");
        if (lines.size() > 1) throw new IllegalArgumentException("Có nhiều dòng thông báo cho cùng hộ, dịch vụ và kỳ.");
        var line = lines.get(0);
        if (!line.status.equals("DA_CHON") || line.amount == null)
            throw new IllegalArgumentException("Dòng " + line.id + " của thông báo " + line.ref + " chưa đối chiếu hoặc thiếu số tiền.");
        return new Bill(line.amount, Map.of("cach_tinh",fee.method,"ma_thong_bao",line.ref,"phien_ban",line.version,
                "dong_id",line.id,"dich_vu",fee.code,"ky",YearMonth.from(end).toString(),"so_tien",line.amount),
                null, line.id, line.due == null ? end : line.due, List.of());
    }

    private String encode(Object basis) {
        try {
            return json.writeValueAsString(basis);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Không thể lưu căn cứ tính.", e);
        }
    }
}
