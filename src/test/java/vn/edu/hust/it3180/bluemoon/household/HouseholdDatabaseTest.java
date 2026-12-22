package vn.edu.hust.it3180.bluemoon.household;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "TV03_TEST_DB_URL", matches = "jdbc:mysql:.*")
class HouseholdDatabaseTest {
    private static final LocalDate DECEMBER = LocalDate.of(2026, 12, 1);
    private static final LocalDate JANUARY = DECEMBER.plusMonths(1);
    private static final BigDecimal AREA = new BigDecimal("75.00");

    @Test
    void preservesDayOneDataAndFeeReferencesAcrossMovesAndConcurrentAssignment() throws Exception {
        var flyway = Flyway.configure().dataSource(System.getenv("TV03_TEST_DB_URL"), System.getenv("TV03_TEST_DB_USER"),
                System.getenv("TV03_TEST_DB_PASSWORD")).load();
        flyway.migrate();
        var dataSource = flyway.getConfiguration().getDataSource();
        var service = new HouseholdService(dataSource);
        long actor = execute(dataSource, """
                INSERT INTO tai_khoan (ten_dang_nhap, mat_khau_bam, quyen, trang_thai, ho_ten, tao_luc)
                VALUES ('tv03-test', 'fixture', 'NGHIEP_VU', 'KHOA', 'TV03', UTC_TIMESTAMP(3))
                """);
        long an = resident(dataSource, "990000000001");
        long ha = resident(dataSource, "990000000002");
        long bao = resident(dataSource, "990000000003");
        long apartment = service.createApartment("302", (short) 3, null, AREA, DECEMBER);
        long otherApartment = service.createApartment("303", null, null, AREA, DECEMBER);

        assertThatThrownBy(() -> service.createHousehold("THIEU", apartment, null, DECEMBER, null, actor))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("chủ hộ");
        assertThatThrownBy(() -> service.createHousehold("ROLLBACK", apartment, an, DECEMBER, null, 0))
                .isInstanceOf(SQLException.class);
        assertThat(service.households()).isEmpty();
        assertThat(service.apartmentDetail(apartment).occupancy()).isEmpty();
        long a = service.createHousehold(" bm-h01 ", apartment, an, DECEMBER, null, actor);
        assertThatThrownBy(() -> service.createHousehold("BM-H01", otherApartment, ha, DECEMBER, null, actor))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Mã hộ đã tồn tại");
        assertThatThrownBy(() -> service.createHousehold("BM-H02", apartment, ha, DECEMBER, null, actor))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("trùng").hasMessageContaining("Căn hộ");
        assertThatThrownBy(() -> service.createHousehold("TRUNG-NGUOI", otherApartment, an, DECEMBER, null, actor))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Nhân khẩu");
        assertThat(service.households()).extracting(HouseholdService.Household::code).containsExactly("BM-H01");

        assertThat(service.billingResidences(DECEMBER.minusDays(1))).isEmpty();
        var december = service.billingResidences(DECEMBER).get(0);
        assertThat(december.area()).isEqualByComparingTo(AREA);
        assertThat(december.memberCount()).isEqualTo(1);
        long slip = insertSlip(dataSource, december);

        service.addMember(a, ha, "Người thân", DECEMBER, actor);
        var haMembership = service.householdDetail(a, DECEMBER).members().stream()
                .filter(member -> member.residentId() == ha).findFirst().orElseThrow();
        service.changeHead(a, haMembership.id(), DECEMBER.plusDays(14), actor);
        var afterChange = service.householdDetail(a, DECEMBER.plusDays(14));
        assertHead(afterChange, DECEMBER.plusDays(13), an);
        assertHead(afterChange, DECEMBER.plusDays(14), ha);
        long anMembership = afterChange.members().stream().filter(member -> member.residentId() == an && !member.head())
                .findFirst().orElseThrow().id();
        service.removeMember(a, anMembership, DECEMBER.plusDays(20), actor);
        assertThat(service.billingResidences(DECEMBER.plusDays(19)).get(0).memberCount()).isEqualTo(2);
        assertThat(service.billingResidences(DECEMBER.plusDays(20)).get(0).memberCount()).isEqualTo(1);

        service.move(a, null, JANUARY, actor);
        var departed = service.householdDetail(a, JANUARY);
        assertHead(departed, JANUARY.minusDays(1), ha);
        assertThat(departed.members()).noneMatch(member -> member.activeAt(JANUARY));
        service.changeArea(apartment, new BigDecimal("77.25"), JANUARY);

        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var workerPool = Executors.newFixedThreadPool(2);
        try {
            var b = workerPool.submit(attempt(service, "BM-H02", apartment, bao, actor, ready, start));
            var c = workerPool.submit(attempt(service, "BM-H03", apartment, an, actor, ready, start));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(b.get(10, TimeUnit.SECONDS) ^ c.get(10, TimeUnit.SECONDS)).isTrue();
        } finally {
            workerPool.shutdownNow();
        }
        var before = service.billingResidences(JANUARY.minusDays(1));
        assertThat(before).singleElement().satisfies(row -> {
            assertThat(row.householdId()).isEqualTo(a);
            assertThat(row.end()).isEqualTo(JANUARY);
            assertThat(row.area()).isEqualByComparingTo("75.00");
        });
        var after = service.billingResidences(JANUARY);
        assertThat(after).singleElement().satisfies(row -> {
            assertThat(row.householdId()).isNotEqualTo(a);
            assertThat(row.start()).isEqualTo(JANUARY);
            assertThat(row.apartmentCode()).isEqualTo("302");
            assertThat(row.area()).isEqualByComparingTo("77.25");
        });
        assertThat(service.apartmentDetail(apartment).occupancy()).hasSize(2);
        assertThat(value(dataSource, "SELECT khoang_o_id FROM phieu_thu WHERE id = " + slip))
                .isEqualTo(december.occupancyId());
        assertThat(value(dataSource, "SELECT so_tien_goc FROM phieu_thu WHERE id = " + slip)).isEqualTo(525000);
        long newHousehold = service.createHousehold("BM-H04", otherApartment, ha, JANUARY, null, actor);
        assertHead(service.householdDetail(newHousehold, JANUARY), JANUARY, ha);
        var nextDay = JANUARY.plusDays(1);
        var firstAreaDate = nextDay.plusDays(2);
        long apartment304 = service.createApartment("304", null, null, AREA, firstAreaDate);
        service.move(newHousehold, apartment304, nextDay, actor);
        var moved = service.householdDetail(newHousehold, nextDay);
        assertThat(moved.residence().apartmentCode()).isEqualTo("304");
        assertThat(moved.residence().area()).isNull();
        assertHead(moved, nextDay, ha);

        var earlierArea = new BigDecimal("70.00");
        service.changeArea(apartment304, earlierArea, nextDay);
        assertThatThrownBy(() -> service.changeArea(apartment304, AREA, nextDay))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.changeArea(apartment304, AREA, nextDay.plusDays(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(service.apartmentDetail(apartment304).areas()).containsExactly(
                new HouseholdService.Area(AREA, firstAreaDate, null),
                new HouseholdService.Area(earlierArea, nextDay, firstAreaDate));
        assertThat(service.householdDetail(newHousehold, nextDay).residence().area()).isEqualByComparingTo(earlierArea);
        assertThat(service.householdDetail(newHousehold, firstAreaDate).residence().area()).isEqualByComparingTo(AREA);

        assertThatThrownBy(() -> service.renameApartment(apartment, " 303 "))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Mã căn đã tồn tại.");
        assertThatThrownBy(() -> service.renameHousehold(a, " bm-h04 "))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Mã hộ đã tồn tại.");
        assertThatThrownBy(() -> service.renameHousehold(a, " "))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("từ 1 đến 32 ký tự");
        var slips = new PaymentSlips(dataSource);
        var originalSlip = slips.find(slip, DECEMBER).orElseThrow();
        var originalApartment = service.apartmentDetail(apartment);
        service.renameApartment(apartment, " 302-a ");
        service.renameHousehold(a, " bm-h01-moi ");
        assertThat(service.lookupByCode("BM-H01", DECEMBER)).isEmpty();
        assertThat(service.lookupByCode("BM-H01-MOI", DECEMBER)).hasValueSatisfying(found -> {
            assertThat(found.householdId()).isEqualTo(a);
            assertThat(found.residence().occupancyId()).isEqualTo(december.occupancyId());
            assertThat(found.residence().apartmentCode()).isEqualTo("302-A");
        });
        var renamedApartment = service.apartmentDetail(apartment);
        assertThat(renamedApartment.apartment().id()).isEqualTo(apartment);
        assertThat(renamedApartment.apartment().code()).isEqualTo("302-A");
        assertThat(renamedApartment.areas()).isEqualTo(originalApartment.areas());
        assertThat(service.householdDetail(a, JANUARY.minusDays(1)).members()).isEqualTo(departed.members());
        assertThat(slips.find(slip, DECEMBER)).hasValueSatisfying(found -> {
            assertThat(found.householdCode()).isEqualTo("BM-H01-MOI");
            assertThat(found).usingRecursiveComparison().ignoringFields("householdCode").isEqualTo(originalSlip);
        });
    }

    private static void assertHead(HouseholdService.HouseholdDetail detail, LocalDate date, long residentId) {
        assertThat(detail.members().stream().filter(member -> member.head() && member.activeAt(date)))
                .extracting(HouseholdService.Member::residentId).containsExactly(residentId);
    }

    private static Callable<Boolean> attempt(HouseholdService service, String code, long apartment, long resident,
                                             long actor, CountDownLatch ready, CountDownLatch start) {
        return () -> {
            ready.countDown();
            assertThat(start.await(10, TimeUnit.SECONDS)).isTrue();
            try {
                service.createHousehold(code, apartment, resident, JANUARY, null, actor);
                return true;
            } catch (IllegalArgumentException conflict) {
                assertThat(conflict).hasMessageContaining("Căn hộ").hasMessageContaining("trùng");
                return false;
            }
        };
    }

    private static long insertSlip(DataSource dataSource, HouseholdService.BillingResidence residence) throws SQLException {
        long type = execute(dataSource, """
                INSERT INTO loai_khoan_thu (ma_loai, ten, nhom, chu_ky, cach_tinh, tu_ngay)
                VALUES ('TV03-QL', 'Phí quản lý', 'BAT_BUOC', 'THANG', 'DIEN_TICH', '2026-12-01')
                """);
        long month = execute(dataSource, "INSERT INTO ky_thu (loai_ky, nam, thang) VALUES ('THANG', 2026, 12)");
        return execute(dataSource, """
                INSERT INTO phieu_thu (ho_khau_id, loai_khoan_thu_id, ky_thu_id, khoang_o_id, ngay_xet,
                    so_tien_goc, so_tien_hien_hanh, can_cu_goc, han_nop, trang_thai, tao_luc)
                VALUES (%d, %d, %d, %d, '2026-12-01', 525000, 525000, JSON_OBJECT('dienTich', 75),
                    '2026-12-31', 'CHUA_THU', UTC_TIMESTAMP(3))
                """.formatted(residence.householdId(), type, month, residence.occupancyId()));
    }

    private static long resident(DataSource dataSource, String identity) throws SQLException {
        return value(dataSource, "SELECT id FROM nhan_khau WHERE so_dinh_danh = '" + identity + "'");
    }

    private static long value(DataSource dataSource, String sql) throws SQLException {
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement();
             var rows = statement.executeQuery(sql)) {
            assertThat(rows.next()).isTrue();
            return rows.getLong(1);
        }
    }

    private static long execute(DataSource dataSource, String sql) throws SQLException {
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.executeUpdate(sql, java.sql.Statement.RETURN_GENERATED_KEYS);
            try (var keys = statement.getGeneratedKeys()) {
                assertThat(keys.next()).isTrue();
                return keys.getLong(1);
            }
        }
    }
}
