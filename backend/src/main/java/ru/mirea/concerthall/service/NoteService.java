package ru.mirea.concerthall.service;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.concerthall.domain.Role;
import ru.mirea.concerthall.domain.EventRequest;
import ru.mirea.concerthall.domain.EventRequestNote;
import ru.mirea.concerthall.domain.UserAccount;
import ru.mirea.concerthall.dto.NoteDtos.NoteRequest;
import ru.mirea.concerthall.dto.NoteDtos.NoteResponse;
import ru.mirea.concerthall.error.ConflictException;
import ru.mirea.concerthall.error.NotFoundException;
import ru.mirea.concerthall.repository.EventRequestNoteRepository;
import ru.mirea.concerthall.repository.EventRequestRepository;
import ru.mirea.concerthall.security.CurrentUserService;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Управляет заметками и авторскими правами на их изменение. */
@Service
public class NoteService {
    private final EventRequestNoteRepository notes;
    private final EventRequestRepository eventRequests;
    private final CurrentUserService currentUser;
    private final AuditService audit;

    public NoteService(EventRequestNoteRepository notes, EventRequestRepository eventRequests,
                       CurrentUserService currentUser, AuditService audit) {
        this.notes = notes;
        this.eventRequests = eventRequests;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<NoteResponse> list(UUID eventRequestId) {
        requireEventRequest(eventRequestId);
        return notes.findByEventRequestIdOrderByPinnedDescCreatedAtDesc(eventRequestId).stream().map(NoteService::toResponse).toList();
    }

    @Transactional
    public NoteResponse create(UUID eventRequestId, NoteRequest request) {
        EventRequest eventRequest = requireEventRequest(eventRequestId);
        UserAccount actor = currentUser.requireEntity();
        EventRequestNote note = new EventRequestNote(UUID.randomUUID(), eventRequest, actor, request.body().trim(), request.pinned());
        notes.save(note);
        audit.record("NOTE_CREATED", "EVENT_REQUEST_NOTE", note.getId(), "Добавлена заметка к заявке", Map.of("eventRequestId", eventRequestId));
        return toResponse(note);
    }

    @Transactional
    public NoteResponse update(UUID eventRequestId, UUID noteId, NoteRequest request) {
        EventRequestNote note = requireNote(eventRequestId, noteId);
        UserAccount actor = currentUser.requireEntity();
        assertOwnerOrAdmin(note, actor);
        if (request.version() == null || request.version() != note.getVersion())
            throw new ConflictException("Заметка уже изменена. Обновите данные");
        note.setBody(request.body().trim());
        note.setPinned(request.pinned());
        notes.flush();
        audit.record("NOTE_UPDATED", "EVENT_REQUEST_NOTE", noteId, "Изменена заметка", Map.of("eventRequestId", eventRequestId));
        return toResponse(note);
    }

    @Transactional
    public void delete(UUID eventRequestId, UUID noteId) {
        EventRequestNote note = requireNote(eventRequestId, noteId);
        UserAccount actor = currentUser.requireEntity();
        assertOwnerOrAdmin(note, actor);
        notes.delete(note);
        audit.record("NOTE_DELETED", "EVENT_REQUEST_NOTE", noteId, "Удалена заметка", Map.of("eventRequestId", eventRequestId));
    }

    private EventRequest requireEventRequest(UUID id) {
        return eventRequests.findById(id).orElseThrow(() -> new NotFoundException("Заявка не найдена"));
    }

    private EventRequestNote requireNote(UUID eventRequestId, UUID noteId) {
        EventRequestNote note = notes.findById(noteId).orElseThrow(() -> new NotFoundException("Заметка не найдена"));
        if (!note.getEventRequest().getId().equals(eventRequestId)) throw new NotFoundException("Заметка не найдена");
        return note;
    }

    private static void assertOwnerOrAdmin(EventRequestNote note, UserAccount actor) {
        if (!note.getAuthor().getId().equals(actor.getId()) && !actor.getRoles().contains(Role.ADMIN)) {
            throw new AccessDeniedException("Only note author or administrator can modify it");
        }
    }

    private static NoteResponse toResponse(EventRequestNote note) {
        return new NoteResponse(note.getId(), note.getEventRequest().getId(), note.getAuthor().getId(),
                note.getAuthor().getDisplayName(), note.getBody(), note.isPinned(),
                note.getCreatedAt(), note.getUpdatedAt(), note.getVersion());
    }
}
