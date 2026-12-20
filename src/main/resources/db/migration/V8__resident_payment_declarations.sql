CREATE TABLE giao_dich_nop_tien (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    phieu_thu_id BIGINT UNSIGNED NOT NULL,
    nguoi_khai_id BIGINT UNSIGNED,
    so_tien DECIMAL(16,0) NOT NULL,
    phuong_thuc ENUM('TIEN_MAT','CHUYEN_KHOAN','NOI_BO') NOT NULL,
    ghi_chu VARCHAR(255),
    trang_thai ENUM('CHO_DUYET','DA_DUYET','TU_CHOI') NOT NULL DEFAULT 'CHO_DUYET',
    tao_luc DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    xu_ly_boi BIGINT UNSIGNED,
    xu_ly_luc DATETIME(3),
    ngay_thu DATE,
    ly_do VARCHAR(255),
    FOREIGN KEY (phieu_thu_id) REFERENCES phieu_thu(id),
    FOREIGN KEY (nguoi_khai_id) REFERENCES tai_khoan(id),
    FOREIGN KEY (xu_ly_boi) REFERENCES tai_khoan(id),
    CHECK (so_tien > 0),
    CHECK ((phuong_thuc = 'NOI_BO' AND nguoi_khai_id IS NULL AND trang_thai = 'DA_DUYET')
        OR (phuong_thuc <> 'NOI_BO' AND nguoi_khai_id IS NOT NULL)),
    CHECK ((trang_thai = 'CHO_DUYET' AND xu_ly_boi IS NULL AND xu_ly_luc IS NULL
                AND ngay_thu IS NULL AND ly_do IS NULL)
        OR (trang_thai = 'DA_DUYET' AND xu_ly_boi IS NOT NULL AND xu_ly_luc IS NOT NULL
                AND ngay_thu IS NOT NULL AND ly_do IS NULL)
        OR (trang_thai = 'TU_CHOI' AND xu_ly_boi IS NOT NULL AND xu_ly_luc IS NOT NULL
                AND ngay_thu IS NULL AND ly_do IS NOT NULL)),
    INDEX (phieu_thu_id, trang_thai, id),
    INDEX (trang_thai, id)
) ENGINE=InnoDB;

CREATE VIEW tong_thanh_toan_phieu AS
SELECT phieu_thu_id, so_tien_thuc_nhan, ngay_thu, xac_nhan_boi_id, ghi_luc
FROM (
    SELECT phieu_thu_id,
           SUM(so_tien) OVER (PARTITION BY phieu_thu_id) AS so_tien_thuc_nhan,
           ngay_thu, xac_nhan_boi_id, ghi_luc,
           ROW_NUMBER() OVER (PARTITION BY phieu_thu_id ORDER BY ghi_luc DESC, giao_dich_id DESC) AS thu_tu
    FROM (
        SELECT phieu_thu_id, so_tien_thuc_nhan AS so_tien, ngay_thu, xac_nhan_boi_id, ghi_luc, 0 AS giao_dich_id
        FROM thanh_toan_phieu
        UNION ALL
        SELECT phieu_thu_id, so_tien, ngay_thu, xu_ly_boi, xu_ly_luc, id
        FROM giao_dich_nop_tien WHERE trang_thai = 'DA_DUYET'
    ) cac_lan_thu
) tong
WHERE thu_tu = 1;
