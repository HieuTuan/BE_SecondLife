package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.ChatMessage;
import com.secondlife.secondlife.enums.ChatMessageDeliveryStatus;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, UUID> {

    @Query(value = """
            SELECT DISTINCT ON (room_id) * FROM chat_messages
            WHERE room_id IN (:roomIds)
              AND delivery_status = 'SENT'
            ORDER BY room_id, sent_at DESC
            """, nativeQuery = true)
    List<ChatMessage> findLatestByRoomIds(@Param("roomIds") Collection<UUID> roomIds);

    List<ChatMessage> findByChatRoomIdOrderBySentAtAsc(UUID chatRoomId);

    @Query("""
            SELECT m FROM ChatMessage m
            WHERE m.chatRoom.id = :roomId
              AND (m.deliveryStatus = com.secondlife.secondlife.enums.ChatMessageDeliveryStatus.SENT
                   OR m.sender.id = :viewerId)
            ORDER BY m.sentAt ASC
            """)
    List<ChatMessage> findVisibleByChatRoomIdOrderBySentAtAsc(
            @Param("roomId") UUID roomId,
            @Param("viewerId") UUID viewerId);

    Optional<ChatMessage> findFirstByChatRoomIdOrderBySentAtDesc(UUID chatRoomId);

    Optional<ChatMessage> findFirstByChatRoomIdAndDeliveryStatusOrderBySentAtDesc(
            UUID chatRoomId, ChatMessageDeliveryStatus deliveryStatus);

    List<ChatMessage> findByChatRoomIdAndSenderIdAndDeliveryStatusAndSentAtAfterOrderBySentAtDesc(
            UUID chatRoomId,
            UUID senderId,
            ChatMessageDeliveryStatus deliveryStatus,
            Instant since,
            Pageable pageable);
}
