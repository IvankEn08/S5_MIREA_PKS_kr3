package ru.mirea.concerthall.service;

import org.springframework.stereotype.Component;
import ru.mirea.concerthall.domain.RiskLevel;
import ru.mirea.concerthall.domain.EventRequestStatus;

/** Рассчитывает операционный риск заявки на сервере. */
@Component
public class RiskCalculator {
    public RiskLevel calculate(EventRequestStatus status, Integer guestsCount, boolean requiresEquipment) {
        if (status == EventRequestStatus.REJECTED || status == EventRequestStatus.CANCELLED
                || status == EventRequestStatus.COMPLETED) {
            return RiskLevel.NOT_APPLICABLE;
        }
        if (guestsCount != null && guestsCount > 1000) return RiskLevel.CRITICAL;
        if (guestsCount != null && guestsCount > 500) return RiskLevel.HIGH;
        if (requiresEquipment || guestsCount == null || guestsCount > 100) return RiskLevel.MEDIUM;
        return RiskLevel.LOW;
    }
}
