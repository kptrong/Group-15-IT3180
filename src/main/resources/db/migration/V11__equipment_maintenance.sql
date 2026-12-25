ALTER TABLE tai_khoan
    MODIFY quyen ENUM('CAP_TAI_KHOAN','NGHIEP_VU','RESIDENT','KY_THUAT_VIEN') NOT NULL;

CREATE TABLE thiet_bi (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    ma_thiet_bi VARCHAR(32) COLLATE utf8mb4_0900_bin NOT NULL UNIQUE,
    ten VARCHAR(120) NOT NULL,
    loai VARCHAR(80) NOT NULL,
    vi_tri VARCHAR(160) NOT NULL,
    ngay_su_dung DATE NOT NULL,
    ghi_chu VARCHAR(1000),
    trang_thai ENUM('DANG_HOAT_DONG','DANG_BAO_TRI','NGUNG_SU_DUNG') NOT NULL DEFAULT 'DANG_HOAT_DONG',
    phien_ban BIGINT UNSIGNED NOT NULL DEFAULT 0,
    INDEX ix_thiet_bi_loai_trang_thai (loai, trang_thai)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- One schedule is one work item. DATETIME values in this module use Asia/Ho_Chi_Minh.
CREATE TABLE cong_viec_bao_tri (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    thiet_bi_id BIGINT UNSIGNED NOT NULL,
    noi_dung VARCHAR(1000) NOT NULL,
    bat_dau_du_kien DATETIME(3) NOT NULL,
    ket_thuc_du_kien DATETIME(3) NOT NULL,
    ky_thuat_vien_id BIGINT UNSIGNED,
    ghi_chu VARCHAR(1000),
    trang_thai ENUM('CHO_PHAN_CONG','DA_PHAN_CONG','DANG_THUC_HIEN','HOAN_THANH','DA_HUY') NOT NULL,
    bat_dau_thuc_te DATETIME(3),
    ket_thuc_thuc_te DATETIME(3),
    ket_qua VARCHAR(2000),
    ly_do_huy VARCHAR(1000),
    tao_boi BIGINT UNSIGNED NOT NULL,
    tao_luc DATETIME(3) NOT NULL,
    phien_ban BIGINT UNSIGNED NOT NULL DEFAULT 0,
    thiet_bi_dang_lam BIGINT UNSIGNED GENERATED ALWAYS AS
        (CASE WHEN trang_thai='DANG_THUC_HIEN' THEN thiet_bi_id END) STORED,
    ky_thuat_dang_lam BIGINT UNSIGNED GENERATED ALWAYS AS
        (CASE WHEN trang_thai='DANG_THUC_HIEN' THEN ky_thuat_vien_id END) STORED,
    UNIQUE (thiet_bi_dang_lam),
    UNIQUE (ky_thuat_dang_lam),
    FOREIGN KEY (thiet_bi_id) REFERENCES thiet_bi(id),
    FOREIGN KEY (ky_thuat_vien_id) REFERENCES tai_khoan(id),
    FOREIGN KEY (tao_boi) REFERENCES tai_khoan(id),
    CONSTRAINT ck_bao_tri_khoang CHECK (ket_thuc_du_kien > bat_dau_du_kien),
    CONSTRAINT ck_bao_tri_phan_cong CHECK (
        (trang_thai = 'CHO_PHAN_CONG' AND ky_thuat_vien_id IS NULL)
        OR (trang_thai IN ('DA_PHAN_CONG','DANG_THUC_HIEN','HOAN_THANH') AND ky_thuat_vien_id IS NOT NULL)
        OR trang_thai = 'DA_HUY'),
    CONSTRAINT ck_bao_tri_thuc_te CHECK (
        (trang_thai IN ('CHO_PHAN_CONG','DA_PHAN_CONG') AND bat_dau_thuc_te IS NULL AND ket_thuc_thuc_te IS NULL)
        OR (trang_thai = 'DANG_THUC_HIEN' AND bat_dau_thuc_te IS NOT NULL AND ket_thuc_thuc_te IS NULL)
        OR (trang_thai = 'HOAN_THANH' AND bat_dau_thuc_te IS NOT NULL AND ket_thuc_thuc_te IS NOT NULL AND ket_thuc_thuc_te >= bat_dau_thuc_te)
        OR (trang_thai = 'DA_HUY' AND ((bat_dau_thuc_te IS NULL AND ket_thuc_thuc_te IS NULL)
            OR (bat_dau_thuc_te IS NOT NULL AND ket_thuc_thuc_te IS NOT NULL AND ket_thuc_thuc_te >= bat_dau_thuc_te)))),
    CONSTRAINT ck_bao_tri_ket_qua CHECK (
        (trang_thai = 'HOAN_THANH' AND ket_qua IS NOT NULL AND CHAR_LENGTH(TRIM(ket_qua)) > 0)
        OR (trang_thai <> 'HOAN_THANH' AND ket_qua IS NULL)),
    CONSTRAINT ck_bao_tri_huy CHECK (
        (trang_thai = 'DA_HUY' AND ly_do_huy IS NOT NULL AND CHAR_LENGTH(TRIM(ly_do_huy)) > 0)
        OR (trang_thai <> 'DA_HUY' AND ly_do_huy IS NULL)),
    INDEX ix_bao_tri_thiet_bi (thiet_bi_id, trang_thai, bat_dau_du_kien, ket_thuc_du_kien),
    INDEX ix_bao_tri_ky_thuat (ky_thuat_vien_id, trang_thai, bat_dau_du_kien, ket_thuc_du_kien),
    INDEX ix_bao_tri_thoi_gian (bat_dau_du_kien, ket_thuc_du_kien)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE lich_su_bao_tri (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    cong_viec_id BIGINT UNSIGNED NOT NULL,
    phien_ban BIGINT UNSIGNED NOT NULL,
    hanh_dong ENUM('TAO_LICH','DOI_LICH_PHAN_CONG','BAT_DAU','HOAN_THANH','HUY') NOT NULL,
    trang_thai_truoc VARCHAR(24),
    trang_thai_sau VARCHAR(24) NOT NULL,
    chi_tiet VARCHAR(2000) NOT NULL,
    nguoi_thao_tac_id BIGINT UNSIGNED NOT NULL,
    thoi_diem DATETIME(3) NOT NULL,
    FOREIGN KEY (cong_viec_id) REFERENCES cong_viec_bao_tri(id),
    FOREIGN KEY (nguoi_thao_tac_id) REFERENCES tai_khoan(id),
    UNIQUE (cong_viec_id, phien_ban)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
