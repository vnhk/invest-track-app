package com.bervan.investtrack.service.recommendations;

import com.bervan.filestorage.service.FileDiskStorageService;
import com.bervan.investtrack.model.StockPriceData;
import com.bervan.investtrack.service.ReportData;
import com.bervan.logging.BaseProcessContext;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service("Yesterday Winner Continuation Strategy")
public class YesterdayWinnerContinuationShortTermStrategy extends MorningReportStrategy {
    public YesterdayWinnerContinuationShortTermStrategy(FileDiskStorageService files) {
        super(files);
    }

    @Override
    public ReportData loadReportData(LocalDate day, BaseProcessContext ctx) {
        ReportData report = new ReportData();
        String previousFile = fileName(day.minusDays(1), "Evening");
        String morningFile = fileName(day, "Morning");
        if (!files.isTmpFile(previousFile) || !files.isTmpFile(morningFile)) return report;

        List<StockPriceData> previous;
        List<StockPriceData> morning;
        try {
            previous = read(files.getTmpFile(previousFile));
        } catch (Exception e) {
            log.error(ctx.map(), "YesterdayWinnerContinuationStrategy yesterday evening load error", e);
            return report;
        }
        try {
            morning = read(files.getTmpFile(morningFile));
        } catch (Exception e) {
            log.error(ctx.map(), "YesterdayWinnerContinuationStrategy today morning load error", e);
            return report;
        }

        var ranked = RankedMorningStrategy.topGainers(previous, Comparator.comparing(StockPriceData::getChangePercent));
        RankedMorningStrategy.selectMatchingMorningRows(report, ranked, morning);
        Map<String, BigDecimal> changes = morning.stream().filter(p -> p.getSymbol() != null)
                .collect(Collectors.toMap(StockPriceData::getSymbol, StockPriceData::getChangePercent, (a, b) -> a));
        report.setMorningMap(bySymbol(morning));

        String eveningFile = fileName(day, "Evening");
        if (files.isTmpFile(eveningFile)) {
            try {
                process(files.getTmpFile(eveningFile), evening -> evaluate(report,
                        picks -> getGoodComparedToMorning(picks, evening, changes),
                        picks -> getBadComparedToMorning(picks, evening, changes)));
            } catch (Exception e) {
                log.error(ctx.map(), "YesterdayWinnerContinuationStrategy today evening load error", e);
            }
        }
        return report;
    }
}
