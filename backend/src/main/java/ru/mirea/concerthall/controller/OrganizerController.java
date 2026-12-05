package ru.mirea.concerthall.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.mirea.concerthall.dto.OrganizerDtos.OrganizerRequest;
import ru.mirea.concerthall.dto.OrganizerDtos.OrganizerResponse;
import ru.mirea.concerthall.service.OrganizerService;

import java.util.List;
import java.util.UUID;

/** REST-контур справочника организаторов. */
@RestController
@RequestMapping("/api/organizers")
@SecurityRequirement(name = "bearerAuth")
public class OrganizerController {
    private final OrganizerService groups;

    public OrganizerController(OrganizerService groups) { this.groups = groups; }

    @GetMapping
    @PreAuthorize("hasAnyRole('VIEWER','EDITOR','ADMIN')")
    public List<OrganizerResponse> list(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return groups.list(activeOnly);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<OrganizerResponse> create(@Valid @RequestBody OrganizerRequest request) {
        return ResponseEntity.status(201).body(groups.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public OrganizerResponse update(@PathVariable UUID id, @Valid @RequestBody OrganizerRequest request) {
        return groups.update(id, request);
    }

    @PatchMapping("/{id}/active")
    @PreAuthorize("hasRole('ADMIN')")
    public OrganizerResponse setActive(@PathVariable UUID id, @RequestParam boolean active, @RequestParam long version) {
        return groups.setActive(id, active, version);
    }
}
