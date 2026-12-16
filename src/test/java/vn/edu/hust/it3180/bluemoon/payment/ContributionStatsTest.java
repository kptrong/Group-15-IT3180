package vn.edu.hust.it3180.bluemoon.payment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import vn.edu.hust.it3180.bluemoon.payment.Contributions.StatEntry;
import vn.edu.hust.it3180.bluemoon.payment.Contributions.Stats;
import vn.edu.hust.it3180.bluemoon.payment.Contributions.StatsFilter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ContributionStatsTest {
    @Test
    void twoBatchesCountEntriesTwiceButHouseholdsOnce() {
        // Ví dụ nghiệm thu mục 4.2: đợt A có H01 góp 100.000; đợt B có H01 góp 50.000 và H03 góp 25.000.
        var stats = Stats.of(List.of(
                entry("H01", "A", 100000), entry("H01", "B", 50000), entry("H03", "B", 25000)),
                List.of("H02"), LocalDate.of(2026, 12, 31));

        assertThat(stats.total()).isEqualByComparingTo("175000");
        assertThat(stats.entries()).isEqualTo(3);
        assertThat(stats.households()).isEqualTo(2);
        assertThat(stats.notJoined()).containsExactly("H02");
    }

    @Test
    void filterNormalizesCodesAndDropsDuplicateBatches() {
        var filter = StatsFilter.parse(" tv04_quy ", List.of(5L, 5L, 7L), null, null, " bm-h01 ");

        assertThat(filter.fundCode()).isEqualTo("TV04_QUY");
        assertThat(filter.householdCode()).isEqualTo("BM-H01");
        assertThat(filter.batchIds()).containsExactly(5L, 7L);
        assertThat(StatsFilter.parse(null, null, null, null, " ").batchIds()).isEmpty();
    }

    @Test
    void reversedDateRangeIsRejected() {
        assertThatThrownBy(() -> StatsFilter.parse(null, null, LocalDate.of(2026, 12, 31), LocalDate.of(2026, 12, 1), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static StatEntry entry(String household, String batch, long amount) {
        return new StatEntry(household, batch, "QUY", BigDecimal.valueOf(amount), LocalDate.of(2026, 12, 3), "Thu ngân");
    }
}
