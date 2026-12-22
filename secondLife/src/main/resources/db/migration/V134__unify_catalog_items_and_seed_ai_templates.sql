-- V134: Unify overly technical catalog item variants back into intuitive parent items
-- (Máy sấy, Nồi cơm điện, Máy giặt, Máy lọc nước gia đình, Giàn phơi thông minh),
-- ensure Tivi exists under Phòng khách, keep physically distinct items separated,
-- and seed comprehensive AI question templates across all 6 categories.

-- 1. Re-enable intuitive parent items and hide overly technical sub-variants (preserve all rows for FK integrity)
UPDATE items
SET is_selectable = TRUE
WHERE lower(btrim(name)) IN (
    'máy sấy',
    'nồi cơm điện',
    'máy giặt',
    'máy lọc nước gia đình',
    'giàn phơi thông minh',
    'tivi'
);

UPDATE items
SET is_selectable = FALSE
WHERE variant_code IN (
    'dryer-resistance',
    'dryer-heat-pump',
    'rice-mechanical',
    'rice-electronic',
    'washer',
    'washer-dryer',
    'water-passive',
    'water-ro',
    'water-hot-cold',
    'drying-manual',
    'drying-electric'
);

-- 2. Ensure Tivi exists under Phòng khách and inspection flags are properly configured on unified items
DO $$
DECLARE
    v_living_cat_id UUID;
    v_laundry_cat_id UUID;
    v_kitchen_cat_id UUID;
    v_other_cat_id UUID;
BEGIN
    SELECT id INTO v_living_cat_id FROM categories WHERE lower(btrim(name)) IN ('phòng khách', 'living room') LIMIT 1;
    SELECT id INTO v_laundry_cat_id FROM categories WHERE lower(btrim(name)) IN ('ban công & giặt giũ', 'balcony & laundry') LIMIT 1;
    SELECT id INTO v_kitchen_cat_id FROM categories WHERE lower(btrim(name)) IN ('bếp & phòng ăn', 'kitchen') LIMIT 1;
    SELECT id INTO v_other_cat_id FROM categories WHERE lower(btrim(name)) IN ('khác', 'other') LIMIT 1;

    IF v_living_cat_id IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM items WHERE lower(btrim(name)) = 'tivi'
    ) THEN
        INSERT INTO items (id, category_id, name, is_selectable, inspection_supported, mandatory_high_value_inspection)
        VALUES (gen_random_uuid(), v_living_cat_id, 'Tivi', TRUE, TRUE, TRUE);
    END IF;

    IF v_laundry_cat_id IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM items WHERE lower(btrim(name)) = 'máy sấy'
    ) THEN
        INSERT INTO items (id, category_id, name, is_selectable, inspection_supported, mandatory_high_value_inspection)
        VALUES (gen_random_uuid(), v_laundry_cat_id, 'Máy sấy', TRUE, TRUE, TRUE);
    END IF;

    IF v_laundry_cat_id IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM items WHERE lower(btrim(name)) = 'máy giặt'
    ) THEN
        INSERT INTO items (id, category_id, name, is_selectable, inspection_supported, mandatory_high_value_inspection)
        VALUES (gen_random_uuid(), v_laundry_cat_id, 'Máy giặt', TRUE, TRUE, TRUE);
    END IF;

    IF v_kitchen_cat_id IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM items WHERE lower(btrim(name)) = 'nồi cơm điện'
    ) THEN
        INSERT INTO items (id, category_id, name, is_selectable, inspection_supported, mandatory_high_value_inspection)
        VALUES (gen_random_uuid(), v_kitchen_cat_id, 'Nồi cơm điện', TRUE, TRUE, FALSE);
    END IF;

    IF v_other_cat_id IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM items WHERE lower(btrim(name)) = 'máy lọc nước gia đình'
    ) THEN
        INSERT INTO items (id, category_id, name, is_selectable, inspection_supported, mandatory_high_value_inspection)
        VALUES (gen_random_uuid(), v_other_cat_id, 'Máy lọc nước gia đình', TRUE, TRUE, TRUE);
    END IF;
END $$;

UPDATE items
SET inspection_supported = TRUE,
    mandatory_high_value_inspection = TRUE
WHERE lower(btrim(name)) IN ('máy sấy', 'máy giặt', 'tivi', 'tủ lạnh', 'máy lạnh / điều hòa', 'máy lọc nước gia đình', 'máy rửa bát', 'máy nước nóng');

UPDATE items
SET inspection_supported = TRUE
WHERE lower(btrim(name)) IN ('nồi cơm điện', 'giàn phơi thông minh', 'nồi chiên không dầu', 'nồi áp suất điện', 'lò vi sóng', 'lò nướng', 'bếp từ', 'bếp hồng ngoại', 'máy lọc không khí', 'máy hút ẩm', 'máy hút bụi thông thường', 'robot hút bụi / lau nhà');

-- 3. Seed official AI question templates (5-6 targeted questions with clickable answer hints) for all major selectable items
DO $$
DECLARE
    rec RECORD;
    v_item RECORD;
BEGIN
    FOR rec IN SELECT * FROM (VALUES
        ('Tủ lạnh',
         E'**Tần suất và cường độ sử dụng thực tế của tủ lạnh?** (Ví dụ: Dùng gia đình hằng ngày ổn định, Dùng ít cho phòng trọ/căn hộ nhỏ, Mới dùng lướt vài tháng, Ít sử dụng để dự phòng)\n' ||
         E'**Tình trạng ngoại quan của Tủ lạnh và phụ kiện đi kèm?** (Ví dụ: Đẹp 98% đủ toàn bộ khay kính + hộp đá, Vỏ ngoài có xước nhẹ không móp méo, Gioăng cao su kín khít đủ khay kệ, Thiếu 1 khay nhựa nhưng dùng bình thường)\n' ||
         E'**Tình trạng vận hành thực tế của Tủ lạnh?** (Ví dụ: Làm lạnh sâu làm đá nhanh chạy êm, Hoạt động ổn định không đóng tuyết, Có tiếng ồn nhẹ khi nén chạy, Chưa kiểm tra kỹ gần đây)\n' ||
         E'**Dung tích sử dụng của tủ lạnh khoảng bao nhiêu lít?** (Ví dụ: Mini dưới 100 lít, 150 - 250 lít, 260 - 400 lít, Trên 400 lít cỡ lớn)\n' ||
         E'**Kiểu thiết kế cánh tủ và công nghệ Inverter?** (Ví dụ: 2 cánh ngăn đá trên Inverter, 2 cánh ngăn đá dưới Inverter ngăn đông mềm, Side by Side / 4 cánh lấy nước ngoài, Tủ tiêu chuẩn không Inverter)'),

        ('Tivi',
         E'**Tần suất và cường độ sử dụng thực tế của Tivi?** (Ví dụ: Xem buổi tối 2-3 tiếng/ngày, Dùng ít ở phòng khách/phòng ngủ, Mới dùng lướt vài lần, Bật thường xuyên cả ngày)\n' ||
         E'**Tình trạng ngoại quan của Tivi và phụ kiện đi kèm?** (Ví dụ: Đẹp 98-99% đủ điều khiển giọng nói + chân đế, Kèm giá treo tường + dây nguồn zin, Viền trầy nhẹ đủ remote, Fullbox đủ hộp và phụ kiện)\n' ||
         E'**Tình trạng vận hành thực tế của Tivi?** (Ví dụ: Hoạt động hoàn hảo kết nối Wifi/Youtube mượt, Chạy ổn định không lỗi vặt, Đôi lúc hơi chậm khi mở app, Chưa kiểm tra hết các cổng HDMI)\n' ||
         E'**Kích thước màn hình Tivi là bao nhiêu inch?** (Ví dụ: 32 inch, 43 inch, 50 inch, 55 inch, 65 inch, Trên 75 inch)\n' ||
         E'**Độ phân giải màn hình và công nghệ Smart TV?** (Ví dụ: Full HD thường, Smart TV 4K UHD, QLED / MiniLED 4K, OLED 4K cao cấp điều khiển giọng nói)\n' ||
         E'**Chất lượng tấm nền hiển thị và loa âm thanh hiện tại?** (Ví dụ: Màn sáng đẹp không điểm chết không sọc, Hình ảnh sắc nét loa to rõ không rè, Có vết xước rất nhẹ không ảnh hưởng hiển thị, Có đốm sáng nhẹ ở góc)'),

        ('Máy giặt',
         E'**Tần suất và cường độ sử dụng thực tế của Máy giặt?** (Ví dụ: Dùng gia đình 2-3 lần/tuần, Dùng hằng ngày ổn định, Mới dùng lướt ít lần, Dùng cường độ cao cho gia đình đông người)\n' ||
         E'**Tình trạng ngoại quan của Máy giặt và phụ kiện đi kèm?** (Ví dụ: Vỏ đẹp không gỉ sét đủ dây cấp + ống xả, Lồng giặt inox sáng sạch đẹp 98%, Trầy nhẹ bên hông đủ phụ kiện lắp đặt, Như mới full phụ kiện)\n' ||
         E'**Tình trạng vận hành thực tế của Máy giặt?** (Ví dụ: Giặt sạch vắt êm không rung lắc, Hoạt động ổn định mọi chế độ giặt, Hơi rung khi vắt tốc độ cao, Chưa kiểm tra hết các chương trình)\n' ||
         E'**Khối lượng giặt tối đa là bao nhiêu kg và có tích hợp sấy không?** (Ví dụ: Dưới 8 kg, 8.5 - 9.5 kg, 10 - 11 kg, Trên 12 kg hoặc Giặt sấy kết hợp 2 trong 1)\n' ||
         E'**Thiết kế cửa lồng giặt và công nghệ truyền động?** (Ví dụ: Cửa trước lồng ngang Inverter, Cửa trên lồng đứng Inverter, Truyền động trực tiếp êm ái, Cửa trên dây curoa tiêu chuẩn)'),

        ('Máy sấy',
         E'**Tần suất và cường độ sử dụng thực tế của Máy sấy?** (Ví dụ: Chỉ dùng vào mùa mưa 2-3 lần/tuần, Dùng hằng ngày ổn định, Mới dùng lướt vài lần cất kho, Dùng thường xuyên cho gia đình)\n' ||
         E'**Tình trạng ngoại quan của Máy sấy và phụ kiện đi kèm?** (Ví dụ: Vỏ đẹp 98% đủ lưới lọc xơ vải + ống thoát hơi/khay nước, Lồng sấy inox sạch đẹp không móp, Trầy nhẹ bên hông đủ phụ kiện, Như mới full phụ kiện)\n' ||
         E'**Tình trạng vận hành thực tế của Máy sấy?** (Ví dụ: Sấy khô đều êm ái không báo lỗi, Hoạt động bình thường mọi chế độ sấy, Có tiếng ồn nhẹ khi lồng quay, Chưa kiểm tra gần đây)\n' ||
         E'**Loại công nghệ sấy của máy sấy là gì?** (Ví dụ: Máy sấy thông hơi, Máy sấy ngưng tụ, Máy sấy bơm nhiệt Heat Pump, Tủ sấy quần áo)\n' ||
         E'**Khối lượng sấy tối đa là bao nhiêu kg và có Inverter không?** (Ví dụ: 7 - 7.5 kg tiêu chuẩn, 8 - 8.5 kg Inverter, 9 kg Inverter tiết kiệm điện, Từ 10 kg trở lên)'),

        ('Máy lạnh / Điều hòa',
         E'**Tần suất và cường độ sử dụng thực tế của Máy lạnh?** (Ví dụ: Bật buổi tối khi ngủ 6-8 tiếng, Dùng ít chủ yếu mùa nóng, Mới dùng lướt ít giờ, Bật thường xuyên cả ngày)\n' ||
         E'**Tình trạng ngoại quan của Máy lạnh và phụ kiện đi kèm?** (Ví dụ: Dàn nóng + dàn lạnh trắng sáng đủ remote zin, Đẹp 95% kèm giá đỡ dàn nóng, Vỏ dàn lạnh hơi ngả màu nhẹ đủ điều khiển, Full phụ kiện theo máy)\n' ||
         E'**Tình trạng vận hành thực tế của Máy lạnh?** (Ví dụ: Làm lạnh sâu block chạy êm không ồn, Hoạt động ổn định gió mạnh, Cần vệ sinh hoặc kiểm tra bổ sung gas, Đã tháo sẵn chưa test lại)\n' ||
         E'**Công suất làm lạnh của máy là bao nhiêu HP (Ngựa / BTU)?** (Ví dụ: 1 HP - 9000 BTU, 1.5 HP - 12000 BTU, 2 HP - 18000 BTU, 2.5 HP - 24000 BTU)\n' ||
         E'**Loại máy 1 chiều hay 2 chiều và công nghệ tiết kiệm điện?** (Ví dụ: 1 chiều Inverter tiết kiệm điện, 2 chiều Inverter sưởi ấm, 1 chiều Mono tiêu chuẩn, Dòng cao cấp lọc khí khử mùi)'),

        ('Nồi cơm điện',
         E'**Tần suất và cường độ sử dụng thực tế của Nồi cơm điện?** (Ví dụ: Nấu cơm hằng ngày 1-2 bữa, Dùng ít 2-3 lần/tuần, Mới dùng lướt vài lần, Ít dùng để dự phòng)\n' ||
         E'**Tình trạng ngoại quan và lòng nồi chống dính?** (Ví dụ: Lòng nồi chống dính nguyên vẹn không trầy đủ xửng hấp + muôi, Ngoại hình đẹp 95% đủ dây nguồn, Lòng nồi có vết xước nhẹ nhỏ, Fullbox như mới)\n' ||
         E'**Tình trạng vận hành thực tế của Nồi cơm điện?** (Ví dụ: Nấu cơm chín đều giữ ấm tốt mọi nút nhạy, Hoạt động ổn định không lỗi, Ron nắp hơi lỏng nhẹ nhưng vẫn kín, Chưa kiểm tra tất cả chế độ nấu)\n' ||
         E'**Dung tích nồi cơm điện là bao nhiêu lít?** (Ví dụ: Mini 0.6 - 1 lít, Gia đình 1.2 - 1.5 lít, Phổ thông 1.8 lít, Cỡ lớn trên 2 lít)\n' ||
         E'**Loại nồi và công nghệ nấu của sản phẩm?** (Ví dụ: Nồi cơm điện tử đa chức năng, Nồi cơm cao tần IH áp suất, Nồi cơm nắp gài cơ bền bỉ, Nồi cơm nắp rời tiêu chuẩn)'),

        ('Nồi chiên không dầu',
         E'**Tần suất và cường độ sử dụng thực tế của Nồi chiên không dầu?** (Ví dụ: Dùng 2-3 lần/tuần, Mới dùng lướt vài lần còn rất mới, Dùng hằng ngày ổn định, Ít dùng cất tủ)\n' ||
         E'**Tình trạng ngoại quan và khay chiên chống dính?** (Ví dụ: Đẹp 98% khay chống dính nguyên vẹn không bong tróc, Đủ vỉ hứng dầu/phụ kiện đi kèm, Có vết dầu mờ nhẹ bên trong, Fullbox đầy đủ)\n' ||
         E'**Tình trạng vận hành thực tế của Nồi chiên không dầu?** (Ví dụ: Làm nóng nhanh quạt đối lưu êm mọi nút nhạy, Hoạt động bình thường ổn định, Quạt kêu hơi to nhẹ, Chưa test lại gần đây)\n' ||
         E'**Dung tích sử dụng của nồi chiên là bao nhiêu lít?** (Ví dụ: Nhỏ 3 - 4.5 lít, Gia đình 5 - 6.5 lít, Cỡ lớn 7 - 9 lít, Lò chiên không dầu 10 - 15 lít)\n' ||
         E'**Kiểu bảng điều khiển và tính năng nổi bật?** (Ví dụ: Cảm ứng điện tử màn hình LED, Núm vặn cơ chỉnh nhiệt + hẹn giờ, Có cửa kính quan sát + đèn trong khoang, Có xiên quay rotisserie)'),

        ('Nồi áp suất điện',
         E'**Tần suất và cường độ sử dụng thực tế của Nồi áp suất điện?** (Ví dụ: Dùng hầm nấu 1-2 lần/tuần, Mới dùng lướt vài lần, Dùng thường xuyên ổn định, Ít dùng cất kho)\n' ||
         E'**Tình trạng ngoại quan, lòng nồi và gioăng cao su?** (Ví dụ: Lòng nồi chống dính đẹp gioăng kín khít đủ phụ kiện, Ngoại hình đẹp 95% đủ dây nguồn, Vỏ ngoài có xước nhẹ, Fullbox như mới)\n' ||
         E'**Tình trạng vận hành và van xả áp của nồi?** (Ví dụ: Lên áp nhanh van xả an toàn hoạt động tốt, Chạy êm không xì hơi, Màn hình hiển thị rõ mọi nút nhạy, Chưa kiểm tra gần đây)\n' ||
         E'**Dung tích của nồi áp suất điện là bao nhiêu lít?** (Ví dụ: 3 - 4 lít, 5 lít gia đình, 6 lít cỡ lớn, Trên 6 lít)\n' ||
         E'**Kiểu điều khiển và chất liệu lòng nồi?** (Ví dụ: Điện tử cảm ứng đa chế độ, Núm vặn cơ dễ sử dụng, Lòng nồi hợp kim chống dính dày, Lòng nồi inox 304 cao cấp)'),

        ('Lò vi sóng',
         E'**Tần suất và cường độ sử dụng thực tế của Lò vi sóng?** (Ví dụ: Hâm nóng thức ăn hằng ngày, Dùng ít 2-3 lần/tuần, Mới dùng lướt vài lần, Ít dùng để bếp)\n' ||
         E'**Tình trạng ngoại quan và khoang lò đi kèm?** (Ví dụ: Khoang lò sạch không gỉ sét đủ đĩa xoay thủy tinh + vòng xoay, Ngoại hình đẹp 95%, Có xước nhẹ mặt ngoài, Fullbox đủ phụ kiện)\n' ||
         E'**Tình trạng vận hành thực tế của Lò vi sóng?** (Ví dụ: Làm nóng nhanh đĩa xoay êm không đánh lửa, Hoạt động ổn định mọi mức công suất, Đèn khoang lò sáng rõ, Chưa test chế độ nướng)\n' ||
         E'**Dung tích khoang lò vi sóng là bao nhiêu lít?** (Ví dụ: 20 lít tiêu chuẩn, 23 - 25 lít gia đình, 28 - 32 lít cỡ lớn, Âm tủ cao cấp)\n' ||
         E'**Chức năng và bảng điều khiển của lò vi sóng?** (Ví dụ: Chỉ vi sóng hâm/rã đông núm vặn cơ, Vi sóng có nướng bảng điều khiển điện tử, Công nghệ Inverter không đĩa xoay, Điện tử đa thực đơn tự động)'),

        ('Lò nướng',
         E'**Tần suất và cường độ sử dụng thực tế của Lò nướng?** (Ví dụ: Nướng bánh/đồ ăn 1-2 lần/tuần, Mới dùng lướt vài lần, Dùng thường xuyên, Ít sử dụng cất tủ)\n' ||
         E'**Tình trạng ngoại quan và khay nướng đi kèm?** (Ví dụ: Khoang lò sạch đẹp đủ khay nướng + vỉ + xiên quay + tay cầm, Kính cửa trong suốt không nứt, Có vết bám nhẹ do sử dụng, Fullbox)\n' ||
         E'**Tình trạng vận hành thực tế của Lò nướng?** (Ví dụ: Nhiệt chuẩn lên đều thanh nhiệt sáng tốt, Quạt đối lưu chạy êm, Đèn lò và hẹn giờ hoạt động tốt, Chưa kiểm tra gần đây)\n' ||
         E'**Dung tích khoang lò nướng là bao nhiêu lít?** (Ví dụ: Nhỏ 20 - 30 lít, Gia đình 35 - 45 lít, Cỡ lớn 50 - 65 lít, Lò nướng âm tủ trên 65 lít)\n' ||
         E'**Tính năng gia nhiệt và điều khiển của lò nướng?** (Ví dụ: Lửa trên/dưới độc lập có quạt đối lưu, Núm vặn cơ dễ chỉnh nhiệt, Điều khiển điện tử cảm ứng chính xác, Có xiên quay gà nguyên con)'),

        ('Bếp từ',
         E'**Tần suất và cường độ sử dụng thực tế của Bếp từ?** (Ví dụ: Nấu ăn hằng ngày gia đình, Dùng ít 2-3 lần/tuần, Mới dùng lướt vài lần, Ít dùng để dự phòng)\n' ||
         E'**Tình trạng mặt kính và ngoại quan của Bếp từ?** (Ví dụ: Mặt kính nguyên vẹn không nứt vỡ đẹp 98%, Có vết xước mảnh nhẹ trên kính do nồi, Viền inox chắc chắn sạch sẽ, Fullbox đủ phụ kiện)\n' ||
         E'**Tình trạng vận hành thực tế của Bếp từ?** (Ví dụ: Bắt nồi nhanh cảm ứng nhạy quạt tản nhiệt êm, Hoạt động tốt mọi vùng nấu không báo lỗi, Quạt tản nhiệt hơi ồn nhẹ khi nấu công suất cao, Chưa test lại)\n' ||
         E'**Số vùng nấu và kiểu lắp đặt của bếp từ?** (Ví dụ: Bếp từ đơn dương 2000W, Bếp từ đôi lắp âm/dương 4000W, Bếp từ 3 vùng nấu Châu Âu, Bếp từ 4 vùng nấu cao cấp)\n' ||
         E'**Chất liệu mặt kính và tính năng hỗ trợ nấu?** (Ví dụ: Kính Schott Ceran / EuroKera chịu lực, Kính Ceramic bền đẹp, Có Inverter + Booster nấu nhanh + khóa trẻ em, Phím cảm ứng trượt Slider)'),

        ('Bếp hồng ngoại',
         E'**Tần suất và cường độ sử dụng thực tế của Bếp hồng ngoại?** (Ví dụ: Dùng hằng ngày, Dùng ít ăn lẩu/nướng cuối tuần, Mới dùng lướt vài lần, Ít dùng cất hộp)\n' ||
         E'**Tình trạng mặt kính và ngoại quan của Bếp hồng ngoại?** (Ví dụ: Mặt kính sáng đẹp không nứt vỡ, Có vết ố mờ nhẹ ở vùng nhiệt, Đủ vỉ nướng đi kèm, Fullbox)\n' ||
         E'**Tình trạng vận hành thực tế của Bếp hồng ngoại?** (Ví dụ: Mâm nhiệt đỏ đều nóng nhanh quạt chạy êm, Cảm ứng/núm xoay nhạy không lỗi, Hoạt động ổn định mọi mức nhiệt, Chưa kiểm tra gần đây)\n' ||
         E'**Số vùng nấu và công suất của bếp?** (Ví dụ: Bếp đơn 2000W, Bếp đôi 4000W lắp âm/dương, Bếp đôi kết hợp 1 từ 1 hồng ngoại, Bếp 3 vùng nấu)\n' ||
         E'**Kiểu bảng điều khiển và tính năng an toàn?** (Ví dụ: Cảm ứng điện tử màn hình LED, Núm vặn cơ kết hợp phím bấm, Có hẹn giờ + khóa trẻ em + cảnh báo mặt bếp nóng, Dùng được mọi loại nồi)'),

        ('Máy rửa bát',
         E'**Tần suất và cường độ sử dụng thực tế của Máy rửa bát?** (Ví dụ: Rửa hằng ngày 1 mẻ/ngày, Dùng 2-3 lần/tuần, Mới dùng lướt ít lần, Dùng gia đình đông người)\n' ||
         E'**Tình trạng ngoại quan và giàn rửa bên trong?** (Ví dụ: Vỏ đẹp không móp đủ 2-3 giàn rửa + giỏ đũa + ống cấp xả, Khoang inox sáng sạch không gỉ, Trầy nhẹ bên ngoài, Như mới full phụ kiện)\n' ||
         E'**Tình trạng vận hành thực tế của Máy rửa bát?** (Ví dụ: Rửa sạch sấy khô êm ái không rò nước, Hoạt động ổn định mọi chương trình rửa, Bảng điều khiển nhạy rõ nét, Đã tháo sẵn chờ lắp)\n' ||
         E'**Sức chứa của máy rửa bát là bao nhiêu bộ đồ ăn?** (Ví dụ: Mini để bàn 6 - 8 bộ, Độc lập 12 - 13 bộ, Độc lập 14 - 15 bộ, Âm tủ toàn phần/bán phần)\n' ||
         E'**Công nghệ sấy và số giàn rửa của máy?** (Ví dụ: Sấy hé cửa tự động, Sấy Zeolith / khí nóng khô ráo, 3 giàn rửa rộng rãi có rửa nước nóng diệt khuẩn, 2 giàn rửa tiêu chuẩn)'),

        ('Máy lọc nước gia đình',
         E'**Tần suất và cường độ sử dụng thực tế của Máy lọc nước?** (Ví dụ: Dùng nước uống hằng ngày cho gia đình, Dùng ít cho căn hộ nhỏ, Mới lắp dùng lướt vài tháng, Ít dùng để dự phòng)\n' ||
         E'**Tình trạng ngoại quan và phụ kiện đi kèm?** (Ví dụ: Tủ kính cường lực đẹp 98% đủ vòi inox + bình áp + dây cấp, Dạng để gầm tủ gọn gàng đủ phụ kiện, Vỏ có trầy nhẹ, Như mới)\n' ||
         E'**Tình trạng vận hành thực tế của Máy lọc nước?** (Ví dụ: Lọc nước ngon bơm chạy êm tự ngắt tốt, Chế độ nóng lạnh hoạt động nhanh ổn định, Nước chảy hơi chậm cần thay lõi lọc, Đã tháo sẵn)\n' ||
         E'**Loại công nghệ lọc và tính năng của máy lọc nước?** (Ví dụ: Máy lọc nước RO tiêu chuẩn, Máy lọc nước RO nóng lạnh nguội, Bộ lọc Nano / UF không dùng điện, Máy lọc nước ion kiềm)\n' ||
         E'**Số cấp lõi lọc và tình trạng lõi hiện tại?** (Ví dụ: 7 - 8 lõi mới thay dưới 6 tháng, 9 - 10 lõi còn tốt, Cần thay bộ lõi thô định kỳ, Đủ màng RO chính hãng)'),

        ('Máy hút bụi thông thường',
         E'**Tần suất và cường độ sử dụng thực tế của Máy hút bụi?** (Ví dụ: Dùng dọn nhà 2-3 lần/tuần, Dùng hằng ngày, Mới dùng lướt vài lần, Ít dùng cất kho)\n' ||
         E'**Tình trạng ngoại quan và bộ đầu hút đi kèm?** (Ví dụ: Đẹp 98% đủ đầu hút sàn + khe + chổi + ống nối, Hộp bụi và màng lọc HEPA sạch sẽ, Vỏ có trầy nhẹ do va chạm, Fullbox đủ phụ kiện)\n' ||
         E'**Tình trạng vận hành và lực hút/pin hiện tại?** (Ví dụ: Lực hút mạnh chạy êm không nóng máy, Pin cầm tay còn tốt chạy 30-45 phút, Hoạt động ổn định mọi mức hút, Pin giảm nhẹ theo thời gian)\n' ||
         E'**Kiểu dáng và nguồn điện của máy hút bụi?** (Ví dụ: Cầm tay không dây dùng pin sạc, Dạng hộp kéo có dây điện công suất lớn, Dạng đứng 2 trong 1, Máy hút bụi lau nhà cầm tay)\n' ||
         E'**Công suất hút và bộ lọc của máy?** (Ví dụ: Công suất 1600W - 2200W cực mạnh, Lực hút lớn có lọc HEPA mịn, Có đèn LED soi bụi trên sàn, Có hộp chứa bụi không dùng túi)'),

        ('Robot hút bụi / Lau nhà',
         E'**Tần suất và cường độ sử dụng thực tế của Robot hút bụi?** (Ví dụ: Chạy tự động hằng ngày, Chạy 2-3 lần/tuần, Mới dùng lướt vài lần, Ít dùng để dock sạc)\n' ||
         E'**Tình trạng ngoại quan và phụ kiện đi kèm?** (Ví dụ: Đẹp 98% đủ dock sạc + chổi cạnh + giẻ lau + hộp nước, Có trầy nhẹ ở cản trước, Kèm thêm bộ lọc/giẻ dự phòng, Fullbox như mới)\n' ||
         E'**Tình trạng vận hành, cảm biến và pin của Robot?** (Ví dụ: Quét bản đồ nhanh tự về dock sạc pin còn khỏe, Hút sạch lau êm kết nối app ổn định, Pin đủ chạy 1 lượt căn hộ, Cần thay chổi/giẻ mới)\n' ||
         E'**Tính năng của trạm sạc (Dock) đi kèm Robot?** (Ví dụ: Trạm sạc đa năng tự giặt giẻ + sấy khô + hút rác, Trạm tự đổ rác tự động, Dock sạc cơ bản gọn nhẹ, Có cấp xả nước tự động)\n' ||
         E'**Công nghệ điều hướng và lực hút của Robot?** (Ví dụ: Cảm biến Laser LiDAR vẽ bản đồ đa tầng, Camera AI tránh vật cản thông minh, Lực hút mạnh 5000Pa - 10000Pa lau xoay, Lau rung tiêu chuẩn)'),

        ('Quạt máy',
         E'**Tần suất và cường độ sử dụng thực tế của Quạt máy?** (Ví dụ: Dùng hằng ngày mùa nóng, Dùng ít trong phòng máy lạnh, Mới dùng lướt vài lần, Ít dùng cất kho)\n' ||
         E'**Tình trạng ngoại quan và phụ kiện đi kèm?** (Ví dụ: Đẹp 98% lồng quạt sạch không gỉ đủ remote zin, Cánh quạt nguyên vẹn thân chắc chắn, Có trầy nhẹ ở chân đế, Fullbox)\n' ||
         E'**Tình trạng vận hành thực tế của Quạt máy?** (Ví dụ: Chạy siêu êm không rung lắc đảo gió mượt, Hoạt động tốt mọi tốc độ gió, Có tiếng nhẹ ở tốc độ cao nhất, Mọi nút bấm/remote nhạy)\n' ||
         E'**Loại quạt và động cơ của sản phẩm?** (Ví dụ: Quạt đứng động cơ DC Inverter siêu êm, Quạt đứng động cơ bạc đạn tiêu chuẩn, Quạt điều hòa hơi nước, Quạt không cánh / quạt tháp)\n' ||
         E'**Số cánh quạt và tính năng điều khiển?** (Ví dụ: 5 - 7 cánh gió êm có remote + hẹn giờ, 3 cánh gió mạnh phím bấm cơ, Có chế độ gió tự nhiên/gió ngủ, Có tích hợp pin sạc tích điện)'),

        ('Máy lọc không khí',
         E'**Tần suất và cường độ sử dụng thực tế của Máy lọc không khí?** (Ví dụ: Bật buổi tối trong phòng ngủ, Bật liên tục hằng ngày, Mới dùng lướt vài lần, Ít dùng cất hộp)\n' ||
         E'**Tình trạng ngoại quan và màng lọc đi kèm?** (Ví dụ: Vỏ trắng đẹp 98% màng lọc HEPA còn mới sạch, Ngoại hình đẹp đủ dây nguồn/remote, Màng lọc đã dùng cần thay mới sớm, Fullbox)\n' ||
         E'**Tình trạng vận hành và cảm biến bụi?** (Ví dụ: Chạy siêu êm cảm biến bụi mịn PM2.5 nhạy, Kết nối app/chế độ tự động hoạt động tốt, Tạo ẩm/ion hoạt động bình thường, Quạt hơi ồn ở mức Turbo)\n' ||
         E'**Diện tích phòng phù hợp của máy lọc không khí?** (Ví dụ: Phòng nhỏ dưới 25 m², Phòng vừa 25 - 45 m², Phòng lớn 45 - 65 m², Không gian rộng trên 65 m²)\n' ||
         E'**Tính năng tích hợp nổi bật của máy?** (Ví dụ: Lọc bụi mịn HEPA + khử mùi than hoạt tính, Có công nghệ diệt khuẩn Plasmacluster / Ion âm, Tích hợp bù ẩm hoặc bắt muỗi, Kết nối điều khiển qua điện thoại)'),

        ('Máy hút ẩm',
         E'**Tần suất và cường độ sử dụng thực tế của Máy hút ẩm?** (Ví dụ: Chỉ dùng mùa nồm ẩm 1-2 tháng/năm, Dùng thường xuyên cho phòng kín, Mới dùng lướt vài lần, Ít sử dụng)\n' ||
         E'**Tình trạng ngoại quan và bình chứa nước?** (Ví dụ: Đẹp 98% bình nước trong sạch không nứt đủ ống thoát liên tục, Bánh xe di chuyển mượt màng lọc sạch, Trầy nhẹ vỏ ngoài, Fullbox)\n' ||
         E'**Tình trạng vận hành thực tế của Máy hút ẩm?** (Ví dụ: Hút ẩm nhanh block êm tự ngắt khi đầy nước, Hoạt động ổn định cảm biến độ ẩm chuẩn, Chế độ sấy quần áo hoạt động tốt, Chưa test gần đây)\n' ||
         E'**Công suất hút ẩm của máy là bao nhiêu lít/ngày?** (Ví dụ: Mini 10 - 12 lít/ngày, Gia đình 16 - 20 lít/ngày, Công suất lớn 25 - 30 lít/ngày, Trên 30 lít/ngày)\n' ||
         E'**Tính năng bổ sung đi kèm máy hút ẩm?** (Ví dụ: Hút ẩm + sấy khô quần áo, Tích hợp lọc không khí HEPA / Ion, Có hẹn giờ & kết nối Wifi, Tiêu chuẩn dễ sử dụng)'),

        ('Máy nước nóng',
         E'**Tần suất và cường độ sử dụng thực tế của Máy nước nóng?** (Ví dụ: Dùng hằng ngày gia đình, Dùng ít vào mùa lạnh, Mới dùng lướt vài tháng, Đã tháo xuống do chuyển nhà)\n' ||
         E'**Tình trạng ngoại quan và phụ kiện đi kèm?** (Ví dụ: Vỏ đẹp 98% sạch sẽ kèm vòi sen/giá treo/dây cấp, Bình đẹp không rỉ nước không ố vàng, Trầy nhẹ vỏ ngoài, Fullbox)\n' ||
         E'**Tình trạng vận hành và chống giật ELCB?** (Ví dụ: Nước nóng nhanh chống giật ELCB hoạt động tốt, Giữ nhiệt lâu chạy êm không rò rỉ, Đã bảo dưỡng vệ sinh thanh đốt, Đã tháo sẵn chưa test lại)\n' ||
         E'**Loại máy trực tiếp hay gián tiếp và dung tích bình chứa?** (Ví dụ: Bình gián tiếp 15 lít, Bình gián tiếp 20 - 30 lít, Máy trực tiếp có bơm trợ lực êm, Máy trực tiếp không bơm)\n' ||
         E'**Công nghệ an toàn và bảng điều khiển của máy?** (Ví dụ: Bình tráng men Titan + ELCB chống giật, Có màn hình LED hiển thị nhiệt độ, Nút vặn chỉnh nhiệt vô cấp, Tích hợp vòi sen kháng khuẩn)'),

        ('Máy xay sinh tố',
         E'**Tần suất và cường độ sử dụng thực tế của Máy xay sinh tố?** (Ví dụ: Dùng 2-3 lần/tuần, Mới dùng lướt vài lần, Dùng hằng ngày, Ít dùng cất tủ)\n' ||
         E'**Tình trạng ngoại quan, cối xay và lưỡi dao?** (Ví dụ: Đẹp 98% đủ cối lớn + cối xay khô lưỡi dao sắc bén, Cối thủy tinh/nhựa nguyên vẹn không nứt, Cối hơi mờ nhẹ do sử dụng, Fullbox)\n' ||
         E'**Tình trạng vận hành thực tế của Máy xay sinh tố?** (Ví dụ: Motor khỏe xay nhuyễn đá chạy êm không khét, Hoạt động tốt mọi tốc độ và nút nhồi, Khóa an toàn hoạt động tốt, Chưa kiểm tra gần đây)\n' ||
         E'**Loại máy xay và chất liệu cối xay?** (Ví dụ: Máy xay sinh tố đa năng cối thủy tinh, Máy xay cối nhựa cao cấp chống vỡ, Máy xay nấu sữa hạt đa năng, Máy xay cầm tay gọn nhẹ)\n' ||
         E'**Công suất động cơ và số lượng cối đi kèm?** (Ví dụ: 350W - 500W tiêu chuẩn 2 cối, 600W - 1000W xay đá khỏe 2-3 cối, Trên 1000W công suất công nghiệp/sữa hạt, 1 cối chính)'),

        ('Bình đun siêu tốc',
         E'**Tần suất và cường độ sử dụng thực tế của Bình đun siêu tốc?** (Ví dụ: Đun nước hằng ngày, Dùng ít, Mới dùng lướt vài lần, Ít dùng để dự phòng)\n' ||
         E'**Tình trạng ngoại quan và ruột bình?** (Ví dụ: Ruột inox 304 sáng sạch không đóng cặn đủ đế tiếp điện, Ngoại hình đẹp 98%, Có bám cặn nhẹ dưới đáy, Fullbox như mới)\n' ||
         E'**Tình trạng vận hành thực tế của Bình đun siêu tốc?** (Ví dụ: Đun sôi nhanh tự ngắt chuẩn không rò nước, Đèn báo sáng tốt nắp bật mượt, Hoạt động bình thường, Chưa kiểm tra gần đây)\n' ||
         E'**Dung tích và chất liệu thân bình?** (Ví dụ: 1.5 - 1.7 lít inox 2 lớp cách nhiệt, 1.7 - 1.8 lít thủy tinh có đèn LED, 1.5 - 1.8 lít nhựa/inox tiêu chuẩn, Bình có chỉnh nhiệt độ pha trà/sữa)\n' ||
         E'**Công suất đun và tính năng an toàn?** (Ví dụ: 1800W - 2200W đun siêu nhanh tự ngắt khi cạn nước, 1500W tiêu chuẩn bền bỉ, Có giữ ấm nhiệt độ, Đế xoay 360 độ Strix bền bỉ)'),

        ('Bình thủy điện',
         E'**Tần suất và cường độ sử dụng thực tế của Bình thủy điện?** (Ví dụ: Cắm giữ ấm hằng ngày pha trà/sữa, Dùng ít, Mới dùng lướt vài lần, Ít dùng cất tủ)\n' ||
         E'**Tình trạng ngoại quan và ruột bình?** (Ví dụ: Ruột bình chống dính/inox sạch đẹp không gỉ đủ dây nguồn, Vỏ ngoài đẹp 95%, Có vết cặn khoáng nhẹ, Fullbox)\n' ||
         E'**Tình trạng vận hành và chế độ rót nước?** (Ví dụ: Đun sôi giữ nhiệt tốt bơm điện rót êm, Khóa an toàn trẻ em hoạt động tốt, Đèn hiển thị rõ nét, Chưa kiểm tra gần đây)\n' ||
         E'**Dung tích của bình thủy điện là bao nhiêu lít?** (Ví dụ: 2.2 - 3 lít, 3.5 - 4 lít gia đình, 4.5 - 5 lít cỡ lớn, Trên 5 lít)\n' ||
         E'**Các mức giữ nhiệt và cách lấy nước?** (Ví dụ: Chọn nhiều mức nhiệt 60-80-90-98°C bơm điện tử, Giữ ấm 1 mức bơm điện + chạm cốc, Có chế độ khử clo/hẹn giờ đun lại, Bơm cơ kết hợp điện)'),

        ('Bàn ủi / Bàn là',
         E'**Tần suất và cường độ sử dụng thực tế của Bàn ủi?** (Ví dụ: Ủi đồ 2-3 lần/tuần, Dùng hằng ngày, Mới dùng lướt vài lần, Ít sử dụng)\n' ||
         E'**Tình trạng ngoại quan và mặt đế bàn ủi?** (Ví dụ: Mặt đế chống dính/Ceramic trượt mượt không trầy cháy, Đủ phụ kiện giá treo/cốc châm nước, Ngoại hình đẹp 95%, Fullbox)\n' ||
         E'**Tình trạng vận hành thực tế của Bàn ủi?** (Ví dụ: Nóng nhanh phun hơi mạnh không rò nước, Điều chỉnh nhiệt chuẩn tự ngắt tốt, Hoạt động ổn định, Chưa test gần đây)\n' ||
         E'**Loại bàn ủi và công suất của sản phẩm?** (Ví dụ: Bàn ủi hơi nước đứng có cây treo, Bàn ủi hơi nước cầm tay du lịch, Bàn ủi hơi nước đế Ceramic 2000W - 2400W, Bàn ủi khô truyền thống)\n' ||
         E'**Tính năng hỗ trợ nổi bật?** (Ví dụ: Có chế độ tự làm sạch chống đóng cặn, Phun hơi tăng cường ủi đồ dày, Chống nhỏ giọt + tự ngắt an toàn, Tiêu chuẩn dễ sử dụng)'),

        ('Giàn phơi thông minh',
         E'**Tần suất và cường độ sử dụng thực tế của Giàn phơi thông minh?** (Ví dụ: Dùng phơi đồ hằng ngày, Dùng ít ở ban công chung cư, Mới lắp dùng lướt, Đã tháo gọn chờ lắp mới)\n' ||
         E'**Tình trạng ngoại quan và bộ phụ kiện lắp đặt?** (Ví dụ: Thanh phơi nhôm đẹp không cong vênh đủ bộ tời + cáp + puly, Đủ móc định vị chống bay đồ, Có xước nhẹ do sử dụng, Như mới)\n' ||
         E'**Tình trạng vận hành thực tế của Giàn phơi?** (Ví dụ: Nâng hạ trơn tru nhẹ nhàng cáp không sờn, Motor/remote điện tử hoạt động êm nhạy, Hơi rít nhẹ cần tra dầu, Đã tháo sẵn)\n' ||
         E'**Loại cơ chế vận hành của giàn phơi thông minh?** (Ví dụ: Giàn phơi quay tay gắn trần, Giàn phơi điều khiển điện tử có remote, Giàn phơi gắn tường xếp gọn, Giàn phơi điện có đèn sấy/khử khuẩn)\n' ||
         E'**Số thanh phơi và chất liệu hợp kim?** (Ví dụ: 2 thanh nhôm hợp kim chịu lực tốt, 4 thanh đa năng phơi cả chăn ga, Cáp lụa inox 304 chống gỉ, Chất liệu inox tiêu chuẩn)'),

        ('Sofa / Ghế dài',
         E'**Tần suất và cường độ sử dụng thực tế của Sofa?** (Ví dụ: Dùng tiếp khách gia đình hằng ngày, Dùng ít giữ gìn rất kỹ, Mới mua ít ngồi còn như mới, Đặt ở văn phòng/studio)\n' ||
         E'**Tình trạng ngoại quan và phụ kiện đi kèm?** (Ví dụ: Bề mặt đẹp 95-98% không rách không ố kèm đủ gối tựa + đôn, Đệm ngồi căng êm không xẹp lún, Có vết xước/mờ nhẹ nhỏ, Đã vệ sinh giặt sạch)\n' ||
         E'**Tình trạng kết cấu khung và độ êm của Sofa?** (Ví dụ: Khung gỗ chắc chắn không ọp ẹp không mối mọt, Đệm mút đàn hồi tốt lò xo êm, Chân ghế vững chắc không lung lay, Đã bọc lại vỏ mới)\n' ||
         E'**Kiểu dáng và số chỗ ngồi thiết kế của Sofa?** (Ví dụ: Sofa băng 2-3 chỗ gọn gàng, Sofa góc chữ L rộng rãi, Sofa giường (Sofa Bed) gập mở đa năng, Bộ sofa kèm ghế đơn + đôn)\n' ||
         E'**Chất liệu bọc và khung chính của Sofa?** (Ví dụ: Da bò thật / Da Microfiber cao cấp, Da công nghiệp PU dễ lau chùi, Vải nỉ / Vải bố thoáng mát tháo giặt được, Khung gỗ sồi/tần bì tự nhiên)'),

        ('Bàn ăn',
         E'**Tần suất và cường độ sử dụng thực tế của Bàn ăn?** (Ví dụ: Dùng ăn cơm gia đình hằng ngày, Dùng ít giữ gìn kỹ, Mới dùng lướt vài tháng, Đặt ở căn hộ mẫu ít dùng)\n' ||
         E'**Tình trạng ngoại quan và số ghế đi kèm?** (Ví dụ: Mặt bàn đẹp 95-98% không trầy xước kèm đủ 4 hoặc 6 ghế, Chỉ bán riêng bàn không kèm ghế, Có vết xước nhỏ ở cạnh, Rất sạch đẹp)\n' ||
         E'**Tình trạng kết cấu khung chân của Bàn ăn?** (Ví dụ: Khung chân cực kỳ chắc chắn không lung lay không mối mọt, Bản lề mở rộng thông minh trơn tru, Ghế ngồi vững không ọp ẹp, Đã siết ốc chắc chắn)\n' ||
         E'**Kiểu dáng và sức chứa của bộ bàn ăn?** (Ví dụ: Bộ bàn ăn 4 ghế gọn gàng, Bộ bàn ăn 6 ghế gia đình, Bộ bàn ăn 8 ghế cỡ lớn, Bàn ăn thông minh gấp gọn/mở rộng)\n' ||
         E'**Chất liệu mặt bàn và khung chân?** (Ví dụ: Mặt đá Ceramic chống xước chân sắt sơn tĩnh điện, Gỗ tự nhiên sồi/xoan đào/óc chó nguyên khối, Gỗ công nghiệp MDF phủ melamine, Mặt kính cường lực)'),

        ('Tủ quần áo',
         E'**Tần suất và cường độ sử dụng thực tế của Tủ quần áo?** (Ví dụ: Dùng đựng đồ gia đình hằng ngày, Dùng ở phòng phụ ít mở, Mới dùng lướt vài tháng, Chuyển nhà cần thanh lý)\n' ||
         E'**Tình trạng ngoại quan và phụ kiện đi kèm?** (Ví dụ: Bề mặt đẹp 95% đủ thanh treo + ngăn kéo + tay nắm + gương, Không trầy xước không ẩm mốc, Có vết xước nhẹ ở góc, Sạch sẽ không mùi)\n' ||
         E'**Tình trạng bản lề, ray trượt và kết cấu tủ?** (Ví dụ: Cánh mở đóng êm bản lề giảm chấn chắc chắn, Cửa lùa trượt nhẹ không kẹt ray, Kết cấu vững không cong vênh mối mọt, Ray ngăn kéo trơn tru)\n' ||
         E'**Kiểu dáng và số cánh thiết kế của tủ?** (Ví dụ: Tủ 2 cánh mở gọn nhẹ, Tủ 3-4 cánh gia đình có ngăn kéo, Tủ cửa lùa tiết kiệm diện tích, Tủ cánh kính/kết hợp kệ trang trí)\n' ||
         E'**Chất liệu chính của tủ quần áo?** (Ví dụ: Gỗ công nghiệp MDF lõi xanh chống ẩm, Gỗ tự nhiên sồi/xoan đào, Nhựa Đài Loan / Ecoplast chống nước, Tủ khung sắt sơn tĩnh điện)'),

        ('Khung giường',
         E'**Tần suất và cường độ sử dụng thực tế của Khung giường?** (Ví dụ: Dùng phòng ngủ chính hằng ngày, Đặt phòng khách/phòng phụ ít nằm, Mới dùng lướt vài tháng, Chuyển nhà thanh lý)\n' ||
         E'**Tình trạng ngoại quan và phụ kiện đi kèm?** (Ví dụ: Bề mặt đẹp 95-98% đủ dát giường + thanh đỡ + ốc vít, Có trầy nhẹ ở chân giường, Không ẩm mốc không nứt vỡ, Kèm tab đầu giường)\n' ||
         E'**Tình trạng kết cấu chịu lực của Khung giường?** (Ví dụ: Khung cực kỳ chắc chắn không kêu cót két khi nằm, Không mối mọt không cong vênh, Ngăn kéo gầm giường trượt êm, Đã tháo gọn dễ vận chuyển)\n' ||
         E'**Kiểu thiết kế công năng của giường?** (Ví dụ: Giường có hộc kéo chứa đồ tiện lợi, Giường hộp kiểu Nhật tối giản, Giường đầu bọc nệm/da sang trọng, Giường khung tiêu chuẩn có chân thoáng)\n' ||
         E'**Chất liệu chính của khung giường?** (Ví dụ: Gỗ tự nhiên sồi/tần bì/xoan đào, Gỗ công nghiệp MDF lõi xanh chống ẩm, Khung sắt sơn tĩnh điện dày dặn, Bọc da/nỉ cao cấp)'),

        ('Nệm / Đệm',
         E'**Tần suất và cường độ sử dụng thực tế của Nệm?** (Ví dụ: Dùng phòng ngủ hằng ngày có bọc ga bảo vệ, Đặt phòng phụ ít nằm, Mới nằm lướt vài lần, Rất giữ gìn sạch sẽ)\n' ||
         E'**Tình trạng ngoại quan và lớp áo bọc nệm?** (Ví dụ: Sạch đẹp 95-98% không ố vàng không mùi hôi, Áo nệm nguyên vẹn không rách khóa kéo tốt, Có vết mờ nhẹ đã vệ sinh sạch, Kèm ga chống thấm)\n' ||
         E'**Tình trạng độ đàn hồi thực tế của Nệm?** (Ví dụ: Đàn hồi cực tốt không xẹp lún không trũng giữa, Lò xo êm không kêu khi xoay người, Mặt nệm phẳng đều nâng đỡ tốt, Hơi mềm nhẹ ở mép)\n' ||
         E'**Kiểu thiết kế của nệm?** (Ví dụ: Nệm nguyên tấm cao cấp, Nệm gấp 3 gọn nhẹ dễ di chuyển, Nệm lò xo túi độc lập, Nệm cuộn Foam hiện đại)\n' ||
         E'**Chất liệu ruột nệm?** (Ví dụ: Cao su thiên nhiên 100%, Cao su non / Memory Foam thoáng khí, Lò xo túi độc lập bọc vải gấm, Bông ép kháng khuẩn cứng vừa)'),

        ('Bàn làm việc',
         E'**Tần suất và cường độ sử dụng thực tế của Bàn làm việc?** (Ví dụ: Dùng làm việc tại nhà hằng ngày, Dùng ít, Mới dùng lướt vài tháng, Thanh lý văn phòng)\n' ||
         E'**Tình trạng ngoại quan và phụ kiện đi kèm?** (Ví dụ: Mặt bàn phẳng đẹp 95-98% không phồng rộp, Có khay đi dây/hộc tủ/kệ sách liền bàn, Xước nhẹ trên mặt bàn, Rất sạch đẹp)\n' ||
         E'**Tình trạng kết cấu khung chân của Bàn làm việc?** (Ví dụ: Khung chắc chắn không rung lắc khi gõ phím, Động cơ nâng hạ (nếu có) chạy êm mượt, Ngăn kéo trượt nhẹ không kẹt, Đủ ốc vít)\n' ||
         E'**Kiểu dáng và công năng của bàn làm việc?** (Ví dụ: Bàn chữ nhật tối giản chân sắt, Bàn nâng hạ chiều cao thông minh, Bàn góc chữ L rộng rãi, Bàn liền kệ sách / hộc tủ kéo)\n' ||
         E'**Chất liệu mặt bàn và chân bàn?** (Ví dụ: Gỗ MDF lõi xanh phủ Melamine chân sắt sơn tĩnh điện, Gỗ tự nhiên sồi/cao su ghép thanh, Khung thép chữ Z/K gaming chắc chắn, Gỗ công nghiệp tiêu chuẩn)'),

        ('Ghế công thái học / Ghế xoay',
         E'**Tần suất và cường độ sử dụng thực tế của Ghế?** (Ví dụ: Ngồi làm việc hằng ngày 6-8 tiếng, Dùng ít buổi tối, Mới dùng lướt vài tháng, Thanh lý văn phòng)\n' ||
         E'**Tình trạng ngoại quan, lưới và đệm ngồi?** (Ví dụ: Lưới căng đẹp không rách không chùng đệm êm, Tay vịn và tựa đầu sạch đẹp không bong tróc, Trầy nhẹ ở chân xoay, Như mới)\n' ||
         E'**Tình trạng piston nâng hạ, ngả lưng và bánh xe?** (Ví dụ: Piston nâng hạ êm không tụt khóa ngả lưng chắc chắn, Bánh xe lăn mượt không kẹt không ồn, Mọi cần gạt hoạt động tốt, Hơi kêu nhẹ khi ngả)\n' ||
         E'**Các tính năng công thái học của ghế?** (Ví dụ: Tựa đầu 2D/3D + tựa thắt lưng độc lập + tay vịn 3D/4D, Có gác chân kéo gọn ngả 135-150 độ, Ghế xoay lưới văn phòng tiêu chuẩn, Ghế giám đốc bọc da)\n' ||
         E'**Chất liệu lưng ghế và chân ghế?** (Ví dụ: Full lưới thoáng khí chân hợp kim nhôm đúc, Lưng lưới đệm mút đúc chân thép mạ crom, Bọc da PU cao cấp chân nhựa chịu lực, Lưới cao cấp nhập khẩu)')
    ) AS t(item_name, tpl_text)
    LOOP
        FOR v_item IN
            SELECT id, category_id FROM items
            WHERE lower(btrim(name)) = lower(rec.item_name)
              AND is_selectable = TRUE
        LOOP
            IF NOT EXISTS (
                SELECT 1 FROM category_question_templates
                WHERE category_id = v_item.category_id
                  AND item_id = v_item.id
            ) THEN
                INSERT INTO category_question_templates (id, category_id, item_id, template_text)
                VALUES (gen_random_uuid(), v_item.category_id, v_item.id, rec.tpl_text);
            END IF;
        END LOOP;
    END LOOP;
END $$;
