package ru.mirea.concerthall.filter;

import org.springframework.stereotype.Component;
import ru.mirea.concerthall.domain.EventRequestStatus;
import ru.mirea.concerthall.domain.RiskLevel;
import ru.mirea.concerthall.domain.EventType;
import ru.mirea.concerthall.error.BadRequestException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Разбирает фильтры в безопасные параметры Criteria API. */
@Component
public class SmartFilterParser {
    private static final Pattern TOKEN = Pattern.compile("\\\"([^\\\"]*)\\\"|(\\S+)");
    private static final Pattern GUESTS = Pattern.compile("^(?:guests|гости)(<=|>=|=|<|>)([0-9]+)$", Pattern.CASE_INSENSITIVE);

    public EventRequestFilter parse(String source) {
        List<String> free = new ArrayList<>();
        List<EventRequestFilter.GuestCountConstraint> guestCounts = new ArrayList<>();
        String organizer = null;
        EventRequestStatus status = null;
        EventType eventType = null;
        Boolean equipment = null;
        RiskLevel risk = null;
        String tag = null;
        Boolean archived = false;
        if (source == null || source.isBlank()) return new EventRequestFilter("", null, null, null, null, null, null, false, List.of());
        if (source.length() > 500) throw new BadRequestException("Строка фильтра слишком длинная");

        Matcher matcher = TOKEN.matcher(source.trim());
        while (matcher.find()) {
            String token = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            String lower = token.toLowerCase(Locale.ROOT);
            Matcher guests = GUESTS.matcher(lower);
            if (guests.matches()) {
                int value = Integer.parseInt(guests.group(2));
                if (value > 1500) throw new BadRequestException("Количество гостей не может превышать 1500");
                guestCounts.add(new EventRequestFilter.GuestCountConstraint(operator(guests.group(1)), value));
                continue;
            }
            int colon = token.indexOf(':');
            if (colon < 1) { free.add(token); continue; }
            String key = lower.substring(0, colon);
            String value = token.substring(colon + 1).trim();
            String normalized = value.toLowerCase(Locale.ROOT);
            switch (key) {
                case "organizer", "организатор" -> organizer = value;
                case "status", "статус" -> status = status(normalized);
                case "type", "eventtype", "тип" -> eventType = eventType(normalized);
                case "equipment", "оборудование" -> equipment = bool(normalized, "оборудование");
                case "risk", "риск" -> risk = risk(normalized);
                case "tag", "тег" -> tag = value;
                case "archived", "архив" -> archived = normalized.equals("all") || normalized.equals("все") ? null : bool(normalized, "архив");
                default -> free.add(token);
            }
        }
        return new EventRequestFilter(String.join(" ", free), blank(organizer), status, eventType, equipment, risk,
                blank(tag), archived, List.copyOf(guestCounts));
    }

    private static EventRequestFilter.Operator operator(String value) {
        return switch (value) {
            case "<" -> EventRequestFilter.Operator.LT;
            case "<=" -> EventRequestFilter.Operator.LTE;
            case "=" -> EventRequestFilter.Operator.EQ;
            case ">=" -> EventRequestFilter.Operator.GTE;
            case ">" -> EventRequestFilter.Operator.GT;
            default -> throw new BadRequestException("Неизвестный оператор числа гостей");
        };
    }

    private static EventRequestStatus status(String value) {
        return switch (value.toLowerCase(Locale.ROOT).replace('-', '_')) {
            case "new", "новая", "новые" -> EventRequestStatus.NEW;
            case "approved", "одобрена", "согласована" -> EventRequestStatus.APPROVED;
            case "rejected", "отклонена" -> EventRequestStatus.REJECTED;
            case "completed", "завершена" -> EventRequestStatus.COMPLETED;
            case "cancelled", "canceled", "отменена" -> EventRequestStatus.CANCELLED;
            default -> throw new BadRequestException("Неизвестный статус: " + value);
        };
    }

    private static EventType eventType(String value) {
        try { return EventType.valueOf(value.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ex) { throw new BadRequestException("Неизвестный тип мероприятия: " + value); }
    }

    private static RiskLevel risk(String value) {
        return switch (value) {
            case "not_applicable", "не_применяется" -> RiskLevel.NOT_APPLICABLE;
            case "low", "низкий" -> RiskLevel.LOW;
            case "medium", "средний" -> RiskLevel.MEDIUM;
            case "high", "высокий" -> RiskLevel.HIGH;
            case "critical", "критический" -> RiskLevel.CRITICAL;
            default -> throw new BadRequestException("Неизвестный уровень риска: " + value);
        };
    }

    private static Boolean bool(String value, String field) {
        return switch (value) {
            case "yes", "да", "true", "1" -> true;
            case "no", "нет", "false", "0" -> false;
            default -> throw new BadRequestException("Поле «" + field + "» принимает да/нет");
        };
    }

    private static String blank(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
