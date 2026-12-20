# TV03 · Tổng duyệt hộ khẩu, căn hộ và lịch sử

Ca TV03 dùng kỳ **12/2026**, mốc xét phí **01/12/2026** và mốc bàn giao căn **01/01/2027**. Dữ liệu là hồ sơ hư cấu, trong đó ca V2.0 dùng số định danh `990000009004` và mã hộ `BM-B4-A` từ [biên bản Buổi 4](nghiem-thu-buoi-4.md). Trong lần tổng duyệt của nhóm, lấy ID nhân khẩu và ID hộ sau khi lưu trên cơ sở dữ liệu demo dùng chung.

## Chạy lại

1. Khởi động BlueMoon với MySQL thử và profile `demo` theo [README](../README.md) để Flyway nạp danh mục thu hộ và biểu phí xe.
2. **V1.0.** Tạo `BM-H01` ở căn `302` từ `2026-11-20`, chọn Nguyễn Minh An (`990000000001`). Mở chi tiết tại `2026-12-01` để xác nhận chủ hộ và diện tích 75 m². Đặt đơn giá quản lý 7.000 đồng/m² và sinh phí `QL` kỳ 12/2026 trước khi tạo các hộ V2.0.
3. **V2.0.** Lưu nhân khẩu `Nguyen An B4` với định danh thử `990000009004`. Tra lại người đã lưu, tạo `BM-B4-A` tại căn `B4-402` từ `2026-11-20`. Đăng ký hai xe máy và một ô tô với ID hộ vừa tra được. Nhập các thông báo điện 450.000 đồng, nước 120.000 đồng và internet 200.000 đồng. Với điện, nhập mã nguồn `B5-CHUA-KHOP`, rồi dùng màn hình đối chiếu để tra và chọn `BM-B4-A`. Sinh phí `XE`, `DIEN`, `NUOC` và `NET` rồi so ID hộ trên phiếu với ID của đăng ký và dòng nguồn.
4. **Đổi hộ ở cùng căn.** Tạo `BM-B5-CU` ở căn `B4-403` từ `2026-11-20`, lập phiếu điện tháng 12 từ thông báo `B5-DIEN-HO-CU` giá trị 42.000 đồng. Ghi hộ này chuyển đi từ `2027-01-01`, rồi đưa `BM-B5-MOI` vào cùng căn đúng ngày đó. Tra căn tại `2026-12-31` và `2027-01-01`. Mở phiếu tháng 12 bằng mã hộ cũ và đối chiếu mã dòng nguồn. Sinh lại phí điện tháng 12 và so ID phiếu.

## Đối chiếu ERD

Quan hệ giữa căn và hộ đi qua `khoang_o`. Ngày ra nằm ngoài khoảng ở cũ, nên hộ mới có thể vào cùng ngày. Chủ hộ lưu trong `thanh_vien_ho`; việc ghi hộ chuyển đi và việc ghi một thành viên rời hộ cập nhật hai bảng tương ứng.

`phieu_thu.ho_khau_id`, `dong_thong_bao_thu_ho.ho_khau_id` và `dang_ky_gui_xe.ho_khau_id` đều trỏ tới `ho_khau.id`. Phiếu thu hộ còn tham chiếu `phieu_thu.dong_thong_bao_id` nên vẫn mở được nguồn của đúng hộ sau khi căn có người ở mới. [ERD cư trú và thu hộ](erd.md)

## Kiểm thử tích hợp

`HouseholdDayFiveDatabaseTest` đi qua biểu mẫu, API và trang chi tiết của BlueMoon bằng MockMvc, dùng MySQL thật và danh mục từ profile `demo`. Ca kiểm thử lưu các trang HTML đã kết xuất vào `target/tv03-day5-evidence/` để đối chiếu ảnh báo cáo.

Dùng một schema thử trống cho mỗi lần chạy:

```powershell
$env:TV03_DAY5_TEST_DB_URL = 'jdbc:mysql://127.0.0.1:3306/tv03_day5_test'
$env:TV03_DAY5_TEST_DB_USER = 'tv03_day5_test'
$env:TV03_DAY5_TEST_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Mật khẩu MySQL thử' -AsSecureString)).Password
mvn '-Dtest=HouseholdDayFiveDatabaseTest' test
```

## Kết quả trên nhánh TV03

`mvn verify` ngày 20/12/2026 đạt **87/87 kiểm thử**, gồm toàn bộ ca MySQL có cấu hình. Máy thử dùng JDK 21.0.9, Maven 3.8.5 và MySQL 8.0.46. Maven biên dịch theo Java 17. Flyway áp dụng tới V4 và nạp hai danh mục qua profile `demo`. Lần chạy này dùng nhánh TV03 trên nền `main` tại `596b8e6`. Khi TV01 chốt SHA bản nộp, chạy lại ca tại SHA đó để ghi kết quả tổng duyệt chung.

| Hộ | ID hộ | Căn và ID | Khoảng cư trú | Kết quả tra |
| --- | ---: | --- | --- | --- |
| BM-H01 | 1 | 302, ID 1 | Từ 20/11/2026 | Ngày 01/12/2026 trả diện tích 75 m² và chủ hộ Nguyễn Minh An, ID nhân khẩu 1. Phiếu quản lý ID 1 có giá trị 525.000 đồng. |
| BM-B4-A | 2 | B4-402, ID 2 | Từ 20/11/2026 | Ngày 01/12/2026 trả diện tích 75 m² và chủ hộ Nguyen An B4, ID nhân khẩu 4. Ba đăng ký gửi xe và ba dòng thông báo đều trỏ hộ ID 2. |
| BM-B5-CU | 3 | B4-403, ID 3 | Từ 20/11/2026 đến trước 01/01/2027 | Ngày 31/12/2026 hộ còn ở B4-403. Đúng 01/01/2027 tra mã hộ vẫn trả ID 3, với `residence: null`. |
| BM-B5-MOI | 4 | B4-403, ID 3 | Từ 01/01/2027 | Ngày 01/01/2027 căn trả hộ mới ID 4. Lịch sử căn hiện cả hai khoảng ở. |

| Nguồn của BM-B4-A | ID dòng thông báo | ID phiếu | Số tiền |
| --- | ---: | ---: | ---: |
| Ba đăng ký gửi xe | | 2 | 1.340.000 đồng |
| Điện `B5-DIEN-1226` | 1 | 5 | 450.000 đồng |
| Nước `B5-NUOC-1226` | 2 | 3 | 120.000 đồng |
| Internet `B5-NET-1226` | 3 | 4 | 200.000 đồng |

Sau khi đổi hộ tại B4-403, phiếu điện ID 6 vẫn thuộc BM-B5-CU, trỏ tới dòng thông báo ID 4 (`B5-DIEN-HO-CU`). Sinh lại khoản điện tháng 12 trả đúng hai ID phiếu cũ 5 và 6. ID trong các bảng là ID của schema thử.

## Ảnh quy trình cư trú

Các ảnh được kết xuất từ trang HTML thật mà ứng dụng trả về trong ca kiểm thử trên MySQL, dùng CSS của BlueMoon và dữ liệu hư cấu.

- [Căn B4-403 ngày 31/12/2026, hộ cũ còn ở](evidence/tv03-buoi5/lich-su-can-2026-12-31.png)
- [Căn B4-403 ngày 01/01/2027, hộ mới đã vào](evidence/tv03-buoi5/lich-su-can-2027-01-01.png)
- [Phiếu điện của hộ cũ và mã thông báo nguồn](evidence/tv03-buoi5/phieu-ho-cu.png)
