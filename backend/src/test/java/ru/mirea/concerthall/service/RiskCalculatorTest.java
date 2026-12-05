package ru.mirea.concerthall.service;

import org.junit.jupiter.api.Test;
import ru.mirea.concerthall.domain.RiskLevel;
import ru.mirea.concerthall.domain.EventRequestStatus;

import static org.assertj.core.api.Assertions.assertThat;

/** Фиксирует правила расчёта риска мероприятия. */
class RiskCalculatorTest {
    private final RiskCalculator calculator = new RiskCalculator();

    @Test
    void moreThanThousandGuestsAreCritical() {
        assertThat(calculator.calculate(EventRequestStatus.NEW, 1200, false))
                .isEqualTo(RiskLevel.CRITICAL);
    }

    @Test
    void smallEventIsLowRisk() {
        assertThat(calculator.calculate(EventRequestStatus.NEW, 60, false))
                .isEqualTo(RiskLevel.LOW);
    }

    @Test
    void rejectedEventHasNoOperationalRisk() {
        assertThat(calculator.calculate(EventRequestStatus.REJECTED, 1200, true))
                .isEqualTo(RiskLevel.NOT_APPLICABLE);
    }
}
