CREATE TABLE yeu_cau_dang_ky (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    ten_dang_nhap VARCHAR(64) COLLATE utf8mb4_0900_bin NOT NULL,
    ho_ten VARCHAR(120) NOT NULL,
    email VARCHAR(254),
    dien_thoai VARCHAR(20),
    trang_thai ENUM('CHO_DUYET', 'DA_DUYET', 'TU_CHOI') NOT NULL,
    ten_dang_nhap_cho VARCHAR(64) COLLATE utf8mb4_0900_bin
        GENERATED ALWAYS AS (CASE WHEN trang_thai = 'CHO_DUYET' THEN ten_dang_nhap END) STORED,
    gui_luc DATETIME(3) NOT NULL,
    duyet_boi_id BIGINT UNSIGNED,
    duyet_luc DATETIME(3),
    ly_do VARCHAR(255),
    PRIMARY KEY (id),
    UNIQUE KEY uq_yeu_cau_ten_cho (ten_dang_nhap_cho),
    CONSTRAINT ck_yeu_cau_lien_he CHECK (email IS NOT NULL OR dien_thoai IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE tai_khoan (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    yeu_cau_id BIGINT UNSIGNED,
    ten_dang_nhap VARCHAR(64) COLLATE utf8mb4_0900_bin NOT NULL,
    mat_khau_bam VARCHAR(255) NOT NULL,
    quyen ENUM('CAP_TAI_KHOAN', 'NGHIEP_VU') NOT NULL,
    trang_thai ENUM('CHO_KICH_HOAT', 'HOAT_DONG', 'KHOA') NOT NULL,
    ho_ten VARCHAR(120) NOT NULL,
    email VARCHAR(254),
    dien_thoai VARCHAR(20),
    tao_luc DATETIME(3) NOT NULL,
    doi_mat_khau_luc DATETIME(3),
    PRIMARY KEY (id),
    UNIQUE KEY uq_tai_khoan_ten (ten_dang_nhap),
    UNIQUE KEY uq_tai_khoan_yeu_cau (yeu_cau_id),
    CONSTRAINT fk_tai_khoan_yeu_cau FOREIGN KEY (yeu_cau_id) REFERENCES yeu_cau_dang_ky (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Add the reverse reference after both tables have been created.
ALTER TABLE yeu_cau_dang_ky
    ADD CONSTRAINT fk_yeu_cau_nguoi_duyet FOREIGN KEY (duyet_boi_id) REFERENCES tai_khoan (id);

CREATE TABLE can_ho (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    ma_can VARCHAR(32) COLLATE utf8mb4_0900_bin NOT NULL,
    tang SMALLINT,
    vi_tri VARCHAR(120),
    ghi_chu VARCHAR(255),
    PRIMARY KEY (id),
    UNIQUE KEY uq_can_ho_ma (ma_can)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE dien_tich_can_ho (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    can_ho_id BIGINT UNSIGNED NOT NULL,
    dien_tich_m2 DECIMAL(10,2) NOT NULL,
    tu_ngay DATE NOT NULL,
    den_ngay DATE,
    PRIMARY KEY (id),
    UNIQUE KEY uq_dien_tich_can_moc (can_ho_id, tu_ngay),
    CONSTRAINT fk_dien_tich_can FOREIGN KEY (can_ho_id) REFERENCES can_ho (id),
    CONSTRAINT ck_dien_tich_duong CHECK (dien_tich_m2 > 0),
    CONSTRAINT ck_dien_tich_khoang CHECK (den_ngay IS NULL OR den_ngay > tu_ngay)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ho_khau (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    ma_ho VARCHAR(32) COLLATE utf8mb4_0900_bin NOT NULL,
    tao_luc DATETIME(3) NOT NULL,
    ghi_chu VARCHAR(255),
    PRIMARY KEY (id),
    UNIQUE KEY uq_ho_khau_ma (ma_ho)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE nhan_khau (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    ho_ten VARCHAR(120) NOT NULL,
    so_dinh_danh VARCHAR(20) COLLATE utf8mb4_0900_bin,
    ngay_sinh DATE,
    dien_thoai VARCHAR(20),
    ghi_chu VARCHAR(255),
    PRIMARY KEY (id),
    UNIQUE KEY uq_nhan_khau_dinh_danh (so_dinh_danh)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE khoang_o (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    can_ho_id BIGINT UNSIGNED NOT NULL,
    ho_khau_id BIGINT UNSIGNED NOT NULL,
    tu_ngay DATE NOT NULL,
    den_ngay DATE,
    PRIMARY KEY (id),
    UNIQUE KEY uq_khoang_o_can_moc (can_ho_id, tu_ngay),
    UNIQUE KEY uq_khoang_o_ho_moc (ho_khau_id, tu_ngay),
    CONSTRAINT fk_khoang_o_can FOREIGN KEY (can_ho_id) REFERENCES can_ho (id),
    CONSTRAINT fk_khoang_o_ho FOREIGN KEY (ho_khau_id) REFERENCES ho_khau (id),
    CONSTRAINT ck_khoang_o_ngay CHECK (den_ngay IS NULL OR den_ngay > tu_ngay)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE thanh_vien_ho (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    ho_khau_id BIGINT UNSIGNED NOT NULL,
    nhan_khau_id BIGINT UNSIGNED NOT NULL,
    vai_tro ENUM('CHU_HO', 'THANH_VIEN') NOT NULL,
    quan_he VARCHAR(40),
    tu_ngay DATE NOT NULL,
    den_ngay DATE,
    PRIMARY KEY (id),
    UNIQUE KEY uq_thanh_vien_nhan_khau_moc (nhan_khau_id, tu_ngay),
    KEY ix_thanh_vien_ho_moc (ho_khau_id, tu_ngay),
    CONSTRAINT fk_thanh_vien_ho FOREIGN KEY (ho_khau_id) REFERENCES ho_khau (id),
    CONSTRAINT fk_thanh_vien_nhan_khau FOREIGN KEY (nhan_khau_id) REFERENCES nhan_khau (id),
    CONSTRAINT ck_thanh_vien_khoang CHECK (den_ngay IS NULL OR den_ngay > tu_ngay)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE bien_dong_nhan_khau (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    ho_khau_id BIGINT UNSIGNED,
    nhan_khau_id BIGINT UNSIGNED,
    loai ENUM('CHUYEN_DEN', 'CHUYEN_DI', 'CHUYEN_CAN', 'THEM_THANH_VIEN', 'ROI_HO', 'DOI_CHU_HO') NOT NULL,
    ngay_hieu_luc DATE NOT NULL,
    ly_do VARCHAR(255),
    ghi_boi_id BIGINT UNSIGNED NOT NULL,
    ghi_luc DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_bien_dong_ho FOREIGN KEY (ho_khau_id) REFERENCES ho_khau (id),
    CONSTRAINT fk_bien_dong_nhan_khau FOREIGN KEY (nhan_khau_id) REFERENCES nhan_khau (id),
    CONSTRAINT fk_bien_dong_nguoi_ghi FOREIGN KEY (ghi_boi_id) REFERENCES tai_khoan (id),
    CONSTRAINT ck_bien_dong_chu_the CHECK (ho_khau_id IS NOT NULL OR nhan_khau_id IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE tam_tru_tam_vang (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    nhan_khau_id BIGINT UNSIGNED NOT NULL,
    ho_khau_id BIGINT UNSIGNED,
    loai ENUM('TAM_TRU', 'TAM_VANG') NOT NULL,
    tu_ngay DATE NOT NULL,
    den_ngay DATE,
    ly_do VARCHAR(255) NOT NULL,
    ghi_boi_id BIGINT UNSIGNED NOT NULL,
    ghi_luc DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_khai_bao_nhan_khau FOREIGN KEY (nhan_khau_id) REFERENCES nhan_khau (id),
    CONSTRAINT fk_khai_bao_ho FOREIGN KEY (ho_khau_id) REFERENCES ho_khau (id),
    CONSTRAINT fk_khai_bao_nguoi_ghi FOREIGN KEY (ghi_boi_id) REFERENCES tai_khoan (id),
    CONSTRAINT ck_khai_bao_khoang CHECK (den_ngay IS NULL OR den_ngay > tu_ngay)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE loai_khoan_thu (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    ma_loai VARCHAR(32) COLLATE utf8mb4_0900_bin NOT NULL,
    ten VARCHAR(120) NOT NULL,
    nhom ENUM('BAT_BUOC', 'TU_NGUYEN', 'THU_HO') NOT NULL,
    chu_ky ENUM('THANG', 'NAM', 'DOT') NOT NULL,
    cach_tinh ENUM('DIEN_TICH', 'CO_DINH', 'THANH_VIEN', 'NHAP_TAY', 'GUI_XE', 'THONG_BAO', 'THUC_GOP') NOT NULL,
    tu_ngay DATE NOT NULL,
    den_ngay DATE,
    PRIMARY KEY (id),
    UNIQUE KEY uq_loai_khoan_thu_ma (ma_loai),
    CONSTRAINT ck_loai_khoan_thu_khoang CHECK (den_ngay IS NULL OR den_ngay > tu_ngay),
    CONSTRAINT ck_loai_khoan_thu_phan_loai CHECK (
        (nhom = 'TU_NGUYEN' AND chu_ky = 'DOT' AND cach_tinh = 'THUC_GOP')
        OR (nhom = 'THU_HO' AND chu_ky = 'THANG' AND cach_tinh = 'THONG_BAO')
        OR (nhom = 'BAT_BUOC' AND chu_ky IN ('THANG', 'NAM')
            AND cach_tinh IN ('DIEN_TICH', 'CO_DINH', 'THANH_VIEN', 'NHAP_TAY'))
        OR (nhom = 'BAT_BUOC' AND chu_ky = 'THANG' AND cach_tinh = 'GUI_XE')
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ky_thu (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    loai_ky ENUM('THANG', 'NAM', 'DOT') NOT NULL,
    nam SMALLINT UNSIGNED,
    thang TINYINT UNSIGNED,
    ma_dot VARCHAR(40) COLLATE utf8mb4_0900_bin,
    PRIMARY KEY (id),
    UNIQUE KEY uq_ky_thu_thoi_gian (loai_ky, nam, thang),
    UNIQUE KEY uq_ky_thu_ma_dot (ma_dot),
    CONSTRAINT ck_ky_thu_dinh_dang CHECK (
        (loai_ky = 'THANG' AND nam IS NOT NULL AND nam BETWEEN 1000 AND 9999
            AND thang IS NOT NULL AND thang BETWEEN 1 AND 12 AND ma_dot IS NULL)
        OR (loai_ky = 'NAM' AND nam IS NOT NULL AND nam BETWEEN 1000 AND 9999
            AND thang IS NOT NULL AND thang = 0 AND ma_dot IS NULL)
        OR (loai_ky = 'DOT' AND nam IS NULL AND thang IS NULL
            AND ma_dot IS NOT NULL AND CHAR_LENGTH(TRIM(ma_dot)) > 0)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE don_gia_phi (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    loai_khoan_thu_id BIGINT UNSIGNED NOT NULL,
    don_gia DECIMAL(17,4) NOT NULL,
    tu_ngay DATE NOT NULL,
    den_ngay DATE,
    PRIMARY KEY (id),
    UNIQUE KEY uq_don_gia_phi_loai_moc (loai_khoan_thu_id, tu_ngay),
    CONSTRAINT fk_don_gia_phi_loai FOREIGN KEY (loai_khoan_thu_id) REFERENCES loai_khoan_thu (id),
    CONSTRAINT ck_don_gia_phi_duong CHECK (don_gia > 0),
    CONSTRAINT ck_don_gia_phi_khoang CHECK (den_ngay IS NULL OR den_ngay > tu_ngay)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE dot_dong_gop (
    ky_thu_id BIGINT UNSIGNED NOT NULL,
    loai_khoan_thu_id BIGINT UNSIGNED NOT NULL,
    ten_dot VARCHAR(120) NOT NULL,
    muc_dich VARCHAR(255),
    ngay_mo DATE NOT NULL,
    ngay_ket_thuc DATE NOT NULL,
    muc_goi_y DECIMAL(16,0),
    trang_thai ENUM('MO', 'DONG') NOT NULL,
    tao_boi_id BIGINT UNSIGNED NOT NULL,
    tao_luc DATETIME(3) NOT NULL,
    PRIMARY KEY (ky_thu_id),
    CONSTRAINT fk_dot_dong_gop_ky FOREIGN KEY (ky_thu_id) REFERENCES ky_thu (id),
    CONSTRAINT fk_dot_dong_gop_loai FOREIGN KEY (loai_khoan_thu_id) REFERENCES loai_khoan_thu (id),
    CONSTRAINT fk_dot_dong_gop_nguoi_tao FOREIGN KEY (tao_boi_id) REFERENCES tai_khoan (id),
    CONSTRAINT ck_dot_dong_gop_khoang CHECK (ngay_ket_thuc >= ngay_mo),
    CONSTRAINT ck_dot_dong_gop_muc_goi_y CHECK (muc_goi_y IS NULL OR muc_goi_y > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE dong_gop (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    ho_khau_id BIGINT UNSIGNED NOT NULL,
    dot_id BIGINT UNSIGNED NOT NULL,
    so_tien DECIMAL(16,0) NOT NULL,
    ngay_thu DATE NOT NULL,
    ghi_boi_id BIGINT UNSIGNED NOT NULL,
    ghi_luc DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_dong_gop_ho_dot (ho_khau_id, dot_id),
    KEY ix_dong_gop_dot_ngay_thu (dot_id, ngay_thu),
    CONSTRAINT fk_dong_gop_ho FOREIGN KEY (ho_khau_id) REFERENCES ho_khau (id),
    CONSTRAINT fk_dong_gop_dot FOREIGN KEY (dot_id) REFERENCES dot_dong_gop (ky_thu_id),
    CONSTRAINT fk_dong_gop_nguoi_ghi FOREIGN KEY (ghi_boi_id) REFERENCES tai_khoan (id),
    CONSTRAINT ck_dong_gop_so_tien CHECK (so_tien > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE phieu_thu (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    ho_khau_id BIGINT UNSIGNED NOT NULL,
    loai_khoan_thu_id BIGINT UNSIGNED NOT NULL,
    ky_thu_id BIGINT UNSIGNED NOT NULL,
    khoang_o_id BIGINT UNSIGNED,
    ngay_xet DATE,
    so_tien_goc DECIMAL(16,0) NOT NULL,
    so_tien_hien_hanh DECIMAL(16,0) NOT NULL,
    can_cu_goc JSON NOT NULL,
    han_nop DATE NOT NULL,
    trang_thai ENUM('CHUA_THU', 'DA_THU', 'DA_HUY') NOT NULL,
    ghi_chu VARCHAR(255),
    tao_boi_id BIGINT UNSIGNED,
    tao_luc DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_phieu_thu_ho_loai_ky (ho_khau_id, loai_khoan_thu_id, ky_thu_id),
    KEY ix_phieu_thu_ky_trang_thai_han (ky_thu_id, trang_thai, han_nop),
    CONSTRAINT fk_phieu_thu_ho FOREIGN KEY (ho_khau_id) REFERENCES ho_khau (id),
    CONSTRAINT fk_phieu_thu_loai FOREIGN KEY (loai_khoan_thu_id) REFERENCES loai_khoan_thu (id),
    CONSTRAINT fk_phieu_thu_ky FOREIGN KEY (ky_thu_id) REFERENCES ky_thu (id),
    CONSTRAINT fk_phieu_thu_khoang_o FOREIGN KEY (khoang_o_id) REFERENCES khoang_o (id),
    CONSTRAINT fk_phieu_thu_nguoi_tao FOREIGN KEY (tao_boi_id) REFERENCES tai_khoan (id),
    CONSTRAINT ck_phieu_thu_so_tien CHECK (so_tien_goc > 0 AND so_tien_hien_hanh > 0),
    CONSTRAINT ck_phieu_thu_can_cu CHECK (JSON_TYPE(can_cu_goc) = 'OBJECT')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE thanh_toan_phieu (
    phieu_thu_id BIGINT UNSIGNED NOT NULL,
    so_tien_thuc_nhan DECIMAL(16,0) NOT NULL,
    ngay_thu DATE NOT NULL,
    xac_nhan_boi_id BIGINT UNSIGNED NOT NULL,
    ghi_luc DATETIME(3) NOT NULL,
    PRIMARY KEY (phieu_thu_id),
    CONSTRAINT fk_thanh_toan_phieu FOREIGN KEY (phieu_thu_id) REFERENCES phieu_thu (id),
    CONSTRAINT fk_thanh_toan_nguoi_xac_nhan FOREIGN KEY (xac_nhan_boi_id) REFERENCES tai_khoan (id),
    CONSTRAINT ck_thanh_toan_so_tien CHECK (so_tien_thuc_nhan > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE dieu_chinh_phieu (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    phieu_thu_id BIGINT UNSIGNED NOT NULL,
    thuc_hien_boi_id BIGINT UNSIGNED NOT NULL,
    loai ENUM('CHINH_SUA', 'HUY', 'DOI_SOAT') NOT NULL,
    ly_do VARCHAR(255) NOT NULL,
    truoc JSON,
    sau JSON,
    ghi_luc DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_dieu_chinh_phieu FOREIGN KEY (phieu_thu_id) REFERENCES phieu_thu (id),
    CONSTRAINT fk_dieu_chinh_nguoi_thuc_hien FOREIGN KEY (thuc_hien_boi_id) REFERENCES tai_khoan (id),
    CONSTRAINT ck_dieu_chinh_gia_tri CHECK (loai = 'DOI_SOAT' OR (truoc IS NOT NULL AND sau IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE lan_sinh_phieu (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    ky_thu_id BIGINT UNSIGNED NOT NULL,
    nguon ENUM('THU_CONG', 'LICH') NOT NULL,
    pham_vi ENUM('TAT_CA', 'GUI_XE') NOT NULL,
    kich_hoat_boi_id BIGINT UNSIGNED,
    bat_dau_luc DATETIME(3) NOT NULL,
    ket_thuc_luc DATETIME(3),
    trang_thai ENUM('DANG_CHAY', 'HOAN_TAT', 'CO_LOI', 'THAT_BAI') NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_lan_sinh_ky FOREIGN KEY (ky_thu_id) REFERENCES ky_thu (id),
    CONSTRAINT fk_lan_sinh_nguoi_kich_hoat FOREIGN KEY (kich_hoat_boi_id) REFERENCES tai_khoan (id),
    CONSTRAINT ck_lan_sinh_khoang CHECK (ket_thuc_luc IS NULL OR ket_thuc_luc >= bat_dau_luc),
    CONSTRAINT ck_lan_sinh_nguoi_kich_hoat CHECK (nguon <> 'THU_CONG' OR kich_hoat_boi_id IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ket_qua_sinh_phieu (
    lan_sinh_id BIGINT UNSIGNED NOT NULL,
    ho_khau_id BIGINT UNSIGNED NOT NULL,
    loai_khoan_thu_id BIGINT UNSIGNED NOT NULL,
    phieu_thu_id BIGINT UNSIGNED,
    ket_qua ENUM('TAO_MOI', 'DA_CO', 'THIEU_DU_LIEU', 'MIEN', 'NGOAI_DIEN', 'LOI') NOT NULL,
    chi_tiet VARCHAR(500),
    ghi_luc DATETIME(3) NOT NULL,
    PRIMARY KEY (lan_sinh_id, ho_khau_id, loai_khoan_thu_id),
    CONSTRAINT fk_ket_qua_lan_sinh FOREIGN KEY (lan_sinh_id) REFERENCES lan_sinh_phieu (id),
    CONSTRAINT fk_ket_qua_ho FOREIGN KEY (ho_khau_id) REFERENCES ho_khau (id),
    CONSTRAINT fk_ket_qua_loai FOREIGN KEY (loai_khoan_thu_id) REFERENCES loai_khoan_thu (id),
    CONSTRAINT fk_ket_qua_phieu FOREIGN KEY (phieu_thu_id) REFERENCES phieu_thu (id),
    CONSTRAINT ck_ket_qua_phieu CHECK (ket_qua NOT IN ('TAO_MOI', 'DA_CO') OR phieu_thu_id IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
