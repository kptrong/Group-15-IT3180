package vn.edu.hust.it3180.bluemoon.billing;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService.HouseholdAtDate;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;
import vn.edu.hust.it3180.bluemoon.resident.ResidentService;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "TV03_DAY4_TEST_DB_URL", matches = "jdbc:mysql:.*")
class HouseholdDayFourDatabaseTest {
    private static final YearMonth MONTH = YearMonth.of(2026, 12);
    private static final LocalDate START = LocalDate.of(2026, 11, 20);
    private static final LocalDate DEPARTURE = LocalDate.of(2027, 1, 1);

    @Test
    void resolvesVehicleAndNoticeHouseholdsAndPreservesHistoryAfterApartmentIsReassigned() throws Exception {
        var flyway = Flyway.configure().dataSource(System.getenv("TV03_DAY4_TEST_DB_URL"),
                System.getenv("TV03_DAY4_TEST_DB_USER"), System.getenv("TV03_DAY4_TEST_DB_PASSWORD")).load();
        flyway.migrate();
        var source = flyway.getConfiguration().getDataSource();
        var households = new HouseholdService(source);
        var residents = new ResidentService(source);
        var charges = new MonthlyCharges(source, new ObjectMapper());
        var payments = new PaymentSlips(source);
        try (var connection = source.getConnection()) {
            var db = new BillingSql(connection);
            assertThat(households.households()).isEmpty();
            long actor = db.insert("""
                    INSERT INTO tai_khoan(ten_dang_nhap,mat_khau_bam,quyen,trang_thai,ho_ten,tao_luc)
                    VALUES ('tv03-day4','fixture','NGHIEP_VU','KHOA','TV03',UTC_TIMESTAMP(3))
                    """);
            var head = residents.lookupForHousehold("990000000001", null).get(0).resident();
            var edgeHead = residents.lookupForHousehold("990000000002", null).get(0).resident();
            long standardApartment = households.createApartment("B4-402", null, null, new BigDecimal("75"), START);
            long edgeApartment = households.createApartment("B4-403", null, null, new BigDecimal("75"), START);
            long standardId = households.createHousehold("BM-B4-A", standardApartment, head.id(), START, null, actor);
            long edgeId = households.createHousehold("BM-B4-B", edgeApartment, edgeHead.id(), START, null, actor);

            var standard = households.lookupByCode(" bm-b4-a ", MONTH.atDay(1)).orElseThrow();
            var edge = households.lookupByCode("BM-B4-B", MONTH.atDay(1)).orElseThrow();
            assertThat(standard.householdId()).isEqualTo(standardId);
            assertThat(standard.residence().apartmentCode()).isEqualTo("B4-402");
            assertThat(standard.residence().start()).isEqualTo(START);
            assertThat(households.householdDetail(standardId, MONTH.atDay(1)).members()).singleElement()
                    .satisfies(member -> {
                        assertThat(member.head()).isTrue();
                        assertThat(member.residentId()).isEqualTo(head.id());
                    });
            assertThat(households.lookupByCode("BM-B4-A", START.minusDays(1)).orElseThrow().residence()).isNull();
            assertThat(households.lookupByCode("BM-B4-MISSING", MONTH.atDay(1))).isEmpty();
            assertThat(edge.householdId()).isEqualTo(edgeId);

            long bike = vehicleClass(db, "MAY", 70000);
            long car = vehicleClass(db, "OTO", 1200000);
            createFee(db, "XE", "BAT_BUOC", "GUI_XE");
            register(db, standard.householdId(), bike, "B4-TEST-01", START, null);
            register(db, standard.householdId(), bike, "B4-TEST-02", MONTH.atDay(5), null);
            register(db, standard.householdId(), car, "B4-TEST-03", MONTH.atDay(10), null);
            register(db, standard.householdId(), bike, "B4-TEST-04", START, MONTH.atDay(1).minusDays(1));

            long provider = db.insert("INSERT INTO nha_cung_cap(ma_nha_cung_cap,ten) VALUES ('B4-TEST','Nguồn thử')");
            long period = db.insert("INSERT INTO ky_thu(loai_ky,nam,thang) VALUES ('THANG',2026,12)");
            long electric = createFee(db, "DIEN", "THU_HO", "THONG_BAO");
            long water = createFee(db, "NUOC", "THU_HO", "THONG_BAO");
            long internet = createFee(db, "INTERNET", "THU_HO", "THONG_BAO");
            long electricLine = notice(db, provider, period, electric, "B4-DIEN-A", standard, 450000);
            long waterLine = notice(db, provider, period, water, "B4-NUOC-A", standard, 120000);
            long internetLine = notice(db, provider, period, internet, "B4-INTERNET-A", standard, 200000);
            long oldLine = notice(db, provider, period, electric, "B4-DIEN-B", edge, 42000);

            var batch = charges.generate(MONTH, "", actor);
            assertThat(batch.count("TAO_MOI")).isEqualTo(5);
            assertThat(batch.needsAttention()).isZero();
            long parkingSlip = slip(batch, "BM-B4-A", "XE", 1340000);
            long electricSlip = slip(batch, "BM-B4-A", "DIEN", 450000);
            long waterSlip = slip(batch, "BM-B4-A", "NUOC", 120000);
            long internetSlip = slip(batch, "BM-B4-A", "INTERNET", 200000);
            long oldSlip = slip(batch, "BM-B4-B", "DIEN", 42000);
            assertThat(db.rows("""
                    SELECT d.ho_khau_id FROM chi_tiet_phi_gui_xe x
                    JOIN dang_ky_gui_xe d ON d.id=x.dang_ky_gui_xe_id WHERE x.phieu_thu_id=?
                    """, row -> row.getLong(1), parkingSlip)).containsExactly(standardId, standardId, standardId);
            assertThat(db.rows("""
                    SELECT dong_thong_bao_id FROM phieu_thu WHERE id IN (?, ?, ?)
                    """, row -> row.getLong(1), electricSlip, waterSlip, internetSlip))
                    .containsExactlyInAnyOrder(electricLine, waterLine, internetLine);

            households.move(edgeId, null, DEPARTURE, actor);
            long newHead = residents.save(null, "Phạm Ngọc Mai", "990000000004", LocalDate.of(1988, 6, 15), null, null);
            long newId = households.createHousehold("BM-B4-C", edgeApartment, newHead, DEPARTURE, null, actor);
            var before = households.lookupByCode("BM-B4-B", DEPARTURE.minusDays(1)).orElseThrow();
            var after = households.lookupByCode("BM-B4-B", DEPARTURE).orElseThrow();
            assertThat(before.householdId()).isEqualTo(edgeId);
            assertThat(before.residence().apartmentCode()).isEqualTo("B4-403");
            assertThat(before.residence().occupancyId()).isEqualTo(edge.residence().occupancyId());
            assertThat(before.residence().end()).isEqualTo(DEPARTURE);
            assertThat(after.householdId()).isEqualTo(edgeId);
            assertThat(after.residence()).isNull();
            assertThat(households.lookupByCode("BM-B4-C", DEPARTURE).orElseThrow().residence().apartmentId())
                    .isEqualTo(edgeApartment);
            assertThat(households.apartmentDetail(edgeApartment).occupancy())
                    .extracting(HouseholdService.Occupancy::householdId).containsExactly(newId, edgeId);
            assertThat(payments.find(oldSlip, DEPARTURE)).hasValueSatisfying(value -> {
                assertThat(value.householdCode()).isEqualTo("BM-B4-B");
                assertThat(value.originalAmount()).isEqualByComparingTo("42000");
                assertThat(value.basis()).contains("B4-DIEN-B");
            });
            assertThat(db.rows("""
                    SELECT d.ho_khau_id FROM dong_thong_bao_thu_ho d
                    JOIN phieu_thu p ON p.dong_thong_bao_id=d.id WHERE d.id=? AND p.id=?
                    """, row -> row.getLong(1), oldLine, oldSlip)).containsExactly(edgeId);
            var replay = charges.generate(MONTH, "", actor);
            assertThat(replay.count("DA_CO")).isEqualTo(5);
            assertThat(replay.items()).extracting(MonthlyCharges.Item::id)
                    .containsExactlyInAnyOrder(parkingSlip, electricSlip, waterSlip, internetSlip, oldSlip);
            System.out.printf("TV03 Day 4 | head=%d BM-B4-A=%d B4-402=%d occupancy=%d "
                            + "BM-B4-B=%d B4-403=%d occupancy=%d BM-B4-C=%d "
                            + "XE=%d DIEN=%d NUOC=%d INTERNET=%d oldNotice=%d oldSlip=%d%n",
                    head.id(), standardId, standardApartment, standard.residence().occupancyId(),
                    edgeId, edgeApartment, before.residence().occupancyId(), newId,
                    parkingSlip, electricSlip, waterSlip, internetSlip, oldLine, oldSlip);
        }
    }

    private static long createFee(BillingSql db, String code, String group, String method) throws SQLException {
        return db.insert("""
                INSERT INTO loai_khoan_thu(ma_loai,ten,nhom,chu_ky,cach_tinh,tu_ngay)
                VALUES (?,?,?,'THANG',?,?)
                """, code, code, group, method, START);
    }

    private static long vehicleClass(BillingSql db, String code, long rate) throws SQLException {
        long id = db.insert("INSERT INTO loai_xe(ma_loai,ten) VALUES (?,?)", code, code);
        db.execute("INSERT INTO don_gia_gui_xe(loai_xe_id,gia_thang,tu_ngay) VALUES (?,?,?)", id, rate, START);
        return id;
    }

    private static void register(BillingSql db, long household, long kind, String plate, LocalDate start, LocalDate end)
            throws SQLException {
        long vehicle = db.insert("INSERT INTO phuong_tien(bien_so) VALUES (?)", plate);
        db.execute("""
                INSERT INTO dang_ky_gui_xe(phuong_tien_id,ho_khau_id,loai_xe_id,tu_ngay,den_ngay)
                VALUES (?,?,?,?,?)
                """, vehicle, household, kind, start, end);
    }

    private static long notice(BillingSql db, long provider, long period, long service, String code,
                               HouseholdAtDate household, long amount) throws SQLException {
        long id = db.insert("""
                INSERT INTO thong_bao_thu_ho(nha_cung_cap_id,loai_khoan_thu_id,ky_thu_id,ma_thong_bao,phien_ban,nhan_luc)
                VALUES (?,?,?,?,1,UTC_TIMESTAMP(3))
                """, provider, service, period, code);
        return db.insert("""
                INSERT INTO dong_thong_bao_thu_ho(thong_bao_id,so_dong,ma_doi_chieu,ho_khau_id,so_tien_nguon,trang_thai)
                VALUES (?,1,?,?,?,'DA_CHON')
                """, id, household.householdCode(), household.householdId(), amount);
    }

    private static long slip(MonthlyCharges.Result batch, String household, String fee, long amount) {
        List<MonthlyCharges.Item> matches = batch.items().stream()
                .filter(item -> item.household().equals(household) && item.fee().equals(fee)).toList();
        assertThat(matches).hasSize(1);
        var item = matches.get(0);
        assertThat(item.status()).isEqualTo("TAO_MOI");
        assertThat(item.amount()).isEqualByComparingTo(BigDecimal.valueOf(amount));
        return item.id();
    }
}
