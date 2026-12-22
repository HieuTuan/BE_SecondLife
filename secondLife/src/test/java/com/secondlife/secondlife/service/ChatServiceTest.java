package com.secondlife.secondlife.service;

import com.secondlife.secondlife.dto.response.ChatRoomDto;
import com.secondlife.secondlife.entity.ChatMessage;
import com.secondlife.secondlife.entity.ChatRoom;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.NegotiationStatus;
import com.secondlife.secondlife.mapper.ChatMapper;
import com.secondlife.secondlife.repository.ChatMessageRepository;
import com.secondlife.secondlife.repository.ChatRoomRepository;
import com.secondlife.secondlife.repository.NegotiationRepository;
import com.secondlife.secondlife.repository.PostRepository;
import com.secondlife.secondlife.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import com.secondlife.secondlife.exception.ForbiddenException;
import com.secondlife.secondlife.dto.request.SendMessageRequest;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import com.secondlife.secondlife.mapper.MapperTestSupport;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ChatServiceTest {

    private ChatRoomRepository chatRoomRepository;
    private ChatMessageRepository chatMessageRepository;
    private PostRepository postRepository;
    private UserRepository userRepository;
    private SimpMessagingTemplate messagingTemplate;
    private ChatService chatService;
    private NegotiationRepository negotiations;

    @BeforeEach
    void setUp() {
        chatRoomRepository = mock(ChatRoomRepository.class);
        chatMessageRepository = mock(ChatMessageRepository.class);
        postRepository = mock(PostRepository.class);
        userRepository = mock(UserRepository.class);
        messagingTemplate = mock(SimpMessagingTemplate.class);
        negotiations = mock(NegotiationRepository.class);
        chatService = new com.secondlife.secondlife.service.impl.ChatServiceImpl(
                chatRoomRepository, chatMessageRepository, postRepository, userRepository, messagingTemplate,
                MapperTestSupport.mapper(ChatMapper.class), negotiations, new ObjectMapper());
    }

    @Test
    void getOrCreateRoom_returnsExistingRoomWhenFound() {
        UUID postId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();

        User seller = new User();
        seller.setId(sellerId);
        seller.setEmail("seller@example.com");

        User buyer = new User();
        buyer.setId(buyerId);
        buyer.setEmail("buyer@example.com");

        Post post = new Post();
        post.setId(postId);
        post.setTitle("Test Item");
        post.setUser(seller);

        ChatRoom existingRoom = new ChatRoom();
        existingRoom.setId(UUID.randomUUID());
        existingRoom.setPost(post);
        existingRoom.setBuyer(buyer);
        existingRoom.setSeller(seller);

        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        when(chatRoomRepository.findFirstByPostIdAndBuyerIdAndSellerIdOrderByCreatedAtAsc(postId, buyerId, sellerId))
                .thenReturn(Optional.of(existingRoom));

        ChatRoomDto result = chatService.getOrCreateRoom(postId, buyerId);

        assertNotNull(result);
        assertEquals(existingRoom.getId(), result.id());
        verify(chatRoomRepository, never()).save(any(ChatRoom.class));
    }

    @Test
    void getUserRooms_deduplicatesRoomsForSamePostAndBuyer() {
        UUID userId = UUID.randomUUID();
        UUID partnerId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();

        User me = new User();
        me.setId(userId);
        me.setEmail("me@example.com");

        User partner = new User();
        partner.setId(partnerId);
        partner.setEmail("partner@example.com");

        Post post = new Post();
        post.setId(postId);
        post.setTitle("Test Item");
        post.setUser(partner);

        ChatRoom room1 = new ChatRoom();
        room1.setId(UUID.randomUUID());
        room1.setPost(post);
        room1.setBuyer(me);
        room1.setSeller(partner);

        ChatRoom room2Duplicate = new ChatRoom();
        room2Duplicate.setId(UUID.randomUUID());
        room2Duplicate.setPost(post);
        room2Duplicate.setBuyer(me);
        room2Duplicate.setSeller(partner);

        when(chatRoomRepository.findUserChatRooms(userId)).thenReturn(List.of(room1, room2Duplicate));

        List<ChatRoomDto> rooms = chatService.getUserRooms(userId);

        assertEquals(1, rooms.size());
        assertEquals(room1.getId(), rooms.get(0).id());
    }
    @ParameterizedTest
    @ValueSource(strings = {"ACTIVE", "RESERVED", "SOLD", "PAYMENT_PENDING", "REJECTED"})
    void participantsReadListingDataInAllRoomResponses(String status) {
        ChatRoom room = room(status);
        UUID postId = room.getPost().getId(), buyerId = room.getBuyer().getId(), sellerId = room.getSeller().getId();
        when(postRepository.findById(postId)).thenReturn(Optional.of(room.getPost()));
        when(chatRoomRepository.findFirstByPostIdAndBuyerIdAndSellerIdOrderByCreatedAtAsc(postId, buyerId, sellerId))
                .thenReturn(Optional.of(room));
        when(chatRoomRepository.findUserChatRooms(buyerId)).thenReturn(List.of(room));
        when(chatRoomRepository.findUserChatRooms(sellerId)).thenReturn(List.of(room));

        for (ChatRoomDto dto : List.of(chatService.getRoom(postId, buyerId), chatService.getOrCreateRoom(postId, buyerId),
                chatService.getUserRooms(buyerId).getFirst(), chatService.getUserRooms(sellerId).getFirst())) {
            assertEquals(room.getId(), dto.id());
            assertEquals(postId, dto.postId());
            assertEquals("Product", dto.postTitle());
            assertEquals("https://example.test/product.jpg", dto.postImageUrl());
            assertEquals(new BigDecimal("150000"), dto.postPrice());
            assertEquals(status, dto.postStatus());
            assertEquals(buyerId, dto.buyerId());
            assertEquals(sellerId, dto.sellerId());
            assertEquals("buyer@example.test", dto.buyerName());
            assertEquals("seller@example.test", dto.sellerName());
            assertEquals("New Conversation", dto.lastMessage());
            assertEquals(room.getUpdatedAt(), dto.updatedAt());
            var json = new ObjectMapper().valueToTree(dto);
            for (String field : List.of("id", "postId", "postTitle", "postImageUrl", "buyerId", "buyerName",
                    "buyerAvatar", "sellerId", "sellerName", "sellerAvatar", "lastMessage", "updatedAt")) {
                assertTrue(json.has(field), field);
            }
        }
        verify(chatRoomRepository, never()).save(any());
        verifyNoInteractions(messagingTemplate);
    }

    @ParameterizedTest
    @ValueSource(strings = {"SOLD", "PAYMENT_PENDING", "DRAFT", "REJECTED", "PENDING"})
    void outsiderCannotCreateRoomToReadNonPublicListing(String status) {
        ChatRoom room = room(status);
        when(postRepository.findById(room.getPost().getId())).thenReturn(Optional.of(room.getPost()));
        assertNull(chatService.getRoom(room.getPost().getId(), UUID.randomUUID()));
        assertThrows(ForbiddenException.class,
                () -> chatService.getOrCreateRoom(room.getPost().getId(), UUID.randomUUID()));
        verify(chatRoomRepository, never()).save(any());
        verifyNoInteractions(userRepository, messagingTemplate);
    }

    @Test
    void outsiderCannotReadOrSendRoomMessages() {
        ChatRoom room = room("SOLD");
        when(chatRoomRepository.findById(room.getId())).thenReturn(Optional.of(room));
        UUID outsider = UUID.randomUUID();
        assertThrows(ForbiddenException.class, () -> chatService.getMessages(room.getId(), outsider));
        assertThrows(ForbiddenException.class,
                () -> chatService.sendMessage(room.getId(), outsider, new SendMessageRequest("Hello")));
        verifyNoInteractions(chatMessageRepository, userRepository, messagingTemplate);
    }

    @Test
    void missingOptionalListingFieldsRemainNull() {
        ChatRoom room = room("SOLD");
        room.getPost().setImageUrl(null);
        room.getPost().setPrice(null);
        when(chatRoomRepository.findUserChatRooms(room.getBuyer().getId())).thenReturn(List.of(room));
        var dto = chatService.getUserRooms(room.getBuyer().getId()).getFirst();
        assertNull(dto.postImageUrl());
        assertNull(dto.postPrice());
        assertEquals("SOLD", dto.postStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ACTIVE", "RESERVED"})
    void creatingPublicRoomReturnsListingMetadata(String status) {
        ChatRoom fixture = room(status);
        when(postRepository.findById(fixture.getPost().getId())).thenReturn(Optional.of(fixture.getPost()));
        when(userRepository.findById(fixture.getBuyer().getId())).thenReturn(Optional.of(fixture.getBuyer()));
        when(chatRoomRepository.save(any(ChatRoom.class))).thenAnswer(call -> {
            ChatRoom created = call.getArgument(0); created.setId(UUID.randomUUID()); return created;
        });
        var result = chatService.getOrCreateRoom(fixture.getPost().getId(), fixture.getBuyer().getId());
        assertEquals(new BigDecimal("150000"), result.postPrice());
        assertEquals(status, result.postStatus());
        assertEquals(fixture.getBuyer().getId(), result.buyerId());
        verify(chatRoomRepository).save(any(ChatRoom.class));
    }

    @Test
    void paidOfferUsesCurrentNegotiationStatusInHistoryAndInbox() {
        var room = room("SOLD");
        var negotiationId = UUID.randomUUID();
        var message = acceptedOffer(room, negotiationId);
        var current = mock(NegotiationRepository.ChatOfferState.class);
        when(current.getId()).thenReturn(negotiationId);
        when(current.getPostId()).thenReturn(room.getPost().getId());
        when(current.getBuyerId()).thenReturn(room.getBuyer().getId());
        when(current.getOfferedPrice()).thenReturn(new BigDecimal("1340000"));
        when(current.getStatus()).thenReturn(NegotiationStatus.COMPLETED);
        when(negotiations.findChatOfferStates(Set.of(negotiationId))).thenReturn(List.of(current));
        when(chatRoomRepository.findById(room.getId())).thenReturn(Optional.of(room));
        when(chatMessageRepository.findVisibleByChatRoomIdOrderBySentAtAsc(eq(room.getId()), any())).thenReturn(List.of(message));
        when(chatRoomRepository.findUserChatRooms(room.getSeller().getId())).thenReturn(List.of(room));
        when(chatMessageRepository.findLatestByRoomIds(List.of(room.getId()))).thenReturn(List.of(message));

        for (User participant : List.of(room.getBuyer(), room.getSeller())) {
            var result = chatService.getMessages(room.getId(), participant.getId()).getFirst();
            assertEquals(message.getId(), result.id());
            assertTrue(result.messageContent().contains("\"status\":\"COMPLETED\""));
            assertTrue(result.messageContent().contains("\"price\":1340000"));
        }
        assertTrue(chatService.getUserRooms(room.getSeller().getId()).getFirst().lastMessage()
                .contains("\"status\":\"COMPLETED\""));
        assertTrue(message.getMessageContent().contains("\"status\":\"ACCEPTED\""));
        verify(chatMessageRepository, never()).save(any());
    }

    @Test
    void negotiationFromAnotherBuyerIsNotUsedToRefreshOffer() {
        var room = room("ACTIVE");
        var negotiationId = UUID.randomUUID();
        var message = acceptedOffer(room, negotiationId);
        var other = mock(NegotiationRepository.ChatOfferState.class);
        when(other.getId()).thenReturn(negotiationId);
        when(other.getPostId()).thenReturn(room.getPost().getId());
        when(other.getBuyerId()).thenReturn(UUID.randomUUID());
        when(negotiations.findChatOfferStates(Set.of(negotiationId))).thenReturn(List.of(other));
        when(chatRoomRepository.findById(room.getId())).thenReturn(Optional.of(room));
        when(chatMessageRepository.findVisibleByChatRoomIdOrderBySentAtAsc(room.getId(), room.getBuyer().getId())).thenReturn(List.of(message));

        assertEquals(message.getMessageContent(),
                chatService.getMessages(room.getId(), room.getBuyer().getId()).getFirst().messageContent());
    }

    @Test
    void offerOverlayPreservesSenderRoleAndExpiredAtFromDb() {
        var room = room("ACTIVE");
        var negotiationId = UUID.randomUUID();
        var message = acceptedOffer(room, negotiationId);
        Instant expiredAt = Instant.parse("2026-12-04T10:00:00Z");

        var current = mock(NegotiationRepository.ChatOfferState.class);
        when(current.getId()).thenReturn(negotiationId);
        when(current.getPostId()).thenReturn(room.getPost().getId());
        when(current.getBuyerId()).thenReturn(room.getBuyer().getId());
        when(current.getOfferedPrice()).thenReturn(new BigDecimal("1200000"));
        when(current.getStatus()).thenReturn(NegotiationStatus.PENDING);
        when(current.getProposedByRole()).thenReturn("SELLER");
        when(current.getExpiredAt()).thenReturn(expiredAt);

        when(negotiations.findChatOfferStates(Set.of(negotiationId))).thenReturn(List.of(current));
        when(chatRoomRepository.findById(room.getId())).thenReturn(Optional.of(room));
        when(chatMessageRepository.findVisibleByChatRoomIdOrderBySentAtAsc(room.getId(), room.getBuyer().getId())).thenReturn(List.of(message));

        var result = chatService.getMessages(room.getId(), room.getBuyer().getId()).getFirst();
        assertTrue(result.messageContent().contains("\"status\":\"PENDING\""));
        assertTrue(result.messageContent().contains("\"price\":1200000"));
        assertTrue(result.messageContent().contains("\"senderRole\":\"seller\""));
        assertTrue(result.messageContent().contains("\"expiredAt\":\"2026-12-04T10:00:00Z\""));
    }

    private ChatMessage acceptedOffer(ChatRoom room, UUID negotiationId) {
        var message = new ChatMessage();
        message.setId(UUID.randomUUID());
        message.setChatRoom(room);
        message.setSender(room.getSeller());
        message.setMessageContent("""
                SYSTEM: {"type":"OFFER","status":"ACCEPTED","price":1340000,"negotiationId":"%s"}
                """.formatted(negotiationId));
        return message;
    }

    private ChatRoom room(String status) {
        var seller = new User(); seller.setId(UUID.randomUUID()); seller.setEmail("seller@example.test");
        var buyer = new User(); buyer.setId(UUID.randomUUID()); buyer.setEmail("buyer@example.test");
        var post = new Post(); post.setId(UUID.randomUUID()); post.setUser(seller); post.setStatus(status);
        post.setTitle("Product"); post.setPrice(new BigDecimal("150000")); post.setImageUrl("https://example.test/product.jpg");
        var room = new ChatRoom(); room.setId(UUID.randomUUID()); room.setPost(post); room.setBuyer(buyer); room.setSeller(seller);
        room.setUpdatedAt(Instant.parse("2026-11-04T01:00:00Z"));
        return room;
    }

}
