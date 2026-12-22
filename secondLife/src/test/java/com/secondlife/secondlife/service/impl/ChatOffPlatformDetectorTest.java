package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.enums.ChatSafetyViolationCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatOffPlatformDetectorTest {

    private final ChatOffPlatformDetector detector = new ChatOffPlatformDetector();

    @ParameterizedTest
    @DisplayName("Blocks direct, punctuated, international, and homoglyph Vietnamese phone numbers")
    @ValueSource(strings = {
            "Gọi mình số 0987654321 nhé",
            "098.765.4321 alo nha",
            "098-765-4321",
            "+84 912 345 678",
            "0 9 8 7 6 5 4 3 2 1",
            "0987o12345",
            "09l2345678",
            "0987 rồi 654 rồi 321",
            "０９８７６５４３２１"
    })
    void blocksDirectAndObfuscatedPhoneNumbers(String msg) {
        var result = detector.scanSingleMessage(msg);
        assertTrue(result.isPresent(), "Expected block for: " + msg);
        assertEquals(ChatSafetyViolationCode.PHONE_NUMBER_DETECTED, result.get().violationCode());
    }

    @Test
    @DisplayName("Blocks Shopee bypass #1: Vietnamese tone-mark tampering for bank account ('sộ tái khoạn')")
    void blocksToneMarkTamperedBankSolicitation() {
        var result = detector.scanSingleMessage("Vâng bạn nhắn mình sộ tái khoạn nhé");
        assertTrue(result.isPresent());
        assertEquals(ChatSafetyViolationCode.BANK_ACCOUNT_DETECTED, result.get().violationCode());
        assertEquals("so tai khoan", result.get().detectedPattern());
    }

    @Test
    @DisplayName("Blocks Shopee bypass #2: tone-mark + phonetic evasion ('khống tảm bá bổn chìn khổng khống hải bải xấu')")
    void blocksShopeePhoneticToneTamperedDigits() {
        var result = detector.scanSingleMessage("khống tảm bá bổn chìn khổng khống hải bải xấu");
        assertTrue(result.isPresent());
        assertEquals(ChatSafetyViolationCode.PHONE_NUMBER_DETECTED, result.get().violationCode());
        assertEquals("0834900276", result.get().detectedPattern());
    }

    @Test
    @DisplayName("Blocks Shopee bypass #3: 10-line acrostic poem hiding digits at start of each line")
    void blocksLineStartAcrosticPoem() {
        String poem = """
                không vui vẻ
                tám chuyện hay
                ba người cười
                bốn cốc nước
                chín giờ về
                không trang điểm
                không váy áo
                hai chiếc bánh
                bảy sắc màu
                sáu chú chim
                """;
        var result = detector.scanSingleMessage(poem);
        assertTrue(result.isPresent());
        assertEquals(ChatSafetyViolationCode.PHONE_NUMBER_DETECTED, result.get().violationCode());
        assertEquals("0834900276", result.get().detectedPattern());
    }

    @Test
    @DisplayName("Blocks user example: diluted mixed digits + Vietnamese words ('0 giờ ngày HAI 9 tháng 10 NĂM 678')")
    void blocksDilutedMixedDigitAndWordStream() {
        var result = detector.scanSingleMessage("0 giờ ngày HAI 9 tháng 10 NĂM 678");
        assertTrue(result.isPresent());
        assertEquals(ChatSafetyViolationCode.PHONE_NUMBER_DETECTED, result.get().violationCode());
        assertEquals("029105678", result.get().detectedPattern());
    }

    @ParameterizedTest
    @DisplayName("Blocks social links, emails, handles, and Vietnamese social media slang")
    @ValueSource(strings = {
            "Kết bạn zalo mình nhé",
            "Nhắn qua z.a.l.o cho tiện",
            "Tìm tên shop trên phở bò nha",
            "Dép lào mình là abc",
            "Liên hệ fb.com/myshop",
            "Link sản phẩm https://zalo.me/g/abc123",
            "Gửi mail về buyer123@gmail.com",
            "Nhắn @shopdocuhcm nhé",
            "Qua tele trao đổi đi"
    })
    void blocksSocialLinksAndSlang(String msg) {
        var result = detector.scanSingleMessage(msg);
        assertTrue(result.isPresent(), "Expected block for: " + msg);
        assertEquals(ChatSafetyViolationCode.SOCIAL_LINK_OR_HANDLE_DETECTED, result.get().violationCode());
    }

    @ParameterizedTest
    @DisplayName("Blocks off-platform transaction and bank transfer solicitation")
    @ValueSource(strings = {
            "Mình bán ngoài khỏi qua sàn cho đỡ tốn phí nhé",
            "Bạn cọc ngoài 500k trước đi rồi mình ship ngoài",
            "Cho mình xin stk mb bank",
            "Chuyển khoản trực tiếp qua vcb 190365588991",
            "Gửi mã QR đi mình quét luôn"
    })
    void blocksOffPlatformAndBankTransfers(String msg) {
        var result = detector.scanSingleMessage(msg);
        assertTrue(result.isPresent(), "Expected block for: " + msg);
        assertTrue(result.get().violationCode() == ChatSafetyViolationCode.OFF_PLATFORM_TRANSACTION_INTENT
                || result.get().violationCode() == ChatSafetyViolationCode.BANK_ACCOUNT_DETECTED);
    }

    @Test
    @DisplayName("Blocks split-message bypass across consecutive messages (digits and phonetic words)")
    void blocksSplitMessagesAcrossRecentHistory() {
        var digitSplit = detector.scanWithRecentHistory("321", List.of("0987", "654"));
        assertTrue(digitSplit.isPresent());
        assertEquals(ChatSafetyViolationCode.SPLIT_MESSAGE_BYPASS, digitSplit.get().violationCode());
        assertEquals("0987654321", digitSplit.get().detectedPattern());

        var phoneticSplit = detector.scanWithRecentHistory(
                "khổng khống hải bải xấu",
                List.of("khống tảm bá bổn chìn"));
        assertTrue(phoneticSplit.isPresent());
        assertEquals(ChatSafetyViolationCode.SPLIT_MESSAGE_BYPASS, phoneticSplit.get().violationCode());
        assertEquals("0834900276", phoneticSplit.get().detectedPattern());
    }

    @ParameterizedTest
    @DisplayName("Allows legitimate marketplace negotiation messages without false positives")
    @ValueSource(strings = {
            "Shop ơi máy giặt LG FX1411N5W 11kg mua năm 2024 còn không ạ?",
            "Anh fix giúp em 4.500.000đ hoặc 4 triệu 5 nhé, em ở quận 9",
            "2 giờ chiều nay giao giúp em, giảm thêm 500k được không?",
            "Nồi cơm điện Cuckoo 1.8L đời 2023 dùng 2 năm rồi có trầy xước gì không?",
            "Kệ tivi gỗ 180x50x50cm giá 1.250.000₫ bao kiểm định không shop?",
            "Máy lạnh Daikin 9000 BTU 1HP inverter chạy êm không bạn?",
            "Em đặt luôn trên SecondLife qua Escrow nha shop, cảm ơn anh nhiều"
    })
    void allowsLegitimateMarketplaceMessages(String msg) {
        var result = detector.scanSingleMessage(msg);
        assertTrue(result.isEmpty(), "Unexpected false positive on: " + msg + " -> " + result);
    }
}
