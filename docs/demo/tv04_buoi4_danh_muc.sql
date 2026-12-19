-- Chọn database thử đã chạy Flyway trước khi nạp tệp này.
START TRANSACTION;

-- Ba loại dịch vụ thu hộ. Số tiền lấy từ thông báo của từng hộ.
INSERT INTO loai_khoan_thu
    (ma_loai, ten, nhom, chu_ky, cach_tinh, tu_ngay)
SELECT s.ma_loai, s.ten, 'THU_HO', 'THANG', 'THONG_BAO', '2026-12-01'
FROM (
    SELECT 'DIEN' AS ma_loai, 'Điện' AS ten
    UNION ALL SELECT 'NUOC', 'Nước'
    UNION ALL SELECT 'NET', 'Internet'
) AS s
WHERE NOT EXISTS (
    SELECT 1 FROM loai_khoan_thu AS l WHERE l.ma_loai = s.ma_loai
);

-- Ba nhà cung cấp giả để thử luồng nhập thông báo.
INSERT INTO nha_cung_cap (ma_nha_cung_cap, ten)
SELECT s.ma_ncc, s.ten
FROM (
    SELECT 'B4-NCC-DIEN' AS ma_ncc, 'Nhà cung cấp điện mẫu' AS ten
    UNION ALL SELECT 'B4-NCC-NUOC', 'Nhà cung cấp nước mẫu'
    UNION ALL SELECT 'B4-NCC-NET', 'Nhà cung cấp internet mẫu'
) AS s
WHERE NOT EXISTS (
    SELECT 1 FROM nha_cung_cap AS n WHERE n.ma_nha_cung_cap = s.ma_ncc
);

COMMIT;
