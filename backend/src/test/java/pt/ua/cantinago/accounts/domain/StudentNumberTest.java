package pt.ua.cantinago.accounts.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** BR11: only UA students with a valid number can be couriers. Boundaries: 4 and 7 digits refused. */
class StudentNumberTest {

    @ParameterizedTest
    @ValueSource(strings = {"12345", "123456"})
    void fiveOrSixDigitsAreValid(String number) {
        assertThat(StudentNumber.isValid(number)).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"1234", "1234567", "12a45", " 12345", "12345 ", "１２３４５"})
    void anythingElseIsInvalid(String number) {
        assertThat(StudentNumber.isValid(number)).isFalse();
    }
}
