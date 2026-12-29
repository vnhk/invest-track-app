package com.bervan.investtrack.service.recommendations;

import com.bervan.filestorage.service.FileDiskStorageService;
import com.bervan.investtrack.model.StockPriceData;
import com.bervan.investtrack.service.ReportData;
import com.bervan.logging.BaseProcessContext;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

abstract class MorningChangeStrategy extends MorningReportStrategy {
    protected record Band(int minTransactions, BigDecimal minChange, BigDecimal maxChange) {
        boolean matches(StockPriceData price) {
            return price.getTransactions() != null && price.getTransactions() >= minTransactions
                    && price.getChangePercent().compareTo(minChange) >= 0
                    && price.getChangePercent().compareTo(maxChange) <= 0;
        }
    }

    protected MorningChangeStrategy(FileDiskStorageService files) {
        super(files);
    }

    @Override
    public ReportData loadReportData(LocalDate day, BaseProcessContext ctx) {
        ReportData report = new ReportData();
        // These two strategies read the original, unpadded filenames.
        String prefix = "STOCKS_PL_" + day.getDayOfMonth() + "_" + day.getMonthValue() + "_";
        String morning = prefix + "Morning.xlsx";
        if (!files.isTmpFile(morning)) return report;
        Path path = files.getTmpFile(morning);
        log.debug(ctx.map(), "Loading excel file: " + path.toAbsolutePath());
        try {
            process(path, prices -> {
                select(report, prices);
                report.setMorningMap(bySymbol(prices));
            });
        } catch (IOException e) {
            log.error(ctx.map(), "Error loading excel file: " + path.toAbsolutePath(), e);
        }

        String evening = prefix + "Evening.xlsx";
        if (files.isTmpFile(evening)) {
            Path eveningPath = files.getTmpFile(evening);
            log.debug(ctx.map(), "Loading excel file: " + eveningPath.toAbsolutePath());
            try {
                process(eveningPath, prices -> evaluateChanges(report, prices, ctx));
            } catch (IOException e) {
                log.error(ctx.map(), "Error loading excel file: " + eveningPath.toAbsolutePath(), e);
            }
        }
        return report;
    }

    protected abstract void select(ReportData report, List<StockPriceData> prices);

    protected static void selectBands(ReportData report, List<StockPriceData> prices, int direction,
                                      Band best, Band good, Band risky) {
        var matching = prices.stream()
                .filter(p -> p.getChangePercent() != null && p.getChangePercent().signum() == direction)
                .toList();
        report.setBestToInvest(matching.stream().filter(best::matches).toList());
        report.setRiskyToInvest(matching.stream().filter(risky::matches)
                .filter(p -> p.getTransactions() < good.minTransactions()).toList());
        Set<String> selectedSymbols = Stream.concat(report.getBestToInvest().stream(), report.getRiskyToInvest().stream())
                .map(StockPriceData::getSymbol).filter(Objects::nonNull).collect(Collectors.toSet());
        report.setGoodToInvest(matching.stream().filter(good::matches)
                .filter(p -> p.getTransactions() < best.minTransactions())
                .filter(p -> !selectedSymbols.contains(p.getSymbol())).toList());
    }

    private void evaluateChanges(ReportData report, List<StockPriceData> evening, BaseProcessContext ctx) {
        // A recovery that still ends below zero is not a win in the original change strategies.
        var nonNegative = bySymbol(evening.stream()
                .filter(p -> p.getSymbol() != null && p.getChangePercent().signum() >= 0).toList());
        var all = bySymbol(evening);
        evaluate(report, picks -> changes(picks, nonNegative, 1), picks -> changes(picks, all, -1));
        log.info(ctx.map(), "calculateTotalProbability: Good count: " + concatGood(report).size());
        log.info(ctx.map(), "calculateTotalProbability: Bad count: " + concatBad(report).size());
    }

    private List<StockPriceData> changes(List<StockPriceData> picks, Map<String, StockPriceData> evening, int direction) {
        List<StockPriceData> matches = new ArrayList<>();
        for (StockPriceData pick : picks) {
            StockPriceData price = evening.get(pick.getSymbol());
            if (price != null && price.getChangePercent() != null
                    && price.getChangePercent().compareTo(pick.getChangePercent()) == direction) {
                matches.add(price);
            }
        }
        return matches;
    }
}
