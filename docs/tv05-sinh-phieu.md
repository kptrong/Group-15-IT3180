# TV05 · Sinh phiếu tháng và bàn giao TV06

## Chạy thử trên giao diện

1. Khởi động ứng dụng theo README với một database thử riêng, trống. Flyway áp dụng V1, V2 và V3.
2. Mở [dữ liệu giả tháng 12/2026](../src/test/resources/billing/tv05-december.sql) trong MySQL Workbench, chọn đúng schema thử rồi chạy toàn bộ tệp một lần, trong cùng kết nối.
3. Đăng nhập BlueMoon, vào **Khoản thu → Sinh phiếu tháng**, chọn tháng 12/2026, nhập mã `QL` rồi bấm **Sinh phiếu**. Mở **Căn cứ tính và số tiền gốc** ở dòng BM-H01. Sinh lại cùng kỳ để xem kết quả **Đã có** cùng ID.
4. Thử lần lượt `DV`, `XE`, `DIEN`, hoặc để trống mã để sinh tất cả. Tháng 12 hộ mẫu có phí dịch vụ 750.000 đồng, phí xe 70.000 đồng và điện 450.000 đồng. Hạn mặc định là 31/12/2026, riêng thông báo điện có hạn 05/01/2027. Chọn tháng 01/2027 và mã `XE` cho kết quả 0 phiếu. Khoản tự nguyện thuộc đợt góp và chỉ ghi nhận khi thực góp.

## Phiếu mẫu TV06

Kết quả đọc từ MySQL sau khi sinh đồng thời hai lần trên bộ dữ liệu thử. ID do database cấp và có thể khác khi chạy trên máy khác.

| ID | Hộ | Loại phí | Kỳ | Hạn | Gốc / hiện hành | Trạng thái đầu | Căn cứ |
|---|---|---|---|---|---|---|---|
| 1 | BM-H01 | QL | 12/2026 | 31/12/2026 | 525.000 / 525.000 đồng | CHUA_THU | Căn 302, 75 m² × 7.000 đồng/m² |

TV06 lấy số phải thu từ `so_tien_hien_hanh`. Bản chụp `can_cu_goc` và `so_tien_goc` giữ nguyên khi sinh bù. Truy vấn tra ID trên máy nhận bàn giao:

```sql
SELECT p.id, h.ma_ho, f.ma_loai, k.nam, k.thang, p.han_nop,
       p.so_tien_goc, p.so_tien_hien_hanh, p.can_cu_goc, p.trang_thai
FROM phieu_thu p
JOIN ho_khau h ON h.id = p.ho_khau_id
JOIN loai_khoan_thu f ON f.id = p.loai_khoan_thu_id
JOIN ky_thu k ON k.id = p.ky_thu_id
WHERE h.ma_ho = 'BM-H01' AND f.ma_loai = 'QL' AND k.nam = 2026 AND k.thang = 12;
```

## Hợp đồng dữ liệu

- **TV03** cung cấp hộ, căn, khoảng ở và lịch sử diện tích. Phí diện tích xét ngày 01 với ngày ra là ngày đầu hết cư trú.
- **TV04** cung cấp mã loại, nhóm, chu kỳ, cách tính và đơn giá có hiệu lực. Thu hộ dùng dòng thông báo đã đối chiếu theo hộ–dịch vụ–kỳ. Giá trị 0 được miễn. Dòng chưa xác định được hộ hiện mã thông báo và số dòng trên màn hình.
- **TV07** cung cấp ID hộ, loại xe, biển số đã chuẩn hóa, ngày bắt đầu và ngày cuối còn gửi. Điều kiện tính là `tu_ngay <= cuối tháng` và `den_ngay IS NULL OR den_ngay >= đầu tháng`. Cộng đơn giá theo loại có hiệu lực ngày 01, mỗi biển số một lần cho cả tháng. Khi cùng xe xuất hiện ở hai hộ hoặc hai loại trong tháng, TV05 báo cần đối chiếu để tránh thu hai lần. Mức 70.000 đồng nằm trong dữ liệu thử.
- **TV05** đọc trực tiếp các bảng MySQL. Dữ liệu mẫu thay cho thao tác nhập của các phân hệ bạn. Lần sinh, kết quả theo hộ và phiếu dùng chung một giao dịch. Lỗi dữ liệu từng khoản hiển thị cùng hộ, loại phí và lý do. Sinh lại sau khi sửa nguồn chỉ bổ sung phiếu thiếu.

## Sinh phiếu năm và lịch tự động (Tuần 4)

- **Sinh phiếu năm thủ công:** Vào **Khoản thu → Sinh phiếu năm**, nhập năm (ví dụ `2026` hoặc `2027`) và mã loại phí năm (hoặc để trống để sinh tất cả). Kỳ năm dùng `ky_thu(loai_ky='NAM', thang=0)`, mốc xét là `01/01` và hạn mặc định `31/12`, độc lập với các kỳ tháng cùng năm. Nếu chưa có loại phí năm hiệu lực (để trống mã), kết quả trả về 0 phiếu.
- **Lịch tự động:** Mặc định tắt (`false`) để tránh sinh ngoài ý muốn. Bật độc lập qua biến môi trường `BLUEMOON_SCHEDULE_MONTHLY_ENABLED=true` (mặc định `00:05` ngày 01 hằng tháng, múi giờ `Asia/Ho_Chi_Minh`) và `BLUEMOON_SCHEDULE_ANNUAL_ENABLED=true` (mặc định `00:10` ngày 01/01 hằng năm). Cả lịch và thao tác thủ công dùng chung dịch vụ `MonthlyCharges`, chống trùng bằng khóa duy nhất `uq_phieu_thu_ho_loai_ky` và ghi `lan_sinh_phieu.nguon = 'LICH'` (`kich_hoat_boi_id = NULL`).
- **Điều kiện tiến trình lịch hoạt động:** Ứng dụng Spring Boot BlueMoon và kết nối MySQL phải đang chạy tại thời điểm kích hoạt cron. Nếu ứng dụng hoặc máy chủ tắt qua mốc lịch, tác vụ không tự chạy bù khi khởi động lại; BQT vào **Khoản thu** để bấm sinh phiếu thủ công cho kỳ bị lỡ (hoặc chạy lại mà không lo trùng phiếu).

## Nghiệm thu tự động

Chạy `mvn verify` để kiểm tra phép tính (diện tích, cố định, thành viên, làm tròn, thiếu dữ liệu), biên mốc đầu kỳ, biên đăng ký gửi xe, lịch tự động, giao diện (tháng & năm) và quyền truy cập / CSRF. Để chạy cả ca MySQL, cấp một schema thử trống mới cho mỗi lần chạy và đặt các biến sau trong terminal Maven. Ca này tạo các bản ghi thử, đổi đơn giá và giữ dữ liệu sau kiểm tra để đối soát.

```powershell
$env:TV05_TEST_DB_URL = 'jdbc:mysql://127.0.0.1:3306/tv05_test'
$env:TV05_TEST_DB_USER = 'tv05_test'
$env:TV05_TEST_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL test password' -AsSecureString)).Password
mvn verify
```

Đã chạy kiểm thử biên dịch Java 17 trên JDK 21: 20/20 kiểm thử đơn vị & giao diện đạt (cùng 1 ca tích hợp MySQL khi cấp `TV05_TEST_DB_URL`, tổng 21 kiểm thử). Ca tích hợp kiểm tra chạy đồng thời, báo lỗi diện tích của hộ thứ hai, sinh bù sau khi sửa, giữ nguyên tiền gốc của hộ thứ nhất, biên cư trú, phí xe qua năm mới, đăng ký lại cùng biển số, gửi chưa có ngày cuối, tiền điện theo hạn nguồn, công nợ tự nguyện, sinh phiếu năm (`NAM`) và chạy lặp lịch tự động (`LICH`).
