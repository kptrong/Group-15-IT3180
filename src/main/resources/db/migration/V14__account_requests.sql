-- Tên đăng nhập được người duyệt đặt, các đơn trước V14 vẫn giữ dữ liệu đã nhập.
ALTER TABLE yeu_cau_dang_ky
    MODIFY ten_dang_nhap VARCHAR(64) COLLATE utf8mb4_0900_bin NULL,
    MODIFY nhom ENUM('NHAN_VIEN','CU_DAN','BAN_QUAN_LY','KY_THUAT_VIEN') NULL,
    ADD COLUMN so_dinh_danh VARCHAR(20) COLLATE utf8mb4_0900_bin NULL;
