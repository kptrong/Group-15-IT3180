-- TV06 · Dữ liệu thử Tuần 1 cho màn hình Thu phí (/thu-phi).
-- Chạy MỘT LẦN trên database demo mới, sau khi ứng dụng đã khởi động để Flyway tạo bảng
-- và đã có ít nhất một tài khoản. Toàn bộ mã đều có tiền tố TV06 để không đụng dữ liệu nhóm khác.
--   USE <tên_database_demo>;
--   SOURCE docs/demo/tv06-tuan1.sql;

START TRANSACTION;

SET @nguoi_thao_tac = (SELECT MIN(id) FROM tai_khoan);

INSERT INTO ho_khau (ma_ho, tao_luc, ghi_chu) VALUES
    ('TV06-H01', UTC_TIMESTAMP(3), 'Dữ liệu minh họa TV06'),
    ('TV06-H02', UTC_TIMESTAMP(3), 'Dữ liệu minh họa TV06'),
    ('TV06-H03', UTC_TIMESTAMP(3), 'Dữ liệu minh họa TV06');

INSERT INTO loai_khoan_thu (ma_loai, ten, nhom, chu_ky, cach_tinh, tu_ngay) VALUES
    ('TV06_QL',   'Phí quản lý (TV06)', 'BAT_BUOC', 'THANG', 'DIEN_TICH', '2026-01-01'),
    ('TV06_DIEN', 'Tiền điện (TV06)',   'THU_HO',   'THANG', 'THONG_BAO', '2026-01-01');

-- Kỳ tháng có thể đã được TV04/TV05 tạo trước, nên bỏ qua nếu trùng.
INSERT IGNORE INTO ky_thu (loai_ky, nam, thang) VALUES ('THANG', 2026, 11), ('THANG', 2026, 12);

SET @h01 = (SELECT id FROM ho_khau WHERE ma_ho = 'TV06-H01');
SET @h02 = (SELECT id FROM ho_khau WHERE ma_ho = 'TV06-H02');
SET @h03 = (SELECT id FROM ho_khau WHERE ma_ho = 'TV06-H03');
SET @ql = (SELECT id FROM loai_khoan_thu WHERE ma_loai = 'TV06_QL');
SET @dien = (SELECT id FROM loai_khoan_thu WHERE ma_loai = 'TV06_DIEN');
SET @k11 = (SELECT id FROM ky_thu WHERE loai_ky = 'THANG' AND nam = 2026 AND thang = 11);
SET @k12 = (SELECT id FROM ky_thu WHERE loai_ky = 'THANG' AND nam = 2026 AND thang = 12);

-- 1. H01 · phí quản lý 11/2026 · đã thu đủ
INSERT INTO phieu_thu (ho_khau_id, loai_khoan_thu_id, ky_thu_id, so_tien_goc, so_tien_hien_hanh,
                       can_cu_goc, han_nop, trang_thai, tao_boi_id, tao_luc)
VALUES (@h01, @ql, @k11, 525000, 525000, JSON_OBJECT('nguon', 'TV06 demo', 'dien_tich_m2', 75, 'don_gia', 7000),
        '2026-11-30', 'DA_THU', @nguoi_thao_tac, UTC_TIMESTAMP(3));
INSERT INTO thanh_toan_phieu (phieu_thu_id, so_tien_thuc_nhan, ngay_thu, xac_nhan_boi_id, ghi_luc)
VALUES (LAST_INSERT_ID(), 525000, '2026-11-20', @nguoi_thao_tac, UTC_TIMESTAMP(3));

-- 2. H02 · phí quản lý 11/2026 · chưa thu, hạn 30/11 → hiển thị Quá hạn
INSERT INTO phieu_thu (ho_khau_id, loai_khoan_thu_id, ky_thu_id, so_tien_goc, so_tien_hien_hanh,
                       can_cu_goc, han_nop, trang_thai, tao_boi_id, tao_luc)
VALUES (@h02, @ql, @k11, 420000, 420000, JSON_OBJECT('nguon', 'TV06 demo', 'dien_tich_m2', 60, 'don_gia', 7000),
        '2026-11-30', 'CHUA_THU', @nguoi_thao_tac, UTC_TIMESTAMP(3));

-- 3. H01 · phí quản lý 12/2026 · chưa thu, còn trong hạn
INSERT INTO phieu_thu (ho_khau_id, loai_khoan_thu_id, ky_thu_id, so_tien_goc, so_tien_hien_hanh,
                       can_cu_goc, han_nop, trang_thai, tao_boi_id, tao_luc)
VALUES (@h01, @ql, @k12, 525000, 525000, JSON_OBJECT('nguon', 'TV06 demo', 'dien_tich_m2', 75, 'don_gia', 7000),
        '2026-12-31', 'CHUA_THU', @nguoi_thao_tac, UTC_TIMESTAMP(3));

-- 4. H03 · phí quản lý 12/2026 · đã hủy vì lập nhầm hộ (giữ lịch sử điều chỉnh)
INSERT INTO phieu_thu (ho_khau_id, loai_khoan_thu_id, ky_thu_id, so_tien_goc, so_tien_hien_hanh,
                       can_cu_goc, han_nop, trang_thai, ghi_chu, tao_boi_id, tao_luc)
VALUES (@h03, @ql, @k12, 350000, 350000, JSON_OBJECT('nguon', 'TV06 demo', 'dien_tich_m2', 50, 'don_gia', 7000),
        '2026-12-31', 'DA_HUY', 'Lập nhầm hộ', @nguoi_thao_tac, UTC_TIMESTAMP(3));
INSERT INTO dieu_chinh_phieu (phieu_thu_id, thuc_hien_boi_id, loai, ly_do, truoc, sau, ghi_luc)
VALUES (LAST_INSERT_ID(), @nguoi_thao_tac, 'HUY', 'Lập nhầm hộ',
        JSON_OBJECT('trang_thai', 'CHUA_THU'), JSON_OBJECT('trang_thai', 'DA_HUY'), UTC_TIMESTAMP(3));

-- 5. H02 · tiền điện 12/2026 (thu hộ) · chưa thu
INSERT INTO phieu_thu (ho_khau_id, loai_khoan_thu_id, ky_thu_id, so_tien_goc, so_tien_hien_hanh,
                       can_cu_goc, han_nop, trang_thai, tao_boi_id, tao_luc)
VALUES (@h02, @dien, @k12, 450000, 450000, JSON_OBJECT('nguon', 'TV06 demo', 'thong_bao', 'EVN-TV06-1226'),
        '2026-12-20', 'CHUA_THU', @nguoi_thao_tac, UTC_TIMESTAMP(3));

COMMIT;
