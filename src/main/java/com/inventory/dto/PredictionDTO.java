package com.inventory.dto;

import java.util.ArrayList;
import java.util.List;

public class PredictionDTO {
    private Long productId;
    private String productName;
    private int currentStock;
    private int leadTimeDays;
    private double predictedDemand;
    private double weeklyDemand;
    private int daysToStockout;
    private double stockoutRisk;
    private int recommendedReorderQty;
    private String alertMessage;
    private String stockStatus;
    private String recommendationMessage;
    private String demandInsight;
    private String aiInsightMessage;
    private List<String> salesDates = new ArrayList<>();
    private List<Integer> last7DaysSales = new ArrayList<>();

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = productId;
    }

    public String getProductName() {
        return productName;
    }

    public void setProductName(String productName) {
        this.productName = productName;
    }

    public int getCurrentStock() {
        return currentStock;
    }

    public void setCurrentStock(int currentStock) {
        this.currentStock = currentStock;
    }

    public int getLeadTimeDays() {
        return leadTimeDays;
    }

    public void setLeadTimeDays(int leadTimeDays) {
        this.leadTimeDays = leadTimeDays;
    }

    public double getPredictedDemand() {
        return predictedDemand;
    }

    public void setPredictedDemand(double predictedDemand) {
        this.predictedDemand = predictedDemand;
    }

    public double getWeeklyDemand() {
        return weeklyDemand;
    }

    public void setWeeklyDemand(double weeklyDemand) {
        this.weeklyDemand = weeklyDemand;
    }

    public int getDaysToStockout() {
        return daysToStockout;
    }

    public void setDaysToStockout(int daysToStockout) {
        this.daysToStockout = daysToStockout;
    }

    public double getStockoutRisk() {
        return stockoutRisk;
    }

    public void setStockoutRisk(double stockoutRisk) {
        this.stockoutRisk = stockoutRisk;
    }

    public int getRecommendedReorderQty() {
        return recommendedReorderQty;
    }

    public void setRecommendedReorderQty(int recommendedReorderQty) {
        this.recommendedReorderQty = recommendedReorderQty;
    }

    public String getAlertMessage() {
        return alertMessage;
    }

    public void setAlertMessage(String alertMessage) {
        this.alertMessage = alertMessage;
    }

    public String getStockStatus() {
        return stockStatus;
    }

    public void setStockStatus(String stockStatus) {
        this.stockStatus = stockStatus;
    }

    public String getRecommendationMessage() {
        return recommendationMessage;
    }

    public void setRecommendationMessage(String recommendationMessage) {
        this.recommendationMessage = recommendationMessage;
    }

    public String getDemandInsight() {
        return demandInsight;
    }

    public void setDemandInsight(String demandInsight) {
        this.demandInsight = demandInsight;
    }

    public String getAiInsightMessage() {
        return aiInsightMessage;
    }

    public void setAiInsightMessage(String aiInsightMessage) {
        this.aiInsightMessage = aiInsightMessage;
    }

    public List<String> getSalesDates() {
        return salesDates;
    }

    public void setSalesDates(List<String> salesDates) {
        this.salesDates = salesDates;
    }

    public List<Integer> getLast7DaysSales() {
        return last7DaysSales;
    }

    public void setLast7DaysSales(List<Integer> last7DaysSales) {
        this.last7DaysSales = last7DaysSales;
    }
}
