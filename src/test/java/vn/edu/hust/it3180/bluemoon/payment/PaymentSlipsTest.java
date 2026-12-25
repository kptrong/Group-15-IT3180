package vn.edu.hust.it3180.bluemoon.payment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.Test;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips.Filter;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips.Slip;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips.Status;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentSlipsTest {
    @Test
    void blankFilterMeansNoFilter() {
        assertThat(Filter.parse(null, " ", "")).isEqualTo(Filter.none());
    }

    @Test
    void householdCodeIsTrimmedAndUppercased() {
        var filter = Filter.parse("  tv06-h01 ", "2026-12", "QUA_HAN");
        assertThat(filter.householdCode()).isEqualTo("TV06-H01");
        assertThat(filter.month()).isEqualTo(YearMonth.of(2026, 12));
        assertThat(filter.status()).isEqualTo(Status.QUA_HAN);
        assertThat(filter.mandatoryOutstanding()).isFalse();
    }

    @Test
    void feeTypeFilterIsNormalizedAndKeptWithOutstandingFilter() {
        assertThat(Filter.parse(null, null, null, " ql ").typeCode()).isEqualTo("QL");
        assertThat(Filter.parse(null, null, null, " ").typeCode()).isNull();
        var outstanding = Filter.parse(null, "2026-12", "CON_PHAI_THU", "dv");
        assertThat(outstanding.mandatoryOutstanding()).isTrue();
        assertThat(outstanding.typeCode()).isEqualTo("DV");
    }

    @Test
    void reportOutstandingFilterKeepsMonthAndDoesNotRestrictDisplayedStatus() {
        var filter = Filter.parse(null, "2026-12", "CON_PHAI_THU");

        assertThat(filter.month()).isEqualTo(YearMonth.of(2026, 12));
        assertThat(filter.mandatoryOutstanding()).isTrue();
        assertThat(filter.status()).isNull();
    }

    @Test
    void invalidMonthOrStatusIsRejected() {
        assertThatThrownBy(() -> Filter.parse(null, "12/2026", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Filter.parse(null, null, "DA_TRA")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void summaryMatchesDemoDataAndExcludesCancelledSlips() {
        var slips = List.of(
                slip("TV06-H01", "BAT_BUOC", 525000, Status.DA_THU, 525000),
                slip("TV06-H02", "BAT_BUOC", 420000, Status.QUA_HAN, null),
                slip("TV06-H01", "BAT_BUOC", 525000, Status.CHUA_THU, null),
                slip("TV06-H03", "BAT_BUOC", 350000, Status.DA_HUY, null),
                slip("TV06-H02", "THU_HO", 450000, Status.CHUA_THU, null));

        var summary = PaymentSlips.summarize(slips);

        assertThat(summary.count()).isEqualTo(5);
        assertThat(summary.collected()).isEqualByComparingTo("525000");
        assertThat(summary.outstanding()).isEqualByComparingTo("945000");
        assertThat(summary.onBehalfOutstanding()).isEqualByComparingTo("450000");
        assertThat(summary.cancelled()).isEqualTo(1);
    }

    @Test
    void reconciliationMatchesListedTotalsAndFlagsInconsistentPayments() {
        var listed = PaymentSlips.summarize(List.of(
                slip("TV06-H01", "BAT_BUOC", 525000, Status.DA_THU, 525000),
                slip("TV06-H03", "BAT_BUOC", 350000, Status.DA_HUY, null)));
        var db = new PaymentSlips.Reconciliation(YearMonth.of(2026, 11), 2, new BigDecimal("525000"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                1, 0, 0, 1, 0, 0);
        assertThat(db.matches(listed)).isTrue();
        assertThat(db.consistent()).isTrue();
        var broken = new PaymentSlips.Reconciliation(YearMonth.of(2026, 11), 2, new BigDecimal("525000"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                1, 0, 0, 1, 1, 0);
        assertThat(broken.consistent()).isFalse();
    }

    @Test
    void amountsMustBePositiveWholeDong() {
        PaymentActions.validateAmount(new BigDecimal("525000"));
        assertThatThrownBy(() -> PaymentActions.validateAmount(BigDecimal.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PaymentActions.validateAmount(new BigDecimal("10.5"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PaymentActions.requireReason("  ")).isInstanceOf(IllegalArgumentException.class);
    }

    private static Slip slip(String household, String group, long amount, Status status, Integer paid) {
        return new Slip(1, household, "TV06_QL", "Phí quản lý", group, "DIEN_TICH", "12/2026", BigDecimal.valueOf(amount),
                BigDecimal.valueOf(amount), LocalDate.of(2026, 12, 31), status, null,
                paid == null ? null : BigDecimal.valueOf(paid), paid == null ? null : LocalDate.of(2026, 11, 20),
                null, paid == null ? null : "Thu ngân", "{}", false);
    }
}
