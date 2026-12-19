# Bàn giao TV02 — Buổi 5

## Phạm vi

Theo phiếu TV02 trang 5 của Hướng dẫn Buổi 5, ca này cần tạo và tìm lại cư dân giả, kiểm tra ngày 04/12 và 05/12/2026 của hồ sơ tạm vắng, xác nhận lịch sử hộ vẫn còn, rồi gửi thông tin cho TV03 và ảnh/log cho TV01. Tạo hộ và gán vai trò chủ hộ thuộc TV03.

## Quy trình chạy trên bản nghiệm thu

1. Dùng đúng SHA do TV01 chốt. Khởi động MySQL demo theo [README](../README.md), bật profile `demo` nếu cần nạp danh mục, rồi đăng nhập và mở **Cư trú**.
2. Tạo một cư dân hư cấu bằng số định danh thử chưa dùng. Ghi số định danh, tên sau khi lưu và ID từ danh sách/API. Tải lại trang, tìm lại theo chính số định danh đó, mở hồ sơ và xác nhận tên cùng ID không đổi.
3. Gửi tên, số định danh thử và ID vừa tìm lại cho TV03. TV03 dùng đúng cư dân này để tạo/chọn chủ hộ. Ghi mã hộ và ID hộ TV03 trả về.
4. Trên hồ sơ cư dân, chọn hộ liên quan, tạo **Tạm vắng** từ `2026-12-02` đến `2026-12-05`, kèm lý do thử. Tra lịch sử tại `2026-12-04`: tạm vắng và liên kết hộ phải còn hiệu lực. Tra `2026-12-05`: tạm vắng không còn hiệu lực, nhưng liên kết hộ vẫn còn hiệu lực; bản ghi tạm vắng vẫn xuất hiện trong toàn bộ lịch sử.
5. Tải lại trang chi tiết, mở lại cư dân, chụp ảnh thấy dữ liệu giả, tên/ID, hộ và kết quả tra tại một ngày. Lưu ảnh hoặc log trong `docs/evidence/tv02-buoi5/`, ghi SHA chạy thử và gửi TV01.

Khoảng ngày là `[bắt đầu, kết thúc)`: ngày 02/12 được tính; ngày 05/12 không được tính. Không dùng ID ví dụ trong tài liệu làm ID cố định vì MySQL tự cấp ID.

## Kiểm thử tích hợp MySQL

`ResidentHistoryDatabaseTest` dùng schema thử riêng, chạy Flyway, tạo dữ liệu giả mới và kiểm tra cả ngày 04/12, ngày kết thúc 05/12, liên kết hộ và bản ghi lịch sử. Không trỏ biến kiểm thử vào database demo hoặc database đang dùng chung.

```powershell
$env:TV02_TEST_DB_URL = 'jdbc:mysql://127.0.0.1:3306/tv02_test'
$env:TV02_TEST_DB_USER = 'tv02_test'
$env:TV02_TEST_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL test password' -AsSecureString)).Password
mvn test
```

Nếu `TV02_TEST_DB_URL` chưa được đặt, bài kiểm thử tích hợp này sẽ bị skip; kết quả `mvn test` khi đó không xác nhận database MySQL.

## Dữ liệu và trạng thái bằng chứng đã có

[Biên bản nghiệm thu Buổi 4](nghiem-thu-buoi-4.md) ghi lần kiểm tra MySQL trước đó: cư dân giả số `990000009004`, tên `Nguyen An B4`, ID nhân khẩu `4`; TV03 chọn người này làm chủ hộ `BM-B4-A`, ID hộ `1`. Ca tạm vắng 02/12–05/12 đã được ghi nhận đúng tại hai mốc, liên kết chủ hộ và lịch sử vẫn còn.

| Yêu cầu Buổi 5 | Trạng thái trong repo |
| --- | --- |
| Tạo, tra theo số định danh và lấy tên/ID | Đã có kết quả của lần chạy trước trong biên bản Buổi 4. Cần lặp lại trên SHA nghiệm thu Buổi 5. |
| Tải lại màn hình rồi tìm lại cùng cư dân | Chưa có kết quả riêng được ghi trong biên bản; cần thực hiện và ghi lại. |
| TV03 chọn được cư dân làm chủ hộ | Đã có trong lần chạy trước: `BM-B4-A` (ID 1). Cần dùng lại ID thực tế nếu chạy trên database khác. |
| Ngày 04/12 còn hiệu lực, ngày 05/12 hết hiệu lực; lịch sử hộ còn tra được | Đã ghi nhận trong biên bản Buổi 4; có thêm test hồi quy MySQL để chạy trên schema thử. |
| Ảnh chi tiết hoặc log gửi TV01 | Chưa có tệp ảnh/log trong repo; lưu bằng chứng mới trong `docs/evidence/tv02-buoi5/`. |

Không đánh dấu toàn bộ bàn giao Buổi 5 là đạt chỉ dựa trên biên bản cũ. Cần cập nhật SHA, kết quả tìm lại sau tải trang và đường dẫn ảnh/log sau khi chạy trên bản nghiệm thu.
