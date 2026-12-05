package ru.mirea.concerthall.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.concerthall.domain.Organizer;
import ru.mirea.concerthall.dto.OrganizerDtos.OrganizerRequest;
import ru.mirea.concerthall.dto.OrganizerDtos.OrganizerResponse;
import ru.mirea.concerthall.error.BadRequestException;
import ru.mirea.concerthall.error.ConflictException;
import ru.mirea.concerthall.error.NotFoundException;
import ru.mirea.concerthall.repository.OrganizerRepository;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Управление справочником организаторов. */
@Service
public class OrganizerService {
    private final OrganizerRepository organizers;
    private final AuditService audit;

    public OrganizerService(OrganizerRepository organizers, AuditService audit) {
        this.organizers = organizers;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<OrganizerResponse> list(boolean activeOnly) {
        return (activeOnly ? organizers.findByActiveTrueOrderByCodeAsc() : organizers.findAllByOrderByCodeAsc())
                .stream().map(OrganizerService::toResponse).toList();
    }

    @Transactional
    public OrganizerResponse create(OrganizerRequest request) {
        String code = normalizeCode(request.code());
        if (organizers.existsByCodeIgnoreCase(code)) throw new ConflictException("Организатор с таким кодом уже существует");
        ensureEmailAvailable(request.email(), null);
        Organizer organizer = new Organizer(UUID.randomUUID(), code, normalizeRequired(request.fullName()),
                normalizeEmail(request.email()), normalizeRequired(request.phone()));
        if (request.active() != null) organizer.setActive(request.active());
        organizers.save(organizer);
        audit.record("ORGANIZER_CREATED", "ORGANIZER", organizer.getId(), "Создан организатор " + code, Map.of());
        return toResponse(organizer);
    }

    @Transactional
    public OrganizerResponse update(UUID id, OrganizerRequest request) {
        Organizer organizer = require(id);
        if (request.version() == null || request.version() != organizer.getVersion())
            throw new ConflictException("Организатор уже изменён. Обновите список");
        String code = normalizeCode(request.code());
        organizers.findByCodeIgnoreCase(code).filter(other -> !other.getId().equals(id)).ifPresent(other -> {
            throw new ConflictException("Организатор с таким кодом уже существует");
        });
        ensureEmailAvailable(request.email(), id);
        organizer.setCode(code);
        organizer.setFullName(normalizeRequired(request.fullName()));
        organizer.setEmail(normalizeEmail(request.email()));
        organizer.setPhone(normalizeRequired(request.phone()));
        if (request.active() != null) organizer.setActive(request.active());
        organizers.flush();
        audit.record("ORGANIZER_UPDATED", "ORGANIZER", id, "Изменён организатор " + code, Map.of());
        return toResponse(organizer);
    }

    @Transactional
    public OrganizerResponse setActive(UUID id, boolean active, long version) {
        Organizer organizer = require(id);
        if (version != organizer.getVersion()) throw new ConflictException("Организатор уже изменён. Обновите список");
        organizer.setActive(active);
        organizers.flush();
        audit.record(active ? "ORGANIZER_ACTIVATED" : "ORGANIZER_DEACTIVATED", "ORGANIZER", id,
                (active ? "Активирован" : "Отключён") + " организатор " + organizer.getCode(), Map.of());
        return toResponse(organizer);
    }

    private Organizer require(UUID id) {
        return organizers.findById(id).orElseThrow(() -> new NotFoundException("Организатор не найден"));
    }

    private static OrganizerResponse toResponse(Organizer organizer) {
        return new OrganizerResponse(organizer.getId(), organizer.getCode(), organizer.getFullName(), organizer.getEmail(), organizer.getPhone(),
                organizer.isActive(), organizer.getCreatedAt(), organizer.getUpdatedAt(), organizer.getVersion());
    }

    private static String normalizeCode(String value) {
        if (value == null || value.isBlank()) throw new BadRequestException("Код организатора обязателен");
        return value.trim().replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    private void ensureEmailAvailable(String value, UUID currentId) {
        String email = normalizeEmail(value);
        organizers.findByEmailIgnoreCase(email).filter(other -> !other.getId().equals(currentId)).ifPresent(other -> {
            throw new ConflictException("Email организатора уже используется");
        });
    }

    private static String normalizeRequired(String value) {
        if (value == null || value.isBlank()) throw new BadRequestException("Обязательное поле не заполнено");
        return value.trim().replaceAll("\\s+", " ");
    }

    private static String normalizeEmail(String value) {
        return normalizeRequired(value).toLowerCase(Locale.ROOT);
    }
}
