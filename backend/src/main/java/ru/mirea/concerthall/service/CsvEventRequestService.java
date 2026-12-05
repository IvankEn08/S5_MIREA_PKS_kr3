package ru.mirea.concerthall.service;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import ru.mirea.concerthall.config.AppProperties;
import ru.mirea.concerthall.domain.EventRequest;
import ru.mirea.concerthall.domain.EventRequestStatus;
import ru.mirea.concerthall.domain.EventType;
import ru.mirea.concerthall.domain.Organizer;
import ru.mirea.concerthall.domain.UserAccount;
import ru.mirea.concerthall.dto.ImportDtos.ImportMode;
import ru.mirea.concerthall.dto.ImportDtos.ImportPreview;
import ru.mirea.concerthall.dto.ImportDtos.ImportResult;
import ru.mirea.concerthall.dto.ImportDtos.RowIssue;
import ru.mirea.concerthall.dto.EventRequestDtos.EventRequestRequest;
import ru.mirea.concerthall.dto.EventRequestDtos.EventRequestResponse;
import ru.mirea.concerthall.error.BadRequestException;
import ru.mirea.concerthall.filter.SmartFilterParser;
import ru.mirea.concerthall.filter.EventRequestSpecifications;
import ru.mirea.concerthall.repository.EventRequestRepository;
import ru.mirea.concerthall.repository.OrganizerRepository;
import ru.mirea.concerthall.security.CurrentUserService;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Защищённый CSV import/export.
 *
 * <p>Предварительная проверка отделена от импорта: ошибки видны до записи в базу.
 * При экспорте нейтрализуются значения, которые Excel может воспринять как формулы.</p>
 */
@Service
public class CsvEventRequestService {
    private static final String[] HEADERS = {
            "externalId", "description", "title", "venue", "email", "phone",
            "eventDate", "organizer", "eventType", "status", "guestsCount", "requiresEquipment", "tags"
    };

    private final EventRequestRepository eventRequests;
    private final OrganizerRepository groups;
    private final EventRequestService eventRequestService;
    private final CurrentUserService currentUser;
    private final SmartFilterParser parser;
    private final EventRequestMapper mapper;
    private final Validator validator;
    private final AppProperties properties;
    private final AuditService audit;

    public CsvEventRequestService(EventRequestRepository eventRequests, OrganizerRepository groups,
                             EventRequestService eventRequestService, CurrentUserService currentUser,
                             SmartFilterParser parser, EventRequestMapper mapper, Validator validator,
                             AppProperties properties, AuditService audit) {
        this.eventRequests = eventRequests;
        this.groups = groups;
        this.eventRequestService = eventRequestService;
        this.currentUser = currentUser;
        this.parser = parser;
        this.mapper = mapper;
        this.validator = validator;
        this.properties = properties;
        this.audit = audit;
    }

    /** Проверяет CSV без записи в базу. */
    @Transactional(readOnly = true)
    public ImportPreview preview(MultipartFile file, ImportMode mode) {
        ParsedFile parsed = parse(file, mode == null ? ImportMode.CREATE_ONLY : mode);
        return new ImportPreview(parsed.totalRows(), parsed.rows().size(), parsed.issues().size(), parsed.issues());
    }

    /** Применяет только валидные строки и возвращает детальный итог. */
    @Transactional
    public ImportResult apply(MultipartFile file, ImportMode mode) {
        ImportMode effectiveMode = mode == null ? ImportMode.CREATE_ONLY : mode;
        ParsedFile parsed = parse(file, effectiveMode);
        UserAccount actor = currentUser.requireEntity();
        int created = 0;
        int updated = 0;
        int skipped = parsed.issues().size();
        List<RowIssue> runtimeIssues = new ArrayList<>(parsed.issues());

        for (ParsedRow row : parsed.rows()) {
            try {
                EventRequest existing = eventRequests.findByExternalIdIgnoreCase(row.request().externalId()).orElse(null);
                if (existing != null && effectiveMode == ImportMode.CREATE_ONLY) {
                    runtimeIssues.add(new RowIssue(row.rowNumber(), "externalId", "Запись уже существует"));
                    skipped++;
                    continue;
                }
                eventRequestService.upsertFromImport(existing, row.request(), actor);
                if (existing == null) created++; else updated++;
            } catch (RuntimeException ex) {
                runtimeIssues.add(new RowIssue(row.rowNumber(), "row", safeMessage(ex)));
                skipped++;
            }
        }
        audit.record("EVENT_REQUEST_CSV_IMPORTED", "EVENT_REQUEST", null, "Импортированы заявки из CSV",
                Map.of("created", created, "updated", updated, "skipped", skipped, "mode", effectiveMode.name()));
        return new ImportResult(parsed.totalRows(), created, updated, skipped, List.copyOf(runtimeIssues));
    }

    /** Потоково экспортирует текущую выборку без загрузки всего набора в память. */
    @Transactional(readOnly = true)
    public void export(String query, OutputStream output) throws IOException {
        // BOM записывается до создания CSVPrinter, иначе заголовок окажется перед BOM.
        output.write("\ufeff".getBytes(StandardCharsets.UTF_8));
        try (Writer writer = new OutputStreamWriter(output, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder().setHeader(HEADERS).get())) {
            int page = 0;
            while (true) {
                var result = eventRequests.findAll(EventRequestSpecifications.from(parser.parse(query)),
                        PageRequest.of(page, 500, Sort.by("description").ascending().and(Sort.by("title").ascending())));
                for (EventRequest eventRequest : result.getContent()) {
                    EventRequestResponse dto = mapper.toResponse(eventRequest);
                    printer.printRecord(
                            safeCell(dto.externalId()), safeCell(dto.description()), safeCell(dto.title()),
                            safeCell(dto.venue()), safeCell(dto.email()), safeCell(dto.phone()),
                            dto.eventDate(), safeCell(dto.organizerCode()), dto.eventType(), dto.status(), dto.guestsCount(),
                            dto.requiresEquipment(), safeCell(String.join("|", dto.tags())));
                }
                if (result.isLast()) break;
                page++;
            }
            printer.flush();
        }
        audit.record("EVENT_REQUEST_CSV_EXPORTED", "EVENT_REQUEST", null, "Экспортирована выборка заявок", Map.of("query", query == null ? "" : query));
    }

    private ParsedFile parse(MultipartFile file, ImportMode mode) {
        if (file == null || file.isEmpty()) throw new BadRequestException("Выберите непустой CSV-файл");
        List<ParsedRow> validRows = new ArrayList<>();
        List<RowIssue> issues = new ArrayList<>();
        Set<String> externalIdsInFile = new LinkedHashSet<>();
        int total = 0;

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .get();
        try (Reader reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            reader.mark(1);
            if (reader.read() != '\ufeff') reader.reset();
            try (CSVParser csv = CSVParser.parse(reader, format)) {
                validateHeaders(csv.getHeaderMap());
                for (CSVRecord record : csv) {
                    total++;
                    long rowNumber = record.getRecordNumber() + 1;
                    if (total > properties.importLimits().maxRows()) {
                        throw new BadRequestException("CSV содержит больше " + properties.importLimits().maxRows() + " строк");
                    }
                    try {
                        ParsedRow row = toRow(record, rowNumber);
                        Set<ConstraintViolation<EventRequestRequest>> violations = validator.validate(row.request());
                        if (!violations.isEmpty()) {
                            for (ConstraintViolation<EventRequestRequest> violation : violations) {
                                issues.add(new RowIssue(rowNumber, violation.getPropertyPath().toString(), violation.getMessage()));
                            }
                            continue;
                        }
                        String key = row.request().externalId().toLowerCase(Locale.ROOT);
                        if (!externalIdsInFile.add(key)) {
                            issues.add(new RowIssue(rowNumber, "externalId", "Дубликат externalId внутри файла"));
                            continue;
                        }
                        if (mode == ImportMode.CREATE_ONLY && eventRequests.existsByExternalIdIgnoreCase(row.request().externalId())) {
                            issues.add(new RowIssue(rowNumber, "externalId", "Запись уже существует"));
                            continue;
                        }
                        validRows.add(row);
                    } catch (RuntimeException ex) {
                        issues.add(new RowIssue(rowNumber, "row", safeMessage(ex)));
                    }
                }
            }
        } catch (IOException ex) {
            throw new BadRequestException("Не удалось прочитать CSV в UTF-8");
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Некорректная структура CSV: " + ex.getMessage());
        }
        return new ParsedFile(total, List.copyOf(validRows), List.copyOf(issues));
    }

    private ParsedRow toRow(CSVRecord record, long rowNumber) {
        String externalId = required(record, "externalId");
        String organizerCode = nullable(record, "organizer");
        Organizer organizer = organizerCode == null ? null : groups.findByCodeIgnoreCase(organizerCode)
                .orElseThrow(() -> new BadRequestException("Организатор не найден: " + organizerCode));
        if (organizer != null && !organizer.isActive()) throw new BadRequestException("Организатор отключён: " + organizerCode);

        EventRequestRequest request = new EventRequestRequest(
                externalId,
                required(record, "title"),
                required(record, "description"),
                nullable(record, "venue"),
                nullable(record, "email"),
                nullable(record, "phone"),
                parseDate(nullable(record, "eventDate")),
                organizer == null ? null : organizer.getId(),
                parseEventType(required(record, "eventType")),
                parseStatus(required(record, "status")),
                parseGuestCount(nullable(record, "guestsCount")),
                parseBoolean(nullable(record, "requiresEquipment")),
                parseTags(nullable(record, "tags")),
                null);
        return new ParsedRow(rowNumber, request);
    }

    private static void validateHeaders(Map<String, Integer> actual) {
        for (String header : HEADERS) {
            if (!actual.containsKey(header)) throw new BadRequestException("Отсутствует колонка: " + header);
        }
    }

    private static String required(CSVRecord record, String field) {
        String value = nullable(record, field);
        if (value == null) throw new BadRequestException("Не заполнено поле " + field);
        return value;
    }

    private static String nullable(CSVRecord record, String field) {
        String value = record.get(field);
        if (value == null) return null;
        value = value.replace("\ufeff", "").trim();
        return value.isEmpty() ? null : value;
    }

    private static LocalDate parseDate(String value) {
        if (value == null) return null;
        try { return LocalDate.parse(value); }
        catch (DateTimeParseException ex) { throw new BadRequestException("Дата должна иметь формат YYYY-MM-DD"); }
    }

    private static Integer parseGuestCount(String value) {
        if (value == null) return null;
        try { return Integer.valueOf(value); }
        catch (NumberFormatException ex) { throw new BadRequestException("Некорректный guestsCount"); }
    }

    private static EventType parseEventType(String value) {
        try { return EventType.valueOf(value.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ex) { throw new BadRequestException("Неизвестный eventType: " + value); }
    }

    private static boolean parseBoolean(String value) {
        if (value == null) return false;
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "true", "1", "yes", "да" -> true;
            case "false", "0", "no", "нет" -> false;
            default -> throw new BadRequestException("requiresEquipment принимает true/false или да/нет");
        };
    }

    private static EventRequestStatus parseStatus(String value) {
        String normalized = value.toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return switch (normalized) {
            case "new", "новая" -> EventRequestStatus.NEW;
            case "approved", "согласована", "одобрена" -> EventRequestStatus.APPROVED;
            case "rejected", "отклонена" -> EventRequestStatus.REJECTED;
            case "completed", "завершена" -> EventRequestStatus.COMPLETED;
            case "cancelled", "canceled", "отменена" -> EventRequestStatus.CANCELLED;
            default -> throw new BadRequestException("Неизвестный status: " + value);
        };
    }

    private static Set<String> parseTags(String value) {
        if (value == null) return Set.of();
        LinkedHashSet<String> tags = new LinkedHashSet<>();
        Arrays.stream(value.split("\\|")).map(String::trim).filter(v -> !v.isEmpty())
                .map(v -> v.toLowerCase(Locale.ROOT)).forEach(tags::add);
        return tags;
    }

    private static String safeCell(Object value) {
        if (value == null) return "";
        String cell = String.valueOf(value);
        if (!cell.isEmpty() && "=+-@\t\r".indexOf(cell.charAt(0)) >= 0) return "'" + cell;
        return cell;
    }

    private static String safeMessage(RuntimeException ex) {
        String message = ex.getMessage();
        return message == null || message.isBlank() ? "Некорректная строка" : message;
    }

    private record ParsedRow(long rowNumber, EventRequestRequest request) { }
    private record ParsedFile(int totalRows, List<ParsedRow> rows, List<RowIssue> issues) { }
}

