package vn.edu.hust.it3180.bluemoon.billing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import javax.sql.DataSource;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

@Service
public class MonthlyCharges {
    private final DataSource source;
    private final ObjectMapper json;

    public MonthlyCharges(DataSource source, ObjectMapper json) {
        this.source = source;
        this.json = json;
    }

    public record Item(String household, String fee, Long id, String status, String detail) {}
    public record Result(long run, List<Item> items) {
        public long count(String status) {
            return items.stream().filter(i -> i.status.equals(status)).count();
        }
    }
    private record Fee(long id, String code, String method) {}
    private record Home(long id, String code) {}
    private record Vehicle(long registration, Long priceId, String plate, String type, BigDecimal price,
                           String start, String end, boolean otherHome) {}
    private record Bill(BigDecimal amount, Object basis, Long stay, Long notice, LocalDate due, List<Vehicle> cars) {}

    static BigDecimal areaAmount(BigDecimal area, BigDecimal rate) {
        if (area == null) throw new IllegalArgumentException("Thiếu diện tích căn hộ.");
        if (rate == null) throw new IllegalArgumentException("Thiếu đơn giá theo diện tích.");
        return area.multiply(rate).setScale(0, RoundingMode.HALF_UP);
    }

    public Result generate(YearMonth month, String feeCode, long operator) throws SQLException {
        if (month.getYear() < 1000 || month.getYear() > 9999)
            throw new IllegalArgumentException("Năm phải từ 1000 đến 9999.");
        LocalDate day = month.atDay(1), end = month.atEndOfMonth();
        try (var connection = source.getConnection()) {
            connection.setTransactionIsolation(java.sql.Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            var db = new BillingSql(connection);
            try {
                // The unique period row serializes generation for the same month, including retries.
                db.execute("INSERT INTO ky_thu(loai_ky,nam,thang) VALUES ('THANG',?,?) ON DUPLICATE KEY UPDATE id=id",
                        month.getYear(), month.getMonthValue());
                long period = db.rows("SELECT id FROM ky_thu WHERE loai_ky='THANG' AND nam=? AND thang=? FOR UPDATE",
                        r -> r.getLong(1), month.getYear(), month.getMonthValue()).get(0);
                var fees = db.rows("""
                        SELECT id,ma_loai,cach_tinh FROM loai_khoan_thu
                        WHERE chu_ky='THANG' AND cach_tinh IN ('DIEN_TICH','GUI_XE','THONG_BAO')
                        AND tu_ngay<=? AND (den_ngay IS NULL OR den_ngay>?) AND (?='' OR ma_loai=?)
                        ORDER BY id
                        """, r -> new Fee(r.getLong(1), r.getString(2), r.getString(3)), day, day, feeCode, feeCode);
                if (fees.isEmpty()) throw new IllegalArgumentException("Không có loại phí tháng phù hợp có hiệu lực trong kỳ.");
                long run = db.insert("""
                        INSERT INTO lan_sinh_phieu(ky_thu_id,nguon,pham_vi,kich_hoat_boi_id,bat_dau_luc,trang_thai)
                        VALUES (?,'THU_CONG',?,?,NOW(3),'DANG_CHAY')
                        """, period, fees.size()==1 && fees.get(0).method.equals("GUI_XE") ? "GUI_XE" : "TAT_CA", operator);
                var items = new ArrayList<Item>();
                for (var fee : fees) {
                    generateFee(db, fee, period, run, operator, day, end, items);
                }
                var result = new Result(run, List.copyOf(items));
                db.execute("UPDATE lan_sinh_phieu SET trang_thai=?,ket_thuc_luc=NOW(3) WHERE id=?",
                        result.count("THIEU_DU_LIEU") > 0 ? "CO_LOI" : "HOAN_TAT", run);
                connection.commit();
                return result;
            } catch (RuntimeException | SQLException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    private void generateFee(BillingSql db, Fee fee, long period, long run, long operator,
                             LocalDate day, LocalDate end, List<Item> items) throws SQLException {
        String candidates = switch (fee.method) {
            case "DIEN_TICH" -> "SELECT ho_khau_id FROM khoang_o WHERE tu_ngay<=? AND (den_ngay IS NULL OR den_ngay>?)";
            case "GUI_XE" -> "SELECT ho_khau_id FROM dang_ky_gui_xe WHERE tu_ngay<=? AND (den_ngay IS NULL OR den_ngay>=?)";
            default -> """
                    SELECT d.ho_khau_id FROM dong_thong_bao_thu_ho d JOIN thong_bao_thu_ho t ON t.id=d.thong_bao_id
                    WHERE t.ky_thu_id=? AND t.loai_khoan_thu_id=? AND d.trang_thai<>'DA_THAY_THE'
                    """;
        };
        boolean notice = fee.method.equals("THONG_BAO");
        var homes = db.rows("SELECT id,ma_ho FROM ho_khau WHERE id IN (" + candidates + """
                 UNION SELECT ho_khau_id FROM phieu_thu WHERE ky_thu_id=? AND loai_khoan_thu_id=?) ORDER BY id
                """, r -> new Home(r.getLong(1), r.getString(2)),
                notice ? period : fee.method.equals("GUI_XE") ? end : day, notice ? fee.id : day, period, fee.id);
        if (notice) {
            items.addAll(db.rows("""
                    SELECT t.ma_thong_bao,d.so_dong,d.ma_doi_chieu FROM dong_thong_bao_thu_ho d
                    JOIN thong_bao_thu_ho t ON t.id=d.thong_bao_id WHERE t.ky_thu_id=? AND t.loai_khoan_thu_id=?
                    AND d.ho_khau_id IS NULL AND d.trang_thai<>'DA_THAY_THE'
                    """, r -> new Item("Chưa đối chiếu", fee.code, null, "THIEU_DU_LIEU",
                    "Thiếu ID hộ ở thông báo " + r.getString(1) + ", dòng " + r.getInt(2)
                            + ", mã " + Objects.toString(r.getString(3), "—")), period, fee.id));
        }
        for (var home : homes) {
            var existing = db.rows("""
                    SELECT id,can_cu_goc FROM phieu_thu WHERE ho_khau_id=? AND loai_khoan_thu_id=? AND ky_thu_id=?
                    """, r -> new Item(home.code, fee.code, r.getLong(1), "DA_CO", r.getString(2)), home.id, fee.id, period);
            Item item;
            if (!existing.isEmpty()) item = existing.get(0);
            else {
                try {
                    Bill bill = switch (fee.method) {
                        case "DIEN_TICH" -> area(db, fee, home, day, end);
                        case "GUI_XE" -> parking(db, home, day, end);
                        default -> utility(db, fee, home, period, end);
                    };
                    if (bill.amount.signum() == 0 && fee.method.equals("THONG_BAO"))
                        item = new Item(home.code, fee.code, null, "MIEN", "Số tiền thông báo bằng 0 đồng.");
                    else {
                        if (bill.amount.signum() <= 0 || bill.amount.precision() > 16)
                            throw new IllegalArgumentException("Số tiền ngoài phạm vi phiếu thu.");
                        String basis = encode(bill.basis);
                        long id = db.insert("""
                                INSERT INTO phieu_thu(ho_khau_id,loai_khoan_thu_id,ky_thu_id,khoang_o_id,
                                dong_thong_bao_id,ngay_xet,so_tien_goc,so_tien_hien_hanh,can_cu_goc,han_nop,
                                trang_thai,tao_boi_id,tao_luc) VALUES (?,?,?,?,?,?,?,?,?,?,'CHUA_THU',?,NOW(3))
                                """, home.id, fee.id, period, bill.stay, bill.notice, day, bill.amount, bill.amount,
                                basis, bill.due, operator);
                        for (var car : bill.cars)
                            db.execute("""
                                    INSERT INTO chi_tiet_phi_gui_xe(phieu_thu_id,dang_ky_gui_xe_id,don_gia_gui_xe_id,
                                    bien_so_goc,ma_loai_xe_goc,gia_goc) VALUES (?,?,?,?,?,?)
                                    """, id, car.registration, car.priceId, car.plate, car.type, car.price);
                        item = new Item(home.code, fee.code, id, "TAO_MOI", basis);
                    }
                } catch (IllegalArgumentException invalid) {
                    item = new Item(home.code, fee.code, null, "THIEU_DU_LIEU", invalid.getMessage());
                }
            }
            db.execute("""
                    INSERT INTO ket_qua_sinh_phieu(lan_sinh_id,ho_khau_id,loai_khoan_thu_id,phieu_thu_id,
                    ket_qua,chi_tiet,ghi_luc) VALUES (?,?,?,?,?,?,NOW(3))
                    """, run, home.id, fee.id, item.id, item.status, item.id == null ? item.detail : null);
            items.add(item);
        }
    }

    private Bill area(BillingSql db, Fee fee, Home home, LocalDate day, LocalDate end) throws SQLException {
        record Area(long stay, String apartment, BigDecimal size) {}
        var areas = db.rows("""
                SELECT k.id,c.ma_can,a.dien_tich_m2 FROM khoang_o k JOIN can_ho c ON c.id=k.can_ho_id
                LEFT JOIN dien_tich_can_ho a ON a.can_ho_id=c.id AND a.tu_ngay<=? AND (a.den_ngay IS NULL OR a.den_ngay>?)
                WHERE k.ho_khau_id=? AND k.tu_ngay<=? AND (k.den_ngay IS NULL OR k.den_ngay>?)
                """, r -> new Area(r.getLong(1), r.getString(2), r.getBigDecimal(3)), day, day, home.id, day, day);
        if (areas.size()!=1) throw new IllegalArgumentException("Cư trú hoặc diện tích chồng lấn tại ngày đầu tháng.");
        var area = areas.get(0);
        var rates = db.rows("""
                SELECT don_gia FROM don_gia_phi WHERE loai_khoan_thu_id=? AND tu_ngay<=? AND (den_ngay IS NULL OR den_ngay>?)
                """, r -> r.getBigDecimal(1), fee.id, day, day);
        if (rates.size()>1) throw new IllegalArgumentException("Đơn giá theo diện tích chồng lấn.");
        BigDecimal rate = rates.isEmpty() ? null : rates.get(0);
        BigDecimal amount = areaAmount(area.size, rate);
        return new Bill(amount, Map.of("cach_tinh", fee.method, "ma_can", area.apartment,
                "dien_tich_m2", area.size, "don_gia_vnd_m2", rate, "so_tien", amount), area.stay, null, end, List.of());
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
        if (lines.size()!=1) throw new IllegalArgumentException("Có nhiều dòng thông báo cho cùng hộ, dịch vụ và kỳ.");
        var line = lines.get(0);
        if (!line.status.equals("DA_CHON") || line.amount == null)
            throw new IllegalArgumentException("Kiểm tra số tiền và đối chiếu dòng " + line.id + " của " + line.ref + ".");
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
