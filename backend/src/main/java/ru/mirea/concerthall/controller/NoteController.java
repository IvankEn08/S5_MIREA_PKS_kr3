package ru.mirea.concerthall.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.mirea.concerthall.dto.NoteDtos.NoteRequest;
import ru.mirea.concerthall.dto.NoteDtos.NoteResponse;
import ru.mirea.concerthall.service.NoteService;

import java.util.List;
import java.util.UUID;

/** REST-контур преподавательских заметок. */
@RestController
@RequestMapping("/api/event-requests/{eventRequestId}/notes")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
public class NoteController {
    private final NoteService notes;

    public NoteController(NoteService notes) { this.notes = notes; }

    @GetMapping
    public List<NoteResponse> list(@PathVariable UUID eventRequestId) { return notes.list(eventRequestId); }

    @PostMapping
    public ResponseEntity<NoteResponse> create(@PathVariable UUID eventRequestId,
                                               @Valid @RequestBody NoteRequest request) {
        return ResponseEntity.status(201).body(notes.create(eventRequestId, request));
    }

    @PutMapping("/{noteId}")
    public NoteResponse update(@PathVariable UUID eventRequestId, @PathVariable UUID noteId,
                               @Valid @RequestBody NoteRequest request) {
        return notes.update(eventRequestId, noteId, request);
    }

    @DeleteMapping("/{noteId}")
    public ResponseEntity<Void> delete(@PathVariable UUID eventRequestId, @PathVariable UUID noteId) {
        notes.delete(eventRequestId, noteId);
        return ResponseEntity.noContent().build();
    }
}
