package com.bervan.investtrack.service.recommendations;

import com.bervan.filestorage.service.FileDiskStorageService;
import com.bervan.investtrack.model.StockPriceData;
import com.bervan.investtrack.service.ReportData;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service("Growth At Morning Strategy")
public class GrowthAtMorningStrategyShortTerm extends MorningChangeStrategy {
    public static Integer minAmountOfTransactionsBestToInvest = 50;
    public static Integer minAmountOfTransactionsGoodToInvest = 25;
    public static Integer minAmountOfTransactionsRiskyToInvest = 5;
    public static BigDecimal maxPercentageChangeBestToInvest = BigDecimal.valueOf(10);
    public static BigDecimal minPercentageChangeBestToInvest = BigDecimal.valueOf(1);
    public static BigDecimal maxPercentageChangeGoodToInvest = BigDecimal.valueOf(15);
    public static BigDecimal minPercentageChangeGoodToInvest = BigDecimal.valueOf(1);
    public static BigDecimal maxPercentageChangeRiskyToInvest = BigDecimal.valueOf(50);
    public static BigDecimal minPercentageChangeRiskyToInvest = BigDecimal.valueOf(5);

    public GrowthAtMorningStrategyShortTerm(FileDiskStorageService files) {
        super(files);
    }

    @Override
    protected void select(ReportData report, List<StockPriceData> prices) {
        selectBands(report, prices, 1,
                new Band(minAmountOfTransactionsBestToInvest, minPercentageChangeBestToInvest, maxPercentageChangeBestToInvest),
                new Band(minAmountOfTransactionsGoodToInvest, minPercentageChangeGoodToInvest, maxPercentageChangeGoodToInvest),
                new Band(minAmountOfTransactionsRiskyToInvest, minPercentageChangeRiskyToInvest, maxPercentageChangeRiskyToInvest));
    }
}
