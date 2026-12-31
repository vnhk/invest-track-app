package com.bervan.investtrack.api;

import com.bervan.budget.BudgetEntryTag;
import com.bervan.budget.entry.BudgetEntry;
import com.bervan.budget.entry.BudgetEntryAttachment;
import com.bervan.budget.entry.BudgetEntryRepository;
import com.bervan.budget.entry.BudgetEntryService;
import com.bervan.common.config.EntityConfigValidator;
import com.bervan.common.controller.ValidationErrorResponse;
import com.bervan.common.mapper.BervanDTOMapper;
import com.bervan.common.search.SearchService;
import com.bervan.common.search.model.SortDirection;
import com.bervan.common.search.model.SearchResponse;
import com.bervan.common.user.User;
import com.bervan.investtrack.service.BudgetChartDataService;
import com.bervan.investtrack.service.BudgetEntryAttachmentService;
import com.bervan.investtrack.service.CurrencyConverter;
import com.bervan.investtrack.service.ReceiptScanningService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class BudgetEntryRestControllerTest {
    private final BudgetEntryRepository repository = mock(BudgetEntryRepository.class);
    private final SearchService search = mock(SearchService.class);
    private final BudgetEntryService entries = new BudgetEntryService(repository, search);
    private final EntityConfigValidator validator = mock(EntityConfigValidator.class);
    private final ReceiptScanningService scanner = mock(ReceiptScanningService.class);
    private final BudgetEntryAttachmentService attachments = mock(BudgetEntryAttachmentService.class);
    private final BudgetTagDtoToModelMapper tagMapper = new BudgetTagDtoToModelMapper(entries);
    private final BervanDTOMapper mapper = new BervanDTOMapper(List.of(tagMapper, new BudgetTagToDtoMapper()), List.of(), List.of());
    private final BudgetChartDataService charts = new BudgetChartDataService(entries, new CurrencyConverter());
    private final BudgetEntryRestController controller = new BudgetEntryRestController(
            entries, validator, charts, scanner, attachments, mapper);
    private final List<MultipartFile> files = List.of(new MockMultipartFile("files", new byte[]{1}));
    private final User owner = new User();

    @BeforeEach
    void signIn() {
        owner.setId(UUID.randomUUID());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(owner, null));
        when(repository.save(any(BudgetEntry.class))).thenAnswer(call -> call.getArgument(0));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createsOwnedEntryWithVisibleTagsAndAttachesFilesOnlyAfterSaving() {
        BudgetEntry visible = entry("Card", "Income", "10", "PLN");
        BudgetEntryTag shared = new BudgetEntryTag();
        shared.setName("shared");
        visible.getTags().add(shared);
        results(visible);

        BudgetEntryRequestDto request = new BudgetEntryRequestDto();
        request.setTags(" shared , , second ");
        request.setName("Lunch");
        var response = controller.createWithAttachments(request, files);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        BudgetEntryDto created = (BudgetEntryDto) response.getBody();
        assertThat(created.getId()).isNotNull();
        assertThat(created.getTags().split(", ")).containsExactlyInAnyOrder("shared", "second");
        verify(validator).validate("BudgetEntry", Map.of("name", "Lunch", "tags", request.getTags()));
        var order = inOrder(repository, attachments);
        order.verify(repository).save(argThat((BudgetEntry saved) -> saved.getOwners().contains(owner)
                && saved.getId().equals(created.getId()) && saved.getTags().contains(shared)
                && !saved.getDeleted() && saved.getModificationDate() != null));
        order.verify(attachments).addAttachments(created.getId(), files);
        verify(search).search(any(), any());
    }

    @Test
    void editsOnlySubmittedValuesOnThePathEntryAndPreservesManagedCollections() {
        BudgetEntry existing = entry("Cash", "Expense", "4", "USD");
        BudgetEntryTag tag = new BudgetEntryTag();
        tag.setName("current");
        existing.getTags().add(tag);
        var originalTags = existing.getTags();
        BudgetEntryAttachment attachment = new BudgetEntryAttachment();
        existing.getAttachments().add(attachment);
        results(existing);
        UUID id = existing.getId();

        BudgetEntryRequestDto request = new BudgetEntryRequestDto();
        request.setId(UUID.randomUUID());
        request.setEntryDate(LocalDate.of(2026, 2, 1));
        request.setIsRecurring(false);
        var response = controller.updateWithAttachments(id, request, files);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(existing.getId()).isEqualTo(id);
        assertThat(existing.getEntryDate()).isEqualTo(request.getEntryDate());
        assertThat(existing.getIsRecurring()).isFalse();
        assertThat(existing.getValue()).isEqualByComparingTo("4");
        assertThat(existing.getCurrency()).isEqualTo("USD");
        assertThat(existing.getTags()).isSameAs(originalTags).containsExactly(tag);
        assertThat(existing.getOwners()).containsExactly(owner);
        assertThat(existing.getAttachments()).containsExactly(attachment);
        verify(validator).validate("BudgetEntry", Map.of("entryDate", "2026-02-01", "isRecurring", false));
        verify(attachments).addAttachments(id, files);
    }

    @Test
    void explicitBlankTagsClearOnlyTheAssociation() {
        BudgetEntry existing = entry("Card", "Income", "10", "PLN");
        existing.getTags().add(new BudgetEntryTag());
        results(existing);
        BudgetEntryRequestDto request = new BudgetEntryRequestDto();
        request.setTags(", , ");

        var response = controller.update(existing.getId(), request);

        assertThat(existing.getTags()).isEmpty();
        assertThat(((BudgetEntryDto) response.getBody()).getTags()).isEmpty();
        verify(validator).validate("BudgetEntry", Map.of());
    }

    @Test
    void rejectedMultipartRequestDoesNotPersistFilesOrAnEntry() {
        when(validator.validate(eq("BudgetEntry"), anyMap()))
                .thenReturn(List.of(new EntityConfigValidator.FieldError("name", "Too short")));

        var response = controller.createWithAttachments(new BudgetEntryRequestDto(), files);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isInstanceOf(ValidationErrorResponse.class);
        verifyNoInteractions(repository, attachments);
    }

    @Test
    void hiddenEntryCannotBeUpdatedOrDeleted() {
        results();
        UUID id = UUID.randomUUID();

        assertThat(controller.updateWithAttachments(id, new BudgetEntryRequestDto(), files).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(controller.delete(id).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verifyNoInteractions(repository, attachments);
        verify(search, times(2)).search(argThat(request ->
                        request.criteria.stream().anyMatch(c -> c.attr.equals("id") && id.equals(c.value))
                        && request.criteria.stream().anyMatch(c -> c.attr.equals("[owners].id") && owner.getId().equals(c.value))
                        && request.criteria.stream().anyMatch(c -> c.attr.equals("deleted") && Boolean.FALSE.equals(c.value))),
                argThat(options -> options.getPageSize() == 1));
    }

    @Test
    void removesAttachmentsBeforeSoftDeletingAnAccessibleEntry() {
        BudgetEntry existing = entry("Card", "Income", "10", "PLN");
        results(existing);

        assertThat(controller.delete(existing.getId()).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        var order = inOrder(attachments, repository);
        order.verify(attachments).deleteAllForEntry(existing.getId());
        order.verify(repository).save(existing);
        assertThat(existing.getDeleted()).isTrue();
    }

    @Test
    void moneyFlowKeepsDateOrderAndConvertsExpensesBeforeSeparatingCashAndBank() {
        BudgetEntry latest = entry("cash", "EXPENSE", "2", "EUR");
        latest.setEntryDate(LocalDate.of(2026, 3, 5));
        results(latest, entry("Cash", "Income", "10", "pln"), entry("Card", "Expense", "7", "PLN"),
                entry("Transfer", "Income", "3", "USD"));

        MoneyFlowDto flow = controller.getMoneyFlow(new LinkedMultiValueMap<>()).getBody();

        assertThat(flow.getCashFlow()).isEqualByComparingTo("1.40");
        assertThat(flow.getBankFlow()).isEqualByComparingTo("4.10");
        assertThat(flow.getFromDate()).isEqualTo("03-05-2026");
        assertThat(flow.getToDate()).isEqualTo("01-01-2026");
    }

    @Test
    void receiptPreviewUsesSubmittedDateAndDefaultsWithoutSaving() throws IOException {
        results();
        when(scanner.scanReceipt("image", List.of())).thenReturn(List.of(new ReceiptScanningService.ParsedReceiptEntry()));
        LocalDate date = LocalDate.of(2026, 2, 1);

        var response = controller.scanReceipt(new ReceiptScanRequest("image", date));

        var preview = (BudgetEntryDto) ((List<?>) response.getBody()).get(0);
        assertThat(preview.getId()).isNull();
        assertThat(preview.getName()).isEqualTo("Receipt item");
        assertThat(preview.getCategory()).isEqualTo("Uncategorized");
        assertThat(preview.getEntryDate()).isEqualTo(date);
        assertThat(preview.getValue()).isEqualByComparingTo("0");
        assertThat(preview.getTags()).isEmpty();
        assertThat(preview.getIsRecurring()).isFalse();
        verifyNoInteractions(repository, attachments);
    }

    @Test
    void importsTrimmedTagsWithOneLookupAndKeepsReadResponseFormatting() {
        BudgetEntry visible = entry("Card", "Income", "10", "PLN");
        BudgetEntryTag shared = new BudgetEntryTag();
        shared.setName("shared");
        visible.getTags().add(shared);
        results(visible);

        var tags = tagMapper.map(" shared, , other ", null, null);

        assertThat(tags).contains(shared).extracting(BudgetEntryTag::getName).containsExactlyInAnyOrder("shared", "other");
        verify(search).search(any(), any());
        var readMapper = new BudgetTagToDtoMapper();
        assertThat(readMapper.map(tags, null, null).split(",")).containsExactlyInAnyOrder("shared", "other");
        assertThat(readMapper.map(java.util.Set.of(), null, null)).isNull();
    }

    @Test
    void treeSortsNewestFirstAndRoundsTheMonthlyNetAfterConversion() {
        BudgetEntry lastYear = entry("Cash", "Expense", "50", "PLN");
        lastYear.setEntryDate(LocalDate.of(2025, 12, 31));
        BudgetEntry income = entry("Cash", "Income", "1.004", "PLN");
        income.setCategory("A");
        BudgetEntry expense = entry("Cash", "Expense", "1", "EUR");
        results(lastYear, expense, income);

        var tree = new BudgetTreeRestController(entries, new CurrencyConverter())
                .getTree("2025-12-01", "2026-01-31").getBody();

        assertThat(tree).extracting(BudgetTreeRestController.MonthDto::key).containsExactly("1-2026", "12-2025");
        var january = tree.get(0);
        assertThat(january.label()).isEqualTo("January 2026");
        assertThat(january.totalPln()).isEqualTo("3.30");
        assertThat(january.entryType()).isEqualTo("Expense");
        assertThat(january.categories()).extracting(BudgetTreeRestController.CategoryDto::name)
                .containsExactly("A", "Uncategorized");
        assertThat(january.categories().get(1).items().get(0).entryDate()).isEqualTo("01.01");
        verify(search).search(any(), argThat(opts -> opts.getSortDirection() == SortDirection.DESC
                && opts.getPageSize() == 1_000_000));
    }

    @Test
    void chartPreservesEmptyMonthsAndAbsoluteValues() {
        results(entry("Card", "Income", "-4", "EUR"), entry("Card", "Expense", "-3", "PLN"));

        var monthly = charts.getMonthlyIncomeExpense(LocalDate.of(2025, 12, 1), LocalDate.of(2026, 1, 31));

        assertThat(monthly.income().keySet()).containsExactly("2025-12", "2026-01");
        assertThat(monthly.income().values()).containsExactly(BigDecimal.ZERO, BigDecimal.valueOf(4));
        assertThat(monthly.expense().values()).containsExactly(BigDecimal.ZERO, BigDecimal.valueOf(3));
        verify(search).search(any(), argThat(opts -> opts.getSortDirection() == SortDirection.ASC
                && opts.getPageSize() == 100_000));
    }

    @Test
    void detailUsesScopedSearchAndReturnsNotFoundForInaccessibleRows() {
        BudgetEntry visible = entry("Card", "Expense", "42.50", "PLN");
        results(visible);
        var dto = controller.getById(visible.getId()).getBody();
        assertThat(dto.getId()).isEqualTo(visible.getId());
        assertThat(dto.getValue()).isEqualByComparingTo("42.50");
        results();
        assertThat(controller.getById(UUID.randomUUID()).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verifyNoInteractions(repository, attachments, scanner);
    }

    private BudgetEntry entry(String payment, String type, String amount, String currency) {
        BudgetEntry entry = new BudgetEntry();
        entry.setId(UUID.randomUUID());
        entry.setPaymentMethod(payment);
        entry.setEntryType(type);
        entry.setValue(new BigDecimal(amount));
        entry.setCurrency(currency);
        entry.setEntryDate(LocalDate.of(2026, 1, 1));
        entry.addOwner(owner);
        return entry;
    }

    private void results(BudgetEntry... items) {
        when(search.<BudgetEntry>search(any(), any()))
                .thenReturn(new SearchResponse<>(List.of(items), items.length, 0, (long) items.length));
    }
}
