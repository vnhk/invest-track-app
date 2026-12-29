package com.bervan.investtrack.service.recommendations;

import com.bervan.filestorage.service.FileDiskStorageService;
import com.bervan.ieentities.BaseExcelImport;
import com.bervan.investtrack.model.StockPriceData;
import com.bervan.investtrack.service.ReportData;
import com.bervan.logging.BaseProcessContext;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class MorningStrategyTest {
    private static final LocalDate DATE = LocalDate.of(2026, 2, 4);
    private static final String MORNING = "STOCKS_PL_04_02_Morning.xlsx";
    private static final String EVENING = "STOCKS_PL_04_02_Evening.xlsx";
    private final FileDiskStorageService files = mock(FileDiskStorageService.class);

    @Test
    void rankedReportsKeepStrategySpecificOrderingAndCompareAgainstFirstMorningValue() {
        var morning = List.of(stock("A", 0.5, 25), stock("B", 2, 22), stock("C", 1, 23), stock("D", 10, 10));
        var evening = List.of(stock("A", 1, 0), stock("B", 2, 0), stock("C", 0, 0), stock("C", 2, 0));
        var data = Map.of(MORNING, morning, EVENING, evening);

        var spike = report(ExtremeMorningSpikeStrategyShortTerm::new, data);
        assertThat(spike.getBestToInvest()).containsExactly(morning.get(1), morning.get(2), morning.get(3));
        assertThat(spike.getGoodToInvest()).containsExactly(morning.get(0));
        assertThat(spike.getGoodInvestmentTotalProbabilityBasedOnToday()).isEqualTo(new BigDecimal("0.50"));
        assertThat(spike.getGoodInvestmentProbabilityBasedOnGoodToday()).isEqualTo(new BigDecimal("1.00"));
        assertThat(spike.getBadInvestmentsBasedOnBestRecommendation()).containsExactly(evening.get(2));
        assertThat(report(HighVolumeMomentumStrategyShortTerm::new, data).getBestToInvest())
                .extracting(StockPriceData::getSymbol).containsExactly("A", "C", "B");
        assertThat(report(LowVolatilityGrowersStrategyShortTerm::new, data).getBestToInvest())
                .extracting(StockPriceData::getSymbol).containsExactly("A", "C", "B");
    }

    @Test
    void continuationNeedsYesterdayAndKeepsTodaysMatchingRowsInOriginalOrder() {
        var morning = List.of(stock("A", -1, 0), stock("B", -2, 0), stock("C", 2, 17));
        var previous = List.of(stock("B", 4, 10), stock("A", 2, 15), stock("C", -1, 20));
        assertThat(report(YesterdayWinnerContinuationShortTermStrategy::new, Map.of(MORNING, morning))
                .getMorningMap()).isEmpty();
        var result = report(YesterdayWinnerContinuationShortTermStrategy::new,
                Map.of(MORNING, morning, "STOCKS_PL_03_02_Evening.xlsx", previous));
        assertThat(result.getBestToInvest()).containsExactly(morning.get(0), morning.get(1));
        assertThat(result.getGoodInvestmentTotalProbabilityBasedOnToday()).isEqualTo(BigDecimal.ZERO);
    }

    @Test
    void randomUsesRepeatableDailySeedAndSplitsTheTenPicks() {
        var morning = IntStream.range(0, 12).mapToObj(i -> stock("S" + i, 1, i == 0 ? 9 : 10)).toList();
        var data = Map.of(MORNING, morning);
        var result = report(RandomStrategyShortTerm::new, data);
        assertThat(result.getBestToInvest()).hasSize(3).doesNotContain(morning.get(0))
                .isEqualTo(report(RandomStrategyShortTerm::new, data).getBestToInvest());
        assertThat(result.getGoodToInvest()).hasSize(4);
        assertThat(result.getRiskyToInvest()).hasSize(3);
    }

    @Test
    void risingAndFallingUseUnpaddedNamesAndTheirOwnInclusiveThresholds() {
        var morning = List.of(stock("A", 1, 50), stock("B", 15, 25), stock("C", 50, 5),
                stock("D", -0.3, 50), stock("E", -0.31, 25), stock("F", -1.5, 5), stock("A", 2, 26));
        var evening = List.of(stock("A", 2, 0), stock("B", 3, 0), stock("D", -0.1, 0), stock("F", 0, 0));
        var data = Map.of("STOCKS_PL_4_2_Morning.xlsx", morning, "STOCKS_PL_4_2_Evening.xlsx", evening);
        var growth = report(GrowthAtMorningStrategyShortTerm::new, data);
        assertThat(growth.getBestToInvest()).containsExactly(morning.get(0));
        assertThat(growth.getGoodToInvest()).containsExactly(morning.get(1));
        assertThat(growth.getRiskyToInvest()).containsExactly(morning.get(2));
        assertThat(growth.getMorningMap().get("A")).isSameAs(morning.get(0));
        assertThat(growth.getGoodInvestmentTotalProbabilityBasedOnToday()).isEqualTo(new BigDecimal("0.50"));
        var fall = report(FallAtMorningStrategyShortTerm::new, data);
        assertThat(fall.getBestToInvest()).containsExactly(morning.get(3));
        assertThat(fall.getGoodToInvest()).containsExactly(morning.get(4));
        assertThat(fall.getRiskyToInvest()).containsExactly(morning.get(5));
        assertThat(fall.getGoodInvestmentsBasedOnBestRecommendation()).isEmpty();
        assertThat(fall.getGoodInvestmentTotalProbabilityBasedOnToday()).isEqualTo(new BigDecimal("1.00"));
    }

    private ReportData report(Function<FileDiskStorageService, ShortTermRecommendationStrategy> factory,
                              Map<String, List<StockPriceData>> data) {
        try (var ignored = mockConstruction(BaseExcelImport.class, (reader, context) -> {
            for (var entry : data.entrySet()) {
                String filename = entry.getKey();
                Workbook workbook = mock(Workbook.class);
                when(files.isTmpFile(filename)).thenReturn(true);
                when(files.getTmpFile(filename)).thenReturn(Path.of(filename));
                when(reader.load(new File(filename))).thenReturn(workbook);
                doReturn(entry.getValue()).when(reader).importExcel(workbook);
            }
        })) {
            return factory.apply(files).loadReportData(DATE, BaseProcessContext.builder().build());
        }
    }

    private StockPriceData stock(String symbol, double change, int transactions) {
        StockPriceData stock = new StockPriceData();
        stock.setSymbol(symbol);
        stock.setChangePercent(BigDecimal.valueOf(change));
        stock.setTransactions(transactions);
        return stock;
    }
}
