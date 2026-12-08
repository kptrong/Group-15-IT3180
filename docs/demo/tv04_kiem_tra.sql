USE bluemoon_dev;

SET @ngay_xet = '2026-12-01';

SELECT
    k.id AS id_ky,
    l.id AS id_loai_phi,
    l.ma_loai,
    l.ten,
    l.cach_tinh,
    g.don_gia,
    g.don_gia * 75 AS tien_mau_can_75m2
FROM ky_thu AS k
JOIN loai_khoan_thu AS l
    ON l.chu_ky = k.loai_ky
LEFT JOIN don_gia_phi AS g
    ON g.loai_khoan_thu_id = l.id
   AND g.tu_ngay <= @ngay_xet
   AND (g.den_ngay IS NULL OR @ngay_xet < g.den_ngay)
WHERE k.loai_ky = 'THANG'
  AND k.nam = YEAR(@ngay_xet)
  AND k.thang = MONTH(@ngay_xet)
  AND l.ma_loai IN ('TV04_QL', 'TV04_DV')
  AND l.tu_ngay <= @ngay_xet
  AND (l.den_ngay IS NULL OR @ngay_xet < l.den_ngay)
ORDER BY g.don_gia;

USE bluemoon_dev;

SET @ngay_thu = '2026-11-30';

SELECT
    l.ma_loai,
    @ngay_thu AS ngay_tra,
    g.don_gia,
    CASE
        WHEN g.id IS NULL THEN 'Chưa có đơn giá hiệu lực'
        ELSE 'Đã có đơn giá'
    END AS ket_qua
FROM loai_khoan_thu AS l
LEFT JOIN don_gia_phi AS g
    ON g.loai_khoan_thu_id = l.id
   AND g.tu_ngay <= @ngay_thu
   AND (g.den_ngay IS NULL OR @ngay_thu < g.den_ngay)
WHERE l.ma_loai = 'TV04_QL';

SELECT d.ky_thu_id AS id_dot, k.ma_dot, d.ten_dot,
       l.nhom, l.cach_tinh, d.trang_thai
FROM dot_dong_gop AS d
JOIN ky_thu AS k ON k.id = d.ky_thu_id
JOIN loai_khoan_thu AS l ON l.id = d.loai_khoan_thu_id
WHERE k.ma_dot = 'TV04-QUY-202612';