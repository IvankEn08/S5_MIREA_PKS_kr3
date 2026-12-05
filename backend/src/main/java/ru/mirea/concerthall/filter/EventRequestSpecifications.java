package ru.mirea.concerthall.filter;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import ru.mirea.concerthall.domain.EventRequest;
import ru.mirea.concerthall.domain.Organizer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Создаёт параметризованную JPA Specification из разобранного фильтра. */
public final class EventRequestSpecifications {
    private EventRequestSpecifications() { }

    public static Specification<EventRequest> from(EventRequestFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            query.distinct(true);

            if (filter.archived() != null) predicates.add(cb.equal(root.get("archived"), filter.archived()));
            if (filter.status() != null) predicates.add(cb.equal(root.get("status"), filter.status()));
            if (filter.eventType() != null) predicates.add(cb.equal(root.get("eventType"), filter.eventType()));
            if (filter.requiresEquipment() != null) predicates.add(cb.equal(root.get("requiresEquipment"), filter.requiresEquipment()));
            if (filter.risk() != null) predicates.add(cb.equal(root.get("riskLevel"), filter.risk()));

            Join<EventRequest, Organizer> organizerJoin = root.join("organizer", JoinType.LEFT);
            if (filter.organizer() != null) {
                predicates.add(cb.like(cb.lower(organizerJoin.get("fullName")), "%" + escape(filter.organizer()) + "%", '\\'));
            }
            if (filter.tag() != null) {
                Join<EventRequest, String> tagJoin = root.joinSet("tags", JoinType.LEFT);
                predicates.add(cb.equal(cb.lower(tagJoin), filter.tag().toLowerCase(Locale.ROOT)));
            }
            if (filter.freeText() != null && !filter.freeText().isBlank()) {
                String like = "%" + escape(filter.freeText()) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("description")), like, '\\'),
                        cb.like(cb.lower(root.get("title")), like, '\\'),
                        cb.like(cb.lower(root.get("venue")), like, '\\'),
                        cb.like(cb.lower(root.get("email")), like, '\\'),
                        cb.like(cb.lower(root.get("externalId")), like, '\\'),
                        cb.like(cb.lower(organizerJoin.get("fullName")), like, '\\')));
            }
            filter.guestCountConstraints().forEach(constraint -> predicates.add(switch (constraint.operator()) {
                case LT -> cb.lessThan(root.<Integer>get("guestsCount"), constraint.value());
                case LTE -> cb.lessThanOrEqualTo(root.<Integer>get("guestsCount"), constraint.value());
                case EQ -> cb.equal(root.get("guestsCount"), constraint.value());
                case GTE -> cb.greaterThanOrEqualTo(root.<Integer>get("guestsCount"), constraint.value());
                case GT -> cb.greaterThan(root.<Integer>get("guestsCount"), constraint.value());
            }));
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String escape(String value) {
        return value.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
