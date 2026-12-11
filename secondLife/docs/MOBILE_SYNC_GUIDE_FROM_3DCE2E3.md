# HƯỚNG DẪN ĐỒNG BỘ MOBILE APP (TỪ COMMIT BE `3dce2e3`)

- **Phạm vi đối chiếu:** Toàn bộ thay đổi Backend (`secondLife`) & Web Frontend (`SEP490_FE_SecondLife`) phát sinh từ sau commit BE `3dce2e3` (`03/12/2026`) đến trạng thái hiện tại.
- **Đối tượng áp dụng:** Mobile Flutter Team (**Buyer App**, **Seller App**, **Inspector App**).
- **Mục tiêu:** Liệt kê chính xác các thay đổi API, DTO, quy tắc nghiệp vụ và điều kiện hiển thị UI để team Mobile cập nhật đồng bộ với BE và Web.

---

## TÓM TẮT NHANH THEO VAI TRÒ

| Role trên Mobile | Hạng mục cần sửa | Mức độ |
|---|---|---|
| **Buyer** | 1. Ẩn nút yêu cầu kiểm định trong 60 ngày (`inspectedAt`), xử lý `409 Conflict` | Bắt buộc |
| **Buyer** | 2. Chuẩn hóa nút **Trả giá** / **Mua hàng** trong phòng Chat & parse thông báo hết hạn tiếng Việt | Bắt buộc |
| **Buyer** | 3. Cho phép **Tạo lại vận đơn hoàn (`BUYER_TO_SELLER`)** khi Lalamove `REJECTED`/`EXPIRED` | Bắt buộc |
| **Seller** | 4. API hủy tin đang `PENDING_INSPECTION` chưa thanh toán/chưa có đơn kiểm định active | Nên có |
| **Seller** | 5. Sửa hiển thị đơn kiểm định tại nhà bị `FAILED` (tránh hiện nhầm `Đạt chuẩn`), chỉ dùng slot ca cố định khi đổi lịch hẹn | Bắt buộc |
| **Inspector** | 6. Tận dụng payload chi tiết mới của `GET /api/v1/inspector/orders` & quét mã đơn kiểm định tại nhà đa định dạng | Bắt buộc |
| *(Admin)* | *Đối soát / quyết toán Lalamove trên Ví hệ thống (`AdminSystemWalletController`, `V122`/`V123`)* | *Chỉ dành cho Web Admin, Mobile bỏ qua nếu không có màn Admin* |

---

## 1. CHI TIẾT THAY ĐỔI CHO BUYER APP

### 1.1. Quy tắc bảo chứng 60 ngày sau kiểm định đạt chuẩn (`inspectedAt`)
- **Thay đổi Backend:**
  - DTO `MarketplaceListingResponse` (trả ra từ `GET /api/v1/posts`, `GET /api/v1/posts/marketplace`, v.v.) có thêm field:
    ```json
    "inspectedAt": "2026-12-05T08:15:30Z"
    ```
    (`Instant` ISO-8601 UTC, lấy từ `COALESCE(o.updated_at, o.created_at)` của đơn kiểm định đã đạt `PASSED` / `DELIVERING_TO_BUYER` / `COMPLETED` gần nhất).
  - Khi Buyer gửi yêu cầu kiểm định cho sản phẩm đang trong **60 ngày** (`inspectedAt + 60 days > now`), BE (`InspectionServiceImpl`) trả **`409 Conflict`**:
    > *"Sản phẩm đã được kiểm định đạt chuẩn vào ngày dd/MM/yyyy (chưa đủ 60 ngày). Chỉ có thể yêu cầu tái kiểm định nếu sản phẩm chưa bán được sau 60 ngày."*
- **Việc Mobile cần sửa:**
  1. Cập nhật model `MarketplaceListing` / `ListingDetail` để parse thêm `DateTime? inspectedAt`.
  2. Tính `isWithinCooldown`:
     - Nếu `isInspected == true`:
       - Nếu `inspectedAt == null` hoặc `DateTime.now().isBefore(inspectedAt.add(Duration(days: 60)))`: `isWithinCooldown = true`.
       - Đã qua 60 ngày và `status != 'SOLD'`: `canRequestReinspection = true`.
  3. **Trên màn Chi tiết bài đăng & Phòng Chat:**
     - Nếu `isWithinCooldown == true`: **ẨN nút "Yêu cầu kiểm định"** (chỉ giữ badge/thẻ thông tin *"Sản phẩm đã đạt kiểm định ... • Đang trong thời hạn bảo chứng 60 ngày"*).
     - Nếu `canRequestReinspection == true` và `isInspected == true`: có thể cho bấm yêu cầu tái kiểm định, kèm dialog xác nhận trước khi gửi.
     - Vẫn bắt lỗi `409` từ API để hiển thị message tiếng Việt thân thiện nếu trạng thái client bị trễ.

---

### 1.2. Nút "Trả giá" / "Mua hàng" & Tin nhắn hệ thống hết hạn thương lượng trong Chat
- **Vấn đề trước đây trên Web:** Mở từ phòng chat đôi khi dùng dữ liệu listing cache cũ hoặc trạng thái phòng chat chưa khớp với trạng thái thực tế của bài đăng (hoặc bài đang `RETURNING` từ Hub về Seller).
- **Việc Mobile cần sửa ở màn Phòng Chat (`ChatRoomScreen`):**
  1. **Đồng bộ trạng thái bài đăng mới nhất khi vào phòng chat:**
     - Gọi chi tiết bài đăng (`GET /api/v1/posts/{postId}`) để lấy `status`, `isInspected`, `inspectedAt`, `inspectionMethod`.
     - Nếu `room.postStatus` là `ACTIVE` hoặc `RESERVED` nhưng chi tiết bài đăng trả `status == 'RETURNING'` (đang hoàn về người bán từ Hub), ưu tiên hiển thị trạng thái `RETURNING` (*"Đang hoàn hàng về người bán"*) và khóa thao tác mua/trả giá.
  2. **Điều kiện thống nhất hiện 2 nút hành động:**
     - `canNegotiate` (hiện nút **Trả giá**): `price != null && price > 0 && normalizedPostStatus == 'ACTIVE'` (không phụ thuộc vào việc sản phẩm đã kiểm định tại nhà hay chưa).
     - `canBuy` (hiện nút **Mua hàng**): `price != null && price > 0 && (normalizedPostStatus == 'ACTIVE' || (normalizedPostStatus == 'RESERVED' && acceptedNegotiationId != null))`.
     - Với thẻ Offer `ACCEPTED` trong luồng chat: chỉ cho bấm mua từ thẻ Offer khi Offer còn hiệu lực (chưa hết hạn) **và** `canBuy == true`.
  3. **Render tin nhắn hệ thống hết hạn thương lượng (`NegotiationExpirationScheduler`):**
     - BE đã đổi nội dung message trong payload JSON sang tiếng Việt:
       ```json
       {"type":"SYSTEM", "message":"Thương lượng giá với <email> đã hết hạn do người mua không thanh toán đúng hạn. Sản phẩm của bạn đã mở bán (ACTIVE) trở lại."}
       ```
     - **Lưu ý parser Chat trên Mobile:** Một số bản ghi cũ/mới được lưu với prefix `SYSTEM: {"type":"SYSTEM","message":"..."}`. Mobile cần **parse chuỗi JSON sau `SYSTEM:`** và chỉ render nội dung `message` (dưới dạng banner/card hệ thống gọn gàng), **không** hiển thị thô `SYSTEM: {"type":"SYSTEM", "message":...}` lên giao diện chat.

---

### 1.3. Tạo lại vận đơn hoàn (`BUYER_TO_SELLER`) khi Lalamove `REJECTED` hoặc `EXPIRED`
- **Bối cảnh:** Khi Buyer khiếu nại và được duyệt hoàn hàng + hoàn tiền (`RETURN_AND_REFUND`), Buyer đặt vận đơn trả hàng (`BUYER_TO_SELLER`). Nếu Lalamove từ chối (`REJECTED`) hoặc hết hạn tìm tài xế (`EXPIRED`), BE chuyển trạng thái nội bộ sang `status = "FAILED"`. Trước đây cả BE và FE chỉ cho tạo lại khi `status == "CANCELLED"`.
- **Thay đổi Backend:**
  1. **`GET /api/v1/orders/feed`** — object `orderReturn` (`OrderReturnResponse`) bổ sung **2 field mới**:
     ```json
     "orderReturn": {
       "orderId": "uuid",
       "reportId": "uuid",
       "shipmentId": "uuid | null",
       "shipmentStatus": "FAILED",
       "providerStatus": "REJECTED",
       "orderCode": "3643549994520924393",
       "refundedAt": null,
       "canRebook": true
     }
     ```
     - `canRebook` là `true` khi chưa hoàn tiền (`refundedAt == null`) và:
       - chưa có `shipmentId`, hoặc
       - `shipmentStatus == "CANCELLED"`, hoặc
       - `shipmentStatus == "FAILED"` với `provider == "LALAMOVE"`, `orderCode != null`, `providerStatus` là `"REJECTED"` hoặc `"EXPIRED"`, `deliveredAt == null`, `podUrl == null`, và **chưa có event `PICKED_UP` hoặc `COMPLETED`**.
  2. **`GET /api/v1/orders/{orderId}/shipments`** — `ShipmentResponse` trả `canRebook = true` cho đúng `BUYER` trên vận đơn `BUYER_TO_SELLER` đủ điều kiện đặt lại (phía `SELLER` sẽ luôn nhận `canRebook = false`).
  3. **`POST /api/v1/orders/{orderId}/shipments`** — body:
     ```json
     {
       "requestId": "<UUID MỚI>",
       "reportId": "<reportId>",
       "leg": "BUYER_TO_SELLER"
     }
     ```
     - BE đã gỡ chặn cho `BUYER_TO_SELLER` cũ bị `FAILED` (`REJECTED`/`EXPIRED`, chưa lấy/giao hàng) và tự cập nhật `UserReport.returnShipmentId` sang vận đơn mới.
     - **Bắt buộc:** Mỗi lần bấm **"Tạo lại vận đơn hoàn"**, Mobile **phải sinh `requestId` UUID mới** (nếu gửi lại `requestId` của lần `FAILED`/`CANCELLED` trước, BE sẽ trả lại đúng vận đơn hỏng cũ theo cơ chế idempotency).
     - Nếu `PICKED_UP` đã xảy ra trước khi bị `FAILED`, BE vẫn chặn và trả `409 Conflict` (cần Staff đối soát).
- **Việc Mobile Buyer App cần sửa:**
  1. Cập nhật model `OrderReturnInfo` thêm `String? providerStatus` và `bool? canRebook`.
  2. **Điều kiện hiện nút đặt / đặt lại vận đơn hoàn trên Thẻ đơn hàng (`OrderCard`):**
     - Ngoài `!shipmentId || shipmentStatus == 'CANCELLED'`, cho phép hiện nút khi `canRebook == true` (hoặc fallback `shipmentStatus == 'FAILED' && (providerStatus == 'REJECTED' || providerStatus == 'EXPIRED') && canRebook != false`), với điều kiện đơn thuộc Buyer, `refundedAt == null` và `escrowStatus == 'FROZEN'`.
     - Nhãn nút: nếu `shipmentId != null` dùng chữ **"Tạo lại vận đơn hoàn"**; nếu chưa có `shipmentId` dùng **"Tạo vận đơn hoàn"**.
  3. **Cập nhật nhãn trạng thái trên Thẻ đơn hàng (`getApprovedReturnLabel`):**
     - Khi `shipmentStatus == 'FAILED'`:
       - Nếu đủ điều kiện `canRebook`:
         - `providerStatus == 'EXPIRED'` → `"Vận đơn hoàn hết hạn tìm tài xế · Chờ tạo lại"`
         - `providerStatus == 'REJECTED'` → `"Lalamove từ chối vận đơn hoàn · Chờ tạo lại"`
       - Ngược lại (`canRebook == false` / sự cố sau khi lấy hàng) → giữ `"Vận đơn hoàn cần đối soát"`.
  4. **Trong màn Theo dõi vận đơn (`OrderTrackingScreen`):**
     - Khi user là **Buyer**, leg là `BUYER_TO_SELLER`, chưa `deliveredAt`, chưa `refundedAt`, và `shipment.canRebook == true` (hoặc fallback `status == 'FAILED' && providerStatus in ['REJECTED', 'EXPIRED']` và không có event `PICKED_UP`/`COMPLETED`):
     - Hiển thị nút **"Tạo lại vận đơn hoàn"** ngay dưới banner sự cố *"Lalamove đã từ chối chuyển / Lalamove đã dừng tìm tài xế cho chuyến này"* để mở modal xác nhận đặt lại với `requestId` mới.
  5. **Trong modal Đặt vận đơn hoàn:**
     - Kiểm tra cả `shipment.status == 'CANCELLED'` **lẫn `shipment.status == 'FAILED'`** sau khi gọi `POST /orders/{orderId}/shipments`: nếu rơi vào 2 trạng thái này, giữ modal mở, hiển thị `shipment.lastError` (hoặc thông báo thử lại) và **reset `requestId` sang UUID mới** để user bấm thử lại được ngay.

---

## 2. CHI TIẾT THAY ĐỔI CHO SELLER APP

### 2.1. Hủy tin đăng đang chờ kiểm định (`cancel-pending-inspection`)
- **API mới ở Backend (`PostController`):**
  - `POST /api/v1/posts/{postId}/cancel-pending-inspection`
  - Quyền: `LISTING_CREATE_SELF` (chủ tin đăng).
  - **Điều kiện BE cho phép:**
    - `post.status == "PENDING_INSPECTION"`
    - `listingCreditCharged == false` và `publishedAt == null`
    - Chưa có đơn kiểm định `PRE_LISTING` đang hoạt động và chưa có đơn nào ở trạng thái `PASSED`, `COMPLETED`, `FAILED`, `REJECTED`.
  - **Kết quả:** BE chuyển `post.status` sang `CANCELLED`, đóng phiên `AiChatSession` liên quan và trả về `PostDto`.
- **Việc Mobile Seller App cần sửa:**
  - Tại màn hình Quản lý tin đăng (khu vực tin `PENDING_INSPECTION`), nếu tin chưa thanh toán / chưa vào quy trình kiểm định active, bổ sung nút **"Hủy chờ kiểm định"** gọi endpoint trên với dialog xác nhận.

---

### 2.2. Sửa hiển thị nhầm trạng thái ở đơn kiểm định tại nhà bị `FAILED` (Seller & Buyer)
- **Lỗi đã phát hiện trên Web:** Đơn kiểm định tại nhà có badge góc trên phải là **"Kiểm định không đạt" (`FAILED`)**, nhưng phần khung thông tin bên dưới lại hiển thị **"KIỂM ĐỊNH TẬN NHÀ (ĐẠT CHUẨN) · KTV đã hoàn tất kiểm định..."**.
- **Nguyên nhân:** Kiểm tra `isInspPassed` trước `isInspFailed` (hoặc xét `inspectorId != null` để suy ra đã đạt) nên khi `inspectionStatus / backendStatus / escrowStatus == INSPECTION_FAILED` nhưng vẫn còn `inspectorId`, UI rơi vào nhánh `PASSED`.
- **Việc Mobile cần kiểm tra & sửa (trên cả `OrderCard` và `OrderDetail`):**
  - Phải đánh giá **`isInspFailed` TRƯỚC**, rồi mới gán `isInspPassed = !isInspFailed && (...)`:
    - `isInspFailed = true` khi `escrowStatus == 'INSPECTION_FAILED'`, hoặc `backendStatus == 'FAILED'`, hoặc `status == 'FAILED'`, hoặc `inspectionStatus == 'FAILED'`, hoặc `inspectionReport.status == 'FAILED'`, hoặc `inspectionReport.verdict == 'FAIL'`.
  - Khi `isInspFailed == true`, phần body bắt buộc hiển thị khối **Kiểm định không đạt** kèm lý do (`inspectionNote` / ghi chú kiểm định), **không** render chữ *"Đạt chuẩn SecondLife"* hay *"Đang chờ người mua xác nhận mua hàng"*.

---

### 2.3. Lịch hẹn kiểm định & Đối đề xuất lịch (`ScheduleAppointment`)
- **Thay đổi Backend (`InspectionServiceImpl`):**
  - Khi `appointmentStatus == COUNTERED_BY_CENTER` mà Seller đề xuất lịch khác:
    - Trùng từng phút (`truncatedTo(MINUTES)`) với `counterScheduledAt` (lịch Trung tâm vừa đề xuất) → BE báo `400 Bad Request`: *"Thời gian bạn chọn trùng với lịch Trung tâm vừa đề xuất; hãy chọn lịch khác hoặc bấm đồng ý lịch này"*.
    - Trùng từng phút với `appointmentScheduledAt` (lịch Seller đã gửi trước đó) → BE báo `400 Bad Request`: *"Lịch hẹn mới phải khác thời gian bạn đã đề xuất trước đó"*.
  - Ngoài ra BE đã bổ sung fallback lấy địa chỉ + tọa độ từ profile Seller khi Seller chưa điền contact riêng lúc tạo đơn vận chuyển kiểm định.
- **Việc Mobile Seller App cần sửa:**
  - Khi đặt lịch / đề xuất lại lịch kiểm định, **chỉ dùng bộ chọn khung giờ (slot) cố định theo ca**, bỏ picker cho phép tự chỉnh phút lẻ.
  - Validate trước trên UI (hoặc bắt `400` từ BE): không cho bấm gửi nếu chọn đúng khung giờ trùng `counterScheduledAt` (gợi ý bấm **"Đồng ý lịch này"**) hoặc trùng `appointmentScheduledAt` cũ.

---

## 3. CHI TIẾT THAY ĐỔI CHO INSPECTOR APP (KỸ THUẬT VIÊN)

### 3.1. `GET /api/v1/inspector/orders` trả về đầy đủ chi tiết đơn kiểm định
- **Thay đổi Backend (`InspectionServiceImpl.getMyOrders`):**
  - Trước đây `getMyOrders` chỉ map bằng `inspectionOrderMapper::toResponse` (bị thiếu địa chỉ nhà Seller, thông tin liên hệ và chi tiết bài đăng trong danh sách đơn của KTV).
  - Nay BE đã đổi sang `.map(this::toOrderDetail)` nên danh sách trả về từ `GET /api/v1/inspector/orders` có đầy đủ thông tin chi tiết (`sellerAddress`, `sellerName`, `sellerPhone`, thông tin post...).
- **Việc Mobile Inspector App cần sửa:**
  - Đọc và hiển thị trực tiếp địa chỉ người bán (`sellerAddress` / `pickupAddress`) và thông tin liên hệ từ `GET /api/v1/inspector/orders` ở thẻ đơn `AT_HOME` (tránh hardcode fallback kiểu `"TP. Hồ Chí Minh"` khi đã có `sellerAddress`).

### 3.2. Quét mã đơn kiểm định tại nhà (`AT_HOME` Check-in)
- Theo bản cập nhật Web (`AtHomeIntakeBarcode` & `InspectorPortalView`):
  - Khi KTV quét mã QR/Barcode của đơn kiểm định tại nhà để check-in/mở nhanh đơn, parser trên app cần **chuẩn hóa chuỗi quét** (trim, lowercase, bỏ các prefix `sl-insp-`, `inspection-`, `order-`, `sl-athome-`, `athome-`, `#`) và khớp được theo `order.id`, mã `SL-ATHOME-...`, `listingId`, hoặc `trackingNumber` trong `shippingLegs`.
  - Đồng thời kiểm tra quá hạn lịch hẹn dựa trên `appointmentTime` trên màn hình check-in tại nhà.

---

## 4. HẠNG MỤC CHỈ DÀNH CHO WEB ADMIN (MOBILE KHÔNG CẦN LÀM)
Các file mới/cập nhật sau trong Backend phục vụ **Ví hệ thống & Quyết toán cước Lalamove cho System Admin**, Mobile app không cần triển khai trừ khi có portal Admin riêng:
- `AdminSystemWalletController.java`
- `SystemWalletServiceImpl.java` / `SystemWalletService.java`
- `SystemWalletLalamoveSettleRequest.java`, `SystemWalletLalamoveSettlementResultResponse.java`, `SystemWalletPendingLalamoveShipmentResponse.java`
- Migrations: `V122__lalamove_settlement_and_system_wallet_logs.sql`, `V123__allow_multiple_lalamove_settlements_per_order.sql`

---

## 5. CHECKLIST KIỂM TRA TRƯỚC KHI RELEASE MOBILE
- [ ] Parse được field mới `inspectedAt` trong `MarketplaceListingResponse`; ẩn nút yêu cầu kiểm định trong 60 ngày và xử lý lỗi `409`.
- [ ] Sync `postStatus` thực tế khi vào Chat (`ACTIVE` vs `RETURNING`), hiển thị nhất quán nút `Trả giá` / `Mua hàng`, và parse JSON `SYSTEM: {"type":"SYSTEM","message":...}` thành text tiếng Việt sạch.
- [ ] Parse được `providerStatus` + `canRebook` trong `orderReturn` (`/api/v1/orders/feed`) và `canRebook` trong `/api/v1/orders/{orderId}/shipments`; hiển thị nút **"Tạo lại vận đơn hoàn"** khi Lalamove `REJECTED`/`EXPIRED` (kèm sinh `requestId` UUID mới).
- [ ] Hỗ trợ nút hủy tin chờ kiểm định (`POST /api/v1/posts/{postId}/cancel-pending-inspection`) khi chưa thanh toán/chưa có đơn active.
- [ ] Đơn kiểm định tại nhà `FAILED` không bao giờ hiển thị nhầm text "Đạt chuẩn"; chọn lịch hẹn dùng slot cố định theo ca.
- [ ] Inspector app đọc đầy đủ `sellerAddress` từ `GET /api/v1/inspector/orders` và hỗ trợ các prefix mã khi quét check-in `AT_HOME`.
