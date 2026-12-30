package com.bervan.investtrack.api;

import com.bervan.budget.BudgetEntryTag;
import com.bervan.budget.entry.BudgetEntry;
import com.bervan.budget.entry.BudgetEntryService;
import com.bervan.common.config.EntityConfigValidator;
import com.bervan.common.controller.BaseOwnedController;
import com.bervan.common.controller.ImportResult;
import com.bervan.common.controller.ValidationErrorResponse;
import com.bervan.common.mapper.BervanDTOMapper;
import com.bervan.common.search.SearchRequest;
import com.bervan.common.search.model.Operator;
import com.bervan.common.search.model.SearchOperation;
import com.bervan.common.search.model.SortDirection;
import com.bervan.common.service.AuthService;
import com.bervan.investtrack.service.BudgetChartDataService;
import com.bervan.investtrack.service.BudgetEntryAttachmentService;
import com.bervan.investtrack.service.ReceiptScanningService;
import com.bervan.logging.JsonLogger;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static java.util.Objects.requireNonNullElse;

@RestController
@RequestMapping("/api/invest-track/budget-entries")
public class BudgetEntryRestController extends BaseOwnedController<BudgetEntry, UUID> {

    private final BudgetEntryService budgetEntryService;
    private final ReceiptScanningService receiptScanningService;
    private final BudgetChartDataService charts;
    private final BudgetEntryAttachmentService attachmentService;
    private final JsonLogger log = JsonLogger.getLogger(getClass(), "investments");

    public BudgetEntryRestController(BudgetEntryService budgetEntryService,
                                     EntityConfigValidator validator,
                                     BudgetChartDataService charts,
                                     ReceiptScanningService receiptScanningService,
                                     BudgetEntryAttachmentService attachmentService,
                                     BervanDTOMapper bervanDTOMapper) {
        super(budgetEntryService, bervanDTOMapper, validator, "BudgetEntry");
        this.budgetEntryService = budgetEntryService;
        this.charts = charts;
        this.receiptScanningService = receiptScanningService;
        this.attachmentService = attachmentService;
    }

    private BudgetEntryDto toDto(BudgetEntry e) {
        // Write responses use a space after the comma, unlike list and export responses.
        String commaSeparatedTags = e.getTags().stream().map(BudgetEntryTag::getName).collect(Collectors.joining(", "));

        return new BudgetEntryDto(e.getId(), e.getName(), e.getCategory(), e.getCurrency(), e.getValue(),
                e.getEntryDate(), e.getPaymentMethod(), e.getEntryType(), e.getNotes(), commaSeparatedTags,
                e.getIsRecurring(), e.getModificationDate());
    }

    @Override
    protected SearchRequest buildSearchRequest(MultiValueMap<String, String> params, Class<?> entityClass) {
        SearchRequest request = super.buildSearchRequest(params, entityClass);
        if (params == null) return request;

        String tags = params.getFirst("tags");
        if (tags != null && !tags.isBlank()) {
            request.addCriterion("BUDGET_TAG_FILTER", entityClass, "[tags].name",
                    SearchOperation.LIKE_OPERATION, tags.strip());
        }

        String filter = params.getFirst("filter");
        if (filter != null && !filter.isBlank()) {
            request.addCriterion("TEXT_FILTER_GROUP", Operator.OR_OPERATOR, entityClass, "[tags].name",
                    SearchOperation.LIKE_OPERATION, filter);
        }
        return request;
    }

    @GetMapping
    public ResponseEntity<Page<BudgetEntryDto>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam MultiValueMap<String, String> allParams) {
        return super.search(allParams, page, size, BudgetEntryDto.class, BudgetEntry.class, "entryDate", SortDirection.DESC);
    }

    @GetMapping(path = "/money-flow")
    public ResponseEntity<MoneyFlowDto> getMoneyFlow(
            @RequestParam MultiValueMap<String, String> allParams) {
        return ResponseEntity.ok(charts.moneyFlow(list(0, 10_000, allParams).getBody().getContent()));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam MultiValueMap<String, String> allParams) {
        return super.exportAll(allParams, BudgetEntryDto.class, "budget-entries", BudgetEntry.class);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportResult> importData(@RequestParam("file") MultipartFile file) {
        return super.importAll(file, BudgetEntryRequestDto.class);
    }

    @GetMapping("/categories")
    public ResponseEntity<List<String>> getCategories() {
        return ResponseEntity.ok(budgetEntryService.availableCategories());
    }

    @GetMapping("/tags")
    public ResponseEntity<List<BudgetTagDto>> getTags() {
        return ResponseEntity.ok(budgetEntryService.availableTags().stream()
                .map(tag -> new BudgetTagDto(tag.getId(), tag.getName())).toList());
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> create(@RequestBody BudgetEntryRequestDto req) {
        BudgetEntry entry = new BudgetEntry();
        entry.setId(Objects.requireNonNullElseGet(req.getId(), UUID::randomUUID));
        return save(entry, req, true);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public ResponseEntity<?> createWithAttachments(@RequestPart("entry") BudgetEntryRequestDto req,
                                                   @RequestPart(value = "files", required = false) List<MultipartFile> files) {
        ResponseEntity<?> response = create(req);
        if (!response.getStatusCode().is2xxSuccessful()) return response;
        BudgetEntryDto created = (BudgetEntryDto) response.getBody();
        if (created != null && files != null && !files.isEmpty()) {
            attachmentService.addAttachments(created.getId(), files);
        }
        return response;
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> update(@PathVariable UUID id, @RequestBody BudgetEntryRequestDto req) {
        if (req.getId() == null) req.setId(id);
        Optional<BudgetEntry> match = service.loadById(id);
        if (match.isEmpty()) return ResponseEntity.notFound().build();
        return save(match.get(), req, false);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public ResponseEntity<?> updateWithAttachments(@PathVariable UUID id,
                                                   @RequestPart("entry") BudgetEntryRequestDto req,
                                                   @RequestPart(value = "files", required = false) List<MultipartFile> files) {
        ResponseEntity<?> response = update(id, req);
        if (!response.getStatusCode().is2xxSuccessful()) return response;
        if (files != null && !files.isEmpty()) attachmentService.addAttachments(id, files);
        return response;
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        Optional<BudgetEntry> match = service.loadById(id);
        if (match.isEmpty()) return ResponseEntity.notFound().build();
        attachmentService.deleteAllForEntry(id);
        service.delete(match.get());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/scan-receipt")
    public ResponseEntity<?> scanReceipt(@RequestBody ReceiptScanRequest req) {
        if (req.base64Image == null || req.base64Image.isBlank()) {
            return ResponseEntity.badRequest().body(new ValidationErrorResponse(
                    List.of(new EntityConfigValidator.FieldError("base64Image", "Image data is required"))
            ));
        }

        try {
            var parsed = receiptScanningService.scanReceipt(req.base64Image, budgetEntryService.availableCategories());
            return ResponseEntity.ok(parsed.stream().map(item -> preview(item, req.entryDate)).toList());
        } catch (IOException e) {
            log.error("Failed to scan receipt", e);
            return ResponseEntity.ok(List.of());
        }
    }

    private BudgetEntryDto preview(ReceiptScanningService.ParsedReceiptEntry item, LocalDate fallbackDate) {
        LocalDate date = item.getDate() != null ? item.getDate() : Objects.requireNonNullElseGet(fallbackDate, LocalDate::now);
        return new BudgetEntryDto(null, requireNonNullElse(item.getName(), "Receipt item"),
                requireNonNullElse(item.getCategory(), "Uncategorized"), requireNonNullElse(item.getCurrency(), "PLN"),
                requireNonNullElse(item.getValue(), BigDecimal.ZERO), date, "Card", "Expense", item.getNotes(),
                "", false, LocalDateTime.now());
    }

    private ResponseEntity<?> save(BudgetEntry entry, BudgetEntryRequestDto req, boolean creating) {
        // Only supplied fields may change. In particular, keep the managed attachment and tag collections.
        Map<String, Object> fields = new HashMap<>();
        apply(fields, "name", req.getName(), entry::setName);
        apply(fields, "category", req.getCategory(), entry::setCategory);
        apply(fields, "currency", req.getCurrency(), entry::setCurrency);
        apply(fields, "value", req.getValue(), entry::setValue);
        apply(fields, "entryDate", req.getEntryDate(), entry::setEntryDate);
        apply(fields, "paymentMethod", req.getPaymentMethod(), entry::setPaymentMethod);
        apply(fields, "entryType", req.getEntryType(), entry::setEntryType);
        apply(fields, "notes", req.getNotes(), entry::setNotes);
        apply(fields, "isRecurring", req.getIsRecurring(), entry::setIsRecurring);
        if (req.getTags() != null) {
            budgetEntryService.replaceTags(entry.getTags(), req.getTags());
            if (creating) fields.put("tags", req.getTags());
        }
        var errors = validator.validate("BudgetEntry", fields);
        if (!errors.isEmpty()) return ResponseEntity.badRequest().body(new ValidationErrorResponse(errors));

        entry.setModificationDate(LocalDateTime.now());
        if (creating) {
            entry.setDeleted(false);
            entry.addOwner(AuthService.getLoggedUser()
                    .orElseThrow(() -> new IllegalStateException("Authenticated user is required.")));
        }
        return ResponseEntity.status(creating ? HttpStatus.CREATED : HttpStatus.OK).body(toDto(service.save(entry)));
    }

    private <V> void apply(Map<String, Object> fields, String name, V value, Consumer<V> setter) {
        if (value == null) return;
        setter.accept(value);
        fields.put(name, value instanceof LocalDate ? value.toString() : value);
    }
}
