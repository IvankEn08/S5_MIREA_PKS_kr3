package ru.mirea.concerthall.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.mirea.concerthall.domain.Organizer;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Репозиторий справочника организаторов. */
public interface OrganizerRepository extends JpaRepository<Organizer, UUID> {
    Optional<Organizer> findByCodeIgnoreCase(String code);
    Optional<Organizer> findByEmailIgnoreCase(String email);
    boolean existsByCodeIgnoreCase(String code);
    List<Organizer> findAllByOrderByCodeAsc();
    List<Organizer> findByActiveTrueOrderByCodeAsc();
}
