# TV03 · Nghiệm thu Ngày 2

Kịch bản dùng kỳ thử **12/2026**, ngày xét **01/12/2026**. Ngày bắt đầu cư trú và ngày áp dụng diện tích là **30/11/2026**, trước đầu kỳ. Nếu nhóm dùng kỳ khác, đặt lại ngày hiệu lực và dùng cùng kỳ khi thiết lập, tra cứu và sinh phiếu.

## Thực hiện trên BlueMoon

1. Khởi động ứng dụng theo [README](../README.md) với MySQL thử riêng, để Flyway tạo schema. Tạo dữ liệu qua các màn hình dưới đây. Các bộ SQL demo TV05 và TV07 cũng dùng mã `BM-H01` nên có thể trùng với hộ tạo trong ca này.
2. Vào **Cư trú → Nhân khẩu**, lưu **Phạm Ngọc Mai**, số định danh giả `990000000004`, sinh `1988-06-15`. Mở lại danh sách và tìm theo số định danh để đối chiếu hồ sơ đã lưu.
3. Vào **Cư trú → Căn hộ**, tạo căn `302`, tầng 3, diện tích `75.00` m², ngày áp dụng `2026-11-30`. Vào **Cư trú → Hộ khẩu**, nhập `BM-H01`, chọn căn 302, tìm `990000000004`, chọn Phạm Ngọc Mai làm chủ hộ và đặt ngày bắt đầu `2026-11-30`.
4. Mở lại chi tiết BM-H01 tại mốc `2026-12-01`. Đối chiếu tên chủ hộ, một thành viên, căn 302 và diện tích 75 m². Ghi nhận ID hộ từ đường dẫn chi tiết và chạy [truy vấn tại mốc tính phí](tv03-can-ho-va-ho-khau.md#hợp-đồng-dữ-liệu-cho-tv05-và-tv07).
5. Vào **Khoản thu → Thiết lập khoản thu**, tạo kỳ `2026-12` và đơn giá quản lý `QL` là `7000` đồng/m² có hiệu lực từ `2026-11-30`. Vào **Khoản thu → Sinh phiếu tháng**, chọn kỳ `2026-12` và mã `QL`. Đối chiếu phiếu BM-H01 có số tiền gốc **525.000 đồng**. Chạy lần hai để xác nhận kết quả **Đã có** cùng ID phiếu.

## Dữ liệu bàn giao TV05

Tra bằng `HouseholdService.billingResidences(LocalDate.of(2026, 12, 1))` hoặc truy vấn ở bước 4. Dùng ID từ chính database đang nghiệm thu.

| Trường | Giá trị của kịch bản |
| --- | --- |
| Kỳ tháng và mốc tính | `2026-12`, ngày `2026-12-01` |
| Mã hộ và mã căn | `BM-H01`, `302` |
| Chủ hộ | Phạm Ngọc Mai, tìm qua API TV02 theo định danh giả `990000000004` |
| Khoảng cư trú | Từ `2026-11-30`, ngày kết thúc `NULL` |
| Dữ liệu đầu kỳ | `75.00` m² và `1` thành viên |
| Phiếu quản lý | `QL`, 75 m² × 7.000 đồng/m² = 525.000 đồng, trạng thái `CHUA_THU` |

Các khoảng cư trú và diện tích dùng quy ước `[tu_ngay, den_ngay)`. Mốc bắt đầu được tính, ngày kết thúc nằm ngoài khoảng và `NULL` biểu thị khoảng còn mở.

## Kiểm thử có thể chạy lại

Ca tích hợp dùng Spring MVC và MySQL. Bài kiểm thử đăng nhập, gửi biểu mẫu lưu nhân khẩu, tra lại trong phiên mới, gửi ID đã tra được để tạo hộ, mở lại chi tiết và gọi TV05 sinh phiếu. Ca lỗi ở lần ghi biến động cuối cùng xác nhận cả hộ và các liên kết được hoàn tác. Ca sinh lại xác nhận vẫn chỉ có một phiếu cho hộ và kỳ.

Cấp một schema MySQL thử trống cho mỗi lần chạy ca tích hợp rồi chạy lệnh sau:

```powershell
$env:TV03_DAY2_TEST_DB_URL = 'jdbc:mysql://127.0.0.1:3306/tv03_day2_test'
$env:TV03_DAY2_TEST_DB_USER = 'tv03_day2_test'
$env:TV03_DAY2_TEST_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL test password' -AsSecureString)).Password
mvn '-Dtest=HouseholdDayTwoTest' test
```

## Kết quả nghiệm thu

Đã chạy `mvn verify` ngày **09/12/2026** với MySQL 8.0.46 trên nền `main` tại `018be2d`. Cả **49 kiểm thử** đạt, gồm ca tích hợp Ngày 2. Luồng TV02 → TV03 → TV05 đi qua các biểu mẫu và API của ứng dụng bằng MockMvc, lưu và đọc lại dữ liệu trong MySQL.

Log từ ca thử:

```text
TV03 Day 2 | resident=4 household=2 apartment=1 occupancy=2 from=2026-11-30 asOf=2026-12-01 area=75.00 members=1 rate=7000 slip=1 amount=525000 replay=DA_CO rollback=OK
```

Trong schema thử này, TV05 đọc **hộ ID 2**, **căn ID 1** và **khoảng ở ID 2** để sinh **phiếu ID 1**. Khi chạy trên schema khác, lấy lại các ID do MySQL cấp.
