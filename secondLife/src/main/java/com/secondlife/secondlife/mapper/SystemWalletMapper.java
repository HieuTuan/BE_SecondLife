package com.secondlife.secondlife.mapper;

import com.secondlife.secondlife.config.MapStructConfiguration;
import com.secondlife.secondlife.dto.response.SystemWalletResponse;
import com.secondlife.secondlife.dto.response.SystemWalletTransactionResponse;
import com.secondlife.secondlife.entity.SystemWallet;
import com.secondlife.secondlife.entity.SystemWalletStatementEntry;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class SystemWalletMapper {
    private final Delegate delegate;

    public SystemWalletMapper(Delegate delegate) {
        this.delegate = delegate;
    }

    public record LalamoveTraceInfo(
            UUID shipmentId,
            UUID lalamovePaymentId,
            String lalamovePaymentCode,
            String lalamoveOrderCode,
            String lalamoveProviderStatus,
            String lalamoveShareLink,
            String lalamovePodUrl,
            BigDecimal lalamoveActualFee
    ) {
        public static final LalamoveTraceInfo EMPTY = new LalamoveTraceInfo(
                null, null, null, null, null, null, null, null
        );
    }

    public SystemWalletTransactionResponse toTransactionResponse(SystemWalletStatementEntry entry, BigDecimal userShippingFee) {
        return toTransactionResponse(entry, userShippingFee, LalamoveTraceInfo.EMPTY);
    }

    public SystemWalletTransactionResponse toTransactionResponse(SystemWalletStatementEntry entry,
                                                               BigDecimal userShippingFee,
                                                               LalamoveTraceInfo trace) {
        LalamoveTraceInfo effective = trace != null ? trace : LalamoveTraceInfo.EMPTY;
        UUID resolvedShipmentId = entry.getShipmentId() != null ? entry.getShipmentId() : effective.shipmentId();
        UUID resolvedPaymentId = entry.getLalamovePaymentId() != null ? entry.getLalamovePaymentId() : effective.lalamovePaymentId();
        return delegate.toTransactionResponse(entry, userShippingFee, resolvedShipmentId, resolvedPaymentId, effective);
    }

    public SystemWalletResponse toResponse(SystemWallet wallet, BigDecimal inspectionHeldBalance, BigDecimal totalHubPaid,
                                           BigDecimal packageRevenueBalance, BigDecimal creditPurchaseRevenueBalance,
                                           BigDecimal orderCommissionRevenueBalance, BigDecimal inspectionRetainedRevenueBalance,
                                           BigDecimal totalUnfundedExpense) {
        BigDecimal safeUnfunded = totalUnfundedExpense != null ? totalUnfundedExpense : BigDecimal.ZERO;
        BigDecimal safeRevenue = wallet.getRevenueBalance() != null ? wallet.getRevenueBalance() : BigDecimal.ZERO;
        BigDecimal estimatedNetProfit = safeRevenue.subtract(safeUnfunded);
        return delegate.toResponse(
                wallet,
                inspectionHeldBalance != null ? inspectionHeldBalance : BigDecimal.ZERO,
                totalHubPaid != null ? totalHubPaid : BigDecimal.ZERO,
                packageRevenueBalance != null ? packageRevenueBalance : BigDecimal.ZERO,
                creditPurchaseRevenueBalance != null ? creditPurchaseRevenueBalance : BigDecimal.ZERO,
                orderCommissionRevenueBalance != null ? orderCommissionRevenueBalance : BigDecimal.ZERO,
                inspectionRetainedRevenueBalance != null ? inspectionRetainedRevenueBalance : BigDecimal.ZERO,
                safeUnfunded,
                estimatedNetProfit
        );
    }

    @Mapper(config = MapStructConfiguration.class)
    public interface Delegate {
        @Mapping(target = "userShippingFee", source = "userShippingFee")
        @Mapping(target = "shipmentId", source = "resolvedShipmentId")
        @Mapping(target = "lalamovePaymentId", source = "resolvedPaymentId")
        @Mapping(target = "lalamovePaymentCode", source = "trace.lalamovePaymentCode")
        @Mapping(target = "lalamoveOrderCode", source = "trace.lalamoveOrderCode")
        @Mapping(target = "lalamoveProviderStatus", source = "trace.lalamoveProviderStatus")
        @Mapping(target = "lalamoveShareLink", source = "trace.lalamoveShareLink")
        @Mapping(target = "lalamovePodUrl", source = "trace.lalamovePodUrl")
        @Mapping(target = "lalamoveActualFee", source = "trace.lalamoveActualFee")
        SystemWalletTransactionResponse toTransactionResponse(SystemWalletStatementEntry entry,
                                                              BigDecimal userShippingFee,
                                                              UUID resolvedShipmentId,
                                                              UUID resolvedPaymentId,
                                                              LalamoveTraceInfo trace);

        @Mapping(target = "totalBalance", expression = "java(wallet.getHeldBalance().add(wallet.getShippingBalance()).add(wallet.getRevenueBalance()))")
        @Mapping(target = "heldBalance", expression = "java(wallet.getHeldBalance().subtract(inspectionHeldBalance))")
        @Mapping(target = "totalHubPaid", source = "totalHubPaid")
        @Mapping(target = "inspectionHeldBalance", source = "inspectionHeldBalance")
        @Mapping(target = "packageRevenueBalance", source = "packageRevenueBalance")
        @Mapping(target = "creditPurchaseRevenueBalance", source = "creditPurchaseRevenueBalance")
        @Mapping(target = "orderCommissionRevenueBalance", source = "orderCommissionRevenueBalance")
        @Mapping(target = "inspectionRetainedRevenueBalance", source = "inspectionRetainedRevenueBalance")
        @Mapping(target = "totalUnfundedExpense", source = "totalUnfundedExpense")
        @Mapping(target = "estimatedNetProfit", source = "estimatedNetProfit")
        SystemWalletResponse toResponse(SystemWallet wallet, BigDecimal inspectionHeldBalance, BigDecimal totalHubPaid,
                                        BigDecimal packageRevenueBalance, BigDecimal creditPurchaseRevenueBalance,
                                        BigDecimal orderCommissionRevenueBalance, BigDecimal inspectionRetainedRevenueBalance,
                                        BigDecimal totalUnfundedExpense, BigDecimal estimatedNetProfit);
    }
}
