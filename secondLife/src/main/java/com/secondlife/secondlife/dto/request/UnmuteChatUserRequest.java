package com.secondlife.secondlife.dto.request;

import jakarta.validation.constraints.Size;

public record UnmuteChatUserRequest(
        @Size(max = 500) String reason
) {
}
