package ru.mirea.concerthall.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.concerthall.config.AppProperties;
import ru.mirea.concerthall.domain.EventRequest;
import ru.mirea.concerthall.domain.EventRequestStatus;
import ru.mirea.concerthall.domain.EventType;
import ru.mirea.concerthall.domain.Organizer;
import ru.mirea.concerthall.domain.UserAccount;
import ru.mirea.concerthall.dto.EventRequestDtos.BulkAction;
import ru.mirea.concerthall.dto.EventRequestDtos.BulkFailure;
import ru.mirea.concerthall.dto.EventRequestDtos.BulkRequest;
import ru.mirea.concerthall.dto.EventRequestDtos.BulkResult;
import ru.mirea.concerthall.dto.EventRequestDtos.EventRequestRequest;
import ru.mirea.concerthall.dto.EventRequestDtos.EventRequestResponse;
import ru.mirea.concerthall.error.BadRequestException;
import ru.mirea.concerthall.error.ConflictException;
import ru.mirea.concerthall.error.NotFoundException;
import ru.mirea.concerthall.filter.SmartFilterParser;
import ru.mirea.concerthall.filter.EventRequestFilter;
import ru.mirea.concerthall.filter.EventRequestSpecifications;
import ru.mirea.concerthall.repository.EventRequestNoteRepository;
import ru.mirea.concerthall.repository.EventRequestRepository;
import ru.mirea.concerthall.repository.OrganizerRepository;
import ru.mirea.concerthall.security.CurrentUserService;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Бизнес-операции над заявками. */
@Service
public class EventRequestService {
    private final EventRequestRepository eventRequests;
    private final EventRequestNoteRepository notes;
    private final OrganizerRepository groups;
    private final CurrentUserService currentUser;
    private final SmartFilterParser parser;
    private final EventRequestMapper mapper;
    private final RiskCalculator riskCalculator;
    private final AuditService audit;
    private final AppProperties properties;

    public EventRequestService(EventRequestRepository eventRequests, EventRequestNoteRepository notes,
                          OrganizerRepository groups, CurrentUserService currentUser,
                          SmartFilterParser parser, EventRequestMapper mapper,
                          RiskCalculator riskCalculator, AuditService audit,
                          AppProperties properties) {
        this.eventRequests = eventRequests;
        this.notes = notes;
        this.groups = groups;
        this.currentUser = currentUser;
        this.parser = parser;
        this.mapper = mapper;
        this.riskCalculator = riskCalculator;
        this.audit = audit;
        this.properties = properties;
    }

    /** Выполняет безопасный умный поиск с пагинацией. */
    @Transactional(readOnly = true)
    public Page<EventRequestResponse> search(String query, Pageable pageable) {
        EventRequestFilter filter = parser.parse(query);
        return eventRequests.findAll(EventRequestSpecifications.from(filter), pageable).map(mapper::toResponse);
    }

    /** Возвращает одну карточку независимо от архивного статуса. */
    @Transactional(readOnly = true)
    public EventRequestResponse get(UUID id) {
        return mapper.toResponse(require(id));
    }

    /** Создаёт карточку и рассчитывает риск на сервере. */
    @Transactional
    public EventRequestResponse create(EventRequestRequest request) {
        UserAccount actor = currentUser.requireEntity();
        validateExternalId(request.externalId(), null);
        EventRequest eventRequest = new EventRequest(UUID.randomUUID(), normalizeRequired(request.title()),
                normalizeRequired(request.description()), actor);
        apply(eventRequest, request, actor);
        eventRequest = eventRequests.saveAndFlush(eventRequest);
        audit.record("EVENT_REQUEST_CREATED", "EVENT_REQUEST", eventRequest.getId(),
                "Создана заявка «" + displayName(eventRequest) + "»", Map.of());
        return mapper.toResponse(eventRequest);
    }

    /** Изменяет карточку только при совпадении optimistic version. */
    @Transactional
    public EventRequestResponse update(UUID id, EventRequestRequest request) {
        EventRequest eventRequest = require(id);
        verifyVersion(request.version(), eventRequest.getVersion());
        validateExternalId(request.externalId(), id);
        UserAccount actor = currentUser.requireEntity();
        apply(eventRequest, request, actor);
        eventRequests.flush();
        audit.record("EVENT_REQUEST_UPDATED", "EVENT_REQUEST", id,
                "Изменена заявка «" + displayName(eventRequest) + "»", Map.of("version", eventRequest.getVersion()));
        return mapper.toResponse(eventRequest);
    }

    /** Архивирует карточку вместо физического удаления. */
    @Transactional
    public EventRequestResponse archive(UUID id) {
        EventRequest eventRequest = require(id);
        archiveInternal(eventRequest, currentUser.requireEntity());
        eventRequests.flush();
        audit.record("EVENT_REQUEST_ARCHIVED", "EVENT_REQUEST", id,
                "Заявка перемещена в архив", Map.of());
        return mapper.toResponse(eventRequest);
    }

    /** Возвращает карточку из архива. */
    @Transactional
    public EventRequestResponse restore(UUID id) {
        EventRequest eventRequest = require(id);
        eventRequest.setArchived(false);
        eventRequest.setArchivedAt(null);
        eventRequest.setArchivedBy(null);
        eventRequest.setUpdatedBy(currentUser.requireEntity());
        eventRequests.flush();
        audit.record("EVENT_REQUEST_RESTORED", "EVENT_REQUEST", id,
                "Заявка восстановлена из архива", Map.of());
        return mapper.toResponse(eventRequest);
    }

    /**
     * Безвозвратно удаляет запись только при включённом feature flag и явном подтверждении.
     */
    @Transactional
    public void permanentDelete(UUID id, String confirmation) {
        if (!properties.permanentDeleteEnabled()) {
            throw new BadRequestException("Безвозвратное удаление отключено конфигурацией сервера");
        }
        if (!"PERMANENTLY_DELETE".equals(confirmation)) {
            throw new BadRequestException("Для удаления требуется заголовок X-Confirm-Delete: PERMANENTLY_DELETE");
        }
        EventRequest eventRequest = require(id);
        String name = displayName(eventRequest);
        eventRequests.delete(eventRequest);
        audit.record("EVENT_REQUEST_PERMANENTLY_DELETED", "EVENT_REQUEST", id,
                "Безвозвратно удалена заявка «" + name + "»", Map.of());
    }

    /** Выполняет ограниченную массовую операцию и сообщает ошибки отдельных UUID. */
    @Transactional
    public BulkResult bulk(BulkRequest request) {
        validateBulkRequest(request);
        UserAccount actor = currentUser.requireEntity();
        int succeeded = 0;
        var failures = new ArrayList<BulkFailure>();
        for (UUID id : request.ids()) {
            EventRequest eventRequest = eventRequests.findById(id).orElse(null);
            if (eventRequest == null) {
                failures.add(new BulkFailure(id, "Заявка не найдена"));
                continue;
            }
            try {
                applyBulk(eventRequest, request, actor);
                succeeded++;
            } catch (RuntimeException ex) {
                failures.add(new BulkFailure(id, ex.getMessage()));
            }
        }
        audit.record("EVENT_REQUEST_BULK_" + request.action().name(), "EVENT_REQUEST", null,
                "Выполнена массовая операция", Map.of("requested", request.ids().size(), "succeeded", succeeded));
        return new BulkResult(request.ids().size(), succeeded, failures);
    }

    /** Используется CSV-сервисом внутри транзакции без дублирования правил. */
    EventRequest upsertFromImport(EventRequest existing, EventRequestRequest request, UserAccount actor) {
        if (existing == null) {
            EventRequest created = new EventRequest(UUID.randomUUID(), normalizeRequired(request.title()),
                    normalizeRequired(request.description()), actor);
            apply(created, request, actor);
            return eventRequests.save(created);
        }
        apply(existing, request, actor);
        return existing;
    }

    private void apply(EventRequest eventRequest, EventRequestRequest request, UserAccount actor) {
        eventRequest.setExternalId(normalizeNullable(request.externalId()));
        eventRequest.setTitle(normalizeRequired(request.title()));
        eventRequest.setDescription(normalizeRequired(request.description()));
        eventRequest.setVenue(normalizeNullable(request.venue()));
        eventRequest.setEmail(normalizeEmail(request.email()));
        eventRequest.setPhone(normalizeNullable(request.phone()));
        eventRequest.setEventDate(request.eventDate());
        eventRequest.setEventType(request.eventType());
        eventRequest.setOrganizer(resolveOrganizer(request.organizerId()));
        eventRequest.setStatus(request.status());
        eventRequest.setGuestsCount(request.guestsCount());
        eventRequest.setRequiresEquipment(request.requiresEquipment());
        eventRequest.setTags(normalizeTags(request.tags()));
        eventRequest.setRiskLevel(riskCalculator.calculate(request.status(), request.guestsCount(), request.requiresEquipment()));
        eventRequest.setUpdatedBy(actor);
    }

    private void applyBulk(EventRequest eventRequest, BulkRequest request, UserAccount actor) {
        switch (request.action()) {
            case ARCHIVE -> archiveInternal(eventRequest, actor);
            case RESTORE -> {
                eventRequest.setArchived(false);
                eventRequest.setArchivedAt(null);
                eventRequest.setArchivedBy(null);
                eventRequest.setUpdatedBy(actor);
            }
            case SET_STATUS -> {
                eventRequest.setStatus(request.status());
                eventRequest.setRiskLevel(riskCalculator.calculate(eventRequest.getStatus(), eventRequest.getGuestsCount(), eventRequest.isRequiresEquipment()));
                eventRequest.setUpdatedBy(actor);
            }
            case ADD_TAG -> {
                Set<String> tags = new LinkedHashSet<>(eventRequest.getTags());
                tags.add(normalizeTag(request.tag()));
                eventRequest.setTags(tags);
                eventRequest.setUpdatedBy(actor);
            }
            case REMOVE_TAG -> {
                Set<String> tags = new LinkedHashSet<>(eventRequest.getTags());
                tags.remove(normalizeTag(request.tag()));
                eventRequest.setTags(tags);
                eventRequest.setUpdatedBy(actor);
            }
        }
    }

    private static void validateBulkRequest(BulkRequest request) {
        if (request.action() == BulkAction.SET_STATUS && request.status() == null) {
            throw new BadRequestException("Для SET_STATUS требуется status");
        }
        if ((request.action() == BulkAction.ADD_TAG || request.action() == BulkAction.REMOVE_TAG)
                && (request.tag() == null || request.tag().isBlank())) {
            throw new BadRequestException("Для операции с тегом требуется tag");
        }
    }

    private static void archiveInternal(EventRequest eventRequest, UserAccount actor) {
        eventRequest.setArchived(true);
        eventRequest.setArchivedAt(Instant.now());
        eventRequest.setArchivedBy(actor);
        eventRequest.setUpdatedBy(actor);
    }

    private EventRequest require(UUID id) {
        return eventRequests.findById(id).orElseThrow(() -> new NotFoundException("Заявка не найдена"));
    }

    private Organizer resolveOrganizer(UUID id) {
        if (id == null) return null;
        Organizer organizer = groups.findById(id).orElseThrow(() -> new BadRequestException("Организатор не найден"));
        if (!organizer.isActive()) throw new BadRequestException("Нельзя назначить отключённого организатора");
        return organizer;
    }

    private void validateExternalId(String externalId, UUID currentId) {
        String normalized = normalizeNullable(externalId);
        if (normalized == null) return;
        boolean exists = currentId == null
                ? eventRequests.existsByExternalIdIgnoreCase(normalized)
                : eventRequests.existsByExternalIdIgnoreCaseAndIdNot(normalized, currentId);
        if (exists) throw new ConflictException("Внешний идентификатор уже используется");
    }

    private static void verifyVersion(Long requested, long actual) {
        if (requested == null) throw new BadRequestException("Для изменения требуется поле version");
        if (requested != actual) throw new ConflictException("Карточка уже изменена. Обновите данные и повторите операцию");
    }

    private static Set<String> normalizeTags(Set<String> tags) {
        if (tags == null) return Set.of();
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String tag : tags) result.add(normalizeTag(tag));
        if (result.size() > 20) throw new BadRequestException("Допустимо не более 20 тегов");
        return result;
    }

    private static String normalizeTag(String value) {
        String normalized = normalizeRequired(value).toLowerCase(Locale.ROOT);
        if (normalized.length() > 50) throw new BadRequestException("Тег длиннее 50 символов");
        return normalized;
    }

    private static String normalizeEmail(String value) {
        String normalized = normalizeNullable(value);
        return normalized == null ? null : normalized.toLowerCase(Locale.ROOT);
    }

    private static String normalizeRequired(String value) {
        if (value == null || value.trim().isEmpty()) throw new BadRequestException("Обязательное текстовое поле не заполнено");
        return value.trim().replaceAll("\\s+", " ");
    }

    private static String normalizeNullable(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim().replaceAll("\\s+", " ");
    }

    private static String displayName(EventRequest eventRequest) {
        return eventRequest.getTitle();
    }
}
