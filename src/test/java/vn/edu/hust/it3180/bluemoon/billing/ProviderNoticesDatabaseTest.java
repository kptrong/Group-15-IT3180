package vn.edu.hust.it3180.bluemoon.billing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "TV04_TEST_DB_URL", matches = "jdbc:mysql:.*")
class ProviderNoticesDatabaseTest {
    @Test
    void matchesElectricityAndBackfillsOnlyItsSlipWhileRejectingASecondSource() throws Exception {
        var flyway = Flyway.configure().dataSource(System.getenv("TV04_TEST_DB_URL"),
                System.getenv("TV04_TEST_DB_USER"), System.getenv("TV04_TEST_DB_PASSWORD")).load();
        flyway.migrate();
        var source = flyway.getConfiguration().getDataSource();
        var householdService = new HouseholdService(source);
        var setup = new ChargeSetup(source);
        var notices = new ProviderNotices(source);
        var json = new ObjectMapper();
        var generation = new MonthlyCharges(source, json);
        var slips = new PaymentSlips(source);
        var month = YearMonth.of(2026, 12);
        var moveIn = LocalDate.of(2026, 11, 20);
        var filter = PaymentSlips.Filter.parse("BM-B4-A", month.toString(), null);
        long actor;
        long resident;
        try (var connection = source.getConnection()) {
            var db = new BillingSql(connection);
            actor = db.insert("""
                    INSERT INTO tai_khoan(ten_dang_nhap,mat_khau_bam,quyen,trang_thai,ho_ten,tao_luc)
                    VALUES ('tv04-test','fixture','CAP_TAI_KHOAN','HOAT_DONG','TV04',UTC_TIMESTAMP(3))
                    """);
            resident = db.rows("SELECT id FROM nhan_khau WHERE so_dinh_danh='990000000001'", row -> row.getLong(1)).get(0);
            for (var service : List.of("DIEN", "NUOC", "NET")) {
                db.execute("""
                        INSERT INTO loai_khoan_thu(ma_loai,ten,nhom,chu_ky,cach_tinh,tu_ngay)
                        VALUES (?,?,'THU_HO','THANG','THONG_BAO',?)
                        """, service, service, month.atDay(1));
                db.execute("INSERT INTO nha_cung_cap(ma_nha_cung_cap,ten) VALUES (?,?)", "NCC-" + service, service);
            }
        }
        long apartment = householdService.createApartment("B4-402", null, null, BigDecimal.valueOf(75), moveIn);
        long household = householdService.createHousehold("BM-B4-A", apartment, resident, moveIn, null, actor);
        setup.ensurePeriod(month);
        long electricity = notices.save("NCC-DIEN", "DIEN", month, "B4-DIEN-1226", "CT-CHUA-KHOP", BigDecimal.valueOf(450000));
        notices.save("NCC-NUOC", "NUOC", month, "B4-NUOC-1226", "BM-B4-A", BigDecimal.valueOf(120000));
        notices.save("NCC-NET", "NET", month, "B4-NET-1226", "BM-B4-A", BigDecimal.valueOf(200000));
        var pending = notices.findLine(electricity).orElseThrow();
        assertThat(pending.status()).isEqualTo("CHO_DOI_CHIEU");
        assertThat(pending.householdCode()).isNull();

        var first = generation.generate(month, "", actor);
        assertThat(first.count("TAO_MOI")).isEqualTo(2);
        assertThat(first.count("THIEU_DU_LIEU")).isEqualTo(1);
        assertThat(first.items()).filteredOn(item -> item.status().equals("THIEU_DU_LIEU")).singleElement()
                .satisfies(item -> assertThat(item.detail()).contains("B4-DIEN-1226", "CT-CHUA-KHOP"));
        var originals = slips.search(filter, month.atEndOfMonth());
        assertThat(originals).extracting(PaymentSlips.Slip::typeCode).containsExactlyInAnyOrder("NUOC", "NET");
        assertThat(originals.stream().map(PaymentSlips.Slip::currentAmount).map(BigDecimal::intValueExact))
                .containsExactlyInAnyOrder(120000, 200000);

        assertThat(notices.matchHousehold(electricity, household)).isEqualTo("BM-B4-A");
        var selected = notices.findLine(electricity).orElseThrow();
        assertThat(selected.status()).isEqualTo("DA_CHON");
        assertThat(selected.householdCode()).isEqualTo("BM-B4-A");
        assertThat(selected).usingRecursiveComparison().ignoringFields("status", "householdCode").isEqualTo(pending);

        var retry = generation.generate(month, "", actor);
        assertThat(retry.count("TAO_MOI")).isEqualTo(1);
        assertThat(retry.count("DA_CO")).isEqualTo(2);
        var newSlip = retry.items().stream().filter(item -> item.status().equals("TAO_MOI")).findFirst().orElseThrow();
        assertThat(newSlip.fee()).isEqualTo("DIEN");
        assertThat(newSlip.amount()).isEqualByComparingTo("450000");
        var electricSlip = slips.find(newSlip.id(), month.atEndOfMonth()).orElseThrow();
        var basis = json.readTree(electricSlip.basis());
        assertThat(basis.required("ma_thong_bao").asText()).isEqualTo("B4-DIEN-1226");
        assertThat(basis.required("dong_id").asLong()).isEqualTo(electricity);
        assertThat(slips.search(filter, month.atEndOfMonth())).containsAll(originals).contains(electricSlip).hasSize(3);
        assertThat(generation.generate(month, "", actor).count("DA_CO")).isEqualTo(3);
        assertThat(slips.search(filter, month.atEndOfMonth())).containsAll(originals).contains(electricSlip).hasSize(3);

        long conflict = notices.save("NCC-DIEN", "DIEN", month, "B4-DIEN-TRUNG", "CT-KHAC", BigDecimal.valueOf(460000));
        var beforeConflict = notices.findLine(conflict).orElseThrow();
        assertThatThrownBy(() -> notices.matchHousehold(conflict, household))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("#" + electricity);
        assertThat(notices.findLine(conflict)).contains(beforeConflict);
        assertThat(notices.findLine(electricity)).contains(selected);
        assertThatThrownBy(() -> notices.save("NCC-DIEN", "DIEN", month, "B4-DIEN-TRUNG-2", "BM-B4-A",
                BigDecimal.valueOf(460000))).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("#" + electricity);
        assertThat(notices.listNotices()).hasSize(4);
    }
}
