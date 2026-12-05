package ru.mirea.concerthall.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.mirea.concerthall.domain.EventRequestNote;

import java.util.List;
import java.util.UUID;

/** Persistence gateway for eventRequest notes. */
public interface EventRequestNoteRepository extends JpaRepository<EventRequestNote, UUID> {
    List<EventRequestNote> findByEventRequestIdOrderByPinnedDescCreatedAtDesc(UUID eventRequestId);
}
