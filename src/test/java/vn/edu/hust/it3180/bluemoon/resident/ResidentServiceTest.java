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
}
