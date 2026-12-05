package ru.mirea.concerthall.filter;

import ru.mirea.concerthall.domain.RiskLevel;
import ru.mirea.concerthall.domain.EventRequestStatus;
import ru.mirea.concerthall.domain.EventType;

import java.util.List;

/** Результат безопасного разбора строки умного фильтра. */
public record EventRequestFilter(
        String freeText,
        String organizer,
        EventRequestStatus status,
        EventType eventType,
        Boolean requiresEquipment,
        RiskLevel risk,
        String tag,
        Boolean archived,
        List<GuestCountConstraint> guestCountConstraints) {

    public enum Operator { LT, LTE, EQ, GTE, GT }
    public record GuestCountConstraint(Operator operator, int value) { }
}
