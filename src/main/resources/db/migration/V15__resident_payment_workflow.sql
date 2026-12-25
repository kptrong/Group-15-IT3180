-- V8 tạo CHECK thứ ba cho các cột xử lý. Giữ lịch sử và bổ sung trạng thái cư dân rút yêu cầu.
ALTER TABLE giao_dich_nop_tien
    DROP CHECK giao_dich_nop_tien_chk_3,
    MODIFY trang_thai ENUM('CHO_DUYET','DA_DUYET','TU_CHOI','DA_HUY') NOT NULL DEFAULT 'CHO_DUYET',
    ADD CONSTRAINT ck_nop_tien_xu_ly CHECK (
        (trang_thai = 'CHO_DUYET' AND xu_ly_boi IS NULL AND xu_ly_luc IS NULL AND ngay_thu IS NULL AND ly_do IS NULL)
        OR (trang_thai = 'DA_DUYET' AND xu_ly_boi IS NOT NULL AND xu_ly_luc IS NOT NULL AND ngay_thu IS NOT NULL AND ly_do IS NULL)
        OR (trang_thai = 'TU_CHOI' AND xu_ly_boi IS NOT NULL AND xu_ly_luc IS NOT NULL AND ngay_thu IS NULL AND ly_do IS NOT NULL)
        OR (trang_thai = 'DA_HUY' AND xu_ly_boi = nguoi_khai_id AND xu_ly_boi IS NOT NULL AND xu_ly_luc IS NOT NULL AND ngay_thu IS NULL AND ly_do IS NULL)
    );

ALTER TABLE thong_bao_cu_dan MODIFY loai ENUM('GUI_XE','PHAN_ANH','NOP_TIEN','GOP_QUY') NOT NULL;

-- Không phát hành phiếu nợ cho quỹ. Chỉ ghi dong_gop trong giao dịch duyệt.
CREATE TABLE yeu_cau_gop_quy (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    ho_khau_id BIGINT UNSIGNED NOT NULL,
    dot_id BIGINT UNSIGNED NOT NULL,
    nguoi_khai_id BIGINT UNSIGNED NOT NULL,
    so_tien DECIMAL(16,0) NOT NULL CHECK (so_tien > 0),
    phuong_thuc ENUM('TIEN_MAT','CHUYEN_KHOAN') NOT NULL,
    ma_tham_chieu CHAR(22) UNIQUE,
    noi_dung VARCHAR(255),
    trang_thai ENUM('NHAP','CHO_DUYET','DA_DUYET','TU_CHOI','DA_HUY') NOT NULL,
    tao_luc DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    xu_ly_boi BIGINT UNSIGNED,
    xu_ly_luc DATETIME(3),
    ly_do VARCHAR(255),
    dong_gop_id BIGINT UNSIGNED UNIQUE,
    dang_cho BIGINT UNSIGNED GENERATED ALWAYS AS (CASE WHEN trang_thai = 'CHO_DUYET' THEN dot_id END) STORED,
    UNIQUE (ho_khau_id, dang_cho),
    INDEX (trang_thai, id),
    FOREIGN KEY (ho_khau_id) REFERENCES ho_khau(id),
    FOREIGN KEY (dot_id) REFERENCES dot_dong_gop(ky_thu_id),
    FOREIGN KEY (nguoi_khai_id) REFERENCES tai_khoan(id),
    FOREIGN KEY (xu_ly_boi) REFERENCES tai_khoan(id),
    FOREIGN KEY (dong_gop_id) REFERENCES dong_gop(id),
    CHECK ((trang_thai = 'DA_DUYET') = (dong_gop_id IS NOT NULL))
) ENGINE=InnoDB;
