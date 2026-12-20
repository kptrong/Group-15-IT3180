ALTER TABLE tai_khoan
    MODIFY quyen ENUM('CAP_TAI_KHOAN', 'NGHIEP_VU', 'RESIDENT') NOT NULL,
    ADD nhan_khau_id BIGINT UNSIGNED,
    ADD CONSTRAINT uq_tai_khoan_nhan_khau UNIQUE (nhan_khau_id),
    ADD CONSTRAINT fk_tai_khoan_nhan_khau FOREIGN KEY (nhan_khau_id) REFERENCES nhan_khau (id),
    ADD CONSTRAINT ck_tai_khoan_resident CHECK (
        (quyen = 'RESIDENT' AND nhan_khau_id IS NOT NULL)
        OR (quyen <> 'RESIDENT' AND nhan_khau_id IS NULL)
    );
