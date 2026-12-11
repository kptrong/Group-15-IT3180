package vn.edu.hust.it3180.bluemoon.billing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Kiểm thử tích hợp TV05 bằng dữ liệu thật qua TV03 (HouseholdService),
 * TV04 (ChargeSetup), TV05 (MonthlyCharges) và bàn giao TV06 (PaymentSlips).
 */
@EnabledIfEnvironmentVariable(named = "TV05_INTEGRATION_DB_URL", matches = ".+")
class MonthlyChargesIntegrationTest {
    @Test
    void backfillsMissingAreaAndHandsOffMonthlySlipsToTv06() throws Exception {
        var flyway = Flyway.configure().dataSource(
                System.getenv("TV05_INTEGRATION_DB_URL"),
                System.getenv("TV05_INTEGRATION_DB_USER"),
                System.getenv("TV05_INTEGRATION_DB_PASSWORD")).load();
        flyway.migrate();
        var source = flyway.getConfiguration().getDataSource();

        var households = new HouseholdService(source);
        var setup = new ChargeSetup(source);
        var json = new ObjectMapper();
        var charges = new MonthlyCharges(source, json);
        var slips = new PaymentSlips(source);

        var dec2026 = YearMonth.of(2026, 12);
        var decStart = LocalDate.of(2026, 12, 1);
        var decEnd = LocalDate.of(2026, 12, 31);
        var moveIn = LocalDate.of(2026, 11, 1);

        long adminId;
        long headResidentId;
        long secondResidentId;
        try (var connection = source.getConnection()) {
            var db = new BillingSql(connection);
            assertThat(db.rows("SELECT COUNT(*) FROM ho_khau", r -> r.getInt(1))).containsExactly(0);
            adminId = db.insert("""
                    INSERT INTO tai_khoan(ten_dang_nhap,mat_khau_bam,quyen,trang_thai,ho_ten,tao_luc)
                    VALUES ('tv05-int-admin','locked','CAP_TAI_KHOAN','HOAT_DONG','TV05 Integration',UTC_TIMESTAMP(3))
                    """);
            headResidentId = db.rows("SELECT id FROM nhan_khau WHERE so_dinh_danh = '990000000001'",
                    r -> r.getLong(1)).get(0);
            secondResidentId = db.rows("SELECT id FROM nhan_khau WHERE so_dinh_danh = '990000000002'",
                    r -> r.getLong(1)).get(0);
        }

        // 1. TV03: tạo căn 302 (75 m²) và hộ BM-H01 từ cư dân giả đã lưu, cư trú trước đầu kỳ.
        long apt302 = households.createApartment("302", (short) 3, "Tòa A", new BigDecimal("75.00"), moveIn);
        long householdId = households.createHousehold("BM-H01", apt302, headResidentId, moveIn, null, adminId);

        var residences = households.billingResidences(decStart);
        assertThat(residences).hasSize(1);
        assertThat(residences.get(0).householdId()).isEqualTo(householdId);
        assertThat(residences.get(0).householdCode()).isEqualTo("BM-H01");
        assertThat(residences.get(0).apartmentCode()).isEqualTo("302");
        assertThat(residences.get(0).area()).isEqualByComparingTo("75.00");

        // 2. TV04: cấu hình đơn giá QL (7.000), DV (10.000), kỳ tháng 12/2026 và một đợt tự nguyện.
        setup.addRate("QL", new BigDecimal("7000"), decStart);
        setup.addRate("DV", new BigDecimal("10000"), decStart);
        var period = setup.ensurePeriod(dec2026);
        assertThat(period.dueDate()).isEqualTo(decEnd);
        setup.openCampaign("QUY", "Quỹ cộng đồng", "QUY-202612", "Đợt quỹ tháng 12",
                "Góp quỹ chung cư", decStart, decEnd, new BigDecimal("50000"), adminId);
        long demoManagementId;
        try (var connection = source.getConnection()) {
            var db = new BillingSql(connection);
            demoManagementId = db.insert("""
                    INSERT INTO loai_khoan_thu(ma_loai,ten,nhom,chu_ky,cach_tinh,tu_ngay)
                    VALUES ('TV04_QL','Phí quản lý demo','BAT_BUOC','THANG','DIEN_TICH',?)
                    """, moveIn);
            db.execute("""
                    INSERT INTO loai_khoan_thu(ma_loai,ten,nhom,chu_ky,cach_tinh,tu_ngay)
                    VALUES ('TV04_DV','Phí dịch vụ demo','BAT_BUOC','THANG','DIEN_TICH',?)
                    """, decStart);
        }
        setup.addRate("TV04_QL", new BigDecimal("7100"), moveIn);
        setup.addRate("TV04_DV", new BigDecimal("11000"), decStart);

        var november = YearMonth.from(moveIn);
        var legacy = charges.generate(november, "QL", adminId).items().get(0);
        assertThat(legacy.fee()).isEqualTo("TV04_QL");
        assertThat(legacy.amount()).isEqualByComparingTo("532500");
        try (var connection = source.getConnection()) {
            new BillingSql(connection).execute("UPDATE loai_khoan_thu SET tu_ngay=? WHERE ma_loai='QL'", moveIn);
        }
        setup.addRate("QL", new BigDecimal("7000"), moveIn);
        var legacyRetry = charges.generate(november, "tv04_ql", adminId).items().get(0);
        assertThat(legacyRetry.status()).isEqualTo("DA_CO");
        assertThat(legacyRetry.id()).isEqualTo(legacy.id());
        assertThat(legacyRetry.amount()).isEqualByComparingTo("532500");

        // 3. TV05 tra cấu hình từ đúng điểm gọi của luồng sinh phiếu (kể cả ca thiếu đơn giá hiệu lực).
        var configs = charges.inspectMonthlyConfig(dec2026, "");
        assertThat(configs).hasSize(2);
        assertThat(configs).extracting(MonthlyCharges.FeeConfig::code).containsExactly("QL", "DV");
        assertThat(configs.get(0).effectiveRate()).isEqualByComparingTo("7000");
        assertThat(configs.get(0).dueDate()).isEqualTo(decEnd);
        assertThat(configs.get(0).ready()).isTrue();
        assertThat(configs.get(1).effectiveRate()).isEqualByComparingTo("10000");
        assertThat(configs.get(1).ready()).isTrue();

        // Trước khi có loại phí hiệu lực ở kỳ 10/2026 -> báo rõ thiếu cấu hình loại phí bên TV04.
        assertThatThrownBy(() -> charges.generate(YearMonth.of(2026, 10), "QL", adminId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("QL")
                .hasMessageContaining("TV04");

        // 4. Căn 304 có hộ đang ở nhưng diện tích 75 m² chỉ có hiệu lực sau ngày đầu kỳ.
        long apt304 = households.createApartment("304", (short) 3, null, new BigDecimal("75.00"), decStart.plusDays(1));
        households.createHousehold("BM-H02", apt304, secondResidentId, moveIn, null, adminId);

        var qlFirst = charges.generate(dec2026, "QL", adminId);
        assertThat(qlFirst.items()).extracting(MonthlyCharges.Item::household).containsExactly("BM-H01", "BM-H02");
        assertThat(qlFirst.count("TAO_MOI")).isEqualTo(1);
        assertThat(qlFirst.count("DA_CO")).isEqualTo(0);
        assertThat(qlFirst.count("THIEU_DU_LIEU")).isEqualTo(1);
        var qlItem = qlFirst.items().get(0);
        assertThat(qlItem.household()).isEqualTo("BM-H01");
        assertThat(qlItem.fee()).isEqualTo("QL");
        assertThat(qlItem.status()).isEqualTo("TAO_MOI");
        assertThat(qlItem.id()).isNotNull();
        assertThat(qlItem.amount()).isEqualByComparingTo("525000");
        assertThat(qlItem.dueDate()).isEqualTo(decEnd);
        assertThat(qlItem.slipStatus()).isEqualTo("CHUA_THU");
        assertThat(qlItem.detail()).contains("302", "75.00", "7000", "525000");
        var missing304 = qlFirst.items().get(1);
        assertThat(missing304.status()).isEqualTo("THIEU_DU_LIEU");
        assertThat(missing304.id()).isNull();
        assertThat(missing304.detail()).contains("diện tích", "304", decStart.toString());
        var firstSlip = slips.find(qlItem.id(), decEnd).orElseThrow();
        assertThat(firstSlip.originalAmount()).isEqualByComparingTo("525000");
        assertThat(slips.search(PaymentSlips.Filter.parse(null, dec2026.toString(), null), decEnd))
                .extracting(PaymentSlips.Slip::id).containsExactly(firstSlip.id());

        // Bổ sung bản ghi lịch sử cho ngày 01/12 trong dữ liệu thử của TV05.
        // Bản ghi diện tích tiếp theo của TV03 đã bắt đầu từ ngày 02/12.
        try (var connection = source.getConnection()) {
            new BillingSql(connection).execute("""
                    INSERT INTO dien_tich_can_ho(can_ho_id,dien_tich_m2,tu_ngay,den_ngay)
                    VALUES (?,?,?,?)
                    """, apt304, new BigDecimal("70.00"), decStart, decStart.plusDays(1));
        }
        var qlSecond = charges.generate(dec2026, "QL", adminId);
        assertThat(qlSecond.items()).extracting(MonthlyCharges.Item::household).containsExactly("BM-H01", "BM-H02");
        assertThat(qlSecond.count("TAO_MOI")).isEqualTo(1);
        assertThat(qlSecond.count("DA_CO")).isEqualTo(1);
        assertExistingSlip(qlSecond.items().get(0), firstSlip, json);
        var ql304 = qlSecond.items().get(1);
        assertThat(ql304.status()).isEqualTo("TAO_MOI");
        assertThat(ql304.fee()).isEqualTo("QL");
        assertThat(ql304.id()).isNotNull().isNotEqualTo(qlItem.id());
        assertThat(ql304.amount()).isEqualByComparingTo("490000");
        assertThat(ql304.detail()).contains("304", "70.00", "7000", "490000");
        var secondSlip = slips.find(ql304.id(), decEnd).orElseThrow();
        assertThat(secondSlip.originalAmount()).isEqualByComparingTo("490000");

        var qlThird = charges.generate(dec2026, "QL", adminId);
        assertThat(qlThird.items()).extracting(MonthlyCharges.Item::household).containsExactly("BM-H01", "BM-H02");
        assertThat(qlThird.count("TAO_MOI")).isZero();
        assertThat(qlThird.count("DA_CO")).isEqualTo(2);
        assertExistingSlip(qlThird.items().get(0), firstSlip, json);
        assertExistingSlip(qlThird.items().get(1), secondSlip, json);
        assertThat(slips.search(PaymentSlips.Filter.parse(null, dec2026.toString(), null), decEnd))
                .containsExactly(firstSlip, secondSlip);

        // 5. Dùng cùng luồng cho phí dịch vụ -> 75 x 10.000 = 750.000 đồng, và chạy lặp.
        var dvFirst = charges.generate(dec2026, "TV04_DV", adminId);
        assertThat(dvFirst.count("TAO_MOI")).isEqualTo(2);
        var dvItem = dvFirst.items().get(0);
        assertThat(dvItem.fee()).isEqualTo("DV");
        assertThat(dvItem.amount()).isEqualByComparingTo("750000");
        assertThat(dvItem.dueDate()).isEqualTo(decEnd);
        assertThat(dvItem.slipStatus()).isEqualTo("CHUA_THU");

        var allRepeat = charges.generate(dec2026, "", adminId);
        assertThat(allRepeat.count("TAO_MOI")).isEqualTo(0);
        assertThat(allRepeat.count("DA_CO")).isEqualTo(4);

        // 6. Kiểm tra báo rõ trường thiếu: thiếu diện tích (TV03) và thiếu đơn giá hiệu lực (TV04).
        try (var connection = source.getConnection()) {
            var db = new BillingSql(connection);
            long noAreaApt = db.insert("INSERT INTO can_ho(ma_can) VALUES ('303')");
            long noAreaHome = db.insert("INSERT INTO ho_khau(ma_ho,tao_luc) VALUES ('BM-H03',UTC_TIMESTAMP(3))");
            db.execute("INSERT INTO khoang_o(can_ho_id,ho_khau_id,tu_ngay) VALUES (?,?,?)", noAreaApt, noAreaHome, moveIn);
            db.execute("""
                    INSERT INTO loai_khoan_thu(ma_loai,ten,nhom,chu_ky,cach_tinh,tu_ngay)
                    VALUES ('PHI_MOI','Phí chưa có giá','BAT_BUOC','THANG','DIEN_TICH','2026-12-01')
                    """);
        }
        var missingConfig = charges.inspectMonthlyConfig(dec2026, "PHI_MOI");
        assertThat(missingConfig).hasSize(1);
        assertThat(missingConfig.get(0).ready()).isFalse();
        assertThat(missingConfig.get(0).error()).contains("đơn giá", "PHI_MOI", "TV04");

        var missingAreaRun = charges.generate(dec2026, "QL", adminId);
        assertThat(missingAreaRun.count("DA_CO")).isEqualTo(2);
        assertThat(missingAreaRun.count("THIEU_DU_LIEU")).isEqualTo(1);
        var missingAreaItem = missingAreaRun.items().stream()
                .filter(i -> i.household().equals("BM-H03")).findFirst().orElseThrow();
        assertThat(missingAreaItem.detail()).contains("diện tích", "303", "TV03");

        var missingRateRun = charges.generate(dec2026, "PHI_MOI", adminId);
        var missingRateItem = missingRateRun.items().stream()
                .filter(i -> i.household().equals("BM-H01")).findFirst().orElseThrow();
        assertThat(missingRateItem.status()).isEqualTo("THIEU_DU_LIEU");
        assertThat(missingRateItem.detail()).contains("đơn giá", "PHI_MOI", "TV04");

        // 7. TV06 đọc trực tiếp phiếu sinh thật từ MySQL trong cùng kỳ (không gồm đợt tự nguyện).
        var tv06List = slips.search(PaymentSlips.Filter.parse("BM-H01", "2026-12", null), LocalDate.of(2026, 12, 15));
        assertThat(tv06List).hasSize(2);
        assertThat(tv06List).extracting(PaymentSlips.Slip::typeCode).containsExactly("DV", "QL");
        var qlSlip = slips.find(qlItem.id(), LocalDate.of(2026, 12, 15)).orElseThrow();
        assertThat(qlSlip.householdCode()).isEqualTo("BM-H01");
        assertThat(qlSlip.currentAmount()).isEqualByComparingTo("525000");
        assertThat(qlSlip.dueDate()).isEqualTo(decEnd);
        assertThat(qlSlip.status()).isEqualTo(PaymentSlips.Status.CHUA_THU);
        var basis = json.readTree(qlSlip.basis());
        assertThat(basis.required("ma_can").asText()).isEqualTo("302");
        assertThat(basis.required("dien_tich_m2").decimalValue()).isEqualByComparingTo("75");
        assertThat(basis.required("don_gia_vnd_m2").decimalValue()).isEqualByComparingTo("7000");
        assertThat(basis.required("so_tien").decimalValue()).isEqualByComparingTo("525000");

        long duplicateId;
        try (var connection = source.getConnection()) {
            duplicateId = new BillingSql(connection).insert("""
                    INSERT INTO phieu_thu(ho_khau_id,loai_khoan_thu_id,ky_thu_id,khoang_o_id,ngay_xet,so_tien_goc,
                                         so_tien_hien_hanh,can_cu_goc,han_nop,trang_thai,tao_boi_id,tao_luc)
                    SELECT ho_khau_id,?,ky_thu_id,khoang_o_id,ngay_xet,so_tien_goc,
                           so_tien_hien_hanh,can_cu_goc,han_nop,trang_thai,tao_boi_id,tao_luc
                    FROM phieu_thu WHERE id=?
                    """, demoManagementId, qlItem.id());
        }
        var duplicateRun = charges.generate(dec2026, "QL", adminId);
        assertThat(duplicateRun.count("TAO_MOI")).isZero();
        assertThat(duplicateRun.count("LOI")).isEqualTo(1);
        var conflict = duplicateRun.items().stream().filter(i -> i.status().equals("LOI")).findFirst().orElseThrow();
        assertThat(conflict.detail()).contains("#" + qlItem.id(), "#" + duplicateId, "TV04_QL");
        assertThat(slips.find(qlItem.id(), decEnd).orElseThrow().currentAmount()).isEqualByComparingTo("525000");
        assertThat(slips.find(duplicateId, decEnd).orElseThrow().currentAmount()).isEqualByComparingTo("525000");
    }

    private static void assertExistingSlip(MonthlyCharges.Item item, PaymentSlips.Slip saved, ObjectMapper json)
            throws JsonProcessingException {
        assertThat(item.status()).isEqualTo("DA_CO");
        assertThat(item.id()).isEqualTo(saved.id());
        assertThat(item.fee()).isEqualTo(saved.typeCode());
        assertThat(item.amount()).isEqualByComparingTo(saved.currentAmount());
        assertThat(item.slipStatus()).isEqualTo(saved.status().name());
        assertThat(json.readTree(item.detail())).isEqualTo(json.readTree(saved.basis()));
    }
}
