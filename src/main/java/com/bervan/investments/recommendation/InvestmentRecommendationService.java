package com.bervan.investments.recommendation;

import com.bervan.common.service.SystemUserExecutor;
import com.bervan.common.search.SearchService;
import com.bervan.common.service.BaseService;
import com.bervan.history.model.BaseRepository;
import com.bervan.investtrack.model.StockPriceData;
import com.bervan.investtrack.service.ReportData;
import com.bervan.investtrack.service.recommendations.ShortTermRecommendationStrategy;
import com.bervan.logging.BaseProcessContext;
import com.bervan.logging.JsonLogger;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;

// Low-Code START
@Service
public class InvestmentRecommendationService extends BaseService<UUID, InvestmentRecommendation> {
    private final JsonLogger log = JsonLogger.getLogger(getClass(), "recommendations");
    private final Map<String, ShortTermRecommendationStrategy> strategies;
    private final SystemUserExecutor systemUser;

    public InvestmentRecommendationService(BaseRepository<InvestmentRecommendation, UUID> repository,
                                           SearchService searchService,
                                           Map<String, ShortTermRecommendationStrategy> strategies,
                                           SystemUserExecutor systemUser) {
        super(repository, searchService);
        this.strategies = strategies;
        this.systemUser = systemUser;
    }

    @Scheduled(cron = "0 0 20 * * MON-FRI", zone = "Europe/Warsaw")
    public void saveRecommendations() {
        systemUser.run(this::generateRecommendations);
    }

    private void generateRecommendations() {
        log.info("Saving recommendations");
        int saved = 0;
        ArrayList<String> strategiesNames = new ArrayList<>(strategies.keySet());
        LocalDate date = LocalDate.now();
        for (String strategiesName : strategiesNames) {
            ReportData reportData = strategies.get(strategiesName).loadReportData(date, BaseProcessContext.builder().processName("savingRecommendations").build());
            for (StockPriceData stockPriceData : reportData.getGoodInvestmentsBasedOnRiskyRecommendation()) {
                StockPriceData morningRecommendation = reportData.getRiskyToInvest().stream().filter(e -> e.getSymbol().equals(stockPriceData.getSymbol())).findFirst().get();
                InvestmentRecommendation recommendation = getInvestmentRecommendation(stockPriceData, strategiesName, morningRecommendation, "Risky", date, "Good");
                save(recommendation);
                saved++;
            }

            for (StockPriceData stockPriceData : reportData.getBadInvestmentsBasedOnRiskyRecommendation()) {
                StockPriceData morningRecommendation = reportData.getRiskyToInvest().stream().filter(e -> e.getSymbol().equals(stockPriceData.getSymbol())).findFirst().get();
                InvestmentRecommendation recommendation = getInvestmentRecommendation(stockPriceData, strategiesName, morningRecommendation, "Risky", date, "Bad");
                save(recommendation);
                saved++;
            }

            for (StockPriceData stockPriceData : reportData.getGoodInvestmentsBasedOnGoodRecommendation()) {
                StockPriceData morningRecommendation = reportData.getGoodToInvest().stream().filter(e -> e.getSymbol().equals(stockPriceData.getSymbol())).findFirst().get();
                InvestmentRecommendation recommendation = getInvestmentRecommendation(stockPriceData, strategiesName, morningRecommendation, "Good", date, "Good");
                save(recommendation);
                saved++;
            }

            for (StockPriceData stockPriceData : reportData.getBadInvestmentsBasedOnGoodRecommendation()) {
                StockPriceData morningRecommendation = reportData.getGoodToInvest().stream().filter(e -> e.getSymbol().equals(stockPriceData.getSymbol())).findFirst().get();
                InvestmentRecommendation recommendation = getInvestmentRecommendation(stockPriceData, strategiesName, morningRecommendation, "Good", date, "Bad");
                save(recommendation);
                saved++;
            }

            for (StockPriceData stockPriceData : reportData.getGoodInvestmentsBasedOnBestRecommendation()) {
                StockPriceData morningRecommendation = reportData.getBestToInvest().stream().filter(e -> e.getSymbol().equals(stockPriceData.getSymbol())).findFirst().get();
                InvestmentRecommendation recommendation = getInvestmentRecommendation(stockPriceData, strategiesName, morningRecommendation, "Best", date, "Good");
                save(recommendation);
                saved++;
            }

            for (StockPriceData stockPriceData : reportData.getBadInvestmentsBasedOnBestRecommendation()) {
                StockPriceData morningRecommendation = reportData.getBestToInvest().stream().filter(e -> e.getSymbol().equals(stockPriceData.getSymbol())).findFirst().get();
                InvestmentRecommendation recommendation = getInvestmentRecommendation(stockPriceData, strategiesName, morningRecommendation, "Best", date, "Bad");
                save(recommendation);
                saved++;
            }
        }
        log.info("Saved {} recommendations", saved);
    }

    private InvestmentRecommendation getInvestmentRecommendation(StockPriceData stockPriceData, String strategiesName,
                                                                 StockPriceData morningRecommendation, String recType, LocalDate date, String result
    ) {
        InvestmentRecommendation recommendation = new InvestmentRecommendation();
        recommendation.setSymbol(stockPriceData.getSymbol());
        recommendation.setStrategy(strategiesName);
        recommendation.setChangeInPercentMorning(morningRecommendation.getChangePercent());
        recommendation.setChangeInPercentEvening(stockPriceData.getChangePercent());
        recommendation.setRecommendationType(recType);
        recommendation.setRecommendationResult(result);
        recommendation.setDate(date.format(DateTimeFormatter.ofPattern("dd-MM-yyyy")));
        return recommendation;
    }

}
// Low-Code END
