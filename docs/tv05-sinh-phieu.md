# TV05 · Sinh phiếu tháng và bàn giao TV06

## Chạy thử Buổi 2 (dữ liệu thực từ TV03 + TV04, bàn giao TV06)

Không cần nạp SQL giả khi phần TV03 và TV04 đã có trên `main`. Dùng cùng kỳ tháng do TV01 chốt (ví dụ `2026-12`) trên một database thử sạch đã chạy Flyway (`V1`, `V2`, `V3`):

1. **Đầu vào từ TV03 (Cư trú):** Tạo căn `302` diện tích `75 m²` (từ ngày trước hoặc bằng đầu kỳ, ví dụ `2026-11-01`), lập hộ `BM-H01` ở căn `302` với cư dân giả đã lưu (ví dụ `990000000001` – Nguyễn Minh An) làm chủ hộ.
2. **Đầu vào từ TV04 (Khoản thu → Thiết lập khoản thu):** Tạo đơn giá `QL` = `7.000 đồng/m²` và `DV` = `10.000 đồng/m²` có hiệu lực tại đầu kỳ, tạo/chọn kỳ tháng đã chốt, và mở 1 đợt góp quỹ tự nguyện mà `BM-H01` chưa góp.
3. **Sinh phiếu lần đầu (TV05):** Vào **Khoản thu → Sinh phiếu tháng**, chọn kỳ đã chốt (hoặc bấm *Chọn kỳ để sinh phiếu* từ màn hình TV04), nhập `QL` (hỗ trợ tự chuẩn hóa chữ hoa) rồi bấm **Sinh phiếu**:
   - Kết quả hiển thị `Tạo mới 1 · Đã có 0 · Cần xử lý 0`, dòng `BM-H01 · QL`, **ID phiếu**, **525.000 đồng**, **hạn cuối kỳ**, **trạng thái Chưa thu**, phần mở rộng **Căn cứ tính và số tiền gốc** (`75 × 7.000 = 525.000`), và liên kết **Mở phiếu bên Thu phí** (`/thu-phi/{id}`).
4. **Kiểm tra chạy lặp:** Bấm **Sinh phiếu** lại với cùng kỳ và mã `QL`:
   - Kết quả hiển thị `Tạo mới 0 · Đã có 1`, giữ nguyên cùng **ID phiếu** và số tiền `525.000 đồng`, không sinh phiếu trùng.
5. **Sinh phí dịch vụ cùng luồng:** Nhập `DV` (hoặc để trống mã loại phí để sinh toàn bộ phí tháng) rồi bấm **Sinh phiếu**:
   - Phí dịch vụ `75 × 10.000 = 750.000 đồng` được sinh trực tiếp bằng cùng luồng TV05 (không cần nạp từ SQL mẫu); đợt đóng góp tự nguyện không phát sinh phiếu thu.
6. **Kiểm tra thiếu dữ liệu đầu vào:** Nếu căn thiếu diện tích hiệu lực tại đầu kỳ, TV05 báo rõ thiếu diện tích kèm mã căn, mốc xét và hướng xử lý bên **TV03**; nếu thiếu loại phí hoặc đơn giá hiệu lực tại đầu kỳ, TV05 báo rõ mã loại phí, mốc xét và hướng xử lý bên **TV04**. TV04/TV05 cũng có thể gọi `MonthlyCharges.inspectMonthlyConfig(month, feeCode)` để kiểm tra cấu hình và đơn giá hiệu lực trước khi sinh.
7. **Bàn giao TV06:** Bấm **Mở danh sách Thu phí kỳ này** (`/thu-phi?ky=<YYYY-MM>`) hoặc **Mở phiếu bên Thu phí** (`/thu-phi/{id}`) để xác nhận TV06 thấy ngay phiếu thực `525.000 đồng` (QL) và `750.000 đồng` (DV) trong cùng kỳ.

## Chạy thử độc lập bằng dữ liệu mẫu (khi cần tái hiện nhanh v2.0)

1. Khởi động ứng dụng theo README với một database thử riêng, trống. Flyway áp dụng V1, V2 và V3.
2. Mở [dữ liệu giả tháng 12/2026](../src/test/resources/billing/tv05-december.sql) trong MySQL Workbench, chọn đúng schema thử rồi chạy toàn bộ tệp một lần, trong cùng kết nối.
3. Đăng nhập BlueMoon, vào **Khoản thu → Sinh phiếu tháng**, chọn tháng 12/2026, nhập mã `QL` rồi bấm **Sinh phiếu**. Mở **Căn cứ tính và số tiền gốc** ở dòng BM-H01. Sinh lại cùng kỳ để xem kết quả **Đã có** cùng ID.
4. Thử lần lượt `DV`, `XE`, `DIEN`, hoặc để trống mã để sinh tất cả. Tháng 12 hộ mẫu có phí dịch vụ 750.000 đồng, phí xe 70.000 đồng và điện 450.000 đồng. Hạn mặc định là 31/12/2026, riêng thông báo điện có hạn 05/01/2027. Chọn tháng 01/2027 và mã `XE` cho kết quả 0 phiếu. Khoản tự nguyện thuộc đợt góp và chỉ ghi nhận khi thực góp.

## Xem trước phiếu tháng

Trong **Khoản thu → Sinh phiếu tháng**, chọn kỳ và mã loại phí rồi bấm **Xem trước**. Kết quả cho biết khoản dự kiến tạo, phiếu đã có, khoản cần xử lý và khoản miễn. Mở **Căn cứ tính** để xem dữ liệu dùng tính tiền, gồm biển số và đơn giá với phí gửi xe.

Xem trước chạy trong giao dịch chỉ đọc, kể cả khi kỳ chưa được tạo. Khi bấm **Sinh phiếu** từ màn hình xem trước, TV05 đọc lại dữ liệu và lập phiếu theo kết quả tại thời điểm đó.

## Lịch sử lần sinh phiếu

Trong **Khoản thu → Lịch sử lần sinh phiếu**, nhập `2026-12` để lọc kỳ tháng hoặc `2026` để lọc kỳ năm. Để trống rồi bấm **Lọc theo kỳ** để xem tất cả. Danh sách hiển thị nguồn thủ công hoặc theo lịch, thời gian theo giờ Việt Nam và số khoản tạo mới, đã có, cần xử lý.

Mở một lần sinh để xem lại mã hộ, mã phí và lý do của từng khoản cần xử lý tại thời điểm chạy. Sau khi sửa dữ liệu và sinh lại, lần mới có kết quả riêng. Từ migration V4, lịch sử lưu thêm lỗi thông báo thu hộ chưa đối chiếu được ID hộ. Với các lần chạy trước V4, lịch sử hiển thị những kết quả đã được lưu lúc đó.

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

- **Nhiều mã gửi xe.** Các mã có cách tính `GUI_XE` cùng thu một khoản gửi xe theo hộ và kỳ. Khi sinh tất cả hoặc chạy lịch, TV05 dùng mã hiệu lực có ID nhỏ nhất cho phiếu mới. Khi chọn riêng một mã, phiếu mới mang mã đã chọn. Nếu hộ đã có phiếu gửi xe trong kỳ dưới bất kỳ mã nào, TV05 trả lại phiếu đó. Nếu dữ liệu lịch sử có nhiều phiếu gửi xe cho cùng hộ và kỳ, kết quả báo lỗi kèm các ID để đối soát.

- **Mã phí khi sinh lại.** TV05 xét `QL` cùng `TV04_QL` cho phí quản lý và `DV` cùng `TV04_DV` cho phí dịch vụ. Khi cả hai mã cùng có giá hiệu lực, ưu tiên mã chuẩn. Nếu đã có một phiếu của hộ trong kỳ dưới một trong hai mã, trả về ID và số phải thu hiện hành của phiếu đó. Nếu cả hai mã đều đã có phiếu, mục **Cần xử lý** hiển thị cả hai ID để đối soát.
- **Ca biên bàn giao xe.** Trong bảng `dang_ky_gui_xe` của migration V3, `den_ngay` là ngày cuối cùng còn gửi. Xe máy gửi từ 05/12 đến hết 31/12 chịu 70.000 đồng tháng 12 và 0 đồng tháng 1. Nếu ngày cuối là 01/01, xe chịu đủ phí cả tháng 1.

- **TV03** cung cấp hộ, căn, khoảng ở và lịch sử diện tích. Phí diện tích xét ngày 01 với ngày ra là ngày đầu hết cư trú.
- **TV04** cung cấp mã loại, nhóm, chu kỳ, cách tính và đơn giá có hiệu lực. Thu hộ dùng dòng thông báo đã đối chiếu theo hộ–dịch vụ–kỳ. Giá trị 0 được miễn. Dòng chưa xác định được hộ hiện mã thông báo và số dòng trên màn hình.
- **TV07** cung cấp ID hộ, loại xe, biển số đã chuẩn hóa, ngày bắt đầu và ngày cuối còn gửi. Điều kiện tính là `tu_ngay <= cuối tháng` và `den_ngay IS NULL OR den_ngay >= đầu tháng`. Cộng đơn giá theo loại có hiệu lực ngày 01, mỗi biển số một lần cho cả tháng. Khi cùng xe xuất hiện ở hai hộ hoặc hai loại trong tháng, TV05 báo cần đối chiếu để tránh thu hai lần. Mức 70.000 đồng nằm trong dữ liệu thử.
- **TV05** đọc trực tiếp các bảng MySQL. Dữ liệu mẫu thay cho thao tác nhập của các phân hệ bạn. Lần sinh, kết quả theo hộ và phiếu dùng chung một giao dịch. Lỗi dữ liệu từng khoản hiển thị cùng hộ, loại phí và lý do. Sinh lại sau khi sửa nguồn chỉ bổ sung phiếu thiếu.

## Sinh phiếu năm và lịch tự động (Tuần 4)

- **Sinh phiếu năm thủ công:** Vào **Khoản thu → Sinh phiếu năm**, nhập năm (ví dụ `2026` hoặc `2027`) và mã loại phí năm (hoặc để trống để sinh tất cả). Kỳ năm dùng `ky_thu(loai_ky='NAM', thang=0)`, mốc xét là `01/01` và hạn mặc định `31/12`, độc lập với các kỳ tháng cùng năm. Nếu chưa có loại phí năm hiệu lực (để trống mã), kết quả trả về 0 phiếu.
- **Lịch tự động:** Mặc định tắt (`false`) để tránh sinh ngoài ý muốn. Bật độc lập qua biến môi trường `BLUEMOON_SCHEDULE_MONTHLY_ENABLED=true` (mặc định `00:05` ngày 01 hằng tháng, múi giờ `Asia/Ho_Chi_Minh`) và `BLUEMOON_SCHEDULE_ANNUAL_ENABLED=true` (mặc định `00:10` ngày 01/01 hằng năm). Cả lịch và thao tác thủ công dùng chung dịch vụ `MonthlyCharges`, chống trùng bằng khóa duy nhất `uq_phieu_thu_ho_loai_ky` và ghi `lan_sinh_phieu.nguon = 'LICH'` (`kich_hoat_boi_id = NULL`).
- **Điều kiện tiến trình lịch hoạt động:** Ứng dụng Spring Boot BlueMoon và kết nối MySQL phải đang chạy tại thời điểm kích hoạt cron. Nếu ứng dụng hoặc máy chủ tắt qua mốc lịch, tác vụ không tự chạy bù khi khởi động lại; BQT vào **Khoản thu** để bấm sinh phiếu thủ công cho kỳ bị lỡ (hoặc chạy lại mà không lo trùng phiếu).

## Nghiệm thu tự động

Chạy `mvn verify` để kiểm tra phép tính (diện tích, cố định, thành viên, làm tròn, chuẩn hóa mã phí, thiếu dữ liệu TV03/TV04), biên mốc đầu kỳ, biên đăng ký gửi xe, lịch tự động, giao diện (tháng, năm, liên kết bàn giao TV06) và quyền truy cập / CSRF.

Để chạy ca MySQL độc lập (`MonthlyChargesDatabaseTest`) hoặc ca tích hợp đầy đủ Buổi 2 qua TV03 → TV04 → TV05 → TV06 (`MonthlyChargesIntegrationTest`), cấp một schema thử trống riêng rồi đặt các biến tương ứng:

```powershell
# Ca tích hợp đầy đủ Buổi 2 (TV03 HouseholdService + TV04 ChargeSetup + TV05 MonthlyCharges + TV06 PaymentSlips)
$env:TV05_INTEGRATION_DB_URL = 'jdbc:mysql://127.0.0.1:3306/tv05_int_test'
$env:TV05_INTEGRATION_DB_USER = 'tv05_test'
$env:TV05_INTEGRATION_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL test password' -AsSecureString)).Password

# Ca MySQL chi tiết (dữ liệu mẫu + đồng thời + sinh bù + xe + thu hộ + năm + lịch)
$env:TV05_TEST_DB_URL = 'jdbc:mysql://127.0.0.1:3306/tv05_test'
$env:TV05_TEST_DB_USER = 'tv05_test'
$env:TV05_TEST_DB_PASSWORD = $env:TV05_INTEGRATION_DB_PASSWORD
mvn verify
```
