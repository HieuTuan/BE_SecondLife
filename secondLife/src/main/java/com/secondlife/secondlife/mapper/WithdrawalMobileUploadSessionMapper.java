package com.secondlife.secondlife.mapper;

import com.secondlife.secondlife.config.MapStructConfiguration;
import com.secondlife.secondlife.dto.response.WithdrawalMobileUploadSessionResponse;
import com.secondlife.secondlife.entity.WithdrawalMobileUploadSession;
import lombok.RequiredArgsConstructor;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WithdrawalMobileUploadSessionMapper {
    private final Delegate delegate;

    public WithdrawalMobileUploadSessionResponse toResponse(WithdrawalMobileUploadSession session, String token,
                                                             long maxFileSizeBytes) {
        return delegate.toResponse(session, token, maxFileSizeBytes);
    }

    @Mapper(config = MapStructConfiguration.class)
    public interface Delegate {
        @Mapping(target = "sessionId", source = "session.id")
        WithdrawalMobileUploadSessionResponse toResponse(WithdrawalMobileUploadSession session, String token,
                                                         long maxFileSizeBytes);
    }
}
