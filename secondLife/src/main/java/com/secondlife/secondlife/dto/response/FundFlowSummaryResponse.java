package com.secondlife.secondlife.dto.response;

import java.math.BigDecimal;

public record FundFlowSummaryResponse(
        BigDecimal actualBankInflow,
        BigDecimal sepayDepositInflow,
        BigDecimal actualBankOutflow,
        BigDecimal withdrawalOutflowTotal,
        BigDecimal pendingWithdrawalLiability,
        BigDecimal userWalletAvailableTotal,
        BigDecimal userWalletReservedTotal,
        BigDecimal systemWalletHeldBalance,
        BigDecimal systemWalletShippingBalance,
        BigDecimal systemWalletRevenueBalance,
        long pendingReconciliationCount,
        long notRecordedSourceCount,
        long reconciledCount,
        long mismatchCount,
        long underReviewCount,
        long reversedCount,
        long totalRecordedOutflowTransactions,
        boolean realTimeBankBalanceSupported,
        BigDecimal netBankFlow,
        BigDecimal withdrawalOutflow,
        BigDecimal lalamoveOutflow,
        BigDecimal userDepositInflow,
        BigDecimal orderBankPaymentInflow,
        BigDecimal totalSellerReturnShippingDebt,
        BigDecimal totalUnfundedExpense
) {
}
