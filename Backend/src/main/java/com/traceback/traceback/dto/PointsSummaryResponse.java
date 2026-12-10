package com.traceback.traceback.dto;

import java.util.List;

public class PointsSummaryResponse {

    private int totalPoints;
    private int foundItemPointsRule;
    private int returnFinderPointsRule;
    private List<PointTransactionResponse> transactions;

    public PointsSummaryResponse(
            int totalPoints,
            int foundItemPointsRule,
            int returnFinderPointsRule,
            List<PointTransactionResponse> transactions
    ) {
        this.totalPoints = totalPoints;
        this.foundItemPointsRule = foundItemPointsRule;
        this.returnFinderPointsRule = returnFinderPointsRule;
        this.transactions = transactions;
    }

    public int getTotalPoints() {
        return totalPoints;
    }

    public int getFoundItemPointsRule() {
        return foundItemPointsRule;
    }

    public int getReturnFinderPointsRule() {
        return returnFinderPointsRule;
    }

    public List<PointTransactionResponse> getTransactions() {
        return transactions;
    }
}
