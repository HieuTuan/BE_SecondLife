-- V135: Comprehensive Demo Seed Data for Hybrid RAG 3-Tier AI Valuation
-- 1) Tier 2 (valuation_market_references): 45+ Vietnamese market benchmarks covering all 6 categories
--    and all 3 pricing regimes (STANDARD_DEPRECIATION, MARKET_INDEXED, APPRECIATING_OR_COLLECTIBLE).
-- 2) Tier 1 (posts SOLD + orders COMPLETED): 5 high-frequency demo clusters x 5 records each
--    (4 clustered real prices + 1 outlier to demonstrate IQR filtering live):
--    Tủ lạnh Panasonic 255L, Tivi Samsung 4K 55", Máy giặt LG Inverter 9kg,
--    Máy sấy Electrolux 8kg, Nồi cơm điện Cuckoo 1.8L.
-- 3) Intentionally leaves uncommon models (e.g. LG FX1411N5W) & obscure unbranded items unseeded
--    so Tier 3 (Web Grounding) and Honest Abstain (0-credit) can also be demonstrated cleanly.

-- =========================================================================
-- PART 1: TIER 2 MARKET REFERENCES (ALL 6 CATEGORIES & 3 PRICING REGIMES)
-- =========================================================================
DO $$
DECLARE
    rec RECORD;
    v_item_id UUID;
    v_cat_id UUID;
BEGIN
    FOR rec IN SELECT * FROM (VALUES
        -- BẾP & PHÒNG ĂN
        ('44444444-4444-4444-8444-444444440001'::uuid, 'Tủ lạnh', 'Samsung', 'Tủ lạnh Samsung Inverter 236L - 307L',
         'tu lanh samsung inverter 236l 256l 280l 307l ngan dong mem rt22 rt25 rt29', 9900000, 4200000, 6800000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh & thị trường đồ cũ HCM/HN', 'https://www.dienmayxanh.com/tu-lanh-samsung',
         'Dòng tủ 2 cánh Inverter phổ thông, giữ giá tốt nếu gioăng kín và đủ khay kính.'),

        ('44444444-4444-4444-8444-444444440002'::uuid, 'Tủ lạnh', 'LG', 'Tủ lạnh LG Inverter 315L - 374L ngăn đá dưới',
         'tu lanh lg inverter 315l 335l 374l ngan da duoi ltb gn-d315 gn-b315', 13500000, 5800000, 9200000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh & Nguyễn Kim', 'https://www.dienmayxanh.com/tu-lanh-lg',
         'Tủ ngăn đá dưới Inverter bền máy nén, khấu hao ~14%/năm.'),

        ('44444444-4444-4444-8444-444444440003'::uuid, 'Tủ lạnh', 'Toshiba', 'Tủ lạnh Toshiba Inverter 180L - 253L',
         'tu lanh toshiba inverter 180l 194l 233l 253l gr-rt234 gr-rt303', 8200000, 3400000, 5600000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Chợ Lớn', 'https://dienmaycholon.com/tu-lanh-toshiba',
         'Dòng tủ phổ thông phù hợp gia đình nhỏ 2-3 người.'),

        ('44444444-4444-4444-8444-444444440004'::uuid, 'Tủ lạnh', 'Sharp', 'Tủ lạnh Sharp Side by Side / 4 cánh 400L - 556L',
         'tu lanh sharp side by side 4 canh 401l 525l 556l inverter sj-fx', 17500000, 7800000, 12200000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh & thị trường VN', 'https://www.dienmayxanh.com/tu-lanh-sharp',
         'Tủ dung tích lớn 4 cánh, chi phí vận chuyển cao nên giá cũ dao động theo ngoại quan.'),

        ('44444444-4444-4444-8444-444444440005'::uuid, 'Nồi cơm điện', 'Cuckoo', 'Nồi cơm điện cao tần Cuckoo 1.8L (IH / Áp suất)',
         'noi com dien cuckoo 1.8l cao tan ih ap suat crp-pk1000s crp-g1015m', 5800000, 2200000, 3800000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh & Cuckoo VN', 'https://www.dienmayxanh.com/noi-com-dien-cuckoo',
         'Nồi Cuckoo Hàn Quốc giữ giá tốt khi lòng nồi chống dính không bong tróc và ron kín.'),

        ('44444444-4444-4444-8444-444444440006'::uuid, 'Nồi cơm điện', 'Panasonic', 'Nồi cơm điện tử Panasonic 1.8L',
         'noi com dien tu panasonic 1.8l sr-cl188 sr-cp188 sr-zg185', 2600000, 950000, 1750000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Nguyễn Kim & Điện Máy Xanh', 'https://www.nguyenkim.com/noi-com-dien-panasonic',
         'Dòng nồi điện tử gia đình phổ thông, dễ thanh khoản.'),

        ('44444444-4444-4444-8444-444444440007'::uuid, 'Nồi cơm điện', 'Sharp', 'Nồi cơm điện cơ nắp gài Sharp 1.8L',
         'noi com dien co nap gai sharp 1.8l ks-18tjv ks-n182etv', 950000, 350000, 620000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh', 'https://www.dienmayxanh.com/noi-com-dien-sharp',
         'Nồi cơ bền bỉ, phân khúc giá phổ thông sinh viên/gia đình.'),

        ('44444444-4444-4444-8444-444444440008'::uuid, 'Nồi chiên không dầu', 'Philips', 'Nồi chiên không dầu Philips 5.6L - 7.3L XXL',
         'noi chien khong dau philips hd9270 hd9280 hd9650 xxl 6.2l 7.3l', 4500000, 1600000, 2900000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh & Philips VN', 'https://www.dienmayxanh.com/noi-chien-khong-dau-philips',
         'Thương hiệu nồi chiên phổ biến nhất, giữ giá cao nếu lớp chống dính nguyên vẹn.'),

        ('44444444-4444-4444-8444-444444440009'::uuid, 'Nồi chiên không dầu', 'Lock&Lock', 'Nồi chiên không dầu Lock&Lock 5.2L - 7L',
         'noi chien khong dau locknlock lock&lock ejf351 ejf357 5.2l 5.5l 7l', 2500000, 850000, 1550000,
         'STANDARD_DEPRECIATION', 'Tham chiếu thị trường đồ gia dụng VN', 'https://www.dienmayxanh.com/noi-chien-khong-dau',
         'Phân khúc tầm trung, khấu hao nhanh hơn Philips.'),

        ('44444444-4444-4444-8444-444444440010'::uuid, 'Nồi áp suất điện', 'Bluestone', 'Nồi áp suất điện Bluestone / Philips 5L - 6L',
         'noi ap suat dien bluestone pcb-5629 philips hd2137 5l 6l', 2600000, 950000, 1750000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh', 'https://www.dienmayxanh.com/noi-ap-suat',
         'Kiểm tra độ kín gioăng cao su và van xả áp khi định giá.'),

        ('44444444-4444-4444-8444-444444440011'::uuid, 'Lò vi sóng', 'Sharp', 'Lò vi sóng Sharp / Electrolux 20L - 25L',
         'lo vi song sharp r-205vn r-g222vn electrolux emm20k22b 20l 23l 25l', 2400000, 850000, 1550000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh', 'https://www.dienmayxanh.com/lo-vi-song',
         'Bản có nướng + điện tử giá cao hơn bản cơ 200k-400k.'),

        ('44444444-4444-4444-8444-444444440012'::uuid, 'Lò nướng', 'Sanaky', 'Lò nướng Sanaky / Electrolux 35L - 50L',
         'lo nuong sanaky vh-3599s2d vh-5099s2d electrolux eot38mxb 35l 50l', 2800000, 1000000, 1850000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Chợ Lớn', 'https://dienmaycholon.com/lo-nuong',
         'Có quạt đối lưu + xiên quay và khoang sạch giữ giá tốt.'),

        ('44444444-4444-4444-8444-444444440013'::uuid, 'Bếp từ', 'Bosch', 'Bếp từ đôi Bosch / Hafele lắp âm 4000W+',
         'bep tu doi bosch ppi82560ms hafele hc-i772a schott ceran lap am', 14500000, 5800000, 9800000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Nguyễn Kim & đại lý thiết bị bếp', 'https://www.nguyenkim.com/bep-tu-bosch',
         'Mặt kính Schott Ceran không nứt vỡ là yếu tố quyết định giá trị.'),

        ('44444444-4444-4444-8444-444444440014'::uuid, 'Bếp từ', 'Sunhouse', 'Bếp từ đôi Sunhouse / Kangaroo lắp âm',
         'bep tu doi sunhouse shb9101 mama kangaroo kg498n', 5500000, 1800000, 3400000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh', 'https://www.dienmayxanh.com/bep-tu',
         'Phân khúc phổ thông dễ bán lại.'),

        ('44444444-4444-4444-8444-444444440015'::uuid, 'Bếp hồng ngoại', 'Sunhouse', 'Bếp hồng ngoại đơn / đôi Sunhouse 2000W',
         'bep hong ngoai sunhouse shd6015 shd6005 kangaroo 2000w', 1200000, 400000, 750000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh', 'https://www.dienmayxanh.com/bep-hong-ngoai',
         'Bếp đơn phổ thông dùng được mọi loại nồi.'),

        ('44444444-4444-4444-8444-444444440016'::uuid, 'Máy rửa bát', 'Bosch', 'Máy rửa bát độc lập Bosch Serie 4 / Serie 6 (13-14 bộ)',
         'may rua bat bosch serie 4 serie 6 sms4 sms6 13 bo 14 bo zeolith', 21000000, 9500000, 15500000,
         'MARKET_INDEXED', 'Tham chiếu thị trường thiết bị bếp Châu Âu tại VN', 'https://www.dienmayxanh.com/may-rua-chen-bosch',
         'Hàng nhập khẩu Đức/Châu Âu giữ giá mạnh theo nguồn cung thị trường.'),

        ('44444444-4444-4444-8444-444444440017'::uuid, 'Máy xay sinh tố', 'Philips', 'Máy xay sinh tố Philips / Panasonic cối thủy tinh 600W',
         'may xay sinh to philips hr2221 hr2223 panasonic mx-ex1561', 1500000, 500000, 950000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh', 'https://www.dienmayxanh.com/may-xay-sinh-to',
         'Cối thủy tinh nguyên vẹn, đủ 2 cối bán lại nhanh.'),

        ('44444444-4444-4444-8444-444444440018'::uuid, 'Bình đun siêu tốc', 'Philips', 'Bình đun siêu tốc Philips / Lock&Lock 1.7L inox',
         'binh dun sieu toc philips hd9350 lock&lock 1.7l 1.8l inox', 750000, 250000, 480000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh', 'https://www.dienmayxanh.com/binh-dun-sieu-toc',
         'Gia dụng nhỏ phổ thông.'),

        ('44444444-4444-4444-8444-444444440019'::uuid, 'Bàn ăn', 'Nội thất gỗ sồi', 'Bộ bàn ăn gỗ sồi / mặt đá 4 - 6 ghế',
         'bo ban an go soi mat da ceramic 4 ghe 6 ghe gia dinh', 8500000, 3200000, 5800000,
         'STANDARD_DEPRECIATION', 'Khảo sát sàn nội thất cũ HCM & Hà Nội', 'https://secondlife.vn/catalog/ban-an',
         'Giá phụ thuộc tình trạng mặt bàn, số lượng ghế đủ bộ và chất liệu gỗ/đá.'),

        -- PHÒNG KHÁCH (TIVI, SOFA, KỆ TIVI, BÀN TRÀ...)
        ('44444444-4444-4444-8444-444444440020'::uuid, 'Tivi', 'Samsung', 'Smart Tivi Samsung 4K UHD 55 inch (Crystal / QLED)',
         'tivi samsung smart 4k uhd 55 inch crystal qled ua55au ua55bu ua55cu qa55q', 12900000, 5400000, 8600000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh & Nguyễn Kim', 'https://www.dienmayxanh.com/tivi-samsung',
         'Dòng Tivi 55 inch 4K phổ biến nhất, tấm nền không sọc không đốm sáng giữ giá tốt.'),

        ('44444444-4444-4444-8444-444444440021'::uuid, 'Tivi', 'Sony', 'Google Tivi Sony Bravia 4K 55 - 65 inch',
         'tivi sony bravia 4k 55 inch 65 inch kd-55x75k kd-55x80l kd-65x80l', 16500000, 7200000, 11500000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh & Sony VN', 'https://www.dienmayxanh.com/tivi-sony',
         'Tivi Sony hình ảnh đẹp, giữ giá tốt hơn mặt bằng chung nếu nguyên zin.'),

        ('44444444-4444-4444-8444-444444440022'::uuid, 'Tivi', 'LG', 'Smart Tivi LG 4K UHD 43 - 55 inch',
         'tivi lg smart 4k 43 inch 50 inch 55 inch 43uq 55uq nanocell', 9900000, 4000000, 6800000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Chợ Lớn', 'https://dienmaycholon.com/tivi-lg',
         'Đi kèm Magic Remote chuột bay là điểm cộng lớn khi định giá.'),

        ('44444444-4444-4444-8444-444444440023'::uuid, 'Tivi', 'LG', 'Smart Tivi LG OLED 4K 55 - 65 inch (C2 / C3 / C4)',
         'tivi lg oled 4k 55 inch 65 inch oled55c2 oled55c3 oled65c3', 32000000, 16500000, 24500000,
         'MARKET_INDEXED', 'Tham chiếu thị trường Tivi OLED cao cấp VN', 'https://www.dienmayxanh.com/tivi-lg-oled',
         'Phân khúc OLED cao cấp biến động theo model mới ra mắt và số giờ chạy màn hình.'),

        ('44444444-4444-4444-8444-444444440024'::uuid, 'Sofa / Ghế dài', 'Nội thất phòng khách', 'Sofa băng 3 chỗ / Sofa góc chữ L bọc da hoặc nỉ',
         'sofa bang 3 cho sofa goc chu l boc da ni phong khach', 11000000, 3800000, 7200000,
         'STANDARD_DEPRECIATION', 'Khảo sát thị trường nội thất cũ HCM/HN', 'https://secondlife.vn/catalog/sofa',
         'Giá phụ thuộc độ mới của da/nỉ, độ đàn hồi đệm và không xẹp lún.'),

        ('44444444-4444-4444-8444-444444440025'::uuid, 'Bàn trà / Bàn sofa', 'Nội thất phòng khách', 'Bàn trà sofa mặt đá / gỗ sồi hiện đại',
         'ban tra ban sofa mat da go soi hien dai phong khach', 3200000, 1100000, 2100000,
         'STANDARD_DEPRECIATION', 'Khảo sát nội thất gia đình cũ', 'https://secondlife.vn/catalog/ban-tra',
         'Nội thất phòng khách phổ thông.'),

        -- BAN CÔNG & GIẶT GIŨ (MÁY GIẶT, MÁY SẤY, BÀN ỦI, GIÀN PHƠI)
        ('44444444-4444-4444-8444-444444440026'::uuid, 'Máy giặt', 'LG', 'Máy giặt LG Inverter cửa trước 9kg - 10kg (AI DD)',
         'may giat lg inverter cua truoc 9kg 10kg ai dd fv1409s4w fv1410s4p', 10500000, 4400000, 6800000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh & Nguyễn Kim', 'https://www.dienmayxanh.com/may-giat-lg',
         'Dòng máy giặt truyền động trực tiếp êm ái, thanh khoản cao nhất thị trường đồ cũ.'),

        ('44444444-4444-4444-8444-444444440027'::uuid, 'Máy giặt', 'Electrolux', 'Máy giặt Electrolux Inverter cửa trước 9kg - 10kg',
         'may giat electrolux inverter cua truoc 9kg 10kg ewf9024 ewf1024 ultimatecare', 11200000, 4600000, 7200000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh', 'https://www.dienmayxanh.com/may-giat-electrolux',
         'Dòng UltimateCare phổ biến, khấu hao đều ~15%/năm.'),

        ('44444444-4444-4444-8444-444444440028'::uuid, 'Máy giặt', 'Samsung', 'Máy giặt Samsung EcoBubble Inverter 9kg - 10kg',
         'may giat samsung ecobubble inverter 9kg 10kg ww90t ww10t cua truoc', 9800000, 4000000, 6300000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Chợ Lớn', 'https://dienmaycholon.com/may-giat-samsung',
         'Dòng cửa trước Inverter phổ thông.'),

        ('44444444-4444-4444-8444-444444440029'::uuid, 'Máy giặt', 'Toshiba', 'Máy giặt Toshiba cửa trên 8kg - 9kg Inverter',
         'may giat toshiba cua tren long dung 8kg 8.5kg 9kg aw-k905 aw-m905', 5600000, 2100000, 3500000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh', 'https://www.dienmayxanh.com/may-giat-toshiba',
         'Máy giặt lồng đứng bền bỉ, giá mềm cho sinh viên/nhà trọ.'),

        ('44444444-4444-4444-8444-444444440030'::uuid, 'Máy sấy', 'Electrolux', 'Máy sấy thông hơi Electrolux 7.5kg - 8.5kg',
         'may say thong hoi electrolux 7.5kg 8kg 8.5kg edv754 edv854 ultimatecare', 9500000, 4100000, 6400000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh & Electrolux VN', 'https://www.dienmayxanh.com/may-say-quan-ao-electrolux',
         'Dòng máy sấy thông hơi bán chạy nhất Việt Nam, nhu cầu cao vào mùa mưa/nồm.'),

        ('44444444-4444-4444-8444-444444440031'::uuid, 'Máy sấy', 'Electrolux', 'Máy sấy ngưng tụ Electrolux 8kg - 9kg',
         'may say ngung tu electrolux 8kg 9kg edc804 edc904', 12900000, 5600000, 8600000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh', 'https://www.dienmayxanh.com/may-say-quan-ao-electrolux',
         'Máy sấy ngưng tụ không cần ống thoát khí, giá cao hơn dòng thông hơi ~1.5-2 triệu.'),

        ('44444444-4444-4444-8444-444444440032'::uuid, 'Máy sấy', 'LG', 'Máy sấy bơm nhiệt LG Heat Pump Inverter 9kg',
         'may say bom nhiet lg heat pump heatpump inverter 9kg dvhp09b dvhp09w', 18900000, 9200000, 13800000,
         'MARKET_INDEXED', 'Tham chiếu Điện Máy Xanh & Nguyễn Kim', 'https://www.dienmayxanh.com/may-say-quan-ao-lg',
         'Công nghệ bơm nhiệt tiết kiệm điện, bảo vệ sợi vải, giữ giá tốt quanh năm.'),

        ('44444444-4444-4444-8444-444444440033'::uuid, 'Bàn ủi / Bàn là', 'Philips', 'Bàn ủi hơi nước đứng Philips 1800W - 2000W',
         'ban ui hoi nuoc dung philips gc485 gc487 ste5010', 2400000, 850000, 1500000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh', 'https://www.dienmayxanh.com/ban-ui-philips',
         'Bàn ủi hơi nước đứng tiện dụng cho gia đình & shop.'),

        ('44444444-4444-4444-8444-444444440034'::uuid, 'Giàn phơi thông minh', 'Hòa Phát', 'Giàn phơi thông minh Hòa Phát quay tay / điện tử',
         'gian phoi thong minh hoa phat quay tay dien tu 2 thanh nhom', 2200000, 750000, 1400000,
         'STANDARD_DEPRECIATION', 'Khảo sát thị trường phụ kiện ban công VN', 'https://secondlife.vn/catalog/gian-phoi',
         'Bản điều khiển điện tử có sấy có giá cao hơn bản quay tay.'),

        -- PHÒNG NGỦ
        ('44444444-4444-4444-8444-444444440035'::uuid, 'Tủ quần áo', 'Nội thất phòng ngủ', 'Tủ quần áo gỗ MDF lõi xanh / gỗ sồi 3 - 4 cánh',
         'tu quan ao go mdf loi xanh go soi 3 canh 4 canh cua lua', 7500000, 2600000, 4800000,
         'STANDARD_DEPRECIATION', 'Khảo sát nội thất cũ HCM/HN', 'https://secondlife.vn/catalog/tu-quan-ao',
         'Tủ gỗ tự nhiên giữ giá tốt hơn MDF.'),

        ('44444444-4444-4444-8444-444444440036'::uuid, 'Khung giường', 'Nội thất phòng ngủ', 'Giường ngủ gỗ sồi / MDF có hộc kéo 1m6 - 1m8',
         'khung giuong giuong ngu go soi mdf hoc keo 1m6 1m8', 6800000, 2400000, 4400000,
         'STANDARD_DEPRECIATION', 'Khảo sát nội thất phòng ngủ cũ', 'https://secondlife.vn/catalog/giuong',
         'Khung chắc chắn, không mối mọt và đầy đủ dát giường.'),

        ('44444444-4444-4444-8444-444444440037'::uuid, 'Nệm / Đệm', 'Liên Á', 'Nệm cao su thiên nhiên Liên Á / Kim Cương 1m6 - 1m8',
         'nem cao su thien nhien lien a kim cuong kymdan classic 1m6 1m8', 11500000, 4200000, 7400000,
         'STANDARD_DEPRECIATION', 'Tham chiếu thị trường nệm chính hãng VN', 'https://www.liena.com.vn',
         'Độ sạch áo nệm và không xẹp lún quyết định lớn đến giá bán lại.'),

        ('44444444-4444-4444-8444-444444440038'::uuid, 'Bàn làm việc', 'Nội thất văn phòng', 'Bàn làm việc chân sắt / bàn nâng hạ thông minh',
         'ban lam viec chan sat ban nang ha thong minh epione nice design', 4500000, 1600000, 3100000,
         'STANDARD_DEPRECIATION', 'Khảo sát đồ văn phòng & WFH VN', 'https://secondlife.vn/catalog/ban-lam-viec',
         'Bàn nâng hạ 2 motor giữ giá tốt trên thị trường WFH.'),

        ('44444444-4444-4444-8444-444444440039'::uuid, 'Ghế công thái học / Ghế xoay', 'Sihoo', 'Ghế công thái học Sihoo M57 / M18 / Epione',
         'ghe cong thai hoc sihoo m57 m18 v1 epione ergonomic full luoi', 4600000, 1900000, 3200000,
         'STANDARD_DEPRECIATION', 'Khảo sát cộng đồng setup WFH Việt Nam', 'https://secondlife.vn/catalog/ghe-cong-thai-hoc',
         'Piston không tụt và lưới còn căng giữ giá rất tốt.'),

        -- PHÒNG TẮM & VỆ SINH
        ('44444444-4444-4444-8444-444444440040'::uuid, 'Máy nước nóng', 'Ariston', 'Bình nóng lạnh gián tiếp Ariston 20L - 30L (Andris2 / Slim2)',
         'may nuoc nong binh nong lanh gian tiep ariston 20l 30l andris2 slim2 ferroli', 3600000, 1300000, 2300000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh', 'https://www.dienmayxanh.com/may-nuoc-nong-ariston',
         'Kiểm tra chống giật ELCB và bình tráng men không rò rỉ.'),

        -- KHÁC (MÁY LẠNH, MÁY LỌC NƯỚC, ROBOT HÚT BỤI, MÁY LỌC KHÔNG KHÍ, QUẠT, HÀNG SƯU TẦM)
        ('44444444-4444-4444-8444-444444440041'::uuid, 'Máy lạnh / Điều hòa', 'Panasonic', 'Máy lạnh Panasonic Inverter 1HP - 1.5HP (9000 - 12000 BTU)',
         'may lanh dieu hoa panasonic inverter 1hp 1.5hp 9000btu 12000btu cu/cs-pu9 cu/cs-xu12', 11800000, 5200000, 8200000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh & Nguyễn Kim', 'https://www.dienmayxanh.com/may-lanh-panasonic',
         'Panasonic & Daikin là 2 dòng máy lạnh giữ giá nhất thị trường Việt Nam.'),

        ('44444444-4444-4444-8444-444444440042'::uuid, 'Máy lạnh / Điều hòa', 'LG', 'Máy lạnh LG Dual Inverter 1HP - 1.5HP',
         'may lanh dieu hoa lg dual inverter 1hp 1.5hp v10win v13win', 9600000, 4100000, 6500000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh', 'https://www.dienmayxanh.com/may-lanh-lg',
         'Phân khúc Inverter tầm trung tiết kiệm điện.'),

        ('44444444-4444-4444-8444-444444440043'::uuid, 'Máy lọc nước gia đình', 'Karofi', 'Máy lọc nước RO nóng lạnh Karofi / Kangaroo 10 lõi',
         'may loc nuoc ro nong lanh karofi kangaroo 10 loi kad-d66 kg10a3', 8900000, 3400000, 5800000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh', 'https://www.dienmayxanh.com/may-loc-nuoc-karofi',
         'Có chế độ nóng lạnh nguội giữ giá tốt hơn bản RO thường.'),

        ('44444444-4444-4444-8444-444444440044'::uuid, 'Robot hút bụi / Lau nhà', 'Roborock', 'Robot hút bụi lau nhà Roborock Q Revo / S8 Pro Ultra',
         'robot hut bui lau nha roborock q revo s8 pro ultra ecovacs deebot t20 x1', 18900000, 8800000, 13800000,
         'MARKET_INDEXED', 'Tham chiếu thị trường Smart Home Việt Nam', 'https://www.dienmayxanh.com/robot-hut-bui',
         'Giá biến động mạnh theo đời trạm sạc tự giặt/sấy và tình trạng pin + cảm biến LiDAR.'),

        ('44444444-4444-4444-8444-444444440045'::uuid, 'Máy lọc không khí', 'Sharp', 'Máy lọc không khí Sharp / Xiaomi 40 - 50m²',
         'may loc khong khi sharp fp-j40e kc-g40ev xiaomi air purifier 4 pro', 4500000, 1700000, 3000000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh', 'https://www.dienmayxanh.com/may-loc-khong-khi',
         'Màng lọc HEPA còn sạch sẽ tăng giá trị thanh khoản.'),

        ('44444444-4444-4444-8444-444444440046'::uuid, 'Máy hút ẩm', 'Sharp', 'Máy hút ẩm kiêm lọc không khí Sharp 16L - 20L',
         'may hut am sharp dw-d12a dw-d20a dw-e16fa 16l 20l', 7800000, 3500000, 5600000,
         'MARKET_INDEXED', 'Tham chiếu Điện Máy Xanh & thị trường miền Bắc', 'https://www.dienmayxanh.com/may-hut-am',
         'Giá tăng nhẹ vào mùa nồm miền Bắc (tháng 2 - tháng 4).'),

        ('44444444-4444-4444-8444-444444440047'::uuid, 'Quạt máy', 'Mitsubishi', 'Quạt đứng Mitsubishi / Panasonic Inverter có điều khiển',
         'quat dung mitsubishi lv16 panasonic f-409k f-308nhp co remote', 2300000, 950000, 1650000,
         'STANDARD_DEPRECIATION', 'Tham chiếu Điện Máy Xanh', 'https://www.dienmayxanh.com/quat',
         'Quạt Nhật bền bỉ, rất được ưa chuộng trên sàn đồ cũ.'),

        -- HÀNG HIẾM / SƯU TẦM GIỮ & TĂNG GIÁ (APPRECIATING_OR_COLLECTIBLE)
        ('44444444-4444-4444-8444-444444440048'::uuid, 'Quạt máy', 'National', 'Quạt cổ Nhật nội địa National / Toshiba gang đúc sưu tầm',
         'quat co nhat noi dia national toshiba gang duc vintage suu tam 1970 1980', 5500000, 6500000, 14500000,
         'APPRECIATING_OR_COLLECTIBLE', 'Cộng đồng sưu tầm quạt cổ Nhật nội địa VN', 'https://secondlife.vn/catalog/collectible-fan',
         'Quạt cổ gang đúc nguyên bản không áp khấu hao năm; giá tăng theo độ hiếm và nguyên zin.'),

        ('44444444-4444-4444-8444-444444440049'::uuid, 'Bộ nồi chảo', 'Le Creuset', 'Nồi gang đúc tráng men Le Creuset Pháp phiên bản giới hạn',
         'noi gang duc le creuset staub phap limited vintage suu tam', 9500000, 7500000, 13500000,
         'APPRECIATING_OR_COLLECTIBLE', 'Thị trường sưu tầm đồ bếp Châu Âu', 'https://www.lecreuset.com',
         'Phiên bản màu hiếm/ngừng sản xuất có thể giữ hoặc vượt giá bán lẻ ban đầu.')
    ) AS r(id, item_name, brand, model_keyword, search_keywords, new_retail, used_min, used_max, regime, src_name, src_url, notes)
    LOOP
        v_item_id := NULL;
        v_cat_id := NULL;
        SELECT i.id, i.category_id INTO v_item_id, v_cat_id
        FROM items i
        WHERE lower(btrim(i.name)) = lower(rec.item_name)
          AND i.is_selectable = TRUE
        LIMIT 1;

        INSERT INTO valuation_market_references (
            id, category_id, item_id, brand, model_keyword, search_keywords,
            new_retail_price, used_price_min, used_price_max, pricing_regime,
            source_name, source_url, reference_date, notes, active, created_at, updated_at
        )
        VALUES (
            rec.id, v_cat_id, v_item_id, rec.brand, rec.model_keyword, rec.search_keywords,
            rec.new_retail, rec.used_min, rec.used_max, rec.regime,
            rec.src_name, rec.src_url, CURRENT_DATE, rec.notes, TRUE, NOW(), NOW()
        )
        ON CONFLICT (id) DO NOTHING;
    END LOOP;
END $$;

-- =========================================================================
-- PART 2: TIER 1 INTERNAL COMPLETED COMPARABLE SALES (5 DEMO CLUSTERS x 5)
-- Each cluster has 4 realistic prices + 1 outlier to demonstrate IQR filtering
-- =========================================================================
DO $$
DECLARE
    v_seller_id UUID;
    v_buyer_id UUID;
    v_item_id UUID;
    v_cat_id UUID;
    rec RECORD;
BEGIN
    SELECT id INTO v_seller_id FROM users WHERE lower(email) = 'seller@secondlife.com' LIMIT 1;
    SELECT id INTO v_buyer_id FROM users WHERE lower(email) = 'buyer@gmail.com' LIMIT 1;

    IF v_seller_id IS NULL OR v_buyer_id IS NULL THEN
        RETURN;
    END IF;

    FOR rec IN SELECT * FROM (VALUES
        -- Cluster 1: Tủ lạnh Panasonic Inverter 255L (4 normal: 5.5M, 5.8M, 6.0M, 6.2M + 1 outlier: 9.8M)
        ('55555555-5555-4555-8555-555555550101'::uuid, '66666666-6666-4666-8666-666666660101'::uuid, 'Tủ lạnh', 'Panasonic',
         'Tủ lạnh Panasonic Inverter 255L ngăn đông mềm đẹp 96%', 5500000, 12),
        ('55555555-5555-4555-8555-555555550102'::uuid, '66666666-6666-4666-8666-666666660102'::uuid, 'Tủ lạnh', 'Panasonic',
         'Tủ lạnh Panasonic Inverter 255L ngăn đông mềm nguyên zin', 5800000, 18),
        ('55555555-5555-4555-8555-555555550103'::uuid, '66666666-6666-4666-8666-666666660103'::uuid, 'Tủ lạnh', 'Panasonic',
         'Tủ lạnh Panasonic Inverter 255L 2 cánh làm lạnh sâu', 6000000, 25),
        ('55555555-5555-4555-8555-555555550104'::uuid, '66666666-6666-4666-8666-666666660104'::uuid, 'Tủ lạnh', 'Panasonic',
         'Tủ lạnh Panasonic Inverter 255L dùng lướt còn rất mới', 6200000, 8),
        ('55555555-5555-4555-8555-555555550105'::uuid, '66666666-6666-4666-8666-666666660105'::uuid, 'Tủ lạnh', 'Panasonic',
         'Tủ lạnh Panasonic Inverter 255L bản trưng bày fullbox', 9800000, 32),

        -- Cluster 2: Tivi Samsung Smart 4K UHD 55 inch (4 normal: 6.2M, 6.5M, 6.8M, 7.0M + 1 outlier: 11.5M)
        ('55555555-5555-4555-8555-555555550201'::uuid, '66666666-6666-4666-8666-666666660201'::uuid, 'Tivi', 'Samsung',
         'Smart Tivi Samsung 4K UHD 55 inch màn sáng đẹp đủ remote', 6200000, 10),
        ('55555555-5555-4555-8555-555555550202'::uuid, '66666666-6666-4666-8666-666666660202'::uuid, 'Tivi', 'Samsung',
         'Tivi Samsung 4K 55 inch Crystal UHD nguyên zin chưa sửa', 6500000, 16),
        ('55555555-5555-4555-8555-555555550203'::uuid, '66666666-6666-4666-8666-666666660203'::uuid, 'Tivi', 'Samsung',
         'Smart Tivi Samsung 55 inch 4K điều khiển giọng nói', 6800000, 22),
        ('55555555-5555-4555-8555-555555550204'::uuid, '66666666-6666-4666-8666-666666660204'::uuid, 'Tivi', 'Samsung',
         'Tivi Samsung 4K 55 inch đẹp 98% đủ chân đế zin', 7000000, 6),
        ('55555555-5555-4555-8555-555555550205'::uuid, '66666666-6666-4666-8666-666666660205'::uuid, 'Tivi', 'Samsung',
         'Tivi Samsung 55 inch 4K phiên bản trưng bày mới bóc hộp', 11500000, 35),

        -- Cluster 3: Máy giặt LG Inverter 9kg cửa trước (4 normal: 4.8M, 5.1M, 5.3M, 5.5M + 1 outlier: 8.9M)
        ('55555555-5555-4555-8555-555555550301'::uuid, '66666666-6666-4666-8666-666666660301'::uuid, 'Máy giặt', 'LG',
         'Máy giặt LG Inverter 9kg cửa trước lồng ngang êm ái', 4800000, 14),
        ('55555555-5555-4555-8555-555555550302'::uuid, '66666666-6666-4666-8666-666666660302'::uuid, 'Máy giặt', 'LG',
         'Máy giặt LG Inverter 9kg AI DD truyền động trực tiếp', 5100000, 19),
        ('55555555-5555-4555-8555-555555550303'::uuid, '66666666-6666-4666-8666-666666660303'::uuid, 'Máy giặt', 'LG',
         'Máy giặt LG Inverter 9kg cửa trước đẹp 97% đủ ống cấp xả', 5300000, 9),
        ('55555555-5555-4555-8555-555555550304'::uuid, '66666666-6666-4666-8666-666666660304'::uuid, 'Máy giặt', 'LG',
         'Máy giặt LG Inverter 9kg lồng ngang dùng lướt', 5500000, 5),
        ('55555555-5555-4555-8555-555555550305'::uuid, '66666666-6666-4666-8666-666666660305'::uuid, 'Máy giặt', 'LG',
         'Máy giặt LG Inverter 9kg hàng kho trưng bày chưa dùng', 8900000, 40),

        -- Cluster 4: Máy sấy thông hơi Electrolux 8kg (4 normal: 4.5M, 4.8M, 5.0M, 5.2M + 1 outlier: 8.5M)
        ('55555555-5555-4555-8555-555555550401'::uuid, '66666666-6666-4666-8666-666666660401'::uuid, 'Máy sấy', 'Electrolux',
         'Máy sấy quần áo thông hơi Electrolux 8kg chạy êm', 4500000, 15),
        ('55555555-5555-4555-8555-555555550402'::uuid, '66666666-6666-4666-8666-666666660402'::uuid, 'Máy sấy', 'Electrolux',
         'Máy sấy thông hơi Electrolux 8kg UltimateCare đẹp 97%', 4800000, 20),
        ('55555555-5555-4555-8555-555555550403'::uuid, '66666666-6666-4666-8666-666666660403'::uuid, 'Máy sấy', 'Electrolux',
         'Máy sấy thông hơi Electrolux 8kg đủ ống thoát gió nguyên zin', 5000000, 11),
        ('55555555-5555-4555-8555-555555550404'::uuid, '66666666-6666-4666-8666-666666660404'::uuid, 'Máy sấy', 'Electrolux',
         'Máy sấy quần áo Electrolux 8kg thông hơi dùng lướt mùa mưa', 5200000, 7),
        ('55555555-5555-4555-8555-555555550405'::uuid, '66666666-6666-4666-8666-666666660405'::uuid, 'Máy sấy', 'Electrolux',
         'Máy sấy Electrolux 8kg bản xuất khẩu trưng bày fullbox', 8500000, 38),

        -- Cluster 5: Nồi cơm điện cao tần Cuckoo 1.8L (4 normal: 2.4M, 2.6M, 2.8M, 3.0M + 1 outlier: 5.5M)
        ('55555555-5555-4555-8555-555555550501'::uuid, '66666666-6666-4666-8666-666666660501'::uuid, 'Nồi cơm điện', 'Cuckoo',
         'Nồi cơm điện cao tần Cuckoo 1.8L lòng nồi đẹp không trầy', 2400000, 13),
        ('55555555-5555-4555-8555-555555550502'::uuid, '66666666-6666-4666-8666-666666660502'::uuid, 'Nồi cơm điện', 'Cuckoo',
         'Nồi cơm điện Cuckoo 1.8L áp suất điện tử Hàn Quốc', 2600000, 21),
        ('55555555-5555-4555-8555-555555550503'::uuid, '66666666-6666-4666-8666-666666660503'::uuid, 'Nồi cơm điện', 'Cuckoo',
         'Nồi cơm điện cao tần Cuckoo 1.8L nguyên zin nấu cơm dẻo', 2800000, 9),
        ('55555555-5555-4555-8555-555555550504'::uuid, '66666666-6666-4666-8666-666666660504'::uuid, 'Nồi cơm điện', 'Cuckoo',
         'Nồi cơm điện Cuckoo 1.8L cao tần IH dùng lướt 98%', 3000000, 5),
        ('55555555-5555-4555-8555-555555550505'::uuid, '66666666-6666-4666-8666-666666660505'::uuid, 'Nồi cơm điện', 'Cuckoo',
         'Nồi cơm điện Cuckoo 1.8L phiên bản mới nguyên seal quà tặng', 5500000, 30)
    ) AS s(post_id, order_id, item_name, brand, title, price, days_ago)
    LOOP
        v_item_id := NULL;
        v_cat_id := NULL;
        SELECT i.id, i.category_id INTO v_item_id, v_cat_id
        FROM items i
        WHERE lower(btrim(i.name)) = lower(rec.item_name)
          AND i.is_selectable = TRUE
        LIMIT 1;

        IF v_item_id IS NULL THEN
            CONTINUE;
        END IF;

        INSERT INTO posts (
            id, user_id, category_id, item_id, title, brand, description,
            status, price, created_at, updated_at, published_at
        )
        VALUES (
            rec.post_id, v_seller_id, v_cat_id, v_item_id, rec.title, rec.brand,
            'Giao dịch mẫu nội sàn đã hoàn tất dùng làm dữ liệu tham chiếu định giá Tầng 1.',
            'SOLD', rec.price,
            NOW() - (rec.days_ago || ' days')::INTERVAL,
            NOW() - (rec.days_ago || ' days')::INTERVAL,
            NOW() - (rec.days_ago || ' days')::INTERVAL
        )
        ON CONFLICT (id) DO NOTHING;

        INSERT INTO orders (
            id, post_id, buyer_id, seller_id, final_price,
            status, escrow_status, payment_method, shipping_fee, shipping_hold,
            paid_at, created_at, updated_at
        )
        VALUES (
            rec.order_id, rec.post_id, v_buyer_id, v_seller_id, rec.price,
            'COMPLETED', 'RELEASED', 'WALLET', 0, FALSE,
            NOW() - (rec.days_ago || ' days')::INTERVAL,
            NOW() - (rec.days_ago || ' days')::INTERVAL,
            NOW() - (rec.days_ago || ' days')::INTERVAL
        )
        ON CONFLICT (id) DO NOTHING;
    END LOOP;
END $$;
