package ru.mirea.concerthall.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ru.mirea.concerthall.domain.RiskLevel;
import ru.mirea.concerthall.domain.EventRequestStatus;
import ru.mirea.concerthall.domain.EventType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** DTO-контракты заявок и массовых операций. */
public final class EventRequestDtos {
    private EventRequestDtos() {
    }

    /** Входная модель создания и изменения карточки. */
    public record EventRequestRequest(
            @Size(max = 100) String externalId,
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 4000) String description,
            @Size(max = 200) String venue,
            @Email @Size(max = 254) String email,
            @Pattern(regexp = "^\\+7-\\d{3}-\\d{3}-\\d{2}-\\d{2}$", message = "некорректный телефон") String phone,
            @NotNull LocalDate eventDate,
            UUID organizerId,
            @NotNull EventType eventType,
            @NotNull EventRequestStatus status,
            @NotNull @Min(1) @Max(1500) Integer guestsCount,
            boolean requiresEquipment,
            @Size(max = 20) Set<@NotBlank @Size(max = 50) String> tags,
            Long version) {
    }

/** Выходная карточка заявки. */
    public record EventRequestResponse(
            UUID id,
            String externalId,
            String title,
            String description,
            String venue,
            String displayName,
            String email,
            String phone,
            LocalDate eventDate,
            UUID organizerId,
            String organizerCode,
            String organizerName,
            EventType eventType,
            EventRequestStatus status,
            Integer guestsCount,
            boolean requiresEquipment,
            RiskLevel riskLevel,
            boolean archived,
            Instant archivedAt,
            Set<String> tags,
            Instant createdAt,
            Instant updatedAt,
            long version) {
    }

    /** Поддерживаемые массовые действия. */
    public enum BulkAction { ARCHIVE, RESTORE, SET_STATUS, ADD_TAG, REMOVE_TAG }

    /** Запрос массового изменения. */
    public record BulkRequest(
            @NotNull @Size(min = 1, max = 500) Set<UUID> ids,
            @NotNull BulkAction action,
            EventRequestStatus status,
            @Size(max = 50) String tag) {
    }

    /** Результат массовой операции с явным списком ошибок. */
    public record BulkResult(int requested, int succeeded, List<BulkFailure> failures) {
    }

    /** Ошибка отдельной записи в массовой операции. */
    public record BulkFailure(UUID id, String message) {
    }
}
