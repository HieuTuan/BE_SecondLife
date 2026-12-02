package com.secondlife.secondlife.service;

import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.exception.AiProviderException;
import com.secondlife.secondlife.integration.ai.AiChatGateway;
import com.secondlife.secondlife.integration.ai.ListingModeration;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ListingModerationTest {
    @Test void policyAndListingHaveSeparateRoles() {
        var post = new Post();
        post.setDescription("Vết trầy bên hông máy");
        var gateway = mock(AiChatGateway.class);
        when(gateway.complete(any(Prompt.class))).thenReturn("APPROVED");
        assertEquals("APPROVED", ListingModeration.review(gateway, post));
        var prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(gateway).complete(prompt.capture());
        var messages = prompt.getValue().getInstructions();
        assertFalse(assertInstanceOf(SystemMessage.class, messages.getFirst()).getText().contains(post.getDescription()));
        assertTrue(assertInstanceOf(UserMessage.class, messages.getLast()).getText().contains(post.getDescription()));
    }

    @Test void conflictingVerdictsAreInvalid() {
        var gateway = mock(AiChatGateway.class);
        when(gateway.complete(any(Prompt.class))).thenReturn("REJECTED:spam\nAPPROVED");
        assertThrows(AiProviderException.class, () -> ListingModeration.review(gateway, new Post()));
    }
}
