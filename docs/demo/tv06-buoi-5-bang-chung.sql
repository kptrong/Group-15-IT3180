-- TV06 · Buổi 5 · Truy vấn bằng chứng thu phí (MySQL 8, chỉ đọc)
-- Chạy trên schema demo SAU khi đã thao tác trên giao diện.
-- Sửa 3 biến dưới đây theo bộ dữ liệu TV03/TV05 bàn giao.
SET @ma_ho = 'BM-B4-A';   -- V1.0 dùng 'BM-H01' trên schema riêng
SET @nam   = 2026;
SET @thang = 12;

-- 1) Danh sách phiếu của hộ trong kỳ: ID, loại, nhóm, số tiền, trạng thái, nguồn thông báo
SELECT p.id AS id_phieu, l.ma_loai, l.nhom, p.so_tien_goc, p.so_tien_hien_hanh,
       p.trang_thai, tb.ma_thong_bao, p.dong_thong_bao_id AS id_dong_nguon,
       COALESCE(t.so_tien_thuc_nhan, 0) AS da_nhan, t.ngay_thu
FROM phieu_thu p
JOIN ho_khau h ON h.id = p.ho_khau_id
JOIN ky_thu k ON k.id = p.ky_thu_id
JOIN loai_khoan_thu l ON l.id = p.loai_khoan_thu_id
LEFT JOIN dong_thong_bao_thu_ho d ON d.id = p.dong_thong_bao_id
LEFT JOIN thong_bao_thu_ho tb ON tb.id = d.thong_bao_id
LEFT JOIN tong_thanh_toan_phieu t ON t.phieu_thu_id = p.id
WHERE h.ma_ho = @ma_ho AND k.loai_ky = 'THANG' AND k.nam = @nam AND k.thang = @thang
ORDER BY p.id;

-- 2) Đếm giao dịch thu trên MỖI phiếu, gộp cả hai bảng
--    (thanh_toan_phieu: thu nội bộ lần đầu; giao_dich_nop_tien DA_DUYET: thu từ V8).
--    Điều kiện đạt: phiếu điện so_giao_dich = 1, tong_thu = 450000; các phiếu khác 0.
SELECT p.id AS id_phieu, l.ma_loai,
       (SELECT COUNT(*) FROM thanh_toan_phieu x WHERE x.phieu_thu_id = p.id)
     + (SELECT COUNT(*) FROM giao_dich_nop_tien g
        WHERE g.phieu_thu_id = p.id AND g.trang_thai = 'DA_DUYET') AS so_giao_dich,
       COALESCE((SELECT SUM(so_tien_thuc_nhan) FROM thanh_toan_phieu x WHERE x.phieu_thu_id = p.id), 0)
     + COALESCE((SELECT SUM(so_tien) FROM giao_dich_nop_tien g
                 WHERE g.phieu_thu_id = p.id AND g.trang_thai = 'DA_DUYET'), 0) AS tong_thu
FROM phieu_thu p
JOIN ho_khau h ON h.id = p.ho_khau_id
JOIN ky_thu k ON k.id = p.ky_thu_id
JOIN loai_khoan_thu l ON l.id = p.loai_khoan_thu_id
WHERE h.ma_ho = @ma_ho AND k.loai_ky = 'THANG' AND k.nam = @nam AND k.thang = @thang
ORDER BY p.id;

-- 3) Chi tiết giao dịch: ngày thu, người ghi nhận (dán vào biên bản)
SELECT 'PT' AS nguon, x.phieu_thu_id, x.so_tien_thuc_nhan AS so_tien, x.ngay_thu,
       a.ho_ten AS nguoi_ghi_nhan, x.ghi_luc
FROM thanh_toan_phieu x
JOIN phieu_thu p ON p.id = x.phieu_thu_id
JOIN ho_khau h ON h.id = p.ho_khau_id
LEFT JOIN tai_khoan a ON a.id = x.xac_nhan_boi_id
WHERE h.ma_ho = @ma_ho
UNION ALL
SELECT CONCAT('NT-', g.id), g.phieu_thu_id, g.so_tien, g.ngay_thu, a.ho_ten, g.xu_ly_luc
FROM giao_dich_nop_tien g
JOIN phieu_thu p ON p.id = g.phieu_thu_id
JOIN ho_khau h ON h.id = p.ho_khau_id
LEFT JOIN tai_khoan a ON a.id = g.xu_ly_boi
WHERE h.ma_ho = @ma_ho AND g.trang_thai = 'DA_DUYET';

-- 4) V1.0: khoản thực góp ghi riêng, không sinh phiếu (chạy trên schema V1.0, @ma_ho = 'BM-H01')
SELECT h.ma_ho, dg.dot_id, dg.so_tien, dg.ngay_thu, a.ho_ten AS nguoi_ghi
FROM dong_gop dg
JOIN ho_khau h ON h.id = dg.ho_khau_id
LEFT JOIN tai_khoan a ON a.id = dg.ghi_boi_id
WHERE h.ma_ho = @ma_ho;

-- 5) Phiên bản migration cuối (ghi vào biên bản cùng SHA)
SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 1;
