-- Only technician responses need a read marker; the other counters use workflow state.
CREATE TABLE phan_hoi_ky_thuat_da_doc (
    tai_khoan_id BIGINT UNSIGNED NOT NULL,
    lich_su_id BIGINT UNSIGNED NOT NULL,
    doc_luc DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (tai_khoan_id, lich_su_id),
    FOREIGN KEY (tai_khoan_id) REFERENCES tai_khoan(id),
    FOREIGN KEY (lich_su_id) REFERENCES lich_su_bao_tri(id)
) ENGINE=InnoDB;
