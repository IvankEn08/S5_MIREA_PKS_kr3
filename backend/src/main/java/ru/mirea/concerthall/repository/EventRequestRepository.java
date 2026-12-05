package ru.mirea.concerthall.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import ru.mirea.concerthall.domain.EventRequest;
import ru.mirea.concerthall.domain.EventRequestStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence gateway for eventRequests, smart specifications and compact analytics. */
public interface EventRequestRepository extends JpaRepository<EventRequest, UUID>, JpaSpecificationExecutor<EventRequest> {
    boolean existsByExternalIdIgnoreCase(String externalId);
    boolean existsByExternalIdIgnoreCaseAndIdNot(String externalId, UUID id);
    Optional<EventRequest> findByExternalIdIgnoreCase(String externalId);
    long countByArchivedFalse();
    long countByArchivedTrue();
    long countByArchivedFalseAndRequiresEquipmentTrue();
    long countByArchivedFalseAndStatus(EventRequestStatus status);

    @Query("select coalesce(avg(s.guestsCount), 0) from EventRequest s where s.archived = false and s.guestsCount is not null")
    Double averageGuestsCountForActive();

    @Query("select coalesce(g.fullName, 'Без организатора'), count(s) from EventRequest s left join s.organizer g " +
           "where s.archived = false group by g.fullName order by count(s) desc")
    List<Object[]> countActiveByOrganizer();

    @Query("select s.status, count(s) from EventRequest s where s.archived = false group by s.status order by count(s) desc")
    List<Object[]> countActiveByStatus();

    @Query("select s.riskLevel, count(s) from EventRequest s where s.archived = false group by s.riskLevel order by count(s) desc")
    List<Object[]> countActiveByRisk();
}
