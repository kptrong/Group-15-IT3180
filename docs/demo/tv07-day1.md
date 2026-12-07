# TV07 · Thống kê Buổi 1

## Số liệu trên màn hình

Bộ lọc chọn **kỳ phí tháng** từ `ky_thu`. Ví dụ, phiếu của kỳ 12/2026 được thu ngày 02/01/2027 vẫn thuộc báo cáo kỳ 12/2026. Màn hình mở lần đầu ở tháng hiện tại theo giờ Việt Nam.

| Chỉ số | Quy tắc |
| --- | --- |
| Đã thu | Cộng `thanh_toan_phieu.so_tien_thuc_nhan` của phiếu `DA_THU` thuộc kỳ. |
| Còn phải thu | Cộng `phieu_thu.so_tien_hien_hanh` của phiếu `CHUA_THU` thuộc nhóm `BAT_BUOC` trong kỳ. |

Phiếu hủy được loại khỏi hai tổng. Đợt tự nguyện dùng sổ đóng góp và số tiền gợi ý của đợt không phát sinh công nợ. TV06 có thể đối soát theo các khóa `phieu_thu.ky_thu_id` và `thanh_toan_phieu.phieu_thu_id` sau khi luồng xác nhận thu được ghép.

## Chạy ca mẫu

1. Tạo database **demo riêng**, rồi chạy ứng dụng theo [README](../../README.md) để Flyway tạo bảng và khởi tạo tài khoản quản trị.
2. Mở MySQL trong thư mục gốc repo, chọn database demo bằng `USE <tên_database_demo>;`, rồi chạy `SOURCE docs/demo/tv07-day1.sql;`. Chạy bộ dữ liệu một lần trên database demo mới.
3. Đăng nhập vào BlueMoon, mở **Thống kê**, rồi thử các kỳ sau.

| Kỳ hoặc tình huống | Đã thu | Còn phải thu |
| --- | ---: | ---: |
| 12/2026, phiếu quản lý đã thu và phiếu dịch vụ chưa thu | 525.000 đồng | 750.000 đồng |
| 12/2026, có thêm phiếu hủy 100.000 đồng và đợt tự nguyện gợi ý 50.000 đồng chưa có người góp | 525.000 đồng | 750.000 đồng |
| 01/2027, không có phiếu thuộc kỳ | 0 đồng | 0 đồng |

## Dữ liệu gửi xe bàn giao cho TV05

| Trường | Ý nghĩa |
| --- | --- |
| ID hộ | Khóa hộ chịu phí |
| Loại xe | Dùng để tra đơn giá tháng |
| Biển số | Đối chiếu xe với danh mục phương tiện |
| Ngày bắt đầu gửi | Ngày đầu tiên được tính |
| Ngày cuối cùng còn gửi | Ngày cuối vẫn được tính. Bỏ trống nếu xe đang gửi. |

TV05 xét từng xe với điều kiện `ngày_bắt_đầu ≤ ngày_cuối_tháng` và `ngày_cuối_còn_gửi trống hoặc ≥ ngày_đầu_tháng`. Tính đủ đơn giá tháng đúng một lần cho mỗi xe đủ điều kiện rồi cộng theo hộ. Dùng `phuong_tien_id` trong ERD làm khóa xe khi tổng hợp. Nếu đọc `dang_ky_gui_xe` trực tiếp, cột `den_ngay` là ngày đầu tiên hết hiệu lực, nên điều kiện phía cuối là `den_ngay IS NULL OR den_ngay > ngày_đầu_tháng`.

| Xe máy | Phí tháng 12/2026 | Phí tháng 01/2027 |
| --- | ---: | ---: |
| Gửi từ 05/12/2026 đến hết 31/12/2026 | 70.000 đồng | 0 đồng |

Nếu xe đổi hộ hoặc đổi loại giữa tháng, TV05 và TV07 cần chốt hộ chịu phí và loại xe dùng để áp giá cho lần tính duy nhất của kỳ. Mức ô tô chính thức vẫn cần xác nhận theo đặc tả.
