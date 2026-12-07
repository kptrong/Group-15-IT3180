package vn.edu.hust.it3180.bluemoon.billing;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class MonthlyChargesTest {
    @Test void managementFeeForApartment302() {
        assertThat(MonthlyCharges.areaAmount(new BigDecimal("75.00"), new BigDecimal("7000.0000")))
                .isEqualByComparingTo("525000");
    }

    @Test void missingAreaIdentifiesTheInput() {
        assertThatThrownBy(() -> MonthlyCharges.areaAmount(null, BigDecimal.TEN))
                .hasMessageContaining("diện tích");
    }

    @Test void roundsHalfDongUp() {
        assertThat(MonthlyCharges.areaAmount(new BigDecimal("1.5"), BigDecimal.ONE))
                .isEqualByComparingTo("2");
    }
}
