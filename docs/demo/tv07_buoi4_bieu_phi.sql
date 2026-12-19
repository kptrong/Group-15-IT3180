-- Chọn database thử đã chạy Flyway trước khi nạp tệp này.
START TRANSACTION;

INSERT INTO loai_xe (ma_loai, ten)
SELECT s.ma_loai, s.ten
FROM (SELECT 'MAY' AS ma_loai, 'Xe máy' AS ten UNION ALL SELECT 'OTO', 'Ô tô') AS s
WHERE NOT EXISTS (SELECT 1 FROM loai_xe AS x WHERE x.ma_loai = s.ma_loai);

INSERT INTO loai_khoan_thu (ma_loai, ten, nhom, chu_ky, cach_tinh, tu_ngay)
SELECT 'XE', 'Phí gửi xe', 'BAT_BUOC', 'THANG', 'GUI_XE', '2026-11-01'
WHERE NOT EXISTS (SELECT 1 FROM loai_khoan_thu WHERE ma_loai = 'XE');

INSERT INTO don_gia_gui_xe (loai_xe_id, gia_thang, tu_ngay)
SELECT x.id, CASE x.ma_loai WHEN 'MAY' THEN 70000 ELSE 1200000 END, '2026-11-01'
FROM loai_xe AS x
WHERE x.ma_loai IN ('MAY', 'OTO')
  AND NOT EXISTS (SELECT 1 FROM don_gia_gui_xe AS g WHERE g.loai_xe_id = x.id);

COMMIT;
