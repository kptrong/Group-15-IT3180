-- Nạp một lần vào database thử riêng đã áp dụng V1, V2 và V3.
START TRANSACTION;
INSERT INTO can_ho(ma_can) VALUES ('302');
SET @apt=LAST_INSERT_ID();
INSERT INTO ho_khau(ma_ho,tao_luc) VALUES ('BM-H01',NOW());
SET @house=LAST_INSERT_ID();
INSERT INTO nhan_khau(ho_ten) VALUES ('Chủ hộ mẫu');
INSERT INTO thanh_vien_ho(ho_khau_id,nhan_khau_id,vai_tro,tu_ngay) VALUES (@house,LAST_INSERT_ID(),'CHU_HO','2026-11-01');
INSERT INTO khoang_o(can_ho_id,ho_khau_id,tu_ngay) VALUES (@apt,@house,'2026-11-01');
INSERT INTO dien_tich_can_ho(can_ho_id,dien_tich_m2,tu_ngay) VALUES (@apt,75,'2026-11-01');
INSERT INTO loai_khoan_thu(ma_loai,ten,nhom,chu_ky,cach_tinh,tu_ngay) VALUES
 ('QL','Phí quản lý','BAT_BUOC','THANG','DIEN_TICH','2026-01-01'),
 ('DV','Phí dịch vụ','BAT_BUOC','THANG','DIEN_TICH','2026-01-01'),
 ('XE','Phí gửi xe','BAT_BUOC','THANG','GUI_XE','2026-01-01'),
 ('DIEN','Điện','THU_HO','THANG','THONG_BAO','2026-01-01'),
 ('QUY','Quỹ tự nguyện','TU_NGUYEN','DOT','THUC_GOP','2026-01-01');
INSERT INTO don_gia_phi(loai_khoan_thu_id,don_gia,tu_ngay)
 SELECT id,CASE ma_loai WHEN 'QL' THEN 7000 ELSE 10000 END,'2026-01-01' FROM loai_khoan_thu WHERE ma_loai IN ('QL','DV');
INSERT INTO loai_xe(ma_loai,ten) VALUES ('XE_MAY','Xe máy');
SET @type=LAST_INSERT_ID();
INSERT INTO don_gia_gui_xe(loai_xe_id,gia_thang,tu_ngay) VALUES (@type,70000,'2026-01-01');
INSERT INTO phuong_tien(bien_so) VALUES ('29B1-000.05');
INSERT INTO dang_ky_gui_xe(phuong_tien_id,ho_khau_id,loai_xe_id,tu_ngay,den_ngay)
 VALUES (LAST_INSERT_ID(),@house,@type,'2026-12-05','2026-12-31');
INSERT INTO ky_thu(loai_ky,nam,thang) VALUES ('THANG',2026,12);
SET @period=LAST_INSERT_ID();
INSERT INTO nha_cung_cap(ma_nha_cung_cap,ten) VALUES ('NCC05','Nhà cung cấp mẫu');
INSERT INTO thong_bao_thu_ho(nha_cung_cap_id,loai_khoan_thu_id,ky_thu_id,ma_thong_bao,phien_ban,nhan_luc)
 SELECT LAST_INSERT_ID(),id,@period,'TB-12',1,NOW() FROM loai_khoan_thu WHERE ma_loai='DIEN';
INSERT INTO dong_thong_bao_thu_ho(thong_bao_id,so_dong,ho_khau_id,so_tien_nguon,han_nop_nguon,trang_thai)
 VALUES (LAST_INSERT_ID(),1,@house,450000,'2027-01-05','DA_CHON');
COMMIT;
