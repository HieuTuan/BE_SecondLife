package com.secondlife.secondlife.service;

import com.secondlife.secondlife.dto.request.NegotiationRequestDTO;
import com.secondlife.secondlife.dto.request.SellerCounterOfferRequestDTO;
import com.secondlife.secondlife.dto.response.NegotiationResponseDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface NegotiationService {
    NegotiationResponseDTO createNegotiation(UUID buyerId, NegotiationRequestDTO requestDTO);
    NegotiationResponseDTO createSellerCounterOffer(UUID sellerId, SellerCounterOfferRequestDTO requestDTO);
    NegotiationResponseDTO acceptNegotiation(UUID userId, UUID negotiationId);
    NegotiationResponseDTO rejectNegotiation(UUID userId, UUID negotiationId);
    NegotiationResponseDTO cancelNegotiation(UUID userId, UUID negotiationId);
    Page<NegotiationResponseDTO> getBuyerNegotiations(UUID buyerId, Pageable pageable);
    Page<NegotiationResponseDTO> getSellerNegotiations(UUID sellerId, Pageable pageable);
}
