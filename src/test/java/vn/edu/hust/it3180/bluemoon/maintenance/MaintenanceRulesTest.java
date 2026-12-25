package vn.edu.hust.it3180.bluemoon.maintenance;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static vn.edu.hust.it3180.bluemoon.maintenance.MaintenanceService.*;

class MaintenanceRulesTest {
    @Test
    void normalizesCodesAndRejectsMissingRequiredEquipmentFields() {
        var input = validate(new DeviceInput(" tb-tm-01 ", " Thang máy số 1 ", "Thang máy", " Sảnh A ", LocalDate.of(2026,1,1), ""));
        assertThat(input.code()).isEqualTo("TB-TM-01");
        assertThat(input.name()).isEqualTo("Thang máy số 1");
        assertThatThrownBy(() -> validate(new DeviceInput("", "Tên", "Loại", "Vị trí", LocalDate.now(), ""))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validate(new DeviceInput("MÃ SAI", "Tên", "Loại", "Vị trí", LocalDate.now(), ""))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validate(new DeviceInput("TB-1", "Tên", "", "Vị trí", LocalDate.now(), ""))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validate(new DeviceInput("TB-1", "Tên", "Loại", "", null, ""))).isInstanceOf(IllegalArgumentException.class);
    }
    @Test
    void rejectsZeroNegativeAndMissingIntervals() {
        var start = LocalDateTime.of(2026,12,28,8,0);
        for (var end : new LocalDateTime[]{start, start.minusMinutes(1), null})
            assertThatThrownBy(() -> validate(new JobInput(1L, "Kiểm tra", start, end, null, ""))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validate(new JobInput(null, "Kiểm tra", start, start.plusHours(1), null, ""))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validate(new JobInput(1L, "  ", start, start.plusHours(1), null, ""))).isInstanceOf(IllegalArgumentException.class);
    }
    @Test
    void overdueIsStrictlyAfterTheExpectedEndAndExcludesBothTerminalStates() {
        var end = LocalDateTime.of(2026,12,28,10,0);
        for (var status : JobStatus.values()) {
            var job = new Job(1,1L,"TB-1","Thang máy","Sảnh A","Kiểm tra",end.minusHours(2),end,2L,"KT01","",status,null,null,null,null,0,null);
            assertThat(job.overdue(end)).isFalse();
            assertThat(job.overdue(end.plusNanos(1))).isEqualTo(!status.terminal());
        }
    }
    @Test
    void dateFilterRejectsReversedAndUnsupportedDates() {
        var day = LocalDate.of(2026,12,28);
        assertThatThrownBy(() -> new Filter(day, day.minusDays(1), null, null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Filter(LocalDate.of(999,1,1), null, null, null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(new Filter(day, day, null, null, null).to()).isEqualTo(day);
    }
}
