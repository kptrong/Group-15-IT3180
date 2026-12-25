# Cư dân gửi yêu cầu đăng ký xe và ban quản lý duyệt

## Demo

1. Dùng schema thử và profile `demo` theo README để có danh mục xe, giá xe máy 70.000 đồng/tháng và khoản phí gửi xe. Chuẩn bị hai hộ A, B có thành viên đang hiệu lực và hai tài khoản `RESIDENT` liên kết đúng nhân khẩu; chuẩn bị một tài khoản `NGHIEP_VU` hoặc `CAP_TAI_KHOAN`.
2. Cư dân A vào **Gửi xe** (`/cu-dan/gui-xe`) từ menu hoặc lối tắt trang chủ. Nhập một biển số chưa có đăng ký, chọn xe máy và ngày mong muốn. Gửi thành công thấy mã `GX-…`, trạng thái **Chờ duyệt**. Thử bỏ trống hoặc nhập ngày/loại xe không hợp lệ: hệ thống báo lỗi và giữ giá trị đã nhập. B không thấy yêu cầu A; thử `/cu-dan/gui-xe?id=<mã số của A>` bằng B trả 404.
3. Nhân viên vào **Cư trú → Yêu cầu gửi xe** cạnh mục **Gửi xe**. Kiểm tra mã hộ, tên nhân khẩu gửi, biển số, loại xe và ngày mong muốn. Trước khi duyệt, sinh riêng khoản phí gửi xe của kỳ liên quan: xe trong yêu cầu chờ chưa xuất hiện trong đăng ký hay chi tiết phí.
4. Duyệt với ngày thực tế khác ngày mong muốn, ví dụ mong muốn 28/12/2026, thực tế 07/01/2027. A tải lại thấy **Đã duyệt**, ngày bắt đầu 07/01/2027 và thời điểm xử lý. Nhân viên mở **Cư trú → Gửi xe**, tìm biển số: chỉ một đăng ký được tạo. Duyệt lại không tạo thêm đăng ký.
5. Sinh phí kỳ 12/2026: xe trên chưa được tính. Sinh phí kỳ 01/2027: dùng đăng ký bắt đầu 07/01/2027, tính đủ tháng theo quy tắc hiện có, lấy giá hiệu lực tại 01/01/2027. Kiểm tra chi tiết phiếu chứa đúng biển số và đăng ký. Khi kỳ đã có phiếu gửi xe của hộ, chạy lại giữ phiếu và căn cứ gốc (`DA_CO`), không tự cộng xe duyệt muộn hay sửa phiếu; nhân viên dùng nghiệp vụ điều chỉnh hiện có khi cần. Kỳ tiếp theo chưa có phiếu sẽ xét các đăng ký đã có hiệu lực.
6. Gửi yêu cầu khác, từ chối với lý do: bắt buộc 1–255 ký tự sau khi bỏ khoảng trắng hai đầu. A thấy lý do; yêu cầu bị từ chối không có đăng ký và không phát sinh phí. Thử duyệt một biển số trùng khoảng gửi hiện có: báo rõ đăng ký xung đột và yêu cầu vẫn chờ.
7. Giữ phiên cư dân đăng nhập, kết thúc quan hệ thành viên hộ tại ngày nghiệp vụ hiện tại. Tải lại màn gửi xe: hướng dẫn liên hệ Ban quản lý, không thấy dữ liệu hộ cũ; gửi mới bị từ chối. Nhân viên duyệt yêu cầu cũ bị chặn, có thể từ chối với lý do để kết thúc xử lý. Luồng tra cứu hộ và phiếu phí tiếp tục kiểm tra hộ hiện tại ở backend.

## Phạm vi và giao dịch

- `ResidentPortal.currentHousehold` suy hộ từ `tai_khoan.nhan_khau_id`, tài khoản `RESIDENT` đang hoạt động và đúng một quan hệ `thanh_vien_ho` tại ngày nghiệp vụ Việt Nam. Khoảng thành viên là `[tu_ngay, den_ngay)`. Gửi và đọc yêu cầu dùng lại hàm này, không tin ID hộ/nhân khẩu từ form hoặc URL.
- Quyền màn duyệt giữ cùng cấu hình với quản lý phương tiện: `NGHIEP_VU`, `CAP_TAI_KHOAN`. Cư dân không có quyền đọc hàng chờ hay POST duyệt/từ chối. Tất cả form POST giữ CSRF.
- Duyệt khóa yêu cầu còn `CHO_DUYET` bằng `FOR UPDATE`, kiểm tra lại cả hộ và ID nhân khẩu đã ghi trong yêu cầu với liên kết tài khoản hiện tại. Khóa chia sẻ phạm vi cư trú giữ quan hệ ổn định trong lúc duyệt.
- `ParkingRegistrations.register(BillingSql, …)` dùng kết nối/giao dịch do bên duyệt truyền vào. Biển số duy nhất và khóa phương tiện tuần tự hóa các đăng ký cùng biển số; giữ quy tắc khoảng gửi có tính ngày cuối của đăng ký trực tiếp. Tạo đăng ký, cập nhật trạng thái/liên kết/người xử lý/thời điểm UTC và ghi thông báo cùng commit. Lỗi SQL hoặc nghiệp vụ rollback toàn bộ; yêu cầu vẫn chờ. Đăng ký trực tiếp vẫn gọi overload tự mở giao dịch hiện có.
- Không cần migration mới: V6 đã lưu đầy đủ ID hộ, nhân khẩu, tài khoản gửi, loại xe, biển số, ngày mong muốn, trạng thái, lý do, người/thời điểm xử lý và liên kết đăng ký duy nhất. V1–V8 giữ nguyên. Phí chỉ đọc `dang_ky_gui_xe`, không đọc bảng yêu cầu; không sửa `MonthlyCharges` hay chính sách giữ phiếu cũ.

## Chạy kiểm thử

`ParkingRequestsMySqlTest` cần schema thử riêng, trống khi bắt đầu. Không dùng schema phát triển hoặc production. Tài khoản MySQL cần quyền DDL/DML cho schema thử để Flyway chạy V1–V8.

```powershell
$env:PARKING_REQUEST_TEST_DB_URL = 'jdbc:mysql://127.0.0.1:3306/bluemoon_parking_test'
$env:PARKING_REQUEST_TEST_DB_USER = 'your_test_user'
$env:PARKING_REQUEST_TEST_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Test DB password' -AsSecureString)).Password
mvn "-Dtest=ParkingRequestsMySqlTest" test
```

Chín ca kiểm tra: định danh/phạm vi hai hộ; lỗi nhập liệu, quyền và CSRF; từ chối; ngày thực tế và dấu vết duyệt; rời hộ/đổi liên kết nhân khẩu; rollback khi đăng ký lỗi sau chèn hoặc cập nhật trạng thái lỗi khóa ngoại; hai nhân viên duyệt cùng yêu cầu; hai yêu cầu cùng biển số và hồi quy đăng ký trực tiếp; sinh phí trước/sau duyệt và kỳ đã có phiếu. Các ca đồng thời dùng hai luồng và hai người xử lý.

Chạy thêm `ResidentPortalMySqlTest`, `ResidentMigrationMySqlTest`, `ParkingDatabaseTest`, `MonthlyChargesIntegrationTest` và `mvn clean verify` theo biến môi trường trong từng lớp test. Mỗi nhóm test database dùng schema riêng để tránh dữ liệu mẫu xung đột. Khi thiếu biến môi trường, JUnit bỏ qua test MySQL; phải kiểm tra số skipped trong báo cáo, không coi đó là đã xác minh database.

## Các tệp bàn giao

Bản gốc ở detached HEAD `596b8e6e1a75e0cfc06f67d0d79b938bc8481820`, có `.vscode/` chưa được theo dõi. Bản gốc và thư mục này được giữ nguyên. Worktree tính năng dùng nhánh `feature/resident-parking-request`; `git pull --ff-only origin main` đã fast-forward đến `86326a650af0ed598138a3abda002590babd067e`. Bản main sau khi pull đã có luồng cơ bản, V6 và các liên kết menu; thay đổi trong nhánh tính năng hoàn thiện trên nền đó.

| Tệp | Thay đổi |
| --- | --- |
| `billing/ParkingRequests.java` | Trả tên người gửi; duyệt đối chiếu cả nhân khẩu đã lưu; hướng dẫn khi thiếu hộ. |
| `web/ResidentPortalController.java` | Kiểm tra đầu vào trống/sai định dạng và giữ dữ liệu form khi lỗi. |
| `web/ParkingRequestReviewController.java` | Báo lỗi ngày thực tế trên màn duyệt; lý do thiếu đi qua kiểm tra bắt buộc. |
| `templates/parking-requests.html` | Hiển thị tên nhân khẩu gửi. |
| `templates/resident-parking.html` | Giữ biển số, loại xe và ngày đã nhập khi lỗi. |
| `src/test/java/vn/edu/hust/it3180/bluemoon/billing/ParkingRequestsMySqlTest.java` | Thêm 9 ca tích hợp MySQL/MockMvc. |
| `README.md` | Liên kết kịch bản demo và kiểm thử chi tiết. |
| `docs/resident-parking-request.md` | Kịch bản demo, giao dịch, danh sách tệp và kết quả nghiệm thu. |

Ba tệp Java nghiệp vụ/web ở dưới `src/main/java/vn/edu/hust/it3180/bluemoon/`; hai template ở `src/main/resources/`. Không thêm hay sửa migration. Không đổi mã tra cứu hộ, tra cứu phiếu phí, đăng ký xe trực tiếp hoặc sinh phí.

## Kết quả kiểm thử thực tế

Lượt cuối `mvn -B -ntp clean verify` hoàn tất **BUILD SUCCESS** ngày 20/12/2026 lúc 20:16:39 +07:00, mất 3 phút 46 giây. Dùng JDK Temurin **17.0.16**, Maven có sẵn trên máy và MySQL Community **8.0.46** chạy riêng trên loopback cổng 33317. Tổng **98 test trong 22 lớp: 0 failures, 0 errors, 0 skipped**; đóng gói Spring Boot JAR thành công. `git diff --check` không báo lỗi khoảng trắng.

Mười một nhóm MySQL dùng các schema mới `bmverify_f0979fddf6_0` đến `_10`, tách khỏi database ứng dụng. Đã chạy đủ các nhóm có điều kiện biến môi trường, gồm:

| Nhóm | Kết quả |
| --- | --- |
| `ParkingRequestsMySqlTest` | 9/9 đạt, gồm hai hộ, dữ liệu giả mạo ID, rời hộ/đổi nhân khẩu, CSRF/quyền, duyệt/từ chối, hai ca đồng thời, rollback sau INSERT và khi UPDATE lỗi, hồi quy POST đăng ký trực tiếp và sinh phí theo ngày thực tế. |
| `ResidentPortalMySqlTest` | Đạt: cấp/kích hoạt/đăng nhập hai cư dân, tra cứu hộ và phiếu, cách ly ID, mất quyền sau chuyển đi; các luồng hiện có của cổng cư dân. |
| `ResidentMigrationMySqlTest` | Đạt: nâng V4 → V5 → V8, giữ tài khoản và phiếu/tiền đã thu, chạy migration lại không thêm lần nữa. |
| `ParkingDatabaseTest` | Đạt: đăng ký trực tiếp, dừng gửi, biên ngày tính cả ngày cuối, xung đột và phí theo lịch sử. |
| `MonthlyChargesDatabaseTest`, `MonthlyChargesIntegrationTest` | Đạt: sinh phiếu và bàn giao thu phí theo dữ liệu thật. |
| `HouseholdDatabaseTest`, `HouseholdDayFourDatabaseTest`, `HouseholdDayTwoTest` | Đạt: nghiệp vụ hộ/căn, cư trú và hồi quy ngày hiệu lực. |
| `ProviderNoticesDatabaseTest`, `ResidentSearchDatabaseTest` | Đạt: thông báo thu hộ và tra cứu nhân khẩu. |

Phí xe được xác minh trên MySQL: chạy sinh khi yêu cầu chờ chưa tính xe; từ chối không tạo đăng ký; duyệt sang tháng thực tế không tính tháng mong muốn trước đó; kỳ thực tế tạo chi tiết liên kết đúng đăng ký với 70.000 đồng; thêm xe sau khi đã sinh giữ phiếu cũ 70.000 đồng và một dòng chi tiết; kỳ tiếp theo tính hai xe 140.000 đồng. Cả lỗi giả lập sau INSERT đăng ký và lỗi khóa ngoại khi cập nhật kết quả đều giữ yêu cầu chờ, không để đăng ký/thông báo dở dang, và cho phép duyệt lại thành công.

Không có ca JUnit bị bỏ qua ở lượt cuối. Chưa chạy lại trên MySQL 8.4 và chưa nghiệm thu bằng thao tác trình duyệt thật; giao diện, thông báo và CSRF đã được kiểm tra bằng MockMvc với Thymeleaf và database thật. MySQL tạm được tắt sau khi bàn giao, dữ liệu thử còn trong thư mục `work` của phiên làm việc.
