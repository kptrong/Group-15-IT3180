package vn.edu.hust.it3180.bluemoon.resident;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResidentServiceTest {
    @Test
    void validateNormalizesIdentityAndBlankOptionalFields() {
        var validated = ResidentService.validate(
                null,
                "  Nguyễn Minh An  ",
                " 001 090 000 123 ",
                LocalDate.of(1990, 4, 12),
                "   ",
                "  ");

        assertThat(validated.name()).isEqualTo("Nguyễn Minh An");
        assertThat(validated.identityNumber()).isEqualTo("001090000123");
        assertThat(validated.birthDate()).isEqualTo(LocalDate.of(1990, 4, 12));
        assertThat(validated.phone()).isNull();
        assertThat(validated.note()).isNull();
    }

    @Test
    void validateMapsBlankIdentityToNull() {
        var validated = ResidentService.validate(null, "Trần Thu Hà", "   ", null, null, null);
        assertThat(validated.identityNumber()).isNull();
    }

    @Test
    void validateRejectsBlankNameWithFieldError() {
        assertThatThrownBy(() -> ResidentService.validate(null, "   ", "990000000001", null, null, null))
                .isInstanceOf(ResidentService.FieldValidationException.class)
                .satisfies(ex -> {
                    var validation = (ResidentService.FieldValidationException) ex;
                    assertThat(validation.fieldErrors()).containsKey("name");
                });
    }

    @Test
    void validateRejectsInvalidIdentityAndFutureBirthDate() {
        assertThatThrownBy(() -> ResidentService.validate(
                null,
                "Nguyễn Văn B",
                "abc",
                LocalDate.now().plusDays(10),
                null,
                null))
                .isInstanceOf(ResidentService.FieldValidationException.class)
                .satisfies(ex -> {
                    var validation = (ResidentService.FieldValidationException) ex;
                    assertThat(validation.fieldErrors()).containsKeys("identityNumber", "birthDate");
                });
    }

    @Test
    void validateRejectsOversizedFields() {
        assertThatThrownBy(() -> ResidentService.validate(
                null,
                "A".repeat(121),
                null,
                null,
                "0".repeat(21),
                "N".repeat(256)))
                .isInstanceOf(ResidentService.FieldValidationException.class)
                .satisfies(ex -> {
                    var validation = (ResidentService.FieldValidationException) ex;
                    assertThat(validation.fieldErrors()).containsKeys("name", "phone", "note");
                });
    }

    @Test
    void validateStayAcceptsHalfOpenDatesAndRejectsInvalidRanges() {
        assertThat(ResidentService.validateStay(
                "TAM_VANG", LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 5), "  Đi công tác  "))
                .isEqualTo("Đi công tác");

        assertThatThrownBy(() -> ResidentService.validateStay(
                "TAM_VANG", LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 5), "Trùng ngày"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Ngày kết thúc phải sau ngày bắt đầu");

        assertThatThrownBy(() -> ResidentService.validateStay(
                "KHAC", LocalDate.of(2026, 12, 2), null, "Lý do"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Loại hồ sơ không hợp lệ");

        assertThatThrownBy(() -> ResidentService.validateStay(
                "TAM_TRU", LocalDate.of(2026, 12, 2), null, "   "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Lý do là bắt buộc");
    }

    @Test
    void validateChangeRejectsNullTypeAndOversizedReason() {
        assertThat(ResidentService.validateChange("CHUYEN_DEN", LocalDate.of(2026, 12, 2), "   "))
                .isNull();

        assertThatThrownBy(() -> ResidentService.validateChange(null, LocalDate.of(2026, 12, 2), "Lý do"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Loại biến động không hợp lệ");

        assertThatThrownBy(() -> ResidentService.validateChange(
                "DOI_CHU_HO", LocalDate.of(2026, 12, 2), "X".repeat(256)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("255");
    }
}
