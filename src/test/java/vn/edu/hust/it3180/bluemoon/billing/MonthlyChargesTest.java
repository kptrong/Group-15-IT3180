package vn.edu.hust.it3180.bluemoon.billing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class MonthlyChargesTest {
    @Test void managementFeeForApartment302() {
        assertThat(MonthlyCharges.areaAmount(new BigDecimal("75.00"), new BigDecimal("7000.0000")))
                .isEqualByComparingTo("525000");
    }

    @Test void serviceFeeForApartment302() {
        assertThat(MonthlyCharges.areaAmount(new BigDecimal("75.00"), new BigDecimal("10000.0000")))
                .isEqualByComparingTo("750000");
    }

    @Test void missingAreaIdentifiesTheInput() {
        assertThatThrownBy(() -> MonthlyCharges.areaAmount(null, BigDecimal.TEN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("diện tích");
    }

    @Test void missingRateIdentifiesTheInput() {
        assertThatThrownBy(() -> MonthlyCharges.areaAmount(new BigDecimal("75.00"), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("đơn giá");
    }

    @Test void missingAreaAndRateIdentifyBothInputs() {
        assertThatThrownBy(() -> MonthlyCharges.areaAmount(null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("diện tích")
                .hasMessageContaining("đơn giá");
    }

    @Test void missingInputMessagesIdentifyFieldAndOwner() {
        LocalDate dec1 = LocalDate.of(2026, 12, 1);
        assertThat(MonthlyCharges.missingAreaMessage("302", dec1))
                .contains("diện tích", "302", "2026-12-01", "TV03");
        assertThat(MonthlyCharges.missingRateMessage("QL", "DIEN_TICH", dec1))
                .contains("đơn giá", "QL", "2026-12-01", "TV04");
        assertThat(MonthlyCharges.missingRateMessage("DV", "CO_DINH", dec1))
                .contains("đơn giá cố định", "DV", "TV04");
        assertThat(MonthlyCharges.missingRateMessage("TV", "THANH_VIEN", dec1))
                .contains("đơn giá theo thành viên", "TV", "TV04");
    }

    @Test void normalizesFeeCodeToUppercaseTrimmed() {
        assertThat(MonthlyCharges.normalizeFeeCode(null)).isEmpty();
        assertThat(MonthlyCharges.normalizeFeeCode("   ")).isEmpty();
        assertThat(MonthlyCharges.normalizeFeeCode(" ql ")).isEqualTo("QL");
        assertThat(MonthlyCharges.normalizeFeeCode("tv04_dv")).isEqualTo("TV04_DV");
    }

    @Test void itemExposesHandoffMetadataAndStatusLabel() {
        var slip = new MonthlyCharges.Item("BM-H01", "QL", 1L, "TAO_MOI", "{}",
                new BigDecimal("525000"), LocalDate.of(2026, 12, 31), "CHUA_THU");
        assertThat(slip.amount()).isEqualByComparingTo("525000");
        assertThat(slip.dueDate()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(slip.slipStatusLabel()).isEqualTo("Chưa thu");
        assertThat(new MonthlyCharges.Item("BM-H01", "QL", 1L, "DA_CO", "{}",
                new BigDecimal("525000"), LocalDate.of(2026, 12, 31), "DA_THU").slipStatusLabel())
                .isEqualTo("Đã thu");
        assertThat(new MonthlyCharges.Item("BM-H01", "QL", null, "THIEU_DU_LIEU", "Thiếu diện tích")
                .slipStatusLabel()).isEmpty();
    }

    @Test void roundsHalfDongUp() {
        assertThat(MonthlyCharges.areaAmount(new BigDecimal("1.5"), BigDecimal.ONE))
                .isEqualByComparingTo("2");
    }

    @Test void fixedAndMemberFeeFormulas() {
        assertThat(MonthlyCharges.fixedAmount(new BigDecimal("150000.4"))).isEqualByComparingTo("150000");
        assertThatThrownBy(() -> MonthlyCharges.fixedAmount(null)).hasMessageContaining("đơn giá");

        assertThat(MonthlyCharges.memberAmount(3, new BigDecimal("25000.5"))).isEqualByComparingTo("75002");
        assertThatThrownBy(() -> MonthlyCharges.memberAmount(0, BigDecimal.TEN)).hasMessageContaining("thành viên");
        assertThatThrownBy(() -> MonthlyCharges.memberAmount(2, null)).hasMessageContaining("đơn giá");
    }

    @Test void residencyBoundaryAtFirstDayOfPeriod() {
        LocalDate firstDay = LocalDate.of(2026, 12, 1);
        assertThat(MonthlyCharges.isActiveAt(LocalDate.of(2026, 12, 1), null, firstDay)).isTrue();
        assertThat(MonthlyCharges.isActiveAt(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 2), firstDay)).isTrue();
        assertThat(MonthlyCharges.isActiveAt(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1), firstDay)).isFalse();
        assertThat(MonthlyCharges.isActiveAt(LocalDate.of(2026, 12, 2), null, firstDay)).isFalse();
    }

    @Test void parkingOverlapBoundaryAcrossMonth() {
        YearMonth dec = YearMonth.of(2026, 12);
        YearMonth jan = YearMonth.of(2027, 1);
        assertThat(MonthlyCharges.overlapsMonth(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 31), dec)).isTrue();
        assertThat(MonthlyCharges.overlapsMonth(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 31), jan)).isFalse();
        assertThat(MonthlyCharges.overlapsMonth(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1), dec)).isTrue();
        assertThat(MonthlyCharges.overlapsMonth(LocalDate.of(2026, 12, 31), LocalDate.of(2026, 12, 31), dec)).isTrue();
        assertThat(MonthlyCharges.overlapsMonth(LocalDate.of(2026, 12, 31), null, jan)).isTrue();
    }

    @Test void resultCountsStatusesIndependently() {
        var result = new MonthlyCharges.Result(1L, List.of(
                new MonthlyCharges.Item("BM-H01", "QL", 1L, "TAO_MOI", "{}"),
                new MonthlyCharges.Item("BM-H01", "DV", 2L, "DA_CO", "{}"),
                new MonthlyCharges.Item("BM-H02", "QL", null, "THIEU_DU_LIEU", "Thiếu diện tích căn hộ."),
                new MonthlyCharges.Item("BM-H01", "NUOC", null, "MIEN", "Số tiền thông báo bằng 0 đồng.")
        ));
        assertThat(result.count("TAO_MOI")).isEqualTo(1);
        assertThat(result.count("DA_CO")).isEqualTo(1);
        assertThat(result.count("THIEU_DU_LIEU")).isEqualTo(1);
        assertThat(result.count("MIEN")).isEqualTo(1);
    }
}
