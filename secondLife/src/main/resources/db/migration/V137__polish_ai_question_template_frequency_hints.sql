-- V137: Polish AI question template frequency hints so Câu 1 strictly asks usage frequency/intensity
-- without mentioning duration ("vài tháng") that overlaps with Step 1 purchase date.

UPDATE category_question_templates
SET template_text = REPLACE(
        REPLACE(template_text, 'Mới lắp dùng lướt vài tháng', 'Mới lắp dùng lướt ít lần'),
        'Mới dùng lướt vài tháng',
        'Mới dùng lướt ít lần'
    )
WHERE template_text LIKE '%dùng lướt vài tháng%';
