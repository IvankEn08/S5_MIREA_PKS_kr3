package ru.mirea.concerthall.domain;

/** Рассчитанный уровень операционного риска мероприятия. */
public enum RiskLevel {
    /** Риск не рассчитывается для завершённого/прекращённого обучения. */
    NOT_APPLICABLE,
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}
