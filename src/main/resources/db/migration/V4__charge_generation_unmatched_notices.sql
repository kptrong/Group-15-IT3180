CREATE TABLE loi_thong_bao_lan_sinh (
    lan_sinh_id BIGINT UNSIGNED NOT NULL,
    dong_thong_bao_id BIGINT UNSIGNED NOT NULL,
    ma_loai VARCHAR(32) NOT NULL,
    chi_tiet VARCHAR(500) NOT NULL,
    PRIMARY KEY (lan_sinh_id, dong_thong_bao_id),
    CONSTRAINT fk_loi_thong_bao_lan_sinh FOREIGN KEY (lan_sinh_id) REFERENCES lan_sinh_phieu (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
