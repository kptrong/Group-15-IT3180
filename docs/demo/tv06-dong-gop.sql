-- TV06 · Đợt đóng góp mẫu để thử luồng ghi nhận đóng góp tự nguyện (/thu-phi/dong-gop).
-- Chạy sau docs/demo/tv06-tuan1.sql, MỘT LẦN trên database demo.
--   SOURCE docs/demo/tv06-dong-gop.sql;

START TRANSACTION;

SET @nguoi_thao_tac = (SELECT MIN(id) FROM tai_khoan);

INSERT INTO loai_khoan_thu (ma_loai, ten, nhom, chu_ky, cach_tinh, tu_ngay)
VALUES ('TV06_QUY', 'Quỹ vì người nghèo (TV06)', 'TU_NGUYEN', 'DOT', 'THUC_GOP', '2026-01-01');

INSERT INTO ky_thu (loai_ky, ma_dot) VALUES ('DOT', 'TV06-QUY-202612');
SET @dot = LAST_INSERT_ID();

INSERT INTO dot_dong_gop (ky_thu_id, loai_khoan_thu_id, ten_dot, muc_dich, ngay_mo, ngay_ket_thuc,
                          muc_goi_y, trang_thai, tao_boi_id, tao_luc)
VALUES (@dot, (SELECT id FROM loai_khoan_thu WHERE ma_loai = 'TV06_QUY'), 'Quỹ vì người nghèo 12/2026',
        'Dữ liệu minh họa TV06', '2026-12-01', '2026-12-31', 50000, 'MO', @nguoi_thao_tac, UTC_TIMESTAMP(3));

-- TV06-H01 đã góp 100.000 đ; TV06-H02 và TV06-H03 chưa góp (không phát sinh công nợ).
INSERT INTO dong_gop (ho_khau_id, dot_id, so_tien, ngay_thu, ghi_boi_id, ghi_luc)
VALUES ((SELECT id FROM ho_khau WHERE ma_ho = 'TV06-H01'), @dot, 100000, '2026-12-03', @nguoi_thao_tac, UTC_TIMESTAMP(3));

COMMIT;
