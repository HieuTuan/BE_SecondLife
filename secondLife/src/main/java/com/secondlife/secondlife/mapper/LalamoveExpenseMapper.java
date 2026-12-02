package com.secondlife.secondlife.mapper;

import com.secondlife.secondlife.common.FinanceFormatUtils;
import com.secondlife.secondlife.config.MapStructConfiguration;
import com.secondlife.secondlife.dto.response.LalamovePaymentAllocationResponse;
import com.secondlife.secondlife.dto.response.LalamovePaymentResponse;
import com.secondlife.secondlife.entity.LalamovePayment;
import com.secondlife.secondlife.entity.LalamovePaymentAllocation;
import com.secondlife.secondlife.entity.Shipment;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class LalamoveExpenseMapper {

    private final Delegate delegate;

    public LalamoveExpenseMapper(Delegate delegate) {
        this.delegate = delegate;
    }

    public LalamovePaymentAllocationResponse toPaymentAllocationResponse(LalamovePaymentAllocation allocation,
                                                                         Shipment shipment) {
        String shipmentOrderCode = shipment != null ? shipment.getOrderCode() : null;
        String shipmentClientOrderCode = shipment != null ? shipment.getClientOrderCode() : null;
        return delegate.toPaymentAllocationResponse(allocation, shipmentOrderCode, shipmentClientOrderCode);
    }

    public LalamovePaymentResponse toPaymentResponse(LalamovePayment payment,
                                                     List<LalamovePaymentAllocation> allocations,
                                                     Map<UUID, Shipment> shipmentsById,
                                                     Map<UUID, String> userNames) {
        BigDecimal allocatedTotal = FinanceFormatUtils.ZERO;
        List<LalamovePaymentAllocationResponse> allocationResponses = new ArrayList<>(allocations.size());
        for (LalamovePaymentAllocation alloc : allocations) {
            BigDecimal amt = FinanceFormatUtils.scaleMoney(alloc.getAllocatedAmount());
            allocatedTotal = FinanceFormatUtils.scaleMoney(allocatedTotal.add(amt));
            Shipment shipment = shipmentsById != null ? shipmentsById.get(alloc.getShipmentId()) : null;
            allocationResponses.add(toPaymentAllocationResponse(alloc, shipment));
        }
        BigDecimal amount = FinanceFormatUtils.scaleMoney(payment.getAmount());
        BigDecimal unallocated = FinanceFormatUtils.scaleMoney(amount.subtract(allocatedTotal).max(FinanceFormatUtils.ZERO));
        String recordedByName = payment.getRecordedBy() == null || userNames == null
                ? null : userNames.get(payment.getRecordedBy());
        return delegate.toPaymentResponse(
                payment,
                amount,
                allocatedTotal,
                unallocated,
                recordedByName,
                allocationResponses
        );
    }

    @Mapper(config = MapStructConfiguration.class)
    public interface Delegate {

        @Mapping(target = "shipmentOrderCode", source = "shipmentOrderCode")
        @Mapping(target = "shipmentClientOrderCode", source = "shipmentClientOrderCode")
        @Mapping(target = "allocatedAmount", source = "allocation.allocatedAmount", qualifiedByName = "scaleMoney")
        LalamovePaymentAllocationResponse toPaymentAllocationResponse(LalamovePaymentAllocation allocation,
                                                                      String shipmentOrderCode,
                                                                      String shipmentClientOrderCode);

        @Mapping(target = "sourceAccountCode", source = "payment.sourceAccountCodeSnapshot")
        @Mapping(target = "sourceBankName", source = "payment.sourceBankNameSnapshot")
        @Mapping(target = "sourceAccountHolder", source = "payment.sourceAccountHolderSnapshot")
        @Mapping(target = "amount", source = "amount")
        @Mapping(target = "allocatedAmount", source = "allocatedAmount")
        @Mapping(target = "unallocatedAmount", source = "unallocatedAmount")
        @Mapping(target = "recordedByName", source = "recordedByName")
        @Mapping(target = "allocations", source = "allocations")
        LalamovePaymentResponse toPaymentResponse(LalamovePayment payment,
                                                  BigDecimal amount,
                                                  BigDecimal allocatedAmount,
                                                  BigDecimal unallocatedAmount,
                                                  String recordedByName,
                                                  List<LalamovePaymentAllocationResponse> allocations);

        @Named("scaleMoney")
        default BigDecimal scaleMoney(BigDecimal value) {
            return FinanceFormatUtils.scaleMoney(value);
        }
    }
}
