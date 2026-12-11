package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.response.MediaUploadResponse;
import com.secondlife.secondlife.dto.response.WalletWithdrawalResponse;
import com.secondlife.secondlife.dto.response.WithdrawalMobileUploadSessionResponse;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.entity.WithdrawalMobileUploadSession;
import com.secondlife.secondlife.entity.WalletWithdrawal;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.exception.NotFoundException;
import com.secondlife.secondlife.mapper.WithdrawalMobileUploadSessionMapper;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.repository.WalletWithdrawalRepository;
import com.secondlife.secondlife.repository.WithdrawalMobileUploadSessionRepository;
import com.secondlife.secondlife.service.MediaService;
import com.secondlife.secondlife.service.WalletService;
import com.secondlife.secondlife.service.WithdrawalMobileUploadSessionService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class WithdrawalMobileUploadSessionServiceImpl implements WithdrawalMobileUploadSessionService {

    private static final String PURPOSE_STAFF_RECEIPT = "STAFF_RECEIPT";
    private static final String PURPOSE_USER_DISPUTE = "USER_DISPUTE";
    private static final String PURPOSE_USER_EXCEPTION = "USER_EXCEPTION";

    private static final long DEFAULT_MAX_EVIDENCE_FILE_BYTES = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    private static final String USER_DISPUTE_FOLDER = "secondlife/withdrawals/disputes";
    private static final String USER_EXCEPTION_FOLDER = "secondlife/withdrawals/exceptions";

    private static final Duration SESSION_TTL = Duration.ofMinutes(10);
    private static final Duration COMPLETED_RETENTION = Duration.ofMinutes(10);

    private final WalletWithdrawalRepository walletWithdrawalRepository;
    private final UserRepository userRepository;
    private final WalletService walletService;
    private final MediaService mediaService;
    private final WithdrawalMobileUploadSessionRepository sessions;
    private final WithdrawalMobileUploadSessionMapper mapper;
    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${app.wallet.withdrawal.evidence.max-file-size-bytes:${app.media.max-file-size-bytes:10485760}}")
    private long maxEvidenceFileBytes = DEFAULT_MAX_EVIDENCE_FILE_BYTES;

    public WithdrawalMobileUploadSessionServiceImpl(
            WalletWithdrawalRepository walletWithdrawalRepository,
            UserRepository userRepository,
            WalletService walletService,
            MediaService mediaService,
            WithdrawalMobileUploadSessionRepository sessions,
            WithdrawalMobileUploadSessionMapper mapper
    ) {
        this.walletWithdrawalRepository = walletWithdrawalRepository;
        this.userRepository = userRepository;
        this.walletService = walletService;
        this.mediaService = mediaService;
        this.sessions = sessions;
        this.mapper = mapper;
    }

    @Override
    public long getMaxEvidenceFileBytes() {
        return maxEvidenceFileBytes > 0 ? maxEvidenceFileBytes : DEFAULT_MAX_EVIDENCE_FILE_BYTES;
    }

    @Override
    @Transactional
    public WithdrawalMobileUploadSessionResponse createSession(UUID staffId, UUID withdrawalId) {
        WalletWithdrawal withdrawal = walletWithdrawalRepository.findById(withdrawalId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy yêu cầu rút tiền với mã: " + withdrawalId));
        if (!"PROCESSING".equals(withdrawal.getStatus())) {
            throw new ConflictException("Chỉ có thể tạo mã QR tải biên lai khi lệnh rút đang ở trạng thái Đang xử lý.");
        }

        User staff = userRepository.findById(staffId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tài khoản nhân viên."));
        if (withdrawal.getAcceptedBy() == null
                || (!withdrawal.getAcceptedBy().getId().equals(staffId) && !staff.hasRole("ADMIN"))) {
            throw new ConflictException("Chỉ nhân viên đang tiếp nhận lệnh rút hoặc quản trị viên mới có thể tải ảnh minh chứng.");
        }

        return registerSession(withdrawal, staffId, PURPOSE_STAFF_RECEIPT, 1);
    }

    @Override
    @Transactional
    public WithdrawalMobileUploadSessionResponse createUserSession(
            UUID userId,
            UUID withdrawalId,
            String rawPurpose,
            Integer requestedMaxFiles
    ) {
        String purpose = normalizeUserPurpose(rawPurpose);
        int maxFiles = requestedMaxFiles == null ? 3 : Math.max(1, Math.min(3, requestedMaxFiles));

        WalletWithdrawal withdrawal = walletWithdrawalRepository.findById(withdrawalId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy yêu cầu rút tiền với mã: " + withdrawalId));
        if (withdrawal.getUser() == null || !withdrawal.getUser().getId().equals(userId)) {
            throw new ConflictException("Bạn không có quyền tạo mã QR tải ảnh cho yêu cầu rút tiền này.");
        }

        validateUserWithdrawalEligibility(withdrawal, purpose);

        return registerSession(withdrawal, userId, purpose, maxFiles);
    }

    @Override
    @Transactional
    public WithdrawalMobileUploadSessionResponse getSessionStatusForStaff(
            UUID staffId,
            UUID withdrawalId,
            String sessionId
    ) {
        var session = sessions.findByIdAndRetainUntilGreaterThanEqual(sessionId, Instant.now()).orElse(null);
        if (session == null
                || !session.getWithdrawalId().equals(withdrawalId)
                || !PURPOSE_STAFF_RECEIPT.equals(session.getPurpose())) {
            throw new NotFoundException("Phiên tải ảnh từ điện thoại không tồn tại hoặc đã hết hạn.");
        }

        User staff = userRepository.findById(staffId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tài khoản nhân viên."));
        if (!session.getActorId().equals(staffId) && !staff.hasRole("ADMIN")) {
            throw new ConflictException("Bạn không có quyền truy cập phiên tải ảnh này.");
        }

        return toResponse(expireIfNeeded(session), null);
    }

    @Override
    @Transactional
    public WithdrawalMobileUploadSessionResponse getSessionStatusForUser(
            UUID userId,
            UUID withdrawalId,
            String sessionId
    ) {
        var session = sessions.findByIdAndRetainUntilGreaterThanEqual(sessionId, Instant.now()).orElse(null);
        if (session == null
                || !session.getWithdrawalId().equals(withdrawalId)
                || PURPOSE_STAFF_RECEIPT.equals(session.getPurpose())) {
            throw new NotFoundException("Phiên tải ảnh từ điện thoại không tồn tại hoặc đã hết hạn.");
        }

        if (!session.getActorId().equals(userId)) {
            throw new ConflictException("Bạn không có quyền truy cập phiên tải ảnh này.");
        }

        return toResponse(expireIfNeeded(session), null);
    }

    @Override
    @Transactional(noRollbackFor = {ExpiredUploadTokenException.class, ConflictException.class})
    public WithdrawalMobileUploadSessionResponse getPublicSessionInfo(String rawToken) {
        var session = resolveSessionByToken(rawToken);
        if ("PENDING".equals(session.getStatus())) {
            requireNotExpired(session);
            WalletWithdrawal withdrawal = walletWithdrawalRepository.findById(session.getWithdrawalId()).orElse(null);
            if (!isWithdrawalStillEligible(withdrawal, session)) {
                expire(session);
                throw new ConflictException("Lệnh rút tiền này không còn ở trạng thái cho phép tải ảnh minh chứng.");
            }
        }

        return toResponse(session, null);
    }

    @Override
    @Transactional(noRollbackFor = ExpiredUploadTokenException.class)
    public WithdrawalMobileUploadSessionResponse uploadEvidenceWithToken(String rawToken, MultipartFile file) {
        var session = resolveSessionByToken(rawToken);
        if ("UPLOADED".equals(session.getStatus()) || session.getEvidenceUrls().size() >= session.getMaxFiles()) {
            throw new ConflictException(
                    PURPOSE_STAFF_RECEIPT.equals(session.getPurpose())
                            ? "Mã QR này đã được sử dụng để tải ảnh thành công. Vui lòng tạo mã mới trên máy tính nếu cần tải lại."
                            : "Phiên tải ảnh đã nhận đủ số lượng ảnh tối đa (" + session.getMaxFiles() + " ảnh)."
            );
        }
        requireNotExpired(session);

        if (PURPOSE_STAFF_RECEIPT.equals(session.getPurpose())) {
            WalletWithdrawalResponse saved = walletService.uploadWithdrawalEvidence(
                    session.getActorId(), session.getWithdrawalId(), file);
            recordUpload(session, saved.evidenceUrl(), true);
            return toResponse(session, null);
        }

        validateUploadedImageFile(file);
        WalletWithdrawal withdrawal = walletWithdrawalRepository.findById(session.getWithdrawalId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy yêu cầu rút tiền."));
        if (withdrawal.getUser() == null || !withdrawal.getUser().getId().equals(session.getActorId())) {
            throw new ConflictException("Yêu cầu rút tiền không khớp chủ tài khoản.");
        }
        validateUserWithdrawalEligibility(withdrawal, session.getPurpose());

        String folder = PURPOSE_USER_EXCEPTION.equals(session.getPurpose())
                ? USER_EXCEPTION_FOLDER : USER_DISPUTE_FOLDER;
        MediaUploadResponse uploaded = mediaService.uploadImage(file, folder);
        String url = uploaded != null ? uploaded.url() : null;
        if (url == null || url.isBlank()) {
            throw new BadRequestException("Không thể lưu ảnh minh chứng. Vui lòng thử lại.");
        }

        recordUpload(session, url, session.getEvidenceUrls().size() + 1 >= session.getMaxFiles());
        return toResponse(session, null);
    }

    @Override
    @Transactional
    public void cleanupExpiredSessions() {
        sessions.purgeExpiredSessions(Instant.now());
    }

    private static void recordUpload(WithdrawalMobileUploadSession session, String url, boolean complete) {
        Instant now = Instant.now();
        session.setEvidenceUrl(url);
        session.setUploadedAt(now);
        if (url != null && !url.isBlank()) {
            session.getEvidenceUrls().add(url);
        }
        if (complete) {
            session.setStatus("UPLOADED");
            session.setRetainUntil(now.plus(COMPLETED_RETENTION));
        }
    }

    private WithdrawalMobileUploadSessionResponse registerSession(
            WalletWithdrawal withdrawal, UUID actorId, String purpose, int maxFiles) {
        sessions.lockRegistration(withdrawal.getId());
        sessions.deleteReplacedSessions(withdrawal.getId(), actorId, purpose);

        String rawToken = generateRawToken();
        Instant now = Instant.now();
        String requestCode = withdrawal.getRequestCode() != null && !withdrawal.getRequestCode().isBlank()
                ? withdrawal.getRequestCode()
                : withdrawal.getId().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        String bankDisplay = withdrawal.getBankName() != null && !withdrawal.getBankName().isBlank()
                ? withdrawal.getBankName() : withdrawal.getBankCode();

        var session = new WithdrawalMobileUploadSession();
        session.setId(UUID.randomUUID().toString());
        session.setTokenHash(sha256Hex(rawToken));
        session.setWithdrawalId(withdrawal.getId());
        session.setActorId(actorId);
        session.setRequestCode(requestCode);
        session.setPurpose(purpose);
        session.setMaxFiles(maxFiles);
        session.setAmount(withdrawal.getAmount());
        session.setBankName(bankDisplay);
        session.setMaskedAccountNumber(maskAccountNumber(withdrawal.getAccountNumber()));
        session.setAccountHolderName(withdrawal.getAccountHolderName());
        session.setCreatedAt(now);
        session.setExpiresAt(now.plus(SESSION_TTL));
        session.setRetainUntil(session.getExpiresAt().plus(Duration.ofMinutes(2)));
        return toResponse(sessions.save(session), rawToken);
    }

    private static String normalizeUserPurpose(String rawPurpose) {
        if (rawPurpose == null || rawPurpose.isBlank()) {
            return PURPOSE_USER_DISPUTE;
        }
        String normalized = rawPurpose.trim().toUpperCase(Locale.ROOT);
        if (PURPOSE_USER_DISPUTE.equals(normalized) || "DISPUTE".equals(normalized)) {
            return PURPOSE_USER_DISPUTE;
        }
        if (PURPOSE_USER_EXCEPTION.equals(normalized) || "EXCEPTION".equals(normalized)) {
            return PURPOSE_USER_EXCEPTION;
        }
        throw new BadRequestException("Mục đích tải ảnh minh chứng không hợp lệ.");
    }

    private static void validateUserWithdrawalEligibility(WalletWithdrawal withdrawal, String purpose) {
        if (PURPOSE_USER_DISPUTE.equals(purpose)) {
            if (!"TRANSFERRED_AWAITING_REVIEW".equals(withdrawal.getStatus())) {
                throw new ConflictException("Chỉ có thể tải ảnh minh chứng báo cáo sự cố khi lệnh rút đang chờ đối soát 48 giờ.");
            }
            if (withdrawal.getDisputeDeadline() != null && Instant.now().isAfter(withdrawal.getDisputeDeadline())) {
                throw new ConflictException("Đã hết thời hạn báo cáo sự cố 48 giờ cho lệnh rút tiền này.");
            }
            return;
        }
        if (PURPOSE_USER_EXCEPTION.equals(purpose)) {
            if (!"COMPLETED".equals(withdrawal.getStatus())) {
                throw new ConflictException("Chỉ có thể tải ảnh minh chứng ngoại lệ khi lệnh rút tiền đã hoàn tất.");
            }
            if (withdrawal.getExceptionRequestedAt() != null) {
                throw new ConflictException("Lệnh rút tiền này đã có yêu cầu hỗ trợ ngoại lệ trước đó.");
            }
        }
    }

    private static boolean isWithdrawalStillEligible(WalletWithdrawal withdrawal, WithdrawalMobileUploadSession session) {
        if (withdrawal == null) return false;
        if (PURPOSE_STAFF_RECEIPT.equals(session.getPurpose())) {
            return "PROCESSING".equals(withdrawal.getStatus());
        }
        if (withdrawal.getUser() == null || !withdrawal.getUser().getId().equals(session.getActorId())) {
            return false;
        }
        if (PURPOSE_USER_DISPUTE.equals(session.getPurpose())) {
            return "TRANSFERRED_AWAITING_REVIEW".equals(withdrawal.getStatus())
                    && (withdrawal.getDisputeDeadline() == null || !Instant.now().isAfter(withdrawal.getDisputeDeadline()));
        }
        if (PURPOSE_USER_EXCEPTION.equals(session.getPurpose())) {
            return "COMPLETED".equals(withdrawal.getStatus()) && withdrawal.getExceptionRequestedAt() == null;
        }
        return false;
    }

    private void validateUploadedImageFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Ảnh minh chứng đang trống.");
        }
        long maxBytes = getMaxEvidenceFileBytes();
        if (file.getSize() > maxBytes) {
            throw new BadRequestException("Ảnh minh chứng không được vượt quá " + formatFileSizeLabel(maxBytes) + ".");
        }
        String contentType = file.getContentType() != null ? file.getContentType().toLowerCase(Locale.ROOT) : "";
        if (!ALLOWED_IMAGE_TYPES.contains(contentType)) {
            throw new BadRequestException("Chỉ chấp nhận ảnh định dạng JPEG, PNG hoặc WEBP.");
        }
    }

    private static String formatFileSizeLabel(long bytes) {
        double mb = bytes / (1024.0 * 1024.0);
        if (mb >= 1.0) {
            if (Math.abs(mb - Math.rint(mb)) < 1e-6) {
                return String.format(Locale.ROOT, "%.0f MB", mb);
            }
            return String.format(Locale.ROOT, "%.1f MB", mb);
        }
        long kb = Math.max(1L, Math.round(bytes / 1024.0));
        return kb + " KB";
    }

    private WithdrawalMobileUploadSession expireIfNeeded(WithdrawalMobileUploadSession session) {
        Instant now = Instant.now();
        if ("PENDING".equals(session.getStatus()) && now.isAfter(session.getExpiresAt())) {
            if (sessions.expirePendingSession(session.getId(), now) > 0) {
                expire(session);
            } else {
                return sessions.findByIdAndRetainUntilGreaterThanEqual(session.getId(), now)
                        .orElseThrow(() -> new NotFoundException("Phiên tải ảnh từ điện thoại không tồn tại hoặc đã hết hạn."));
            }
        }
        return session;
    }

    private static void requireNotExpired(WithdrawalMobileUploadSession session) {
        if (Instant.now().isAfter(session.getExpiresAt())) {
            expire(session);
            throw new ExpiredUploadTokenException();
        }
    }

    private static void expire(WithdrawalMobileUploadSession session) {
        session.setStatus("EXPIRED");
        session.setTokenHash(null);
    }

    private WithdrawalMobileUploadSession resolveSessionByToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new BadRequestException("Thiếu mã xác thực phiên tải ảnh.");
        }
        return sessions.findByTokenHashAndRetainUntilGreaterThanEqual(sha256Hex(rawToken.trim()), Instant.now())
                .orElseThrow(() -> new NotFoundException("Mã QR tải ảnh không hợp lệ hoặc đã hết hạn."));
    }

    private String generateRawToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static String maskAccountNumber(String accountNumber) {
        if (accountNumber == null || accountNumber.isBlank()) return "—";
        String clean = accountNumber.trim();
        if (clean.length() <= 4) return clean;
        return "••••" + clean.substring(clean.length() - 4);
    }

    private WithdrawalMobileUploadSessionResponse toResponse(WithdrawalMobileUploadSession session, String rawToken) {
        return mapper.toResponse(session, rawToken, getMaxEvidenceFileBytes());
    }

    private static final class ExpiredUploadTokenException extends BadRequestException {
        private ExpiredUploadTokenException() {
            super("Mã QR tải ảnh đã hết hạn. Vui lòng tạo mã QR mới trên máy tính.");
        }
    }
}
