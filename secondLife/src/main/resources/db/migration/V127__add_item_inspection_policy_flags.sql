ALTER TABLE items
    ADD COLUMN IF NOT EXISTS inspection_supported BOOLEAN NOT NULL DEFAULT true,
    ADD COLUMN IF NOT EXISTS mandatory_high_value_inspection BOOLEAN NOT NULL DEFAULT false;

ALTER TABLE items
    DROP CONSTRAINT IF EXISTS ck_items_inspection_policy_consistent,
    ADD CONSTRAINT ck_items_inspection_policy_consistent CHECK (
        inspection_supported OR NOT mandatory_high_value_inspection
    );

UPDATE items
SET inspection_supported = false,
    mandatory_high_value_inspection = false
WHERE seed_key IN (
    'kitchen/dining-table', 'kitchen/dining-chair', 'kitchen/cookware-set',
    'living-room/coffee-table', 'living-room/tv-stand', 'living-room/armchair',
    'living-room/bookshelf', 'living-room/floor-lamp', 'living-room/shoe-cabinet',
    'bedroom/bed-frame', 'bedroom/wardrobe', 'bedroom/bedside-table',
    'bedroom/dressing-table', 'bedroom/desk',
    'bathroom/bathroom-cabinet', 'bathroom/washbasin', 'bathroom/mirror',
    'bathroom/shower-set', 'bathroom/toilet',
    'balcony-laundry/drying-rack', 'balcony-laundry/laundry-basket', 'balcony-laundry/balcony-table',
    'other/storage-cabinet', 'other/shoe-rack', 'other/tool-box'
)
   OR variant_code IN ('drying-manual', 'water-passive', 'bath-shelf', 'bath-cabinet')
   OR lower(btrim(name)) IN (
    'bàn ăn', 'ghế ăn / bộ bàn ăn', 'bộ nồi chảo',
    'bàn ban công', 'bàn làm việc', 'bàn làm việc / bàn học',
    'bàn trà / bàn sofa', 'bàn trang điểm', 'bồn cầu',
    'bồn rửa mặt', 'bồn rửa mặt / lavabo', 'đèn đứng', 'đèn đứng / đèn trang trí',
    'ghế bành', 'ghế bành / ghế thư giãn', 'giá phơi đồ', 'giá sách / kệ sách',
    'giỏ đựng đồ giặt', 'gương', 'gương phòng tắm',
    'kệ để giày', 'kệ để giày / tủ giày', 'kệ tivi', 'khung giường', 'khung giường / giường ngủ',
    'tủ đầu giường', 'tủ đựng đồ', 'tủ đựng đồ đa năng', 'tủ quần áo',
    'vòi hoa sen', 'vòi hoa sen / cây sen tắm', 'hộp đồ nghề sửa chữa gia đình',
    'dining table', 'dining chair', 'cookware set', 'balcony table', 'desk',
    'coffee table', 'dressing table', 'toilet', 'washbasin', 'floor lamp',
    'armchair', 'drying rack', 'bookshelf', 'laundry basket', 'mirror',
    'shoe rack', 'shoe cabinet', 'tv stand', 'bed frame', 'bedside table',
    'storage cabinet', 'wardrobe', 'shower set', 'bathroom cabinet', 'tool box'
);

UPDATE items
SET inspection_supported = true,
    mandatory_high_value_inspection = true
WHERE seed_key IN (
    'kitchen/refrigerator', 'kitchen/induction-cooker', 'kitchen/dish-washer', 'kitchen/range-hood',
    'balcony-laundry/washing-machine', 'balcony-laundry/clothes-dryer',
    'bathroom/water-heater', 'other/air-conditioner'
)
   OR variant_code IN (
    'washer', 'washer-dryer', 'dryer-heat-pump', 'dryer-resistance',
    'induction', 'infrared', 'water-ro', 'water-hot-cold', 'robot-vacuum'
)
   OR lower(btrim(name)) IN (
    'tủ lạnh', 'máy giặt', 'máy giặt thông thường', 'máy giặt tích hợp sấy',
    'máy sấy', 'máy sấy quần áo', 'máy sấy bơm nhiệt', 'máy sấy điện trở',
    'máy lạnh / điều hòa', 'máy rửa bát', 'máy hút mùi bếp',
    'bếp từ', 'bếp hồng ngoại', 'bếp từ / bếp hồng ngoại',
    'máy nước nóng', 'máy nước nóng / bình nóng lạnh',
    'máy lọc nước ro', 'máy lọc nước nóng lạnh', 'máy lọc nước gia đình',
    'robot hút bụi / lau nhà',
    'refrigerator', 'washing machine', 'clothes dryer', 'water heater',
    'air conditioner', 'dish washer', 'induction cooker'
);
