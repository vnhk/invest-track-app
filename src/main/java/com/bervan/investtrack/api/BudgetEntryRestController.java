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
import com.bervan.common.user.User;
import com.bervan.investtrack.service.CurrencyConverter;
import com.bervan.investtrack.service.BudgetEntryAttachmentService;
import com.bervan.investtrack.service.ReceiptScanningService;
import com.bervan.logging.JsonLogger;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/invest-track/budget-entries")
public class BudgetEntryRestController extends BaseOwnedController<BudgetEntry, UUID> {

    private final BudgetEntryService budgetEntryService;
    private final EntityConfigValidator validator;
    private final ReceiptScanningService receiptScanningService;
    private final CurrencyConverter currencyConverter;
    private final BudgetEntryAttachmentService attachmentService;
    private final JsonLogger log = JsonLogger.getLogger(getClass(), "investments");

    public BudgetEntryRestController(BudgetEntryService budgetEntryService,
                                     EntityConfigValidator validator,
                                     CurrencyConverter currencyConverter,
                                     ReceiptScanningService receiptScanningService,
                                     BudgetEntryAttachmentService attachmentService,
                                     BervanDTOMapper bervanDTOMapper) {
        super(budgetEntryService, bervanDTOMapper, validator, "BudgetEntry");
        this.budgetEntryService = budgetEntryService;
        this.currencyConverter = currencyConverter;
        this.validator = validator;
        this.receiptScanningService = receiptScanningService;
        this.attachmentService = attachmentService;
    }

    // Use top-level DTO class BudgetEntryDto and common ValidationErrorResponse

    private BudgetEntryDto toDto(BudgetEntry e) {
        // TODO: add multiple selection in react and replace comma separated logic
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
            @RequestParam MultiValueMap<String, String> allParams

    ) {
        return super.search(allParams, page, size, BudgetEntryDto.class, BudgetEntry.class, "entryDate", SortDirection.DESC);
    }

    @GetMapping(path = "/money-flow")
    public ResponseEntity<MoneyFlowDto> getMoneyFlow(
            @RequestParam MultiValueMap<String, String> allParams) {
        ResponseEntity<Page<BudgetEntryDto>> entriesRes = super.search(allParams, 0, 10000, BudgetEntryDto.class, BudgetEntry.class, "entryDate", SortDirection.DESC);
        List<BudgetEntryDto> entries = entriesRes.getBody().getContent();

        BigDecimal cashFlowV = BigDecimal.ZERO; //cash
        BigDecimal bankFlowV = BigDecimal.ZERO; //card + transfer

        if (entries.size() == 0) {
            return ResponseEntity.ok(new MoneyFlowDto(cashFlowV, bankFlowV, "", ""));
        }

        String fromDate = entries.get(0).getEntryDate().format(DateTimeFormatter.ofPattern("MM-dd-yyyy"));
        String toDate = entries.get(entries.size() - 1).getEntryDate().format(DateTimeFormatter.ofPattern("MM-dd-yyyy"));

        for (BudgetEntryDto entry : entries) {
            String currency = entry.getCurrency();
            BigDecimal value = entry.getValue();
            if (!currency.equalsIgnoreCase("PLN")) {
                value = currencyConverter.convert(value, CurrencyConverter.Currency.of(currency), CurrencyConverter.Currency.PLN);
            }

            if (entry.getPaymentMethod().equalsIgnoreCase("Cash")) {
                if (entry.getEntryType().equalsIgnoreCase("Expense")) {
                    cashFlowV = cashFlowV.add(value.multiply(BigDecimal.valueOf(-1)));
                } else {
                    cashFlowV = cashFlowV.add(value);
                }
            } else {
                if (entry.getEntryType().equalsIgnoreCase("Expense")) {
                    bankFlowV = bankFlowV.add(value.multiply(BigDecimal.valueOf(-1)));
                } else {
                    bankFlowV = bankFlowV.add(value);
                }
            }
        }

        return ResponseEntity.ok(new MoneyFlowDto(cashFlowV, bankFlowV, fromDate, toDate));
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
        List<String> categories = getAvailableCategories();
        return ResponseEntity.ok(categories);
    }

    @GetMapping("/tags")
    public ResponseEntity<List<BudgetTagDto>> getTags() {
        List<BudgetTagDto> tags = getAllTagsDto();
        return ResponseEntity.ok(tags);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> create(@RequestBody BudgetEntryRequestDto req) {
        // map DTO -> entity, validate, save
        BudgetEntry model = new BudgetEntry();
        if (req.getId() != null) model.setId(req.getId());
        else model.setId(UUID.randomUUID());
        applyFieldsFromDto(model, req);
        Map<String, Object> fields = new HashMap<>();
        if (req.getName() != null) fields.put("name", req.getName());
        if (req.getCategory() != null) fields.put("category", req.getCategory());
        if (req.getCurrency() != null) fields.put("currency", req.getCurrency());
        if (req.getValue() != null) fields.put("value", req.getValue());
        if (req.getEntryDate() != null) fields.put("entryDate", req.getEntryDate().toString());
        if (req.getPaymentMethod() != null) fields.put("paymentMethod", req.getPaymentMethod());
        if (req.getEntryType() != null) fields.put("entryType", req.getEntryType());
        if (req.getNotes() != null) fields.put("notes", req.getNotes());
        if (req.getIsRecurring() != null) fields.put("isRecurring", req.getIsRecurring());
        if (req.getTags() != null) fields.put("tags", req.getTags());
        List<EntityConfigValidator.FieldError> errors = validator.validate("BudgetEntry", fields);
        if (!errors.isEmpty())
            return ResponseEntity.badRequest().body(new com.bervan.common.controller.ValidationErrorResponse(errors));
        model.setModificationDate(LocalDateTime.now());
        model.setDeleted(false);
        model.addOwner(currentUser());
        BudgetEntry saved = budgetEntryService.save(model);
        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(saved));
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
        Optional<BudgetEntry> match = budgetEntryService.load(PageRequest.of(0, Integer.MAX_VALUE)).stream()
                .filter(e -> e.getId().equals(id)).findFirst();
        if (match.isEmpty()) return ResponseEntity.notFound().build();

        BudgetEntry entry = match.get();
        applyFieldsFromDto(entry, req);
        Map<String, Object> fields2 = new HashMap<>();
        if (req.getName() != null) fields2.put("name", req.getName());
        if (req.getCategory() != null) fields2.put("category", req.getCategory());
        if (req.getCurrency() != null) fields2.put("currency", req.getCurrency());
        if (req.getValue() != null) fields2.put("value", req.getValue());
        if (req.getEntryDate() != null) fields2.put("entryDate", req.getEntryDate().toString());
        if (req.getPaymentMethod() != null) fields2.put("paymentMethod", req.getPaymentMethod());
        if (req.getEntryType() != null) fields2.put("entryType", req.getEntryType());
        if (req.getNotes() != null) fields2.put("notes", req.getNotes());
        if (req.getIsRecurring() != null) fields2.put("isRecurring", req.getIsRecurring());
        List<EntityConfigValidator.FieldError> errors2 = validator.validate("BudgetEntry", fields2);
        if (!errors2.isEmpty())
            return ResponseEntity.badRequest().body(new com.bervan.common.controller.ValidationErrorResponse(errors2));
        entry.setModificationDate(LocalDateTime.now());
        BudgetEntry saved = budgetEntryService.save(entry);
        return ResponseEntity.ok(toDto(saved));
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

    private List<BudgetTagDto> getAllTagsDto() {
        List<BudgetEntryTag> tags = getAllTags();
        return tags.stream().map(tag -> new BudgetTagDto(tag.getId(), tag.getName())).toList();
    }

    private List<String> getAvailableCategories() {
        Set<BudgetEntry> all = budgetEntryService.load(PageRequest.of(0, Integer.MAX_VALUE));
        List<String> categories = all.stream()
                .map(BudgetEntry::getCategory)
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
        return categories;
    }

    private List<BudgetEntryTag> getAllTags() {
        Set<BudgetEntry> all = budgetEntryService.load(PageRequest.of(0, Integer.MAX_VALUE));
        List<BudgetEntryTag> tags = all.stream()
                .map(BudgetEntry::getTags)
                .filter(Objects::nonNull)
                .flatMap(Collection::stream)
                .filter(Objects::nonNull)
                .sorted()
                .toList();
        return tags;
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        Optional<BudgetEntry> match = budgetEntryService.load(PageRequest.of(0, Integer.MAX_VALUE)).stream()
                .filter(e -> e.getId().equals(id)).findFirst();
        if (match.isEmpty()) return ResponseEntity.notFound().build();
        attachmentService.deleteAllForEntry(id);
        budgetEntryService.delete(match.get());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/scan-receipt")
    public ResponseEntity<?> scanReceipt(@RequestBody ReceiptScanRequest req) {
        if (req.base64Image == null || req.base64Image.isBlank()) {
            return ResponseEntity.badRequest().body(new ValidationErrorResponse(
                    List.of(new EntityConfigValidator.FieldError("base64Image", "Image data is required"))
            ));
        }

        List<String> categories = getAvailableCategories();

        List<ReceiptScanningService.ParsedReceiptEntry> parsed = new ArrayList<>();
        try {
            parsed = receiptScanningService.scanReceipt(req.base64Image, categories);
        } catch (IOException e) {
            log.error("Failed to scan receipt", e);
        }

        if (parsed.isEmpty()) {
            return ResponseEntity.ok(Collections.emptyList());
        }


        List<BudgetEntryDto> result = parsed.stream().map(p -> {
            LocalDate entryDate = p.getDate() != null ? p.getDate() : (req.entryDate != null ? req.entryDate : LocalDate.now());

            BudgetEntry entry = new BudgetEntry();
            // entry.setId(UUID.randomUUID()); // Do not set ID for preview
            entry.setName(p.getName() != null ? p.getName() : "Receipt item");
            entry.setCategory(p.getCategory() != null ? p.getCategory() : "Uncategorized");
            entry.setCurrency(p.getCurrency() != null ? p.getCurrency() : "PLN");
            entry.setValue(p.getValue() != null ? p.getValue() : BigDecimal.ZERO);
            entry.setEntryDate(entryDate);
            entry.setPaymentMethod("Card");
            entry.setEntryType("Expense");
            entry.setIsRecurring(false);
            entry.setNotes(p.getNotes());
            entry.setModificationDate(LocalDateTime.now());
            entry.setDeleted(false);
            // Do not persist, just return DTO
            return toDto(entry);
        }).collect(Collectors.toList());

        return ResponseEntity.ok(result);
    }

    private void applyFieldsFromDto(BudgetEntry entry, BudgetEntryRequestDto req) {
        if (req.getName() != null) entry.setName(req.getName());
        if (req.getCategory() != null) entry.setCategory(req.getCategory());
        if (req.getCurrency() != null) entry.setCurrency(req.getCurrency());
        if (req.getValue() != null) entry.setValue(req.getValue());
        if (req.getEntryDate() != null) entry.setEntryDate(req.getEntryDate());
        if (req.getPaymentMethod() != null) entry.setPaymentMethod(req.getPaymentMethod());
        if (req.getEntryType() != null) entry.setEntryType(req.getEntryType());
        if (req.getNotes() != null) entry.setNotes(req.getNotes());
        if (req.getIsRecurring() != null) entry.setIsRecurring(req.getIsRecurring());
        if (req.getTags() != null) {
            // TODO: add multiple selection in react and replace comma separated logic
            String[] tags = req.getTags().split(",");

            // Clear old tags (but they won't be deleted from database)
            entry.getTags().clear();

            for (String tagName : tags) {
                tagName = tagName.trim();
                if (tagName.isBlank()) continue;

                BudgetEntryTag found = findOrCreateTag(tagName);
                entry.getTags().add(found);
            }
        }
    }

    private BudgetEntryTag findOrCreateTag(String tagName) {
        // Search in all existing entries for this tag name
        Set<BudgetEntry> allEntries = budgetEntryService.load(PageRequest.of(0, Integer.MAX_VALUE));
        for (BudgetEntry e : allEntries) {
            for (BudgetEntryTag tag : e.getTags()) {
                if (tagName.equals(tag.getName())) {
                    // Return existing tag - it can be shared between entries
                    return tag;
                }
            }
        }

        // Create new tag if not found
        BudgetEntryTag newTag = new BudgetEntryTag();
        newTag.setName(tagName);
        return newTag;
    }

    private User currentUser() {
        return AuthService.getLoggedUser().orElseThrow(() -> new IllegalStateException("Authenticated user is required."));
    }

    public static class ReceiptScanRequest {
        public String base64Image;
        public LocalDate entryDate;

        public ReceiptScanRequest() {
        }

        public ReceiptScanRequest(String base64Image, LocalDate entryDate) {
            this.base64Image = base64Image;
            this.entryDate = entryDate;
        }

        public String getBase64Image() {
            return base64Image;
        }

        public LocalDate getEntryDate() {
            return entryDate;
        }
    }
}
