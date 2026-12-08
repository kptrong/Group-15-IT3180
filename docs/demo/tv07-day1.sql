-- Nạp một lần vào database demo riêng sau khi Flyway và tài khoản quản trị đã sẵn sàng.
START TRANSACTION;

SET @tv07_now = UTC_TIMESTAMP(3);
SET @tv07_admin = (
    SELECT id FROM tai_khoan
    WHERE quyen = 'CAP_TAI_KHOAN' AND trang_thai = 'HOAT_DONG'
    ORDER BY id LIMIT 1
);

INSERT INTO ho_khau (ma_ho, tao_luc) VALUES ('BM-H01', @tv07_now);
SET @tv07_household = LAST_INSERT_ID();

INSERT INTO ky_thu (loai_ky, nam, thang) VALUES ('THANG', 2026, 12);
SET @tv07_month = LAST_INSERT_ID();

INSERT INTO ky_thu (loai_ky, ma_dot) VALUES ('DOT', 'TV07-QUY-2026-12');
SET @tv07_campaign = LAST_INSERT_ID();

INSERT INTO loai_khoan_thu (ma_loai, ten, nhom, chu_ky, cach_tinh, tu_ngay)
VALUES ('TV07-QUAN-LY', 'Phí quản lý', 'BAT_BUOC', 'THANG', 'DIEN_TICH', '2026-12-01');
SET @tv07_management = LAST_INSERT_ID();

INSERT INTO loai_khoan_thu (ma_loai, ten, nhom, chu_ky, cach_tinh, tu_ngay)
VALUES ('TV07-DICH-VU', 'Phí dịch vụ', 'BAT_BUOC', 'THANG', 'DIEN_TICH', '2026-12-01');
SET @tv07_service = LAST_INSERT_ID();

INSERT INTO loai_khoan_thu (ma_loai, ten, nhom, chu_ky, cach_tinh, tu_ngay)
VALUES ('TV07-PHIEU-HUY', 'Phí đã hủy', 'BAT_BUOC', 'THANG', 'CO_DINH', '2026-12-01');
SET @tv07_cancelled = LAST_INSERT_ID();

INSERT INTO loai_khoan_thu (ma_loai, ten, nhom, chu_ky, cach_tinh, tu_ngay)
VALUES ('TV07-QUY', 'Quỹ tự nguyện', 'TU_NGUYEN', 'DOT', 'THUC_GOP', '2026-12-01');
SET @tv07_fund = LAST_INSERT_ID();

INSERT INTO phieu_thu (
    ho_khau_id, loai_khoan_thu_id, ky_thu_id, ngay_xet, so_tien_goc, so_tien_hien_hanh,
    can_cu_goc, han_nop, trang_thai, tao_boi_id, tao_luc
) VALUES (
    @tv07_household, @tv07_management, @tv07_month, '2026-12-01', 525000, 525000,
    JSON_OBJECT('dien_tich_m2', 75, 'don_gia', 7000), '2026-12-31', 'DA_THU', @tv07_admin, @tv07_now
);
SET @tv07_paid = LAST_INSERT_ID();

INSERT INTO phieu_thu (
    ho_khau_id, loai_khoan_thu_id, ky_thu_id, ngay_xet, so_tien_goc, so_tien_hien_hanh,
    can_cu_goc, han_nop, trang_thai, tao_boi_id, tao_luc
) VALUES (
    @tv07_household, @tv07_service, @tv07_month, '2026-12-01', 750000, 750000,
    JSON_OBJECT('dien_tich_m2', 75, 'don_gia', 10000), '2026-12-31', 'CHUA_THU', @tv07_admin, @tv07_now
), (
    @tv07_household, @tv07_cancelled, @tv07_month, '2026-12-01', 100000, 100000,
    JSON_OBJECT('don_gia', 100000), '2026-12-31', 'DA_HUY', @tv07_admin, @tv07_now
);

INSERT INTO thanh_toan_phieu (phieu_thu_id, so_tien_thuc_nhan, ngay_thu, xac_nhan_boi_id, ghi_luc)
VALUES (@tv07_paid, 525000, '2027-01-02', @tv07_admin, @tv07_now);

INSERT INTO dot_dong_gop (
    ky_thu_id, loai_khoan_thu_id, ten_dot, ngay_mo, ngay_ket_thuc,
    muc_goi_y, trang_thai, tao_boi_id, tao_luc
) VALUES (
    @tv07_campaign, @tv07_fund, 'Đợt tự nguyện chưa góp', '2026-12-01', '2026-12-31',
    50000, 'MO', @tv07_admin, @tv07_now
);

COMMIT;
