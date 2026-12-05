package ru.mirea.concerthall.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.concerthall.dto.AnalyticsDtos.AnalyticsResponse;
import ru.mirea.concerthall.dto.AnalyticsDtos.NamedCount;
import ru.mirea.concerthall.repository.EventRequestRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** Формирует компактную аналитическую сводку на стороне базы. */
@Service
public class AnalyticsService {
    private final EventRequestRepository eventRequests;

    public AnalyticsService(EventRequestRepository eventRequests) {
        this.eventRequests = eventRequests;
    }

    @Transactional(readOnly = true)
    public AnalyticsResponse summary() {
        long total = eventRequests.count();
        long active = eventRequests.countByArchivedFalse();
        long archived = eventRequests.countByArchivedTrue();
        long requiresEquipment = eventRequests.countByArchivedFalseAndRequiresEquipmentTrue();
        Double averageValue = eventRequests.averageGuestsCountForActive();
        BigDecimal averageGuests = averageValue == null ? null
                : BigDecimal.valueOf(averageValue).setScale(2, RoundingMode.HALF_UP);
        return new AnalyticsResponse(total, active, archived, requiresEquipment, averageGuests,
                map(eventRequests.countActiveByOrganizer()), map(eventRequests.countActiveByStatus()), map(eventRequests.countActiveByRisk()));
    }

    private static List<NamedCount> map(List<Object[]> rows) {
        return rows.stream().map(row -> new NamedCount(String.valueOf(row[0]), ((Number) row[1]).longValue())).toList();
    }
}
