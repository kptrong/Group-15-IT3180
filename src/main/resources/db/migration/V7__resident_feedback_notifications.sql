CREATE TABLE phan_anh_cu_dan (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    tai_khoan_id BIGINT UNSIGNED NOT NULL,
    ho_khau_id BIGINT UNSIGNED NOT NULL,
    loai ENUM('CU_TRU','GUI_XE','KHOAN_THU','KHAC') NOT NULL,
    noi_dung VARCHAR(2000) NOT NULL,
    trang_thai ENUM('MOI','DANG_XU_LY','DA_XU_LY') NOT NULL DEFAULT 'MOI',
    phan_hoi VARCHAR(2000),
    phien_ban INT UNSIGNED NOT NULL DEFAULT 0,
    xu_ly_boi BIGINT UNSIGNED,
    xu_ly_luc DATETIME(3),
    tao_luc DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    FOREIGN KEY (tai_khoan_id) REFERENCES tai_khoan(id),
    FOREIGN KEY (ho_khau_id) REFERENCES ho_khau(id),
    FOREIGN KEY (xu_ly_boi) REFERENCES tai_khoan(id),
    INDEX (tai_khoan_id, ho_khau_id, id)
) ENGINE=InnoDB;

CREATE TABLE thong_bao_cu_dan (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    tai_khoan_id BIGINT UNSIGNED NOT NULL,
    ho_khau_id BIGINT UNSIGNED NOT NULL,
    loai ENUM('GUI_XE','PHAN_ANH') NOT NULL,
    nguon_id BIGINT UNSIGNED NOT NULL,
    phien_ban INT UNSIGNED NOT NULL,
    noi_dung VARCHAR(255) NOT NULL,
    tao_luc DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    da_doc_luc DATETIME(3),
    UNIQUE (tai_khoan_id, loai, nguon_id, phien_ban),
    FOREIGN KEY (tai_khoan_id) REFERENCES tai_khoan(id),
    FOREIGN KEY (ho_khau_id) REFERENCES ho_khau(id),
    INDEX (tai_khoan_id, ho_khau_id, da_doc_luc)
) ENGINE=InnoDB;
