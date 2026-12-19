# TV03 · Hộ, căn và dữ liệu tại mốc xét Ngày 4

Dùng cơ sở dữ liệu MySQL thử riêng và kỳ **12/2026** cho ca tái hiện. Nếu nhóm chốt kỳ khác, dùng cùng kỳ cho đăng ký xe, thông báo và bước sinh phiếu.

## Chuẩn bị hộ

1. Chạy Flyway theo [README](../README.md). Vào **Cư trú → Căn hộ**, tạo căn `B4-402` và `B4-403` với diện tích mẫu 75 m², hiệu lực từ `2026-11-20`.
2. Vào **Cư trú → Hộ khẩu**, tạo **BM-B4-A** tại **B4-402** từ **20/11/2026**, chọn **Nguyễn Minh An** từ hồ sơ TV02 theo số định danh giả `990000000001`. Tạo **BM-B4-B** tại **B4-403** cùng ngày với chủ hộ **Trần Thu Hà** (`990000000002`).
3. Trên màn hình **Hộ khẩu**, nhập mã hộ ở ô **Tra theo mã hộ**, chọn ngày `2026-12-01` và mở kết quả. Đối chiếu mã căn, chủ hộ và ID thực tế từ đường dẫn chi tiết hoặc API bên dưới.
4. Sau khi BM-B4-B đã có phiếu điện tháng 12 và dòng thông báo nguồn, ghi hộ rời căn từ `2027-01-01`. Tạo **BM-B4-C** tại **B4-403** từ cùng ngày với một nhân khẩu giả khác. Tra BM-B4-B tại `2026-12-31` và `2027-01-01`, rồi mở lịch sử căn B4-403 và liên kết **Tra phiếu thu theo mã hộ** từ chi tiết BM-B4-B. Phiếu và thông báo cũ vẫn thuộc BM-B4-B.

## Tra cứu cho TV04, TV05 và TV07

Đăng nhập rồi gọi `GET /api/cu-tru/ho-khau?maHo=BM-B4-A&asOf=2026-12-01`. API chuẩn hóa mã hộ bằng cách bỏ khoảng trắng đầu cuối và chuyển chữ hoa. Phản hồi chứa `householdId`, `householdCode`, `asOf` và `residence`. Trong `residence` có mã và ID căn, ID khoảng ở, ngày bắt đầu/kết thúc, diện tích và số thành viên. Mã không tồn tại trả 404. Nếu hộ tồn tại mà không có khoảng ở hiệu lực, API trả ID hộ cũ và `residence: null`.

| Bên nhận | Dữ liệu và mốc áp dụng |
| --- | --- |
| TV04 · Thu hộ | Dùng `householdId` sau khi đối chiếu mã hộ và kỳ thông báo. Nếu nguồn chỉ ghi mã căn, đối chiếu lịch sử cư trú của căn tại mốc liên quan trước khi gắn hộ. Phiếu điện, nước và internet lấy dòng thông báo đã đối chiếu đúng hộ, dịch vụ và kỳ, nên vẫn tra được theo ID hộ cũ khi căn đã đổi người ở. |
| TV07 · Gửi xe | Gắn đăng ký vào `householdId`. Phiếu tháng dùng các đăng ký có giao với cả tháng. Trong schema V3, `dang_ky_gui_xe.den_ngay` là ngày cuối còn gửi, tính cả ngày này. Đơn giá xe lấy tại ngày 01. |
| TV05 · Phí theo cư trú | Phí quản lý và dịch vụ đọc khoảng ở và diện tích hiệu lực ngày 01. Khoảng ở là `[tu_ngay, den_ngay)`, nên hộ rời đúng ngày 01 không còn cư trú ở mốc đó. Với gửi xe và thu hộ, TV05 lấy đối tượng từ đăng ký xe và thông báo, không lọc theo danh sách hộ đang cư trú ngày 01. |

## Kiểm thử lại

Ca `HouseholdDayFourDatabaseTest` chọn cư dân đã lưu qua dịch vụ TV02, tạo hộ qua TV03, lấy ID theo mã và gọi TV05 sinh phiếu. Đăng ký xe và thông báo được tạo dưới dạng dữ liệu thử trong schema V3 để xác nhận liên kết ID và quy tắc tính. Ca này bao gồm hai xe máy, một ô tô, một xe kết thúc trước đầu kỳ, ba thông báo của BM-B4-A và thông báo điện riêng của BM-B4-B.

```powershell
$env:TV03_DAY4_TEST_DB_URL = 'jdbc:mysql://127.0.0.1:3306/tv03_day4_test'
$env:TV03_DAY4_TEST_DB_USER = 'tv03_day4_test'
$env:TV03_DAY4_TEST_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Mật khẩu MySQL thử' -AsSecureString)).Password
mvn '-Dtest=HouseholdDayFourDatabaseTest,HouseholdControllerTest' test
```

Dùng schema thử trống mới mỗi lần chạy. Dòng log `TV03 Day 4` ghi ID thực tế của hộ, căn, khoảng ở, chủ hộ và các phiếu.

## Kết quả trên MySQL thử

`mvn verify` ngày 11/12/2026 trên nền Buổi 3 (`edcb657`), MySQL 8.0.46, đạt 74/74 kiểm thử.

| Mã hộ | ID hộ | Mã căn và ID căn | Khoảng ở | Kết quả tại mốc xét |
| --- | ---: | --- | --- | --- |
| BM-B4-A | 1 | B4-402 (ID 1) | ID 1, `[2026-11-20, ∞)` | Ngày 01/12/2026 trả căn B4-402; chủ hộ Nguyễn Minh An, ID nhân khẩu 1. |
| BM-B4-B | 2 | B4-403 (ID 2) | ID 2, `[2026-11-20, 2027-01-01)` | Ngày 31/12/2026 trả B4-403. Từ 01/01/2027 vẫn trả hộ ID 2, với `residence: null`. |
| BM-B4-C | 3 | B4-403 (ID 2) | Từ `2027-01-01` | Ngày 01/01/2027 trả hộ mới ở B4-403. Lịch sử căn vẫn có khoảng ở của hộ ID 2. |

| Hộ | Nguồn | ID phiếu | Số tiền |
| --- | --- | ---: | ---: |
| BM-B4-A | Ba đăng ký gửi xe | 1 | 1.340.000 đồng |
| BM-B4-A | `B4-DIEN-A` | 2 | 450.000 đồng |
| BM-B4-A | `B4-NUOC-A` | 4 | 120.000 đồng |
| BM-B4-A | `B4-INTERNET-A` | 5 | 200.000 đồng |
| BM-B4-B | `B4-DIEN-B`, dòng thông báo ID 4 | 3 | 42.000 đồng |

Sinh lại kỳ 12/2026 sau khi đổi hộ ở B4-403 trả về cùng năm ID phiếu. Phiếu ID 3 và dòng thông báo ID 4 vẫn thuộc BM-B4-B. Các ID trên được cấp trong lần chạy thử; lấy lại ID từ MySQL khi nghiệm thu trên schema khác.
