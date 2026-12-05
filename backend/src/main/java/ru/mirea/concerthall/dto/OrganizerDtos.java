package ru.mirea.concerthall.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/** DTO-контракты справочника организаторов. */
public final class OrganizerDtos {
    private OrganizerDtos() {
    }

    public record OrganizerRequest(
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 100) String fullName,
            @NotBlank @Email @Size(max = 100) String email,
            @NotBlank @Size(max = 20) String phone,
            Boolean active,
            Long version) {
    }

    public record OrganizerResponse(
            UUID id,
            String code,
            String fullName,
            String email,
            String phone,
            boolean active,
            Instant createdAt,
            Instant updatedAt,
            long version) {
    }
}
