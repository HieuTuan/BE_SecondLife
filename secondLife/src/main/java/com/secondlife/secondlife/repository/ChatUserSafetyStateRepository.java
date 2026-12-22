package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.ChatUserSafetyState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;
import java.util.UUID;

public interface ChatUserSafetyStateRepository
        extends JpaRepository<ChatUserSafetyState, UUID>, JpaSpecificationExecutor<ChatUserSafetyState> {

    long countByMutedUntilAfter(Instant now);
}
