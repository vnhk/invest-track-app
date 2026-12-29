package com.bervan.investtrack.service.recommendations;

import com.bervan.filestorage.service.FileDiskStorageService;
import com.bervan.ieentities.BaseExcelImport;
import com.bervan.investtrack.model.StockPriceData;
import com.bervan.investtrack.service.ReportData;
import com.bervan.logging.JsonLogger;
import org.apache.poi.ss.usermodel.Workbook;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

abstract class MorningReportStrategy implements ShortTermRecommendationStrategy {
    protected final JsonLogger log = JsonLogger.getLogger(getClass(), "investments");
    protected final FileDiskStorageService files;
    private final BaseExcelImport reader = new BaseExcelImport(List.of(StockPriceData.class));

    protected MorningReportStrategy(FileDiskStorageService files) {
        this.files = files;
    }

    @SuppressWarnings("unchecked")
    protected List<StockPriceData> read(Path path) throws IOException {
        try (Workbook workbook = reader.load(path.toFile())) {
            return (List<StockPriceData>) reader.importExcel(workbook);
        }
    }

    @SuppressWarnings("unchecked")
    protected void process(Path path, Consumer<List<StockPriceData>> action) throws IOException {
        try (Workbook workbook = reader.load(path.toFile())) {
            action.accept((List<StockPriceData>) reader.importExcel(workbook));
        }
    }

    protected static Map<String, StockPriceData> bySymbol(List<StockPriceData> prices) {
        return prices.stream().filter(price -> price.getSymbol() != null)
                .collect(Collectors.toMap(StockPriceData::getSymbol, Function.identity(), (first, next) -> first));
    }

    protected void evaluate(ReportData report,
                            Function<List<StockPriceData>, List<StockPriceData>> winners,
                            Function<List<StockPriceData>, List<StockPriceData>> losers) {
        report.setGoodInvestmentsBasedOnBestRecommendation(winners.apply(report.getBestToInvest()));
        report.setGoodInvestmentsBasedOnGoodRecommendation(winners.apply(report.getGoodToInvest()));
        report.setGoodInvestmentsBasedOnRiskyRecommendation(winners.apply(report.getRiskyToInvest()));
        report.setBadInvestmentsBasedOnBestRecommendation(losers.apply(report.getBestToInvest()));
        report.setBadInvestmentsBasedOnGoodRecommendation(losers.apply(report.getGoodToInvest()));
        report.setBadInvestmentsBasedOnRiskyRecommendation(losers.apply(report.getRiskyToInvest()));

        report.setGoodInvestmentProbabilityBasedOnBestToday(probability(
                report.getGoodInvestmentsBasedOnBestRecommendation(), report.getBadInvestmentsBasedOnBestRecommendation()));
        report.setGoodInvestmentProbabilityBasedOnGoodToday(probability(
                report.getGoodInvestmentsBasedOnGoodRecommendation(), report.getBadInvestmentsBasedOnGoodRecommendation()));
        report.setGoodInvestmentProbabilityBasedOnRiskyToday(probability(
                report.getGoodInvestmentsBasedOnRiskyRecommendation(), report.getBadInvestmentsBasedOnRiskyRecommendation()));
        report.setGoodInvestmentTotalProbabilityBasedOnToday(probability(concatGood(report), concatBad(report)));
    }
}
