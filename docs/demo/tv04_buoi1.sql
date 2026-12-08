USE bluemoon_dev;

SET @ngay_bat_dau = '2026-12-01';

INSERT INTO loai_khoan_thu
    (ma_loai, ten, nhom, chu_ky, cach_tinh, tu_ngay)
VALUES
    ('TV04_QL',  'Phí quản lý',   'BAT_BUOC',  'THANG', 'DIEN_TICH', @ngay_bat_dau),
    ('TV04_DV',  'Phí dịch vụ',   'BAT_BUOC',  'THANG', 'DIEN_TICH', @ngay_bat_dau),
    ('TV04_QUY', 'Quỹ cộng đồng', 'TU_NGUYEN', 'DOT',   'THUC_GOP', @ngay_bat_dau);

-- Đơn giá mẫu của hai khoản phí tính theo diện tích
INSERT INTO don_gia_phi (loai_khoan_thu_id, don_gia, tu_ngay)
SELECT id, 7000, tu_ngay
FROM loai_khoan_thu
WHERE ma_loai = 'TV04_QL';

INSERT INTO don_gia_phi (loai_khoan_thu_id, don_gia, tu_ngay)
SELECT id, 10000, tu_ngay
FROM loai_khoan_thu
WHERE ma_loai = 'TV04_DV';

-- Kỳ thu tháng và đợt góp quỹ mẫu của TV04
USE bluemoon_dev;

SET @ngay_dau_ky = '2026-12-01';
SET @ma_dot = CONCAT('TV04-QUY-', DATE_FORMAT(@ngay_dau_ky, '%Y%m'));

-- 1. Tạo kỳ tháng để TV05 gắn phiếu phí quản lý và dịch vụ
INSERT INTO ky_thu (loai_ky, nam, thang)
VALUES ('THANG', YEAR(@ngay_dau_ky), MONTH(@ngay_dau_ky));

-- 2. Tạo mã kỳ riêng cho đợt góp quỹ
START TRANSACTION;

INSERT INTO ky_thu (loai_ky, ma_dot)
VALUES ('DOT', @ma_dot);

SET @id_dot = LAST_INSERT_ID();

-- 3. Lưu thông tin chi tiết của đợt
INSERT INTO dot_dong_gop
    (ky_thu_id, loai_khoan_thu_id, ten_dot, ngay_mo,
     ngay_ket_thuc, trang_thai, tao_boi_id, tao_luc)
VALUES
    (@id_dot,
     (SELECT id FROM loai_khoan_thu WHERE ma_loai = 'TV04_QUY'),
     'Đợt góp quỹ cộng đồng',
     @ngay_dau_ky,
     LAST_DAY(@ngay_dau_ky),
     'MO',
     (SELECT id FROM tai_khoan WHERE ten_dang_nhap = 'bluemoon_admin'),
     UTC_TIMESTAMP(3));

COMMIT;