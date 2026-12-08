CREATE TABLE loai_xe (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    ma_loai VARCHAR(24) NOT NULL UNIQUE,
    ten VARCHAR(80) NOT NULL
) ENGINE=InnoDB;

CREATE TABLE phuong_tien (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    bien_so VARCHAR(24) NOT NULL UNIQUE,
    mo_ta VARCHAR(255)
) ENGINE=InnoDB;

CREATE TABLE dang_ky_gui_xe (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    phuong_tien_id BIGINT UNSIGNED NOT NULL,
    ho_khau_id BIGINT UNSIGNED NOT NULL,
    loai_xe_id BIGINT UNSIGNED NOT NULL,
    tu_ngay DATE NOT NULL,
    den_ngay DATE COMMENT 'Ngày cuối cùng còn gửi, tính cả ngày này',
    UNIQUE (phuong_tien_id, tu_ngay),
    FOREIGN KEY (phuong_tien_id) REFERENCES phuong_tien(id),
    FOREIGN KEY (ho_khau_id) REFERENCES ho_khau(id),
    FOREIGN KEY (loai_xe_id) REFERENCES loai_xe(id),
    CHECK (den_ngay IS NULL OR den_ngay >= tu_ngay)
) ENGINE=InnoDB;

CREATE TABLE don_gia_gui_xe (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    loai_xe_id BIGINT UNSIGNED NOT NULL,
    gia_thang DECIMAL(16,0) NOT NULL,
    tu_ngay DATE NOT NULL,
    den_ngay DATE,
    UNIQUE (loai_xe_id, tu_ngay),
    FOREIGN KEY (loai_xe_id) REFERENCES loai_xe(id),
    CHECK (gia_thang > 0 AND (den_ngay IS NULL OR den_ngay > tu_ngay))
) ENGINE=InnoDB;

CREATE TABLE chi_tiet_phi_gui_xe (
    phieu_thu_id BIGINT UNSIGNED NOT NULL,
    dang_ky_gui_xe_id BIGINT UNSIGNED NOT NULL,
    don_gia_gui_xe_id BIGINT UNSIGNED NOT NULL,
    bien_so_goc VARCHAR(24) NOT NULL,
    ma_loai_xe_goc VARCHAR(24) NOT NULL,
    gia_goc DECIMAL(16,0) NOT NULL,
    PRIMARY KEY (phieu_thu_id, dang_ky_gui_xe_id),
    UNIQUE (phieu_thu_id, bien_so_goc),
    FOREIGN KEY (phieu_thu_id) REFERENCES phieu_thu(id),
    FOREIGN KEY (dang_ky_gui_xe_id) REFERENCES dang_ky_gui_xe(id),
    FOREIGN KEY (don_gia_gui_xe_id) REFERENCES don_gia_gui_xe(id),
    CHECK (gia_goc > 0)
) ENGINE=InnoDB;

CREATE TABLE nha_cung_cap (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    ma_nha_cung_cap VARCHAR(32) NOT NULL UNIQUE,
    ten VARCHAR(150) NOT NULL
) ENGINE=InnoDB;

CREATE TABLE thong_bao_thu_ho (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    nha_cung_cap_id BIGINT UNSIGNED NOT NULL,
    loai_khoan_thu_id BIGINT UNSIGNED NOT NULL,
    ky_thu_id BIGINT UNSIGNED NOT NULL,
    ma_thong_bao VARCHAR(64) NOT NULL,
    phien_ban INT UNSIGNED NOT NULL,
    ngay_phat_hanh DATE,
    tep_tham_chieu VARCHAR(255),
    nhan_luc DATETIME(3) NOT NULL,
    UNIQUE (nha_cung_cap_id, loai_khoan_thu_id, ky_thu_id, ma_thong_bao, phien_ban),
    FOREIGN KEY (nha_cung_cap_id) REFERENCES nha_cung_cap(id),
    FOREIGN KEY (loai_khoan_thu_id) REFERENCES loai_khoan_thu(id),
    FOREIGN KEY (ky_thu_id) REFERENCES ky_thu(id),
    CHECK (phien_ban > 0)
) ENGINE=InnoDB;

CREATE TABLE dong_thong_bao_thu_ho (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    thong_bao_id BIGINT UNSIGNED NOT NULL,
    so_dong INT UNSIGNED NOT NULL,
    ma_doi_chieu VARCHAR(100),
    ho_khau_id BIGINT UNSIGNED,
    so_tien_nguon DECIMAL(16,0),
    han_nop_nguon DATE,
    trang_thai ENUM('CHO_DOI_CHIEU','DA_CHON','XUNG_DOT','DA_THAY_THE') NOT NULL,
    thay_the_dong_id BIGINT UNSIGNED,
    ghi_chu VARCHAR(255),
    UNIQUE (thong_bao_id, so_dong),
    FOREIGN KEY (thong_bao_id) REFERENCES thong_bao_thu_ho(id),
    FOREIGN KEY (ho_khau_id) REFERENCES ho_khau(id),
    FOREIGN KEY (thay_the_dong_id) REFERENCES dong_thong_bao_thu_ho(id),
    CHECK (so_dong > 0 AND (so_tien_nguon IS NULL OR so_tien_nguon >= 0)),
    CHECK (trang_thai <> 'DA_CHON' OR (ho_khau_id IS NOT NULL AND so_tien_nguon IS NOT NULL))
) ENGINE=InnoDB;

ALTER TABLE phieu_thu
    ADD dong_thong_bao_id BIGINT UNSIGNED UNIQUE,
    ADD FOREIGN KEY (dong_thong_bao_id) REFERENCES dong_thong_bao_thu_ho(id);
