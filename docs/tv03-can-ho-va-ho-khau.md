# TV03 · Căn hộ, hộ khẩu và thành viên

Xem [nghiệm thu Ngày 2 và bàn giao TV05](tv03-buoi-2.md) để chạy luồng từ cư dân nhập trên ứng dụng đến phiếu quản lý của hộ ở đầu kỳ.
Xem [bàn giao Ngày 4 cho phí gửi xe và thu hộ](tv03-buoi-4.md) để tra mã hộ theo ngày và kiểm tra lịch sử sau khi căn có hộ mới.
Xem [tổng duyệt Buổi 5](tv03-buoi-5.md) để đối chiếu kết quả V1.0, V2.0 và ca đổi hộ cùng ngày.

## Chạy thử

Khởi động BlueMoon theo [README](../README.md) với cơ sở dữ liệu thử riêng. Flyway V2 thêm các hồ sơ nhân khẩu hư cấu để chọn trên giao diện. Dùng cơ sở dữ liệu thử chưa nạp bộ demo TV05 hoặc TV07 vì các bộ đó cũng dùng mã hộ `BM-H01`.

1. Vào **Cư trú → Căn hộ**, tạo căn `302`, tầng 3, diện tích `75.00` m² từ ngày `2026-12-01`.
2. Vào **Cư trú → Hộ khẩu**, nhập `BM-H01`, chọn căn 302 và tìm chủ hộ theo định danh `990000000001`. Chọn **Nguyễn Minh An**, đặt ngày bắt đầu `2026-12-01` và lưu.
3. Chi tiết hộ tại `2026-12-01` hiện căn 302, diện tích 75 m², một thành viên và Nguyễn Minh An là chủ hộ. Ngày `2026-11-30` hộ chưa có khoảng cư trú hiệu lực.
4. Thử tạo lại với mã `bm-h01`, gửi thiếu chủ hộ hoặc tạo hộ khác với căn 302 và cùng ngày bắt đầu. Mỗi lần thất bại đều giữ nguyên danh sách hộ, thành viên và khoảng ở.
5. Thêm **Trần Thu Hà** (`990000000002`) vào hộ từ `2026-12-05`, đổi chủ hộ sang Hà từ `2026-12-15`, rồi ghi Minh An rời hộ từ `2026-12-20`. Dùng ô ngày tra cứu để đối chiếu các mốc.
6. Ghi BM-H01 chuyển đi ngày `2027-01-01`. Thêm một hồ sơ nhân khẩu hư cấu, chẳng hạn **Phạm Ngọc Mai** (`990000000004`, sinh `1988-06-15`). Dùng hồ sơ này làm chủ hộ BM-H02 tại căn 302 từ đúng ngày đó. Lịch sử căn vẫn hiển thị cả hai khoảng. Nếu đã phát hành phiếu cho BM-H01, dùng **Tra phiếu thu theo mã hộ** trên chi tiết hộ để tìm phiếu cũ.

## Hợp đồng dữ liệu cho TV05 và TV07

TV02 cung cấp nhân khẩu qua [API tra cứu](tv02-handoff-tv03.md). TV03 dùng ID nhân khẩu khi ghi và kiểm tra lại liên kết theo ngày hiệu lực trong giao dịch. Việc kết thúc khoảng ở và việc rời hộ là hai thao tác riêng. Khi chuyển căn, mã hộ và các liên kết thành viên được giữ. Khoảng ở đã kết thúc vẫn giữ ID để phiếu thu đã phát hành tiếp tục tham chiếu.

TV05 đang đọc trực tiếp các bảng MySQL. Có thể dùng `HouseholdService.billingResidences(LocalDate)` hoặc truy vấn bên dưới để đối chiếu. Xét ngày 01 của kỳ tháng. Khoảng hiệu lực tính từ ngày bắt đầu đến trước ngày kết thúc. `NULL` ở ngày kết thúc biểu thị khoảng mở. Số thành viên đếm các liên kết hiệu lực, gồm chủ hộ và người tạm vắng vẫn thuộc hộ. `dien_tich_m2` có thể là `NULL` để TV05 nhận diện dữ liệu diện tích còn thiếu.

```sql
SET @moc_xet = '2026-12-01';

SELECT h.id AS ho_khau_id, h.ma_ho, c.id AS can_ho_id, c.ma_can,
       o.id AS khoang_o_id, o.tu_ngay, o.den_ngay, a.dien_tich_m2,
       (SELECT COUNT(*)
        FROM thanh_vien_ho tv
        WHERE tv.ho_khau_id = h.id
          AND tv.tu_ngay <= @moc_xet AND (tv.den_ngay IS NULL OR tv.den_ngay > @moc_xet)
       ) AS so_thanh_vien
FROM khoang_o o
JOIN ho_khau h ON h.id = o.ho_khau_id
JOIN can_ho c ON c.id = o.can_ho_id
LEFT JOIN dien_tich_can_ho a ON a.can_ho_id = c.id
    AND a.tu_ngay <= @moc_xet AND (a.den_ngay IS NULL OR a.den_ngay > @moc_xet)
WHERE o.tu_ngay <= @moc_xet AND (o.den_ngay IS NULL OR o.den_ngay > @moc_xet)
ORDER BY h.ma_ho;
```

Với các bước 1–3, hàng BM-H01 mang mã căn 302, diện tích 75,00 m², một thành viên và ngày bắt đầu 2026-12-01. ID sinh từ MySQL. Đơn giá quản lý 7.000 đồng/m² cho căn cứ 525.000 đồng.

## Kiểm thử tự động

`mvn verify` kiểm tra quyền truy cập, CSRF, phản hồi khi thiếu chủ hộ và nội dung các trang Thymeleaf. Để chạy thêm kiểm thử tích hợp, cấp một cơ sở dữ liệu MySQL thử trống riêng rồi đặt các biến môi trường trong terminal chạy Maven. Bài kiểm thử chạy Flyway và ghi dữ liệu giả vào schema đó.

```powershell
$env:TV03_TEST_DB_URL = 'jdbc:mysql://127.0.0.1:3306/tv03_test'
$env:TV03_TEST_DB_USER = 'tv03_test'
$env:TV03_TEST_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL test password' -AsSecureString)).Password
mvn verify
```

Ca MySQL kiểm tra rollback khi ghi biến động thất bại, trùng mã và chồng lấn thành viên, hai giao dịch đồng thời cùng chọn một căn, đổi chủ hộ, chuyển căn, diện tích theo thời điểm và phiếu cũ sau khi đổi hộ ở căn 302.
