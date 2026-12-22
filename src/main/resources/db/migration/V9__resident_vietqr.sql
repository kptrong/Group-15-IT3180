CREATE TABLE yeu_cau_vietqr (
    ma_tham_chieu CHAR(22) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
    phieu_thu_id BIGINT UNSIGNED NOT NULL,
    nguoi_khai_id BIGINT UNSIGNED NOT NULL,
    so_tien DECIMAL(13,0) NOT NULL CHECK (so_tien > 0),
    bin_ngan_hang CHAR(6) CHARACTER SET ascii NOT NULL,
    ten_ngan_hang VARCHAR(120) NOT NULL,
    so_tai_khoan VARCHAR(19) CHARACTER SET ascii NOT NULL,
    chu_tai_khoan VARCHAR(120) NOT NULL,
    tao_luc DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    FOREIGN KEY (phieu_thu_id) REFERENCES phieu_thu(id),
    FOREIGN KEY (nguoi_khai_id) REFERENCES tai_khoan(id)
) ENGINE=InnoDB;

ALTER TABLE giao_dich_nop_tien
    ADD COLUMN ma_vietqr CHAR(22) CHARACTER SET ascii COLLATE ascii_bin,
    ADD CONSTRAINT uq_nop_tien_vietqr UNIQUE (ma_vietqr),
    ADD CONSTRAINT fk_nop_tien_vietqr FOREIGN KEY (ma_vietqr) REFERENCES yeu_cau_vietqr(ma_tham_chieu),
    ADD CONSTRAINT ck_nop_tien_vietqr CHECK (ma_vietqr IS NULL OR phuong_thuc = 'CHUYEN_KHOAN');
