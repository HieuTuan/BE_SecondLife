package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.request.CreateReportSubmissionRequest;
import com.secondlife.secondlife.dto.request.ReportRequests.Status;
import com.secondlife.secondlife.dto.response.ReportSubmissionResponse;
import com.secondlife.secondlife.entity.Order;
import com.secondlife.secondlife.entity.ReportSubmission;
import com.secondlife.secondlife.entity.UserReport;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.mapper.ReportSubmissionMapper;
import com.secondlife.secondlife.repository.OrderRepository;
import com.secondlife.secondlife.repository.ReportSubmissionRepository;
import com.secondlife.secondlife.repository.UserReportRepository;
import com.secondlife.secondlife.service.ReportEvidenceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportSubmissionServiceImplTest {
    @Mock UserReportRepository reports;
    @Mock OrderRepository orders;
    @Mock ReportSubmissionRepository submissions;
    @Mock ReportEvidenceService evidence;

    private ReportSubmissionServiceImpl service;
    private ObjectMapper json;
    private Instant now;

    @BeforeEach
    void setUp() {
        json = new ObjectMapper();
        now = Instant.parse("2026-12-19T10:00:00Z");
        service = new ReportSubmissionServiceImpl(
                reports,
                orders,
                submissions,
                evidence,
                new ReportSubmissionMapper((submission, mapperJson) -> new ReportSubmissionResponse(
                        submission.getId(),
                        submission.getReportId(),
                        submission.getAuthorId(),
                        submission.getAuthorRole(),
                        submission.getRequestId(),
                        submission.getDescription(),
                        List.of(),
                        submission.getCreatedAt()
                )),
                json,
                Clock.fixed(now, ZoneOffset.UTC)
        );
    }

    @Test
    void rejectsFourthSubmissionForSameParticipantWhileAllowingIdempotentReplay() {
        UUID buyerId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID reportId = UUID.randomUUID();

        UserReport report = new UserReport();
        report.setId(reportId);
        report.setReporterId(buyerId);
        report.setSellerId(sellerId);
        report.setOrderId(orderId);
        report.setStatus(Status.OPEN);

        Order order = new Order();
        order.setId(orderId);

        when(reports.findById(reportId, false)).thenReturn(Optional.of(report));
        when(reports.findById(reportId, true)).thenReturn(Optional.of(report));
        when(orders.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));

        UUID thirdSupplementalRequestId = UUID.randomUUID();
        when(submissions.findByReportIdAndAuthorIdAndRequestId(reportId, buyerId, thirdSupplementalRequestId))
                .thenReturn(Optional.empty());
        // Buyer already submitted 1 initial report + 2 supplemental submissions = 3 total.
        when(submissions.countByReportIdAndAuthorId(reportId, buyerId))
                .thenReturn((long) (ReportSubmissionServiceImpl.MAX_SUBMISSIONS_PER_PARTICIPANT - 1));

        ConflictException thrown = assertThrows(ConflictException.class, () ->
                service.create(buyerId, reportId, new CreateReportSubmissionRequest(
                        thirdSupplementalRequestId,
                        "Bo sung lan thu 3 (tong lan 4)",
                        List.of()
                )));
        assertEquals("Bạn chỉ được gửi tối đa 3 lần (1 lần khiếu nại ban đầu và tối đa 2 lần bổ sung).", thrown.getMessage());
        verify(submissions, never()).saveAndFlush(any());

        // Seller still gets 3 independent responses because Seller did not create the initial report
        UUID sellerThirdRequestId = UUID.randomUUID();
        when(submissions.findByReportIdAndAuthorIdAndRequestId(reportId, sellerId, sellerThirdRequestId))
                .thenReturn(Optional.empty());
        when(submissions.countByReportIdAndAuthorId(reportId, sellerId)).thenReturn(2L);
        when(submissions.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var sellerResponse = service.create(sellerId, reportId, new CreateReportSubmissionRequest(
                sellerThirdRequestId,
                "Seller giai trinh lan 3",
                List.of()
        ));
        assertEquals("SELLER", sellerResponse.authorRole());

        // Idempotent replay of the 2nd supplemental submission (3rd total) still succeeds
        UUID replayRequestId = UUID.randomUUID();
        ReportSubmission existing = new ReportSubmission(
                UUID.randomUUID(),
                reportId,
                buyerId,
                "BUYER",
                replayRequestId,
                "Lan bo sung thu 2",
                "[]",
                now
        );
        when(submissions.findByReportIdAndAuthorIdAndRequestId(reportId, buyerId, replayRequestId))
                .thenReturn(Optional.of(existing));

        var replayResponse = service.create(buyerId, reportId, new CreateReportSubmissionRequest(
                replayRequestId,
                "Lan bo sung thu 2",
                List.of()
        ));
        assertEquals(existing.getId(), replayResponse.id());
        lenient().when(submissions.countByReportIdAndAuthorId(reportId, sellerId)).thenReturn(3L);
    }
}
