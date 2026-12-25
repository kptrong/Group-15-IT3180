ALTER TABLE phan_anh_cu_dan
    MODIFY loai ENUM('CU_TRU','GUI_XE','KHOAN_THU','KHAC','KY_THUAT') NOT NULL;

-- A service request may concern an apartment rather than an inventoried device.
ALTER TABLE cong_viec_bao_tri
    MODIFY thiet_bi_id BIGINT UNSIGNED NULL,
    ADD phan_anh_id BIGINT UNSIGNED NULL,
    ADD CONSTRAINT fk_cong_viec_phan_anh FOREIGN KEY (phan_anh_id) REFERENCES phan_anh_cu_dan(id),
    ADD CONSTRAINT ck_cong_viec_nguon CHECK (thiet_bi_id IS NOT NULL OR phan_anh_id IS NOT NULL),
    ADD phan_anh_dang_mo BIGINT UNSIGNED GENERATED ALWAYS AS
        (CASE WHEN trang_thai NOT IN ('HOAN_THANH','DA_HUY') THEN phan_anh_id END) STORED,
    ADD UNIQUE (phan_anh_dang_mo),
    ADD INDEX ix_cong_viec_phan_anh (phan_anh_id, id);

-- A locked card can be replaced. The replaced card can never be reactivated.
CREATE TABLE the_gui_xe (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    dang_ky_id BIGINT UNSIGNED NOT NULL,
    cap_boi BIGINT UNSIGNED NOT NULL,
    cap_luc DATETIME(3) NOT NULL,
    khoa_boi BIGINT UNSIGNED,
    khoa_luc DATETIME(3),
    ly_do_khoa VARCHAR(255),
    thay_the_luc DATETIME(3),
    dang_ky_hien_tai BIGINT UNSIGNED GENERATED ALWAYS AS
        (CASE WHEN thay_the_luc IS NULL THEN dang_ky_id END) STORED,
    UNIQUE (dang_ky_hien_tai),
    INDEX ix_the_dang_ky (dang_ky_id, id),
    FOREIGN KEY (dang_ky_id) REFERENCES dang_ky_gui_xe(id),
    FOREIGN KEY (cap_boi) REFERENCES tai_khoan(id),
    FOREIGN KEY (khoa_boi) REFERENCES tai_khoan(id),
    CHECK ((khoa_luc IS NULL AND khoa_boi IS NULL AND ly_do_khoa IS NULL AND thay_the_luc IS NULL)
        OR (khoa_luc IS NOT NULL AND khoa_boi IS NOT NULL AND ly_do_khoa IS NOT NULL
            AND CHAR_LENGTH(TRIM(ly_do_khoa)) > 0 AND khoa_luc >= cap_luc)),
    CHECK (thay_the_luc IS NULL OR thay_the_luc >= khoa_luc)
) ENGINE=InnoDB;
