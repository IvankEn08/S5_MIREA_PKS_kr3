package ru.mirea.concerthall.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import ru.mirea.concerthall.dto.ImportDtos.ImportMode;
import ru.mirea.concerthall.dto.ImportDtos.ImportPreview;
import ru.mirea.concerthall.dto.ImportDtos.ImportResult;
import ru.mirea.concerthall.dto.PageResponse;
import ru.mirea.concerthall.dto.EventRequestDtos.BulkRequest;
import ru.mirea.concerthall.dto.EventRequestDtos.BulkResult;
import ru.mirea.concerthall.dto.EventRequestDtos.EventRequestRequest;
import ru.mirea.concerthall.dto.EventRequestDtos.EventRequestResponse;
import ru.mirea.concerthall.service.CsvEventRequestService;
import ru.mirea.concerthall.service.EventRequestService;
import ru.mirea.concerthall.web.PageableFactory;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

/** REST-контур заявок на мероприятия. */
@RestController
@RequestMapping("/api/event-requests")
@SecurityRequirement(name = "bearerAuth")
public class EventRequestController {
    private final EventRequestService eventRequests;
    private final CsvEventRequestService csv;
    private final PageableFactory pageableFactory;

    public EventRequestController(EventRequestService eventRequests, CsvEventRequestService csv, PageableFactory pageableFactory) {
        this.eventRequests = eventRequests;
        this.csv = csv;
        this.pageableFactory = pageableFactory;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('VIEWER','EDITOR','ADMIN')")
    public PageResponse<EventRequestResponse> search(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            @RequestParam(defaultValue = "title,asc") String sort) {
        return PageResponse.from(eventRequests.search(q, pageableFactory.eventRequests(page, size, sort)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('VIEWER','EDITOR','ADMIN')")
    public EventRequestResponse get(@PathVariable UUID id) {
        return eventRequests.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
    public ResponseEntity<EventRequestResponse> create(@Valid @RequestBody EventRequestRequest request) {
        return ResponseEntity.status(201).body(eventRequests.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
    public EventRequestResponse update(@PathVariable UUID id, @Valid @RequestBody EventRequestRequest request) {
        return eventRequests.update(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
    public EventRequestResponse archive(@PathVariable UUID id) {
        return eventRequests.archive(id);
    }

    @PostMapping("/{id}/restore")
    @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
    public EventRequestResponse restore(@PathVariable UUID id) {
        return eventRequests.restore(id);
    }

    @DeleteMapping("/{id}/permanent")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> permanentDelete(
            @PathVariable UUID id,
            @RequestHeader(name = "X-Confirm-Delete", required = false) String confirmation) {
        eventRequests.permanentDelete(id, confirmation);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/bulk")
    @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
    public BulkResult bulk(@Valid @RequestBody BulkRequest request) {
        return eventRequests.bulk(request);
    }

    @PostMapping(value = "/import/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
    public ImportPreview previewImport(@RequestPart("file") MultipartFile file,
                                       @RequestParam(defaultValue = "CREATE_ONLY") ImportMode mode) {
        return csv.preview(file, mode);
    }

    @PostMapping(value = "/import/apply", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
    public ImportResult applyImport(@RequestPart("file") MultipartFile file,
                                    @RequestParam(defaultValue = "CREATE_ONLY") ImportMode mode) {
        return csv.apply(file, mode);
    }

    @GetMapping(value = "/export", produces = "text/csv;charset=UTF-8")
    @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
    public void export(@RequestParam(defaultValue = "") String q, HttpServletResponse response) throws IOException {
        String filename = "eventRequests-" + LocalDate.now() + ".csv";
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" +
                URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20"));
        csv.export(q, response.getOutputStream());
    }
}
