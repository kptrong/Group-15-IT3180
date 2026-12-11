USE bluemoon_dev;

SELECT
    h.ma_ho,
    k.ma_dot,
    d.ky_thu_id AS id_dot,
    l.nhom,
    l.cach_tinh,
    d.trang_thai AS trang_thai_dot,
    CASE
        WHEN g.id IS NULL THEN 'Chưa góp'
        ELSE 'Đã góp'
    END AS tinh_trang_cua_ho,
    COALESCE(g.so_tien, 0) AS so_tien_da_gop
FROM ky_thu AS k
JOIN dot_dong_gop AS d ON d.ky_thu_id = k.id
JOIN loai_khoan_thu AS l ON l.id = d.loai_khoan_thu_id
JOIN ho_khau AS h ON h.ma_ho = 'BM-H01'
LEFT JOIN dong_gop AS g
    ON g.dot_id = d.ky_thu_id
   AND g.ho_khau_id = h.id
WHERE k.ma_dot = 'TV04-QUY-202612';