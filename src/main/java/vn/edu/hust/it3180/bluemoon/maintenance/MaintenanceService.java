package vn.edu.hust.it3180.bluemoon.maintenance;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.TreeSet;
import javax.sql.DataSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity.Role;
import vn.edu.hust.it3180.bluemoon.billing.BillingSql;

@Service
public class MaintenanceService {
    public static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String OPEN = "('CHO_PHAN_CONG','DA_PHAN_CONG','DANG_THUC_HIEN')";
    private final DataSource source;
    private final Clock clock;

    @Autowired
    public MaintenanceService(DataSource source) { this(source, Clock.system(VIETNAM)); }
    public MaintenanceService(DataSource source, Clock clock) { this.source = source; this.clock = clock.withZone(VIETNAM); }
    public LocalDateTime now() { return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS); }
    public static boolean manager(AccountIdentity actor) {
        return actor.role() == Role.NGHIEP_VU;
    }

    public enum DeviceStatus {
        DANG_HOAT_DONG("Đang hoạt động"), DANG_BAO_TRI("Đang bảo trì"), NGUNG_SU_DUNG("Ngừng sử dụng");
        private final String label;
        DeviceStatus(String label) { this.label = label; }
        public String label() { return label; }
    }
    public enum JobStatus {
        CHO_PHAN_CONG("Chờ phân công"), DA_PHAN_CONG("Đã phân công"), DANG_THUC_HIEN("Đang thực hiện"),
        HOAN_THANH("Hoàn thành"), DA_HUY("Đã hủy");
        private final String label;
        JobStatus(String label) { this.label = label; }
        public String label() { return label; }
        public boolean terminal() { return this == HOAN_THANH || this == DA_HUY; }
        public boolean editable() { return this == CHO_PHAN_CONG || this == DA_PHAN_CONG; }
    }
    public record Device(long id, String code, String name, String type, String location, LocalDate commissioned,
                         String note, DeviceStatus status, long version) { }
    public record DeviceInput(String code, String name, String type, String location, LocalDate commissioned, String note) { }
    public record JobInput(Long deviceId, String description, LocalDateTime start, LocalDateTime end, Long technicianId, String note) { }
    public record Job(long id, Long deviceId, String deviceCode, String deviceName, String location, String description,
                      LocalDateTime start, LocalDateTime end, Long technicianId, String technicianName, String note,
                      JobStatus status, LocalDateTime actualStart, LocalDateTime actualEnd, String result,
                      String cancellationReason, long version, Long feedbackId) {
        public boolean overdue(LocalDateTime time) { return !status.terminal() && end.isBefore(time); }
    }
    public record Technician(long id, String name, String username) { }
    public record Event(long id, String action, JobStatus before, JobStatus after, String detail, String operator, LocalDateTime at) { }
    public record DeviceDetail(Device device, List<Job> upcoming, List<Job> history) { }
    public record JobDetail(Job job, List<Event> events) { }
    public record TechnicianResponse(long eventId, long jobId, String technician, String description,
                                     String action, String detail, LocalDateTime at, JobStatus currentStatus) { }
    public record Filter(LocalDate from, LocalDate to, Long deviceId, Long technicianId, JobStatus status) {
        public Filter {
            if (from != null) requireDay(from);
            if (to != null) requireDay(to);
            if (from != null && to != null && to.isBefore(from)) throw invalid("Ngày đến phải từ ngày bắt đầu lọc trở đi.");
        }
    }
    public static class NotFound extends IllegalArgumentException {
        public NotFound() { super("Không tìm thấy dữ liệu hoặc dữ liệu không thuộc phạm vi được phép."); }
    }

    private static final String DEVICES = "SELECT id,ma_thiet_bi,ten,loai,vi_tri,ngay_su_dung,ghi_chu,trang_thai,phien_ban FROM thiet_bi";
    private static final String JOBS = """
            SELECT c.id,c.thiet_bi_id,COALESCE(t.ma_thiet_bi,CONCAT('PA-',c.phan_anh_id)),
                   COALESCE(t.ten,'Yêu cầu dịch vụ'),COALESCE(t.vi_tri,CONCAT('Hộ ',h.ma_ho)),c.noi_dung,c.bat_dau_du_kien,c.ket_thuc_du_kien,
                   c.ky_thuat_vien_id,a.ho_ten,c.ghi_chu,c.trang_thai,c.bat_dau_thuc_te,c.ket_thuc_thuc_te,
                   c.ket_qua,c.ly_do_huy,c.phien_ban,c.phan_anh_id
            FROM cong_viec_bao_tri c LEFT JOIN thiet_bi t ON t.id=c.thiet_bi_id
            LEFT JOIN phan_anh_cu_dan f ON f.id=c.phan_anh_id
            LEFT JOIN ho_khau h ON h.id=f.ho_khau_id
            LEFT JOIN tai_khoan a ON a.id=c.ky_thuat_vien_id
            """;

    public List<Device> devices(AccountIdentity actor, String query, String type, DeviceStatus status) throws SQLException {
        return BillingSql.transaction(source, db -> {
            requireActor(db, actor, false);
            return db.rows(DEVICES + " WHERE (LOCATE(?,ma_thiet_bi)>0 OR LOCATE(?,ten)>0)"
                    + " AND (?='' OR loai=?) AND (? IS NULL OR trang_thai=?) ORDER BY ma_thiet_bi",
                    MaintenanceService::device, text(query, 120, false).toUpperCase(Locale.ROOT), text(query, 120, false),
                    text(type, 80, false), text(type, 80, false), status, status);
        });
    }

    public List<Technician> technicians(AccountIdentity actor) throws SQLException {
        return BillingSql.transaction(source, db -> {
            requireActor(db, actor, false);
            return db.rows("SELECT id,ho_ten,ten_dang_nhap FROM tai_khoan WHERE quyen='KY_THUAT_VIEN' AND trang_thai='HOAT_DONG' ORDER BY ho_ten,id",
                    r -> new Technician(r.getLong(1), r.getString(2), r.getString(3)));
        });
    }

    public long createDevice(AccountIdentity actor, DeviceInput raw) throws SQLException {
        var input = validate(raw);
        try {
            return BillingSql.transaction(source, db -> {
                requireActor(db, actor, false);
                return db.insert("INSERT INTO thiet_bi(ma_thiet_bi,ten,loai,vi_tri,ngay_su_dung,ghi_chu) VALUES (?,?,?,?,?,?)",
                        input.code, input.name, input.type, input.location, input.commissioned, input.note);
            });
        } catch (SQLException failure) { throw duplicateCode(failure); }
    }

    public void updateDevice(AccountIdentity actor, long id, long version, DeviceInput raw) throws SQLException {
        var input = validate(raw);
        try {
            BillingSql.transaction(source, db -> {
                requireActor(db, actor, false);
                var current = lockDevice(db, id);
                requireVersion(current.version, version);
                if (!db.rows("SELECT id FROM cong_viec_bao_tri WHERE thiet_bi_id=? AND trang_thai<>'DA_HUY'"
                        + " AND (bat_dau_du_kien<? OR bat_dau_thuc_te<?) LIMIT 1", r -> r.getLong(1),
                        id, input.commissioned.atStartOfDay(), input.commissioned.atStartOfDay()).isEmpty())
                    throw invalid("Ngày đưa vào sử dụng không được sau lịch hoặc lần bảo trì đã ghi nhận.");
                db.execute("UPDATE thiet_bi SET ma_thiet_bi=?,ten=?,loai=?,vi_tri=?,ngay_su_dung=?,ghi_chu=?,phien_ban=phien_ban+1 WHERE id=?",
                        input.code, input.name, input.type, input.location, input.commissioned, input.note, id);
                return null;
            });
        } catch (SQLException failure) { throw duplicateCode(failure); }
    }

    public void retireDevice(AccountIdentity actor, long id, long version) throws SQLException {
        BillingSql.transaction(source, db -> {
            requireActor(db, actor, false);
            var current = lockDevice(db, id);
            if (current.status == DeviceStatus.NGUNG_SU_DUNG) return null;
            requireVersion(current.version, version);
            if (!db.rows("SELECT id FROM cong_viec_bao_tri WHERE thiet_bi_id=? AND trang_thai IN " + OPEN + " LIMIT 1",
                    r -> r.getLong(1), id).isEmpty())
                throw invalid("Thiết bị còn công việc chưa kết thúc. Hãy hoàn thành hoặc hủy công việc trước khi ngừng sử dụng.");
            db.execute("UPDATE thiet_bi SET trang_thai='NGUNG_SU_DUNG',phien_ban=phien_ban+1 WHERE id=?", id);
            return null;
        });
    }

    public DeviceDetail deviceDetail(AccountIdentity actor, long id) throws SQLException {
        return BillingSql.transaction(source, db -> {
            requireActor(db, actor, true);
            var found = db.rows(DEVICES + " WHERE id=?", MaintenanceService::device, id).stream().findFirst().orElseThrow(NotFound::new);
            var history = listJobs(db, actor, new Filter(null, null, id, null, null));
            if (!manager(actor) && history.isEmpty()) throw new NotFound();
            var upcoming = history.stream().filter(j -> !j.status.terminal() && !j.end.isBefore(now())).toList();
            return new DeviceDetail(found, upcoming, history);
        });
    }

    public List<Job> jobs(AccountIdentity actor, Filter filter) throws SQLException {
        return BillingSql.transaction(source, db -> { requireActor(db, actor, true); return listJobs(db, actor, filter); });
    }

    /** Read the original work events, including feedback for jobs subsequently cancelled or reassigned. */
    public List<TechnicianResponse> technicianResponses(AccountIdentity actor) throws SQLException {
        return BillingSql.transaction(source, db -> {
            requireActor(db, actor, false);
            return db.rows("""
                    SELECT h.id,c.id,a.ho_ten,c.noi_dung,h.hanh_dong,h.chi_tiet,h.thoi_diem,c.trang_thai
                    FROM lich_su_bao_tri h
                    JOIN cong_viec_bao_tri c ON c.id=h.cong_viec_id
                    JOIN tai_khoan a ON a.id=h.nguoi_thao_tac_id
                    WHERE h.hanh_dong IN ('BAT_DAU','HOAN_THANH')
                    ORDER BY h.thoi_diem DESC,h.id DESC
                    """, r -> new TechnicianResponse(r.getLong(1), r.getLong(2), r.getString(3), r.getString(4),
                    r.getString(5), r.getString(6), r.getObject(7, LocalDateTime.class), JobStatus.valueOf(r.getString(8))));
        });
    }
    private List<Job> listJobs(BillingSql db, AccountIdentity actor, Filter f) throws SQLException {
        Long tech = manager(actor) ? f.technicianId : Long.valueOf(actor.id());
        return db.rows(JOBS + """
                 WHERE (? IS NULL OR c.ket_thuc_du_kien>?) AND (? IS NULL OR c.bat_dau_du_kien<=?)
                 AND (? IS NULL OR c.thiet_bi_id=?) AND (? IS NULL OR c.ky_thuat_vien_id=?)
                 AND (? IS NULL OR c.trang_thai=?) ORDER BY c.bat_dau_du_kien DESC,c.id DESC
                """, MaintenanceService::job, f.from, f.from == null ? null : f.from.atStartOfDay(),
                f.to, f.to == null ? null : f.to.atTime(23,59,59,999000000), f.deviceId, f.deviceId, tech, tech, f.status, f.status);
    }

    public JobDetail jobDetail(AccountIdentity actor, long id) throws SQLException {
        return BillingSql.transaction(source, db -> {
            requireActor(db, actor, true);
            var current = findJob(db, id, false);
            requireAssigned(actor, current);
            var events = db.rows("""
                    SELECT h.id,h.hanh_dong,h.trang_thai_truoc,h.trang_thai_sau,h.chi_tiet,a.ho_ten,h.thoi_diem
                    FROM lich_su_bao_tri h JOIN tai_khoan a ON a.id=h.nguoi_thao_tac_id
                    JOIN cong_viec_bao_tri c ON c.id=h.cong_viec_id
                    WHERE h.cong_viec_id=? AND (? OR c.ky_thuat_vien_id=?) ORDER BY h.phien_ban,h.id
                    """, r -> new Event(r.getLong(1), r.getString(2), r.getString(3) == null ? null : JobStatus.valueOf(r.getString(3)), JobStatus.valueOf(r.getString(4)),
                            r.getString(5), r.getString(6), r.getObject(7, LocalDateTime.class)), id, manager(actor), actor.id());
            return new JobDetail(current, events);
        });
    }

    public long createJob(AccountIdentity actor, JobInput raw) throws SQLException {
        return createJob(actor, raw, null);
    }

    public long createJob(AccountIdentity actor, JobInput raw, Long feedbackId) throws SQLException {
        var input = validate(raw, feedbackId);
        return BillingSql.transaction(source, db -> {
            requireActor(db, actor, false);
            if (feedbackId != null) {
                var state = db.rows("SELECT trang_thai FROM phan_anh_cu_dan WHERE id=? FOR UPDATE",
                        r -> r.getString(1), feedbackId).stream().findFirst().orElseThrow(NotFound::new);
                if (state.equals("DA_XU_LY")) throw invalid("Phản ánh đã được xử lý.");
                if (!db.rows("SELECT id FROM cong_viec_bao_tri WHERE phan_anh_dang_mo=?",
                        r -> r.getLong(1), feedbackId).isEmpty())
                    throw invalid("Phản ánh này đã có công việc đang xử lý.");
                db.execute("""
                        UPDATE phan_anh_cu_dan SET trang_thai='DANG_XU_LY',xu_ly_boi=?,xu_ly_luc=UTC_TIMESTAMP(3)
                        WHERE id=?
                        """, actor.id(), feedbackId);
            }
            var device = lockDevice(db, input.deviceId);
            lockTechnicians(db, input.technicianId, null);
            validateSchedule(db, device, input, null);
            JobStatus status = input.technicianId == null ? JobStatus.CHO_PHAN_CONG : JobStatus.DA_PHAN_CONG;
            long id = db.insert("""
                    INSERT INTO cong_viec_bao_tri(thiet_bi_id,noi_dung,bat_dau_du_kien,ket_thuc_du_kien,
                        ky_thuat_vien_id,ghi_chu,trang_thai,tao_boi,tao_luc,phan_anh_id) VALUES (?,?,?,?,?,?,?,?,?,?)
                    """, input.deviceId, input.description, input.start, input.end, input.technicianId, input.note, status, actor.id(), now(), feedbackId);
            event(db, id, 0, "TAO_LICH", null, status, scheduleText(db, input), actor.id());
            return id;
        });
    }

    public void updateJob(AccountIdentity actor, long id, long version, JobInput raw) throws SQLException {
        BillingSql.transaction(source, db -> {
            requireActor(db, actor, false);
            var peek = findJob(db, id, false);
            var input = validate(raw, peek.feedbackId);
            var device = lockDevice(db, peek.deviceId);
            var current = findJob(db, id, true);
            requireVersion(current.version, version);
            if (!current.status.editable()) throw invalid("Chỉ được đổi lịch hoặc phân công trước khi công việc bắt đầu.");
            if (!Objects.equals(input.deviceId, current.deviceId)) throw invalid("Không đổi thiết bị của lịch đã tạo. Hãy hủy và tạo lịch mới.");
            lockTechnicians(db, current.technicianId, input.technicianId);
            validateSchedule(db, device, input, id);
            JobStatus status = input.technicianId == null ? JobStatus.CHO_PHAN_CONG : JobStatus.DA_PHAN_CONG;
            db.execute("""
                    UPDATE cong_viec_bao_tri SET noi_dung=?,bat_dau_du_kien=?,ket_thuc_du_kien=?,ky_thuat_vien_id=?,
                        ghi_chu=?,trang_thai=?,phien_ban=phien_ban+1 WHERE id=?
                    """, input.description, input.start, input.end, input.technicianId, input.note, status, id);
            String previous = current.start + " → " + current.end + "; "
                    + (current.technicianId == null ? "Chưa phân công" : current.technicianName + " (#" + current.technicianId + ")");
            event(db, id, current.version + 1, "DOI_LICH_PHAN_CONG", current.status, status,
                    "Trước: " + previous + ". Sau: " + scheduleText(db, input), actor.id());
            return null;
        });
    }

    public void start(AccountIdentity actor, long id, long version) throws SQLException {
        workTransition(actor, id, version, "BAT_DAU", null);
    }
    public void complete(AccountIdentity actor, long id, long version, String result) throws SQLException {
        workTransition(actor, id, version, "HOAN_THANH", text(result, 2000, true));
    }
    public void cancel(AccountIdentity actor, long id, long version, String reason) throws SQLException {
        workTransition(actor, id, version, "HUY", text(reason, 1000, true));
    }

    private void workTransition(AccountIdentity actor, long id, long version, String action, String message) throws SQLException {
        BillingSql.transaction(source, db -> {
            requireActor(db, actor, !action.equals("HUY"));
            if (!action.equals("HUY") && actor.role() != Role.KY_THUAT_VIEN) throw new SecurityException("Chỉ kỹ thuật viên được giao mới được xử lý công việc.");
            var peek = findJob(db, id, false);
            var device = lockDevice(db, peek.deviceId);
            var current = findJob(db, id, true);
            requireAssigned(actor, current);
            lockTechnicians(db, current.technicianId, null);
            requireActor(db, actor, !action.equals("HUY"));
            if (action.equals("HOAN_THANH") && current.status == JobStatus.HOAN_THANH) return null;
            if (action.equals("BAT_DAU") && current.status == JobStatus.DANG_THUC_HIEN) return null;
            if (action.equals("HUY") && current.status == JobStatus.DA_HUY) return null;
            requireVersion(current.version, version);
            LocalDateTime time = now();
            JobStatus next;
            if (action.equals("BAT_DAU")) {
                if (current.status != JobStatus.DA_PHAN_CONG) throw invalid("Chỉ được bắt đầu công việc đã phân công.");
                if (device != null && (device.status == DeviceStatus.NGUNG_SU_DUNG || device.commissioned.isAfter(time.toLocalDate())))
                    throw invalid("Thiết bị đã ngừng hoặc chưa đến ngày đưa vào sử dụng.");
                requireActiveTechnician(db, current.technicianId);
                if ((device != null && device.status == DeviceStatus.DANG_BAO_TRI) || !db.rows("""
                        SELECT id FROM cong_viec_bao_tri WHERE id<>? AND trang_thai='DANG_THUC_HIEN'
                        AND (thiet_bi_id=? OR ky_thuat_vien_id=?) LIMIT 1
                        """, r -> r.getLong(1), id, current.deviceId, current.technicianId).isEmpty())
                    throw invalid("Thiết bị hoặc kỹ thuật viên đang thực hiện một công việc khác. Hãy kết thúc công việc đó trước.");
                next = JobStatus.DANG_THUC_HIEN;
                db.execute("UPDATE cong_viec_bao_tri SET trang_thai=?,bat_dau_thuc_te=?,phien_ban=phien_ban+1 WHERE id=?", next, time, id);
                if (device != null) db.execute("UPDATE thiet_bi SET trang_thai='DANG_BAO_TRI',phien_ban=phien_ban+1 WHERE id=?", current.deviceId);
            } else if (action.equals("HOAN_THANH")) {
                if (current.status != JobStatus.DANG_THUC_HIEN) throw invalid("Chỉ được hoàn thành công việc đang thực hiện.");
                next = JobStatus.HOAN_THANH;
                db.execute("UPDATE cong_viec_bao_tri SET trang_thai=?,ket_thuc_thuc_te=?,ket_qua=?,phien_ban=phien_ban+1 WHERE id=?", next, time, message, id);
                restoreDevice(db, current.deviceId);
            } else {
                if (current.status.terminal()) throw invalid("Không thể hủy công việc đã hoàn thành.");
                next = JobStatus.DA_HUY;
                db.execute("UPDATE cong_viec_bao_tri SET trang_thai=?,ket_thuc_thuc_te=?,ly_do_huy=?,phien_ban=phien_ban+1 WHERE id=?",
                        next, current.actualStart == null ? null : time, message, id);
                if (current.status == JobStatus.DANG_THUC_HIEN) restoreDevice(db, current.deviceId);
            }
            event(db, id, current.version + 1, action, current.status, next,
                    message == null ? "Bắt đầu thực hiện bảo trì." : message, actor.id());
            return null;
        });
    }

    private static void restoreDevice(BillingSql db, Long id) throws SQLException {
        if (id == null) return;
        db.execute("UPDATE thiet_bi SET trang_thai='DANG_HOAT_DONG',phien_ban=phien_ban+1 WHERE id=?", id);
    }
    private void validateSchedule(BillingSql db, Device device, JobInput input, Long except) throws SQLException {
        if (device != null && device.status == DeviceStatus.NGUNG_SU_DUNG) throw invalid("Không lập lịch cho thiết bị đã ngừng sử dụng.");
        if (device != null && input.start.toLocalDate().isBefore(device.commissioned)) throw invalid("Lịch bảo trì phải từ ngày đưa thiết bị vào sử dụng.");
        if (input.technicianId != null) requireActiveTechnician(db, input.technicianId);
        var overlap = db.rows("SELECT id FROM cong_viec_bao_tri WHERE trang_thai IN " + OPEN
                + " AND (? IS NULL OR id<>?) AND bat_dau_du_kien<? AND ket_thuc_du_kien>?"
                + " AND (thiet_bi_id=? OR (? IS NOT NULL AND ky_thuat_vien_id=?)) LIMIT 1",
                r -> r.getLong(1), except, except, input.end, input.start, input.deviceId, input.technicianId, input.technicianId);
        if (!overlap.isEmpty()) throw invalid("Trùng lịch thiết bị hoặc kỹ thuật viên với công việc #" + overlap.get(0) + ".");
    }
    // Lock order for every mutation: equipment, work item (if any), then technician IDs ascending.
    // The equipment row protects even an empty calendar; account rows serialize work across different equipment.
    private static void lockTechnicians(BillingSql db, Long first, Long second) throws SQLException {
        var ids = new TreeSet<Long>();
        if (first != null) ids.add(first);
        if (second != null) ids.add(second);
        for (long id : ids) {
            if (db.rows("SELECT id FROM tai_khoan WHERE id=? FOR UPDATE", r -> r.getLong(1), id).isEmpty())
                throw invalid("Không tìm thấy kỹ thuật viên đã chọn.");
        }
    }
    private static void requireActiveTechnician(BillingSql db, Long id) throws SQLException {
        if (id == null || db.rows("SELECT id FROM tai_khoan WHERE id=? AND quyen='KY_THUAT_VIEN' AND trang_thai='HOAT_DONG'",
                r -> r.getLong(1), id).isEmpty()) throw invalid("Chỉ phân công cho tài khoản kỹ thuật viên đang hoạt động.");
    }
    private static void requireActor(BillingSql db, AccountIdentity actor, boolean allowTechnician) throws SQLException {
        if (actor == null || (!manager(actor) && !(allowTechnician && actor.role() == Role.KY_THUAT_VIEN)))
            throw new SecurityException("Tài khoản không có quyền thực hiện thao tác này.");
        if (db.rows("SELECT id FROM tai_khoan WHERE id=? AND quyen=? AND trang_thai='HOAT_DONG'",
                r -> r.getLong(1), actor.id(), actor.role()).isEmpty()) throw new SecurityException("Tài khoản hoặc quyền truy cập đã thay đổi.");
    }
    private static void requireAssigned(AccountIdentity actor, Job job) {
        if (!manager(actor) && !Objects.equals(job.technicianId, actor.id())) throw new NotFound();
    }
    private static Device lockDevice(BillingSql db, Long id) throws SQLException {
        if (id == null) return null;
        return db.rows(DEVICES + " WHERE id=? FOR UPDATE", MaintenanceService::device, id).stream().findFirst().orElseThrow(NotFound::new);
    }
    private static Job findJob(BillingSql db, long id, boolean lock) throws SQLException {
        // Only lock the work row; joins to account rows would violate the technician lock ordering.
        if (lock) db.rows("SELECT id FROM cong_viec_bao_tri WHERE id=? FOR UPDATE", r -> r.getLong(1), id);
        return db.rows(JOBS + " WHERE c.id=?", MaintenanceService::job, id).stream().findFirst().orElseThrow(NotFound::new);
    }
    private String scheduleText(BillingSql db, JobInput input) throws SQLException {
        String who = input.technicianId == null ? "Chưa phân công" : db.rows("SELECT ho_ten FROM tai_khoan WHERE id=?",
                r -> r.getString(1), input.technicianId).get(0) + " (#" + input.technicianId + ")";
        return input.start + " → " + input.end + "; " + who;
    }
    private void event(BillingSql db, long id, long version, String action, JobStatus before, JobStatus after, String detail, long actor) throws SQLException {
        db.insert("INSERT INTO lich_su_bao_tri(cong_viec_id,phien_ban,hanh_dong,trang_thai_truoc,trang_thai_sau,chi_tiet,nguoi_thao_tac_id,thoi_diem) VALUES (?,?,?,?,?,?,?,?)",
                id, version, action, before, after, detail, actor, now());
    }
    static DeviceInput validate(DeviceInput raw) {
        String code = text(raw.code, 32, true).toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9][A-Z0-9._-]{0,31}")) throw invalid("Mã thiết bị chỉ gồm chữ không dấu, số, dấu chấm, gạch ngang hoặc gạch dưới.");
        requireDay(raw.commissioned);
        return new DeviceInput(code, text(raw.name, 120, true), text(raw.type, 80, true), text(raw.location, 160, true),
                raw.commissioned, text(raw.note, 1000, false));
    }
    static JobInput validate(JobInput raw) {
        return validate(raw, null);
    }
    private static JobInput validate(JobInput raw, Long feedbackId) {
        if (feedbackId != null && raw.technicianId == null)
            throw invalid("Chọn kỹ thuật viên cho yêu cầu dịch vụ.");
        if (raw.deviceId == null ? feedbackId == null : raw.deviceId <= 0) throw invalid("Hãy chọn thiết bị.");
        if (raw.start == null || raw.end == null) throw invalid("Hãy nhập đủ thời gian dự kiến.");
        requireDay(raw.start.toLocalDate()); requireDay(raw.end.toLocalDate());
        var start = raw.start.truncatedTo(ChronoUnit.MILLIS);
        var end = raw.end.truncatedTo(ChronoUnit.MILLIS);
        if (!end.isAfter(start)) throw invalid("Thời điểm kết thúc phải sau thời điểm bắt đầu.");
        return new JobInput(raw.deviceId, text(raw.description, 1000, true), start, end, raw.technicianId, text(raw.note, 1000, false));
    }
    private static void requireDay(LocalDate day) {
        if (day == null || day.getYear() < 1000 || day.getYear() > 9999) throw invalid("Ngày không hợp lệ, hãy nhập năm từ 1000 đến 9999.");
    }
    private static void requireVersion(long actual, long expected) {
        if (actual != expected) throw invalid("Dữ liệu đã thay đổi. Hãy tải lại trang trước khi thao tác.");
    }
    private static String text(String raw, int max, boolean required) {
        String value = raw == null ? "" : raw.strip();
        if ((required && value.isBlank()) || value.length() > max) throw invalid("Thông tin bắt buộc không được để trống và phải dài tối đa " + max + " ký tự.");
        return value;
    }
    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
    private static SQLException duplicateCode(SQLException failure) {
        if (failure.getErrorCode() == 1062) throw invalid("Mã thiết bị đã tồn tại sau khi chuẩn hóa.");
        return failure;
    }
    private static Device device(ResultSet r) throws SQLException {
        return new Device(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),
                r.getObject(6,LocalDate.class),r.getString(7),DeviceStatus.valueOf(r.getString(8)),r.getLong(9));
    }
    private static Job job(ResultSet r) throws SQLException {
        return new Job(r.getLong(1),r.getObject(2,Long.class),r.getString(3),r.getString(4),r.getString(5),r.getString(6),
                r.getObject(7,LocalDateTime.class),r.getObject(8,LocalDateTime.class),r.getObject(9,Long.class),
                r.getString(10),r.getString(11),JobStatus.valueOf(r.getString(12)),r.getObject(13,LocalDateTime.class),
                r.getObject(14,LocalDateTime.class),r.getString(15),r.getString(16),r.getLong(17),r.getObject(18,Long.class));
    }
}
