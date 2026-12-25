-- Đơn cũ chưa chọn nhóm được chuyển đến quản trị viên để phân loại.
ALTER TABLE yeu_cau_dang_ky
    ADD COLUMN nhom ENUM('NHAN_VIEN', 'CU_DAN') NULL;

CREATE TABLE cau_hinh_lich (
    id TINYINT NOT NULL PRIMARY KEY,
    thang BOOLEAN NULL,
    nam BOOLEAN NULL,
    cap_nhat_boi BIGINT UNSIGNED,
    cap_nhat_luc DATETIME(3),
    CONSTRAINT ck_lich_duy_nhat CHECK (id = 1),
    CONSTRAINT fk_lich_quan_tri FOREIGN KEY (cap_nhat_boi) REFERENCES tai_khoan(id)
) ENGINE=InnoDB;

-- NULL dùng mặc định của môi trường triển khai.
INSERT INTO cau_hinh_lich (id) VALUES (1);
