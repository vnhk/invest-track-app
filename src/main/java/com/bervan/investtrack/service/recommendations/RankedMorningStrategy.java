package com.bervan.investtrack.service.recommendations;

import com.bervan.filestorage.service.FileDiskStorageService;
import com.bervan.investtrack.model.StockPriceData;
import com.bervan.investtrack.service.ReportData;
import com.bervan.logging.BaseProcessContext;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

abstract class RankedMorningStrategy extends MorningReportStrategy {
    protected RankedMorningStrategy(FileDiskStorageService files) {
        super(files);
    }

    @Override
    public ReportData loadReportData(LocalDate day, BaseProcessContext ctx) {
        ReportData report = new ReportData();
        String morningFile = fileName(day, "Morning");
        if (!files.isTmpFile(morningFile)) return report;

        List<StockPriceData> morning;
        try {
            morning = read(files.getTmpFile(morningFile));
        } catch (Exception e) {
            log.error(ctx.map(), "Morning load error", e);
            return report;
        }

        select(report, day, morning);
        report.setMorningMap(bySymbol(morning));
        Map<String, BigDecimal> changes = morning.stream()
                .filter(p -> p.getSymbol() != null && p.getChangePercent() != null)
                .collect(Collectors.toMap(StockPriceData::getSymbol, StockPriceData::getChangePercent, (a, b) -> a));

        String eveningFile = fileName(day, "Evening");
        if (!files.isTmpFile(eveningFile)) return report;
        List<StockPriceData> evening;
        try {
            evening = read(files.getTmpFile(eveningFile));
        } catch (Exception e) {
            log.error(ctx.map(), "Evening load error", e);
            return report;
        }
        compareWithMorning(report, changes, evening);
        return report;
    }

    protected abstract void select(ReportData report, LocalDate day, List<StockPriceData> morning);

    protected void compareWithMorning(ReportData report, Map<String, BigDecimal> changes, List<StockPriceData> evening) {
        evaluate(report, picks -> getGoodComparedToMorning(picks, evening, changes),
                picks -> getBadComparedToMorning(picks, evening, changes));
    }

    protected static List<StockPriceData> topGainers(List<StockPriceData> prices, Comparator<StockPriceData> order) {
        return prices.stream()
                .filter(p -> p.getSymbol() != null && p.getChangePercent() != null && p.getChangePercent().signum() > 0)
                .filter(p -> p.getTransactions() != null && p.getTransactions() >= 10)
                .sorted(order.reversed()).limit(10).toList();
    }

    protected static void split(ReportData report, List<StockPriceData> ranked) {
        split(report, ranked, UnaryOperator.identity());
    }

    protected static void selectMatchingMorningRows(ReportData report, List<StockPriceData> ranked,
                                                    List<StockPriceData> morning) {
        split(report, ranked, picks -> {
            Set<String> symbols = picks.stream().map(StockPriceData::getSymbol).collect(Collectors.toSet());
            return morning.stream().filter(p -> p.getSymbol() != null && symbols.contains(p.getSymbol())).toList();
        });
    }

    private static void split(ReportData report, List<StockPriceData> ranked, UnaryOperator<List<StockPriceData>> select) {
        int best = Math.min(3, ranked.size());
        int good = Math.min(7, ranked.size());
        report.setBestToInvest(select.apply(ranked.subList(0, best)));
        report.setGoodToInvest(select.apply(ranked.subList(best, good)));
        report.setRiskyToInvest(select.apply(ranked.subList(good, ranked.size())));
    }
}
