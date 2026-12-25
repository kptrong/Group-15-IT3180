package vn.edu.hust.it3180.bluemoon.billing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;
import vn.edu.hust.it3180.bluemoon.payment.PaymentDeclarations;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "TV07_TEST_DB_URL", matches = "jdbc:mysql:.*")
class ParkingDatabaseTest {
    @Test
    void registersStopsAndBillsFromInclusiveHistory() throws Exception {
        var flyway = Flyway.configure().dataSource(System.getenv("TV07_TEST_DB_URL"), System.getenv("TV07_TEST_DB_USER"),
                System.getenv("TV07_TEST_DB_PASSWORD")).load();
        flyway.migrate();
        var source = flyway.getConfiguration().getDataSource();
        var households = new HouseholdService(source);
        var parking = new ParkingRegistrations(source);
        var setup = new ChargeSetup(source);
        var notices = new ProviderNotices(source);
        var charges = new MonthlyCharges(source, new ObjectMapper());
        var slips = new PaymentSlips(source);
        var month = YearMonth.of(2026, 12);
        var novemberStart = LocalDate.of(2026, 11, 20);
        var firstDay = month.atDay(1);
        long actor;
        long bike;
        long car;
        long firstHead;
        long secondHead;
        try (var connection = source.getConnection()) {
            var db = new BillingSql(connection);
            actor = db.insert("""
                    INSERT INTO tai_khoan(ten_dang_nhap,mat_khau_bam,quyen,trang_thai,ho_ten,tao_luc)
                    VALUES ('tv07-test','fixture','NGHIEP_VU','HOAT_DONG','TV07',UTC_TIMESTAMP(3))
                    """);
            var residents = db.rows("SELECT id FROM nhan_khau ORDER BY id LIMIT 2", row -> row.getLong(1));
            firstHead = residents.get(0);
            secondHead = residents.get(1);
            bike = db.insert("INSERT INTO loai_xe(ma_loai,ten) VALUES ('MAY','Xe máy')");
            car = db.insert("INSERT INTO loai_xe(ma_loai,ten) VALUES ('OTO','Ô tô')");
            db.execute("""
                    INSERT INTO don_gia_gui_xe(loai_xe_id,gia_thang,tu_ngay,den_ngay)
                    VALUES (?,70000,?,'2026-12-05'),(?,80000,'2026-12-05',NULL),(?,1200000,?,NULL)
                    """, bike, novemberStart, bike, car, novemberStart);
            db.execute("""
                    INSERT INTO loai_khoan_thu(ma_loai,ten,nhom,chu_ky,cach_tinh,tu_ngay)
                    VALUES ('XE','Phí gửi xe','BAT_BUOC','THANG','GUI_XE',?)
                    """, novemberStart);
            for (var utility : List.of("DIEN", "NUOC", "NET")) {
                db.execute("""
                        INSERT INTO loai_khoan_thu(ma_loai,ten,nhom,chu_ky,cach_tinh,tu_ngay)
                        VALUES (?,?,'THU_HO','THANG','THONG_BAO',?)
                        """, utility, utility, novemberStart);
                db.execute("INSERT INTO nha_cung_cap(ma_nha_cung_cap,ten) VALUES (?,?)", utility, utility);
            }
        }
        long aptA = households.createApartment("B4-402", null, null, BigDecimal.valueOf(75), novemberStart);
        long aptB = households.createApartment("B4-403", null, null, BigDecimal.valueOf(75), novemberStart);
        long homeA = households.createHousehold("BM-B4-A", aptA, firstHead, novemberStart, null, actor);
        long homeB = households.createHousehold("BM-B4-B", aptB, secondHead, novemberStart, null, actor);

        assertThatThrownBy(() -> parking.register("29B1-000.01", homeA, bike, firstDay, firstDay.minusDays(1)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Ngày cuối");
        assertThat(parking.register(" 29b1-000.01 ", homeA, bike, novemberStart, firstDay)).isEqualTo("29B1-000.01");
        assertThatThrownBy(() -> parking.register("29B1-000.01", homeB, car, firstDay, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("chồng");
        parking.register("29B1-000.01", homeA, bike, firstDay.plusDays(1), null);
        parking.register("29B1-000.02", homeA, bike, month.atDay(5), null);
        parking.register("29A-000.03", homeA, car, month.atDay(10), null);
        parking.register("29B1-000.04", homeA, bike, novemberStart, null);
        var endedInNovember = parking.search("29B1-000.04", null, null, null).get(0);
        parking.stop(endedInNovember.id(), firstDay.minusDays(1));
        assertThat(parking.search("29B1-000.04", null, null, month)).isEmpty();
        assertThat(parking.search("29B1-000.01", homeA, bike, month)).hasSize(2);

        setup.ensurePeriod(month);
        long electricity = notices.save("DIEN", "DIEN", month, "B4-DIEN-1226", "CT-CHUA-KHOP", BigDecimal.valueOf(450000));
        notices.save("NUOC", "NUOC", month, "B4-NUOC-1226", "BM-B4-A", BigDecimal.valueOf(120000));
        notices.save("NET", "NET", month, "B4-NET-1226", "BM-B4-A", BigDecimal.valueOf(200000));
        var first = charges.generate(month, "", actor);
        assertThat(first.count("TAO_MOI")).isEqualTo(3);
        assertThat(first.count("THIEU_DU_LIEU")).isEqualTo(1);
        var parkingItem = first.items().stream().filter(item -> item.fee().equals("XE")).findFirst().orElseThrow();
        assertThat(parkingItem.amount()).isEqualByComparingTo("1340000");
        var original = slips.find(parkingItem.id(), firstDay).orElseThrow();
        assertThat(original.basis()).contains("29B1-000.01", "29B1-000.02", "29A-000.03")
                .doesNotContain("29B1-000.04");

        var oneDay = parking.search("29B1-000.02", homeA, bike, null).get(0);
        assertThatThrownBy(() -> parking.stop(oneDay.id(), oneDay.start().minusDays(1)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Ngày cuối");
        parking.stop(oneDay.id(), oneDay.start());
        assertThat(parking.search("29B1-000.02", homeA, bike, month)).singleElement()
                .satisfies(row -> assertThat(row.end()).isEqualTo(row.start()));
        assertThatThrownBy(() -> parking.stop(oneDay.id(), oneDay.start().plusDays(1)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("đã có ngày cuối");

        notices.matchHousehold(electricity, homeA);
        var retry = charges.generate(month, "", actor);
        assertThat(retry.count("TAO_MOI")).isEqualTo(1);
        assertThat(retry.count("DA_CO")).isEqualTo(3);
        assertThat(slips.find(parkingItem.id(), firstDay)).contains(original);
        long electricSlip = retry.items().stream().filter(item -> item.fee().equals("DIEN")).findFirst().orElseThrow().id();
        long owner;
        try (var connection = source.getConnection()) {
            owner = new BillingSql(connection).insert("""
                    INSERT INTO tai_khoan(ten_dang_nhap,mat_khau_bam,quyen,trang_thai,ho_ten,tao_luc,nhan_khau_id)
                    VALUES ('home-a','fixture','RESIDENT','HOAT_DONG','Chủ hộ A',UTC_TIMESTAMP(3),?)
                    """, firstHead);
        }
        var payments = new PaymentDeclarations(source);
        long request = payments.submit(owner, firstDay, electricSlip, java.math.BigDecimal.valueOf(450000), "TIEN_MAT", null);
        assertThat(payments.review(request, actor, firstDay, true, null)).isTrue();
        var comparison = slips.compareMonth(month, firstDay);
        assertThat(comparison.totals().matches(comparison.listed())).isTrue();
        assertThat(comparison.totals().onBehalfCollected()).isEqualByComparingTo("450000");
        assertThat(comparison.totals().onBehalfOutstanding()).isEqualByComparingTo("320000");
        assertThat(comparison.totals().parkingOutstanding()).isEqualByComparingTo("1340000");
        assertThat(comparison.totals().collectionRate()).isEqualByComparingTo("21");
        assertThat(slips.populationAt(firstDay)).isEqualTo(new PaymentSlips.Population(2, 2));
        assertThat(slips.populationAt(novemberStart.minusDays(1))).isEqualTo(new PaymentSlips.Population(0, 0));
        var debts = slips.search(PaymentSlips.Filter.parse(null, "2026-12", "TONG_CON_PHAI_THU"), firstDay);
        assertThat(debts).hasSize(3);
        assertThat(debts.stream().map(PaymentSlips.Slip::remainingAmount).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo(comparison.totals().totalOutstanding());

        // A transition can be recorded, while billing asks for review if both ranges qualify in one month.
        var next = month.plusMonths(1);
        parking.stop(parking.search("29B1-000.01", homeA, bike, next).get(0).id(), next.atDay(10));
        parking.register("29B1-000.01", homeB, bike, next.atDay(11), next.atEndOfMonth());
        assertThat(charges.previewMonthly(next, "XE")).hasSize(2).allSatisfy(item -> {
            assertThat(item.status()).isEqualTo("THIEU_DU_LIEU");
            assertThat(item.detail()).contains("Cần đối chiếu", "29B1-000.01");
        });
        assertThat(parking.search("29B1-000.01", null, bike, next))
                .extracting(ParkingRegistrations.Registration::householdCode).containsExactly("BM-B4-B", "BM-B4-A");
        var following = next.plusMonths(1);
        parking.register("29B1-000.09", homeA, bike, following.atDay(1), following.atDay(10));
        parking.register("29B1-000.09", homeA, car, following.atDay(11), null);
        assertThat(charges.previewMonthly(following, "XE")).singleElement().satisfies(item -> {
            assertThat(item.status()).isEqualTo("THIEU_DU_LIEU");
            assertThat(item.detail()).contains("Cần đối chiếu", "29B1-000.09");
        });
        assertConcurrentOverlapAllowedOnce(parking, homeA, bike, next.atDay(1));
    }

    private static void assertConcurrentOverlapAllowedOnce(ParkingRegistrations parking, long home, long type,
                                                           LocalDate start) throws Exception {
        Callable<Boolean> register = () -> {
            try {
                parking.register("29B1-000.10", home, type, start, null);
                return true;
            } catch (IllegalArgumentException overlap) {
                assertThat(overlap).hasMessageContaining("chồng");
                return false;
            }
        };
        var pool = Executors.newFixedThreadPool(2);
        try {
            var attempts = pool.invokeAll(List.of(register, register));
            assertThat(List.of(attempts.get(0).get(), attempts.get(1).get())).containsExactlyInAnyOrder(true, false);
        } finally {
            pool.shutdownNow();
        }
    }
}
