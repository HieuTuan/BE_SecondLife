-- V136: Publish Terms of Service & Operating Policy v2.0.0 (effective 2026-12-22)
-- Updates legal terms to reflect Dec 12–22 platform changes:
--   * Lazy Locking & competing payment refund to wallet
--   * 4-layer Buyer Anti-Spam & Buyer Trust Score
--   * 3-Tier Hybrid RAG AI Valuation, Honest Abstain & credit protection
--   * Item-level inspection policy flags
--   * Pre-shipment packing evidence & max 3 dispute evidence supplements
--   * Chat Anti-Bypass Moderation (sender-only blocked indicator & configurable mute)
-- Sets requires_reacceptance = FALSE so existing demo accounts are not interrupted.

DO $$
DECLARE
    v_content TEXT := $tos_v2$# Điều khoản sử dụng và Quy chế hoạt động SecondLife

**Nền tảng:** SecondLife – Sàn giao dịch đồ gia dụng đã qua sử dụng  
**Đơn vị vận hành:** Ban Quản trị Nền tảng SecondLife  
**Phiên bản:** 2.0.0  
**Ngày hiệu lực:** 22/12/2026

SecondLife kết nối người mua, người bán và các đơn vị kiểm định thiết bị gia dụng đã qua sử dụng. Điều khoản này giải thích cách sử dụng nền tảng, quyền và nghĩa vụ của các bên, các khoản phí và cơ chế hỗ trợ khi phát sinh vấn đề trong giao dịch.

## Những điều bạn cần biết

| Chính sách | Quy định |
| --- | --- |
| Đăng bán | Người bán phải hoàn tất xác minh danh tính điện tử (eKYC). |
| Kiểm định bắt buộc | Sản phẩm thuộc danh mục hỗ trợ kiểm định có giá niêm yết trên 10.000.000 VNĐ phải đạt kiểm định trước khi công khai. |
| Thương lượng & Khóa bài (Lazy Locking) | Sản phẩm chỉ bị khóa khi tiền thanh toán thực sự vào Quỹ bảo lãnh Escrow; thỏa thuận giá có hiệu lực tối đa 24 giờ và tự hủy nếu có người mua khác thanh toán trước. |
| Thanh toán chuyển khoản đơn hàng | Hoàn tất trong 15 phút; chuyển khoản trùng sau khi sản phẩm đã khóa được tự động hoàn vào số dư ví. |
| Chống spam đặt hàng | Áp dụng Điểm tin cậy người mua; spam tạo đơn quá hạn/hủy liên tiếp có thể bị tạm hạn chế đặt hàng. |
| AI định giá 3 tầng | Đối chiếu giao dịch nội sàn, kho chuẩn giá hệ thống và nguồn thị trường web; không trừ lượt nếu thiếu dữ liệu hoặc bấm định giá lại không đổi thông tin. |
| An toàn trò chuyện (Chat) | Nghiêm cấm trao đổi SĐT, STK, mạng xã hội hoặc lôi kéo giao dịch ngoài sàn; hệ thống tự chặn tin vi phạm và tạm khóa gửi tin nếu tái phạm. |
| Xác nhận và bàn giao đơn hàng | Người bán xác nhận sớm; quá 48 giờ tự hủy đơn. Đơn giao trực tiếp bàn giao trong 48 giờ kèm bằng chứng đóng gói trước vận chuyển. |
| Bảo vệ giao dịch & Kiểm tra 48 giờ | Tiền hàng tạm giữ tại Escrow; người mua có 48 giờ kiểm tra sau nhận hàng và tối đa 3 lần bổ sung bằng chứng khiếu nại. |
| Nạp và rút tiền | Tối thiểu 10.000 VNĐ mỗi lần. |

## Điều 1–5. Phạm vi, Tài khoản, Quyền nghĩa vụ, eKYC và Đăng bán

1. Áp dụng cho mọi cá nhân, tổ chức sử dụng website, ứng dụng di động và dịch vụ của SecondLife.
2. Người bán phải hoàn tất xác minh danh tính điện tử (VNPT eKYC), tối đa 3 lần nộp lại hồ sơ bổ sung.
3. Tin đăng cần 3–6 ảnh chụp thực tế (tối đa 10 MB/ảnh, cạnh ngắn ≥ 600 px), tối đa 30 bản nháp và 5 tin xuất bản trong 10 phút.
4. Sản phẩm thuộc loại thiết bị hỗ trợ kiểm định có giá niêm yết trên 10.000.000 VNĐ phải đạt kiểm định trước khi công khai.

## Điều 6. Sử dụng trợ lý AI và dịch vụ định giá 3 tầng

1. AI định giá vận hành theo cơ chế đối chiếu bằng chứng thị trường 3 tầng: (i) giao dịch hoàn tất nội sàn SecondLife (lọc nhiễu IQR & trọng số thời gian), (ii) kho chuẩn giá thị trường do Ban Quản trị cập nhật, và (iii) nguồn tham khảo thị trường trực tuyến kèm liên kết kiểm chứng. Hệ thống hỗ trợ 3 chế độ định giá: khấu hao chuẩn, biến động theo thị trường và hàng hiếm/sưu tầm.
2. **Từ chối trung thực & bảo vệ lượt dịch vụ:** Nếu cả 3 tầng đều không đủ dữ liệu đáng tin cậy, hệ thống chủ động từ chối đưa ra giá và **không trừ lượt định giá AI**. Bấm định giá lại trên cùng thông tin sản phẩm không đổi cũng không bị trừ thêm lượt.
3. Kết quả AI chỉ mang tính tham khảo, không phải chứng thư thẩm định giá và không thay thế báo cáo kiểm định kỹ thuật. Trợ lý AI hỗ trợ tối đa 20 tin nhắn/phút và 30 tin nhắn/phiên.

## Điều 7. Thương lượng, Đặt hàng (Lazy Locking), Chống spam và Hủy đơn

1. **Khóa muộn (Lazy Locking):** Khi thương lượng thành công hoặc tạo đơn chờ thanh toán, sản phẩm chưa bị khóa mà vẫn mở bán (`ACTIVE`) cho tới khi tiền thực sự vào Quỹ bảo lãnh Escrow. Người thanh toán thành công đầu tiên được quyền mua; các đề xuất/đơn chờ cạnh tranh tự động hủy (`CANCELLED`). Áp dụng khóa chéo giữa thương lượng giá và kiểm định đã đóng phí ký quỹ.
2. **Thanh toán chuyển khoản 15 phút & Chuyển khoản trùng:** Quá 15 phút chưa ghi nhận thanh toán, đơn tự hủy. Nếu hai người mua cùng chuyển khoản cho một sản phẩm, giao dịch đến sau khi bài đã khóa sẽ được tự động hoàn trả vào số dư khả dụng trên ví SecondLife.
3. **Điểm tin cậy người mua & Chống spam 4 lớp:** Giới hạn số đơn chờ thanh toán đồng thời; hành vi spam tạo đơn quá hạn hoặc hủy đơn liên tiếp sẽ bị trừ điểm tin cậy và áp dụng thời gian chờ / tạm khóa quyền đặt hàng, trả giá.
4. **Xác nhận đơn:** Người bán chậm xác nhận quá 24 giờ bị trừ 2 điểm uy tín; quá 48 giờ đơn tự hủy, hoàn tiền cho người mua và trừ 3 điểm uy tín.

## Điều 8–9. Bảo vệ giao dịch Escrow và Chính sách kiểm định

1. Tiền hàng tạm giữ tại Quỹ bảo lãnh Escrow và tự động giải ngân cho người bán sau 48 giờ kể từ khi giao thành công nếu không có khiếu nại hợp lệ.
2. Kiểm định áp dụng cho các loại sản phẩm (`Item`) được nền tảng cấu hình hỗ trợ (tại nhà theo ca 08:00–12:00 / 13:00–17:00 hoặc tại trung tâm kiểm định). Sản phẩm chỉ bị khóa khi phí kiểm định được thanh toán ký quỹ.
3. Thời hạn kiểm định: phản hồi đề xuất 24 giờ, báo giá kiểm định trước đăng bán 15 phút, thanh toán phí kiểm định 12 giờ, thanh toán tiền hàng sau khi đạt kiểm định 6 giờ.

## Điều 10–11. Đóng gói, Vận chuyển, Kiểm tra 48 giờ và Khiếu nại

1. SecondLife hỗ trợ vận chuyển qua Lalamove tại TP. Hồ Chí Minh và Hà Nội. Người bán phải đóng gói an toàn và **lưu, tải lên ảnh/video bằng chứng đóng gói trước khi bàn giao vận chuyển**.
2. Người mua có 48 giờ sau khi nhận hàng để kiểm tra và mở khiếu nại (tối đa 6 ảnh/lượt, video dưới 10 MB dài tối đa 90 giây). Mỗi hồ sơ tranh chấp được gửi **tối đa 3 lần nộp/bổ sung bằng chứng**.
3. Nếu lỗi thuộc về người bán, người bán chịu 100% cước vận chuyển chiều hoàn trả.

## Điều 12–13. Số dư ví, Nạp/Rút tiền, Hoa hồng và Lượt dịch vụ

1. Nạp và rút tiền tối thiểu 10.000 VNĐ/lần; tối đa 3 yêu cầu rút tiền chờ xử lý cùng lúc; 48 giờ xác nhận đã nhận tiền sau khi Ban Quản trị chuyển khoản.
2. Hoa hồng chỉ thu từ người bán trên đơn hoàn tất thành công (không tính trên phí vận chuyển). Lượt dịch vụ không quy đổi ngược thành tiền mặt.

## Điều 14. Điểm uy tín, An toàn trò chuyện (Chat) và Xử lý vi phạm

1. **Điểm uy tín người bán (0–100):** Hiển thị chính thức từ 5 đơn được đánh giá trở lên; có từ 2 vụ gian lận xác minh sẽ bị hạn chế quyền bán.
2. **Quy tắc an toàn trò chuyện & Chống giao dịch ngoài sàn:** Nghiêm cấm trao đổi số điện thoại, số tài khoản ngân hàng, email, liên kết/tài khoản mạng xã hội (Zalo, Facebook, Telegram...) hoặc lôi kéo giao dịch ngoài Quỹ bảo lãnh Escrow (bao gồm viết không dấu, đổi dấu, nói lái, trộn chữ-số, ghép chữ đầu dòng hoặc tách nhiều tin nhắn). Tin nhắn vi phạm bị chặn tức thời (không gửi tới đối phương, chỉ hiển thị dấu cảnh báo đỏ riêng cho người gửi). Vi phạm nhiều lần (mặc định 3 lần trong 60 phút, do Ban Quản trị cấu hình) sẽ bị tạm khóa gửi tin nhắn (mặc định 15 phút).

## Điều 15–18. Hành vi bị nghiêm cấm, Bảo vệ dữ liệu và Liên hệ

1. Nghiêm cấm hàng giả, hàng cấm, gian lận eKYC, spam đặt hàng ảo, lôi kéo giao dịch ngoài sàn, tráo đổi linh kiện hoặc can thiệp tem niêm phong.
2. Dữ liệu cá nhân được bảo vệ theo Chính sách quyền riêng tư với các đối tác vận hành VNPT eKYC, Lalamove, SePay và Cloudinary.
3. **Liên hệ hỗ trợ:** Ban Quản trị Nền tảng SecondLife — Lô E2a-7, Đường D1, Khu Công nghệ cao, P. Tăng Nhơn Phú, TP. Hồ Chí Minh | Email: secondlife.support@gmail.com | Hotline: 0796742217 (08:00–21:00).$tos_v2$;
    v_hash TEXT;
BEGIN
    IF EXISTS (
        SELECT 1 FROM policy_versions
        WHERE policy_type = 'TERMS_OF_SERVICE'
          AND audience = 'ALL_USERS'
          AND language = 'vi'
          AND version = '2.0.0'
    ) THEN
        RETURN;
    END IF;

    UPDATE policy_versions
    SET status = 'ARCHIVED',
        archived_at = NOW(),
        updated_at = NOW()
    WHERE policy_type = 'TERMS_OF_SERVICE'
      AND audience = 'ALL_USERS'
      AND language = 'vi'
      AND status = 'ACTIVE';

    v_hash := encode(sha256(convert_to(v_content, 'UTF8')), 'hex');

    INSERT INTO policy_versions (
        id,
        policy_type,
        audience,
        language,
        title,
        version,
        content_markdown,
        content_hash,
        status,
        requires_reacceptance,
        mandatory_acceptance,
        change_summary,
        published_at,
        effective_at,
        lock_version,
        created_at,
        updated_at
    )
    VALUES (
        '77777777-7777-4777-8777-777777770200'::uuid,
        'TERMS_OF_SERVICE',
        'ALL_USERS',
        'vi',
        'Điều khoản sử dụng và Quy chế hoạt động SecondLife (v2.0)',
        '2.0.0',
        v_content,
        v_hash,
        'ACTIVE',
        FALSE,
        TRUE,
        'Cập nhật cơ chế Khóa muộn (Lazy Locking), chống spam đặt hàng & Điểm tin cậy người mua, AI định giá 3 tầng & Honest Abstain, kiểm định theo loại sản phẩm, bằng chứng đóng gói trước vận chuyển, giới hạn 3 lần bổ sung tranh chấp và quy tắc an toàn chat chống giao dịch ngoài sàn.',
        NOW(),
        NOW(),
        0,
        NOW(),
        NOW()
    );
END $$;
