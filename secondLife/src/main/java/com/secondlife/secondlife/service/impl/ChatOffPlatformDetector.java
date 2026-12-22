package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.enums.ChatSafetyViolationCode;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure deterministic, zero-latency (<5ms) Vietnamese off-platform chat bypass detector.
 * Defeats tone-mark tampering ("sộ tái khoạn"), phonetic digit evasion ("khống tảm bá bổn chìn... bải xấu"),
 * line-start acrostic poems, diluted mixed digit+word streams ("0 giờ ngày HAI 9 tháng 10 NĂM 678"),
 * social links/slang, bank account solicitation, and multi-message splitting while shielding valid
 * marketplace prices, technical specs, and model numbers from false positives.
 */
@Component
class ChatOffPlatformDetector {

    private static final Pattern ZERO_WIDTH_PATTERN = Pattern.compile("[\\u200B-\\u200F\\u2060\\uFEFF\\u00AD]");
    private static final Pattern MODEL_CODE_PATTERN = Pattern.compile("(?<![a-z0-9])[a-z]{2,6}[-_]?\\d{2,6}[a-z0-9-]{0,6}(?![a-z0-9])");
    private static final Pattern FORMATTED_PRICE_CURRENCY_PATTERN = Pattern.compile("(?<![0-9])\\d{1,3}(?:[.,]\\d{3}){1,2}\\s*(?:d|vnd|dong|vn)(?![a-z0-9])");
    private static final Pattern COMPACT_PRICE_PATTERN = Pattern.compile("(?<![0-9])\\d+(?:[.,]\\d+)?\\s*(?:trieu|tr|nghin|ngan|cu|k)(?:\\s*\\d{1,3})?(?![a-z0-9])");
    private static final Pattern FORMATTED_MILLION_PRICE_PATTERN = Pattern.compile("(?<![0-9.])\\d{1,3}[.,]\\d{3}[.,]\\d{3}(?![0-9.])");
    private static final Pattern SPEC_METRIC_PATTERN = Pattern.compile("(?<![0-9])\\d+(?:[.,]\\d+)?\\s*(?:kg|ki|ky|lit|l|ml|hp|ngua|btu|inch|in|w|kw|v|hz|cm|mm|m|gb|tb|mah)(?![a-z0-9])");
    private static final Pattern DIMENSION_PATTERN = Pattern.compile("(?<![0-9])\\d+x\\d+(?:x\\d+)?(?:\\s*(?:cm|mm|m))?(?![a-z0-9])");
    private static final Pattern YEAR_PATTERN = Pattern.compile("\\b(?:nam|doi|mua nam|sx)\\s*(?:199\\d|20[0-2]\\d)\\b");

    private static final Pattern URL_PATTERN = Pattern.compile("(?i)(?:https?://|www\\.)\\S+");
    private static final Pattern BARE_DOMAIN_PATTERN = Pattern.compile(
            "(?i)(?<![a-z0-9@])(?:[a-z0-9-]+\\.)+(?:com|vn|net|org|me|ly|gg|link|io|co|xyz|shop|store|site)(?:/\\S*)?(?![a-z0-9])");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("(?i)[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}");
    private static final Pattern AT_HANDLE_PATTERN = Pattern.compile("(?i)(?<!\\S)@[a-z0-9._]{3,30}\\b");
    private static final Pattern SPACED_OBFUSCATED_SOCIAL_PATTERN = Pattern.compile(
            "(?<![a-z0-9])(?:z[\\s._-]*a[\\s._-]*l[\\s._-]*o|f[\\s._-]*a[\\s._-]*c[\\s._-]*e[\\s._-]*b[\\s._-]*o[\\s._-]*o[\\s._-]*k|f[\\s._-]*b|z[\\s._-]*l)(?![a-z0-9])");

    private static final Pattern PUNCTUATED_DIGIT_RUN_PATTERN = Pattern.compile("(?<![0-9])(?:\\+?84|0)[0-9oOlI\\s._/()-]{7,18}[0-9oOlI](?![0-9])");
    private static final Pattern LONG_PURE_DIGIT_RUN_PATTERN = Pattern.compile("(?<![0-9])\\d[\\d\\s._-]{7,18}\\d(?![0-9])");

    private static final List<String> SOCIAL_PHRASES = List.of(
            "zalo", "da lo", "dep lao", "za lo", "facebook", "pho bo", "ep be",
            "messenger", "telegram", "whatsapp", "viber", "instagram", "wechat", "line id", "tiktok"
    );

    private static final Set<String> SHORT_SOCIAL_TOKENS = Set.of("zl", "fb", "tele", "ig", "insta", "mess");

    private static final List<String> OFF_PLATFORM_PHRASES = List.of(
            "giao dich ngoai", "mua ngoai", "ban ngoai", "ship ngoai", "dat ngoai",
            "coc ngoai", "chuyen coc", "dat coc truc tiep", "chuyen khoan truoc",
            "khong qua san", "bo qua san", "tranh phi", "ne phi", "do ton phi",
            "khoi dat tren web", "khoi dat tren app", "ra ngoai chot", "thanh toan ngoai",
            "tra tien mat ngoai", "gap truc tiep tra tien", "nhan rieng qua", "chot ngoai"
    );

    private static final List<String> BANK_SOLICITATION_PHRASES = List.of(
            "so tai khoan", "so tk", "stk", "tai khoan ngan hang",
            "chuyen khoan truc tiep", "ck ngoai", "ck truc tiep",
            "quet qr", "gui qr", "ma qr", "cho stk", "gui stk", "nhan stk", "xin stk"
    );

    private static final Set<String> BANK_OR_WALLET_TOKENS = Set.of(
            "mb", "mbbank", "vcb", "vietcombank", "tcb", "techcombank", "acb", "bidv",
            "vpb", "vpbank", "tpb", "tpbank", "vib", "sacombank", "agribank", "ocb",
            "msb", "shb", "hdbank", "seabank", "eximbank", "scb", "momo", "zalopay",
            "viettelpay", "vnpay", "timo"
    );

    private static final Set<String> CONTACT_OR_TRANSFER_HINT_TOKENS = Set.of(
            "sdt", "dt", "alo", "goi", "call", "so", "tk", "ck", "chuyen", "gui",
            "nhan", "bank", "ngan", "hang", "vi", "lien", "he", "lh", "kb", "ket", "ban",
            "add", "tim", "ib", "inbox", "nick", "link", "ten", "qua"
    );

    private static final Map<String, String> CORE_PHONETIC_DIGITS = buildCorePhoneticDigits();
    private static final Set<String> CONTEXTUAL_ZERO_WORDS = Set.of("o", "ko", "linh");

    private static Map<String, String> buildCorePhoneticDigits() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("khong", "0"); map.put("khongg", "0"); map.put("zero", "0");
        map.put("mot", "1"); map.put("mott", "1"); map.put("moc", "1"); map.put("nhat", "1"); map.put("one", "1");
        map.put("hai", "2"); map.put("haii", "2"); map.put("nhi", "2"); map.put("two", "2");
        map.put("ba", "3"); map.put("baa", "3"); map.put("three", "3");
        map.put("bon", "4"); map.put("bonn", "4"); map.put("tu", "4"); map.put("four", "4");
        map.put("nam", "5"); map.put("namm", "5"); map.put("lam", "5"); map.put("nham", "5"); map.put("ngu", "5"); map.put("five", "5");
        map.put("sau", "6"); map.put("sauu", "6"); map.put("xau", "6"); map.put("xauu", "6"); map.put("luc", "6"); map.put("six", "6");
        map.put("bay", "7"); map.put("bayy", "7"); map.put("bai", "7"); map.put("baii", "7"); map.put("that", "7"); map.put("seven", "7");
        map.put("tam", "8"); map.put("tamm", "8"); map.put("bat", "8"); map.put("eight", "8");
        map.put("chin", "9"); map.put("chinn", "9"); map.put("cuu", "9"); map.put("nine", "9");
        map.put("muoi", "10");
        return Map.copyOf(map);
    }

    Optional<DetectionMatch> scanSingleMessage(String rawMessage) {
        if (rawMessage == null || rawMessage.isBlank()) {
            return Optional.empty();
        }
        String preCleaned = preCleanRaw(rawMessage);
        String normalized = normalizeVietnamese(preCleaned);
        String masked = maskLegitimateNumbers(normalized);

        // 1. Social links, domains, emails, handles, and obfuscated social app names
        Optional<DetectionMatch> social = detectSocialOrLink(preCleaned, normalized);
        if (social.isPresent()) {
            return social;
        }

        // 2. Explicit off-platform transaction solicitation
        Optional<DetectionMatch> offPlatform = detectOffPlatformIntent(normalized);
        if (offPlatform.isPresent()) {
            return offPlatform;
        }

        // 3. Explicit bank account solicitation (catches "sộ tái khoạn", "stk", "ck ngoài", QR...)
        Optional<DetectionMatch> bankSolicitation = detectBankSolicitation(normalized);
        if (bankSolicitation.isPresent()) {
            return bankSolicitation;
        }

        // 4. Direct / punctuated / homoglyph phone numbers & long bank account digit runs
        Optional<DetectionMatch> directDigits = detectDirectOrPunctuatedDigits(masked, normalized);
        if (directDigits.isPresent()) {
            return directDigits;
        }

        // 5. Multi-line acrostic poem detector (e.g., Shopee 10-line first-word digit bypass)
        Optional<DetectionMatch> acrostic = detectLineStartAcrostic(preCleaned, normalized);
        if (acrostic.isPresent()) {
            return acrostic;
        }

        // 6. Diluted mixed digit + Vietnamese phonetic word stream
        //    (e.g., "0 giờ ngày HAI 9 tháng 10 NĂM 678", "khống tảm bá bổn chìn khổng khống hải bải xấu")
        return detectDilutedDigitStream(masked, normalized);
    }

    Optional<DetectionMatch> scanWithRecentHistory(String currentMessage, List<String> recentMessagesOldestFirst) {
        if (currentMessage == null || currentMessage.isBlank()
                || recentMessagesOldestFirst == null || recentMessagesOldestFirst.isEmpty()) {
            return Optional.empty();
        }
        String currentNorm = normalizeVietnamese(preCleanRaw(currentMessage));
        if (!hasSplitSignal(currentNorm)) {
            return Optional.empty();
        }

        StringBuilder combinedRaw = new StringBuilder();
        for (String recent : recentMessagesOldestFirst) {
            if (recent != null && !recent.isBlank()) {
                if (!combinedRaw.isEmpty()) combinedRaw.append(' ');
                combinedRaw.append(recent.trim());
            }
        }
        if (combinedRaw.isEmpty()) {
            return Optional.empty();
        }
        combinedRaw.append(' ').append(currentMessage.trim());

        String preCleaned = preCleanRaw(combinedRaw.toString());
        String normalized = normalizeVietnamese(preCleaned);
        String masked = maskLegitimateNumbers(normalized);

        Optional<DetectionMatch> direct = detectDirectOrPunctuatedDigits(masked, normalized);
        if (direct.isPresent()) {
            return Optional.of(new DetectionMatch(
                    ChatSafetyViolationCode.SPLIT_MESSAGE_BYPASS,
                    "Ghép nhiều tin nhắn liên tiếp: " + direct.get().ruleLabel(),
                    normalized,
                    direct.get().detectedPattern()
            ));
        }

        Optional<DetectionMatch> diluted = detectDilutedDigitStream(masked, normalized);
        if (diluted.isPresent()) {
            return Optional.of(new DetectionMatch(
                    ChatSafetyViolationCode.SPLIT_MESSAGE_BYPASS,
                    "Ghép nhiều tin nhắn liên tiếp: " + diluted.get().ruleLabel(),
                    normalized,
                    diluted.get().detectedPattern()
            ));
        }
        return Optional.empty();
    }

    private Optional<DetectionMatch> detectSocialOrLink(String preCleaned, String normalized) {
        Matcher urlMatcher = URL_PATTERN.matcher(preCleaned);
        if (urlMatcher.find()) {
            return Optional.of(new DetectionMatch(
                    ChatSafetyViolationCode.SOCIAL_LINK_OR_HANDLE_DETECTED,
                    "Chứa đường dẫn URL ngoài nền tảng",
                    normalized,
                    truncate(urlMatcher.group(), 120)
            ));
        }
        Matcher emailMatcher = EMAIL_PATTERN.matcher(preCleaned);
        if (emailMatcher.find()) {
            return Optional.of(new DetectionMatch(
                    ChatSafetyViolationCode.SOCIAL_LINK_OR_HANDLE_DETECTED,
                    "Chứa địa chỉ email liên lạc cá nhân",
                    normalized,
                    truncate(emailMatcher.group(), 120)
            ));
        }
        Matcher domainMatcher = BARE_DOMAIN_PATTERN.matcher(preCleaned);
        if (domainMatcher.find()) {
            return Optional.of(new DetectionMatch(
                    ChatSafetyViolationCode.SOCIAL_LINK_OR_HANDLE_DETECTED,
                    "Chứa tên miền / liên kết ngoài nền tảng",
                    normalized,
                    truncate(domainMatcher.group(), 120)
            ));
        }
        Matcher handleMatcher = AT_HANDLE_PATTERN.matcher(preCleaned);
        if (handleMatcher.find()) {
            return Optional.of(new DetectionMatch(
                    ChatSafetyViolationCode.SOCIAL_LINK_OR_HANDLE_DETECTED,
                    "Chứa tài khoản định danh (@handle) ngoài nền tảng",
                    normalized,
                    truncate(handleMatcher.group(), 120)
            ));
        }

        for (String phrase : SOCIAL_PHRASES) {
            if (containsWholePhrase(normalized, phrase)) {
                return Optional.of(new DetectionMatch(
                        ChatSafetyViolationCode.SOCIAL_LINK_OR_HANDLE_DETECTED,
                        "Nhắc tới mạng xã hội / ứng dụng chat ngoài (" + phrase + ")",
                        normalized,
                        phrase
                ));
            }
        }

        // Catch letter-spaced obfuscation like "z.a.l.o", "z a l o", "f.b"
        Matcher spacedSocial = SPACED_OBFUSCATED_SOCIAL_PATTERN.matcher(normalized);
        if (spacedSocial.find()) {
            String rawHit = spacedSocial.group().trim();
            String compact = rawHit.replaceAll("[\\s._-]+", "");
            if ("zalo".equals(compact) || "facebook".equals(compact)
                    || ("zl".equals(compact) || "fb".equals(compact))) {
                return Optional.of(new DetectionMatch(
                        ChatSafetyViolationCode.SOCIAL_LINK_OR_HANDLE_DETECTED,
                        "Viết tách/ngụy trang tên ứng dụng ngoài (" + compact + ")",
                        normalized,
                        rawHit
                ));
            }
        }

        List<String> tokens = tokenizeWords(normalized);
        boolean hasContactHint = tokens.stream().anyMatch(CONTACT_OR_TRANSFER_HINT_TOKENS::contains);
        for (String token : tokens) {
            if (SHORT_SOCIAL_TOKENS.contains(token)) {
                if ("zl".equals(token) || "fb".equals(token) || "tele".equals(token) || hasContactHint) {
                    return Optional.of(new DetectionMatch(
                            ChatSafetyViolationCode.SOCIAL_LINK_OR_HANDLE_DETECTED,
                            "Nhắc tới kênh liên lạc ngoài (" + token + ")",
                            normalized,
                            token
                    ));
                }
            }
        }
        return Optional.empty();
    }

    private Optional<DetectionMatch> detectOffPlatformIntent(String normalized) {
        for (String phrase : OFF_PLATFORM_PHRASES) {
            if (containsWholePhrase(normalized, phrase)) {
                return Optional.of(new DetectionMatch(
                        ChatSafetyViolationCode.OFF_PLATFORM_TRANSACTION_INTENT,
                        "Lôi kéo giao dịch ngoài nền tảng (" + phrase + ")",
                        normalized,
                        phrase
                ));
            }
        }
        return Optional.empty();
    }

    private Optional<DetectionMatch> detectBankSolicitation(String normalized) {
        for (String phrase : BANK_SOLICITATION_PHRASES) {
            if (containsWholePhrase(normalized, phrase)) {
                return Optional.of(new DetectionMatch(
                        ChatSafetyViolationCode.BANK_ACCOUNT_DETECTED,
                        "Yêu cầu hoặc chia sẻ số tài khoản / thanh toán ngoài (" + phrase + ")",
                        normalized,
                        phrase
                ));
            }
        }
        return Optional.empty();
    }

    private Optional<DetectionMatch> detectDirectOrPunctuatedDigits(String masked, String normalized) {
        Matcher phoneMatcher = PUNCTUATED_DIGIT_RUN_PATTERN.matcher(masked);
        while (phoneMatcher.find()) {
            String candidate = phoneMatcher.group();
            String digits = normalizeHomoglyphDigits(candidate);
            if (isVietnamesePhoneDigits(digits)) {
                return Optional.of(new DetectionMatch(
                        ChatSafetyViolationCode.PHONE_NUMBER_DETECTED,
                        "Số điện thoại trực tiếp hoặc chèn ký tự phân cách",
                        normalized,
                        digits
                ));
            }
        }

        boolean hasBankToken = hasBankOrWalletToken(normalized);
        Matcher longDigitMatcher = LONG_PURE_DIGIT_RUN_PATTERN.matcher(masked);
        while (longDigitMatcher.find()) {
            String digits = longDigitMatcher.group().replaceAll("\\D", "");
            if (isVietnamesePhoneDigits(digits)) {
                return Optional.of(new DetectionMatch(
                        ChatSafetyViolationCode.PHONE_NUMBER_DETECTED,
                        "Số điện thoại Việt Nam",
                        normalized,
                        digits
                ));
            }
            if (digits.length() >= 9 && digits.length() <= 18) {
                return Optional.of(new DetectionMatch(
                        ChatSafetyViolationCode.BANK_ACCOUNT_DETECTED,
                        "Chuỗi số dài bất thường dạng số tài khoản ngân hàng",
                        normalized,
                        digits
                ));
            }
            if (hasBankToken && digits.length() >= 6) {
                return Optional.of(new DetectionMatch(
                        ChatSafetyViolationCode.BANK_ACCOUNT_DETECTED,
                        "Chuỗi số đi kèm tên ngân hàng / ví điện tử",
                        normalized,
                        digits
                ));
            }
        }
        return Optional.empty();
    }

    private Optional<DetectionMatch> detectLineStartAcrostic(String preCleaned, String normalized) {
        String[] lines = preCleaned.split("\\R+");
        if (lines.length < 8) {
            return Optional.empty();
        }
        StringBuilder digits = new StringBuilder();
        int matchedLines = 0;
        for (String line : lines) {
            String normLine = normalizeVietnamese(line);
            if (normLine.isBlank()) continue;
            List<String> lineTokens = tokenizeWords(normLine);
            if (lineTokens.isEmpty()) continue;
            String first = lineTokens.get(0);
            String mapped = mapTokenToDigits(first, false);
            if (mapped != null) {
                digits.append(mapped);
                matchedLines++;
            }
        }
        if (matchedLines >= 8 && digits.length() >= 9) {
            String seq = digits.toString();
            ChatSafetyViolationCode code = isVietnamesePhoneDigits(seq)
                    ? ChatSafetyViolationCode.PHONE_NUMBER_DETECTED
                    : ChatSafetyViolationCode.BANK_ACCOUNT_DETECTED;
            return Optional.of(new DetectionMatch(
                    code,
                    "Giấu dãy số bằng chữ đầu mỗi dòng (Acrostic)",
                    normalized,
                    seq
            ));
        }
        return Optional.empty();
    }

    private Optional<DetectionMatch> detectDilutedDigitStream(String masked, String normalized) {
        List<String> tokens = tokenizeWords(masked);
        if (tokens.isEmpty()) {
            return Optional.empty();
        }

        boolean hasBankToken = hasBankOrWalletToken(normalized);
        boolean hasContactHint = tokens.stream().anyMatch(CONTACT_OR_TRANSFER_HINT_TOKENS::contains);

        List<DigitToken> extracted = new ArrayList<>();
        for (int i = 0; i < tokens.size(); i++) {
            String token = tokens.get(i);
            if (token.startsWith("mask")) {
                continue;
            }
            String digits = mapTokenToDigits(token, false);
            if (digits != null) {
                // Avoid counting standalone 4-digit years like "2024" as part of phone stream
                if (token.matches("(?:199\\d|20[0-2]\\d)")) {
                    continue;
                }
                extracted.add(new DigitToken(i, token, digits, !token.matches("\\d+")));
            } else if (CONTEXTUAL_ZERO_WORDS.contains(token)) {
                // Only map "o", "ko", "linh" -> "0" if adjacent within 2 tokens of another digit/number-word
                boolean nearDigit = isNearDigitToken(tokens, i);
                if (nearDigit) {
                    extracted.add(new DigitToken(i, token, "0", true));
                }
            }
        }

        if (extracted.isEmpty()) {
            return Optional.empty();
        }

        // Group extracted digit tokens into clusters allowing up to 4 filler words between consecutive digit tokens
        List<List<DigitToken>> clusters = new ArrayList<>();
        List<DigitToken> currentCluster = new ArrayList<>();
        for (DigitToken dt : extracted) {
            if (currentCluster.isEmpty()) {
                currentCluster.add(dt);
            } else {
                DigitToken prev = currentCluster.get(currentCluster.size() - 1);
                if (dt.index() - prev.index() <= 5) {
                    currentCluster.add(dt);
                } else {
                    clusters.add(currentCluster);
                    currentCluster = new ArrayList<>();
                    currentCluster.add(dt);
                }
            }
        }
        if (!currentCluster.isEmpty()) {
            clusters.add(currentCluster);
        }

        for (List<DigitToken> cluster : clusters) {
            StringBuilder seqBuilder = new StringBuilder();
            int wordDigitCount = 0;
            for (DigitToken dt : cluster) {
                seqBuilder.append(dt.digits());
                if (dt.fromWord()) wordDigitCount++;
            }
            String seq = seqBuilder.toString();

            // Check any sliding 9..11-digit substring for Vietnamese phone prefix
            Optional<String> vnPhoneSub = findVietnamesePhoneSubstring(seq);
            if (vnPhoneSub.isPresent() && (cluster.size() >= 2 || wordDigitCount >= 2 || hasContactHint)) {
                return Optional.of(new DetectionMatch(
                        ChatSafetyViolationCode.PHONE_NUMBER_DETECTED,
                        "Chuỗi số ngụy trang bằng chữ bỏ dấu / trộn chữ-số loãng",
                        normalized,
                        vnPhoneSub.get()
                ));
            }

            // Long phonetic / mixed digit cluster (e.g., 9-16 digits bank account written in words)
            if (seq.length() >= 9 && (cluster.size() >= 5 || wordDigitCount >= 4)) {
                ChatSafetyViolationCode code = hasBankToken
                        ? ChatSafetyViolationCode.BANK_ACCOUNT_DETECTED
                        : (seq.startsWith("0") ? ChatSafetyViolationCode.PHONE_NUMBER_DETECTED : ChatSafetyViolationCode.BANK_ACCOUNT_DETECTED);
                return Optional.of(new DetectionMatch(
                        code,
                        "Chuỗi số dài ngụy trang bằng chữ/đồng âm (" + seq.length() + " chữ số)",
                        normalized,
                        seq
                ));
            }

            // Bank/wallet token + >= 6 digits (e.g., "mb khong tam ba bon nam sau")
            if (hasBankToken && seq.length() >= 6 && cluster.size() >= 2) {
                return Optional.of(new DetectionMatch(
                        ChatSafetyViolationCode.BANK_ACCOUNT_DETECTED,
                        "Tên ngân hàng / ví điện tử kèm chuỗi số ngụy trang",
                        normalized,
                        seq
                ));
            }
        }

        return Optional.empty();
    }

    private boolean hasSplitSignal(String normalized) {
        if (hasBankOrWalletToken(normalized)) {
            return true;
        }
        List<String> tokens = tokenizeWords(normalized);
        for (String tok : tokens) {
            if (tok.matches("\\d+") || CORE_PHONETIC_DIGITS.containsKey(tok)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasBankOrWalletToken(String normalized) {
        for (String tok : tokenizeWords(normalized)) {
            if (BANK_OR_WALLET_TOKENS.contains(tok)) {
                return true;
            }
        }
        return false;
    }

    private boolean isNearDigitToken(List<String> tokens, int idx) {
        int start = Math.max(0, idx - 2);
        int end = Math.min(tokens.size() - 1, idx + 2);
        for (int j = start; j <= end; j++) {
            if (j == idx) continue;
            if (mapTokenToDigits(tokens.get(j), false) != null) {
                return true;
            }
        }
        return false;
    }

    private static String mapTokenToDigits(String token, boolean includeContextualZero) {
        if (token == null || token.isBlank()) {
            return null;
        }
        if (token.matches("\\d+")) {
            return token;
        }
        String mapped = CORE_PHONETIC_DIGITS.get(token);
        if (mapped != null) {
            return mapped;
        }
        if (includeContextualZero && CONTEXTUAL_ZERO_WORDS.contains(token)) {
            return "0";
        }
        return null;
    }

    private static Optional<String> findVietnamesePhoneSubstring(String seq) {
        if (seq == null || seq.length() < 9) {
            return Optional.empty();
        }
        if (isVietnamesePhoneDigits(seq)) {
            return Optional.of(seq);
        }
        for (int len = Math.min(11, seq.length()); len >= 9; len--) {
            for (int start = 0; start <= seq.length() - len; start++) {
                String sub = seq.substring(start, start + len);
                if (isVietnamesePhoneDigits(sub)) {
                    return Optional.of(sub);
                }
            }
        }
        return Optional.empty();
    }

    static boolean isVietnamesePhoneDigits(String digits) {
        if (digits == null) return false;
        if (digits.length() == 10 && digits.matches("^0[235789]\\d{8}$")) {
            return true;
        }
        if (digits.length() == 9 && digits.matches("^0[235789]\\d{7}$")) {
            // Covers 9-digit diluted VN phone patterns like "0 giờ ngày HAI 9 tháng 10 NĂM 678" -> 029105678
            return true;
        }
        if (digits.length() == 11 && (digits.matches("^02\\d{9}$") || digits.matches("^84[35789]\\d{8}$"))) {
            return true;
        }
        return false;
    }

    private static String normalizeHomoglyphDigits(String candidate) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < candidate.length(); i++) {
            char ch = candidate.charAt(i);
            if (Character.isDigit(ch)) {
                sb.append(ch);
            } else if (ch == 'o' || ch == 'O') {
                sb.append('0');
            } else if (ch == 'l' || ch == 'I') {
                sb.append('1');
            }
        }
        return sb.toString();
    }

    static String preCleanRaw(String raw) {
        String cleaned = ZERO_WIDTH_PATTERN.matcher(raw).replaceAll("");
        StringBuilder sb = new StringBuilder(cleaned.length());
        for (int i = 0; i < cleaned.length(); i++) {
            char ch = cleaned.charAt(i);
            if (ch >= '\uFF10' && ch <= '\uFF19') {
                sb.append((char) ('0' + (ch - '\uFF10')));
            } else if (ch == '\u24EA') {
                sb.append('0');
            } else if (ch >= '\u2460' && ch <= '\u2468') {
                sb.append((char) ('1' + (ch - '\u2460')));
            } else if (ch == '₫') {
                sb.append(" vnd ");
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    static String normalizeVietnamese(String input) {
        if (input == null || input.isBlank()) {
            return "";
        }
        String nfd = Normalizer.normalize(input, Normalizer.Form.NFD);
        String stripped = nfd.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT);
        return stripped.replaceAll("\\s+", " ").trim();
    }

    static String maskLegitimateNumbers(String normalized) {
        String s = MODEL_CODE_PATTERN.matcher(normalized).replaceAll(" maskmodel ");
        s = FORMATTED_PRICE_CURRENCY_PATTERN.matcher(s).replaceAll(" maskprice ");
        s = COMPACT_PRICE_PATTERN.matcher(s).replaceAll(" maskprice ");
        s = FORMATTED_MILLION_PRICE_PATTERN.matcher(s).replaceAll(" maskprice ");
        s = DIMENSION_PATTERN.matcher(s).replaceAll(" maskdim ");
        s = SPEC_METRIC_PATTERN.matcher(s).replaceAll(" maskspec ");
        s = YEAR_PATTERN.matcher(s).replaceAll(" maskyear ");
        return s.replaceAll("\\s+", " ").trim();
    }

    private static List<String> tokenizeWords(String normalized) {
        String[] raw = normalized.replaceAll("[^a-z0-9]+", " ").trim().split("\\s+");
        List<String> tokens = new ArrayList<>();
        for (String r : raw) {
            if (!r.isBlank()) {
                tokens.add(r);
            }
        }
        return tokens;
    }

    private static boolean containsWholePhrase(String normalized, String phrase) {
        String paddedText = " " + normalized.replaceAll("[^a-z0-9]+", " ").trim() + " ";
        String paddedPhrase = " " + phrase + " ";
        return paddedText.contains(paddedPhrase);
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) return "";
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }

    record DetectionMatch(
            ChatSafetyViolationCode violationCode,
            String ruleLabel,
            String normalizedExcerpt,
            String detectedPattern
    ) {
    }

    private record DigitToken(int index, String rawToken, String digits, boolean fromWord) {
    }
}
