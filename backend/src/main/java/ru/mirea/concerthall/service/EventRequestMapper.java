package ru.mirea.concerthall.service;

import org.springframework.stereotype.Component;
import ru.mirea.concerthall.domain.EventRequest;
import ru.mirea.concerthall.dto.EventRequestDtos.EventRequestResponse;

import java.util.Set;

/** Преобразует entity в публичный DTO внутри активной транзакции. */
@Component
public class EventRequestMapper {
    public EventRequestResponse toResponse(EventRequest eventRequest) {
        String displayName = eventRequest.getTitle();
        return new EventRequestResponse(eventRequest.getId(), eventRequest.getExternalId(), eventRequest.getTitle(),
                eventRequest.getDescription(), eventRequest.getVenue(), displayName, eventRequest.getEmail(),
                eventRequest.getPhone(), eventRequest.getEventDate(),
                eventRequest.getOrganizer() == null ? null : eventRequest.getOrganizer().getId(),
                eventRequest.getOrganizer() == null ? null : eventRequest.getOrganizer().getCode(),
                eventRequest.getOrganizer() == null ? null : eventRequest.getOrganizer().getFullName(),
                eventRequest.getEventType(), eventRequest.getStatus(), eventRequest.getGuestsCount(), eventRequest.isRequiresEquipment(), eventRequest.getRiskLevel(),
                eventRequest.isArchived(), eventRequest.getArchivedAt(), Set.copyOf(eventRequest.getTags()),
                eventRequest.getCreatedAt(), eventRequest.getUpdatedAt(), eventRequest.getVersion());
    }
}
