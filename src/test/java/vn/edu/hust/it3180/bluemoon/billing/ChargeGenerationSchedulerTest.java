package vn.edu.hust.it3180.bluemoon.billing;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class ChargeGenerationSchedulerTest {
    private ScheduleSettings settings(boolean monthly, boolean annual) throws SQLException {
        var settings = mock(ScheduleSettings.class);
        when(settings.current()).thenReturn(new ScheduleSettings.Schedule(
                ScheduleSettings.Mode.DEFAULT, ScheduleSettings.Mode.DEFAULT, monthly, annual));
        return settings;
    }

    @Test
    void doesNothingWhenSchedulesAreDisabled() throws Exception {
        var charges = mock(MonthlyCharges.class);
        var clock = Clock.fixed(Instant.parse("2026-11-30T17:05:00Z"), ChargeGenerationScheduler.VIETNAM_ZONE);
        var scheduler = new ChargeGenerationScheduler(charges, settings(false, false), clock);

        scheduler.runMonthly();
        scheduler.runAnnual();

        verifyNoInteractions(charges);
    }

    @Test
    void runsMonthlyUsingVietnamTimeAndHandlesRepeatAndErrors() throws Exception {
        var charges = mock(MonthlyCharges.class);
        var dec2026 = YearMonth.of(2026, 12);
        when(charges.generateScheduled(dec2026))
                .thenReturn(new MonthlyCharges.Result(1L, List.of(
                        new MonthlyCharges.Item("BM-H01", "QL", 1L, "TAO_MOI", "{}"))))
                .thenReturn(new MonthlyCharges.Result(2L, List.of(
                        new MonthlyCharges.Item("BM-H01", "QL", 1L, "DA_CO", "{}"))))
                .thenThrow(new SQLException("Simulated DB error"));
        // 2026-11-30 17:05 UTC == 2026-12-01 00:05 Asia/Ho_Chi_Minh
        var clock = Clock.fixed(Instant.parse("2026-11-30T17:05:00Z"), ChargeGenerationScheduler.VIETNAM_ZONE);
        var scheduler = new ChargeGenerationScheduler(charges, settings(true, false), clock);

        scheduler.runMonthly();
        scheduler.runMonthly();
        scheduler.runMonthly();

        verify(charges, times(3)).generateScheduled(dec2026);
        verifyNoMoreInteractions(charges);
    }

    @Test
    void runsAnnualUsingVietnamTime() throws Exception {
        var charges = mock(MonthlyCharges.class);
        when(charges.generateAnnualScheduled(2027))
                .thenReturn(new MonthlyCharges.Result(3L, List.of()));
        // 2026-12-31 17:10 UTC == 2027-01-01 00:10 Asia/Ho_Chi_Minh
        var clock = Clock.fixed(Instant.parse("2026-12-31T17:10:00Z"), ChargeGenerationScheduler.VIETNAM_ZONE);
        var scheduler = new ChargeGenerationScheduler(charges, settings(false, true), clock);

        scheduler.runAnnual();

        verify(charges, times(1)).generateAnnualScheduled(2027);
        verifyNoMoreInteractions(charges);
    }
}
