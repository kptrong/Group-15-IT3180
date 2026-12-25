# Thiết bị, lịch bảo trì và phân công kỹ thuật viên

## Đường dẫn và quyền

| Người dùng | Màn hình / đường dẫn |
| --- | --- |
| Ban quản lý (`NGHIEP_VU`) | `/thiet-bi`: tìm mã/tên, lọc loại/trạng thái; `/thiet-bi/them`: thêm; `/thiet-bi/{id}`: chi tiết, lịch sắp tới và lịch sử; `/thiet-bi/{id}/sua`: sửa. |
| Ban quản lý | `/thiet-bi/lich-bao-tri`: danh sách lịch; `/thiet-bi/cong-viec`: danh sách công việc; `/thiet-bi/cong-viec/them`: lập lịch; `/thiet-bi/cong-viec/{id}`: chi tiết/nhật ký/hủy; thêm `/sua` để đổi lịch, phân công. |
| `NGHIEP_VU` | **Duyệt tài khoản** tại `/cu-tru/tai-khoan-cu-dan`. Kiểm tra định danh và duyệt kỹ thuật viên. |
| `KY_THUAT_VIEN` | Sau đăng nhập vào `/ky-thuat/cong-viec`; `/ky-thuat/cong-viec/{id}` chỉ cho công việc hiện giao cho mình; `/ky-thuat/thiet-bi/{id}` chỉ thiết bị liên quan, lịch sử cũng chỉ gồm công việc của mình; `/ca-nhan` giữ hồ sơ/đổi mật khẩu. |
| `RESIDENT` | Giữ `/cu-dan`; không truy cập quản lý thiết bị hay công việc kỹ thuật. |

Các thao tác ghi dùng POST có CSRF, ID người thao tác lấy từ principal và kiểm tra lại quyền/trạng thái tài khoản trong database. ID kỹ thuật viên trên bộ lọc không thay thế phạm vi của tài khoản kỹ thuật viên đang đăng nhập. Người cũ không được đọc hoặc xử lý việc đã chuyển giao, kể cả gửi lại form từ trước khi đổi người.

## Chuẩn bị và demo từ đầu

1. Chọn schema **demo/thử riêng**, giữ nguyên `bluemoon_dev`. Chạy ứng dụng bằng JDK 17 theo README để Flyway áp dụng V1–V15. V11 bổ sung tài khoản kỹ thuật viên và ba bảng bảo trì. V12 bổ sung liên kết đến phản ánh.
2. Gửi hai yêu cầu **Kỹ thuật viên** tại `/dang-ky` với số định danh và thông tin liên hệ. Ban quản lý kiểm tra, đặt tên đăng nhập `kt01`, `kt02` rồi chọn **Duyệt làm kỹ thuật viên**. Gửi tên và mã kích hoạt cho từng người qua kênh riêng. Mỗi người vào `/kich-hoat` để đặt mật khẩu trong 24 giờ. Tài khoản chưa kích hoạt hoặc đã khóa không thể nhận lịch mới.
3. Mở **Thiết bị & bảo trì → Thiết bị → Thêm thiết bị**. Tạo `TB-TM-01`, **Thang máy số 1**, loại **Thang máy**, vị trí **Sảnh A**, ngày sử dụng 01/01/2026. Tạo `TB-BOM-01`, **Máy bơm nước**, loại **Máy bơm**, vị trí **Tầng hầm B1**, cùng ngày. Thử mã ` tb-tm-01 `: bị từ chối vì trùng sau chuẩn hóa. Thử thiếu tên/vị trí hoặc ngày sai: báo lỗi và giữ form.
4. Từ chi tiết thang máy chọn **Lập lịch bảo trì**, nhập nội dung kiểm tra, 28/12/2026 **08:00–10:00**, giao KT01. Có thể để người phụ trách trống để lưu **Chờ phân công**, rồi mở chi tiết → **Đổi lịch / Phân công** để giao sau.
5. Tạo lịch máy bơm 28/12/2026 **09:00–11:00**, chọn KT01: bị chặn vì trùng người. Đổi sang **10:00–11:00**: được phép. Tạo lịch khác cho chính thang máy **09:00–10:00**, chọn KT02: bị chặn vì trùng thiết bị. Thử đổi lịch/đổi người để tạo xung đột: cũng bị từ chối.
6. Đổi người của lịch thang máy sang KT02. Trong phiên KT01, tải lại danh sách. URL chi tiết hoặc POST form cũ của công việc đã chuyển trả 404. Trong phiên KT02, vào **Công việc của tôi** và bấm **Xác nhận đang làm việc** trên dòng tương ứng. Công việc có giờ bắt đầu thực tế và thiết bị chuyển **Đang bảo trì**. Chọn **Xác nhận hoàn thành**, nhập kết quả **Đã kiểm tra và vệ sinh cảm biến cửa** rồi gửi. Thiết bị về **Đang hoạt động**. Ban quản lý thấy giờ thực tế trong danh sách **Công việc** và kết quả trong chi tiết. Gửi lại thao tác hoàn thành giữ nguyên lần ghi đầu.
7. Ban quản lý mở lại thiết bị → **Lịch sử bảo trì** → công việc: thấy người cũ/người mới, mốc dự kiến trước/sau, người thao tác, thời điểm, kết quả và giờ thực tế. Lập một việc có giờ kết thúc dự kiến đã qua để xem **Quá hạn**. Thử hủy với lý do trống: bị chặn; hủy có lý do giữ dòng lịch và giải phóng khung giờ. Hủy khi đang thực hiện ghi giờ kết thúc thực tế và đưa thiết bị về hoạt động trong cùng transaction.
8. Thử **Ngừng sử dụng** khi thiết bị còn việc mở: bị chặn. Kết thúc hoặc hủy hết việc rồi ngừng: vẫn xem lịch sử, không nhận lịch mới. Đăng nhập cư dân để xác nhận không thấy menu và GET/POST đường dẫn nội bộ trả 403.

## Quy trình và giả định

| Trạng thái hiện tại | Thao tác hợp lệ | Kết quả |
| --- | --- | --- |
| Chờ phân công | BQL sửa thời gian/nội dung; giao người; hủy có lý do | Giữ chờ hoặc Đã phân công; Đã hủy. |
| Đã phân công | BQL đổi lịch/đổi người/bỏ phân công; kỹ thuật viên được giao bắt đầu; BQL hủy | Chờ phân công, Đã phân công, Đang thực hiện hoặc Đã hủy. |
| Đang thực hiện | Kỹ thuật viên được giao hoàn thành có kết quả; BQL hủy có lý do | Hoàn thành hoặc Đã hủy; không sửa lịch/đổi người nữa. |
| Hoàn thành / Đã hủy | Chỉ tra cứu; tạo lịch mới cho lần tiếp theo | Giữ nguyên lịch sử. Gửi lặp hoàn thành/hủy không thêm sự kiện. |

- Một lịch là một công việc, không lặp tự động. Thiết bị của lịch không đổi sau khi tạo; muốn chọn thiết bị khác thì hủy và lập lịch mới. Loại thiết bị là nhãn quản lý nhập trên form, danh sách lọc lấy từ danh mục đã có.
- Thiết bị mới mặc định hoạt động; trạng thái **Đang bảo trì** chỉ được suy từ công việc đang chạy. Ngừng sử dụng là thao tác riêng khi không còn việc mở; phiên bản này không có xóa hoặc khôi phục thiết bị đã ngừng.
- Lịch dự kiến phải từ ngày đưa thiết bị vào sử dụng, kết thúc sau bắt đầu. Trạng thái chờ phân công, đã phân công và đang thực hiện giữ chỗ; lịch hoàn thành/hủy giải phóng khoảng dự kiến. Khoảng là `[bắt đầu, kết thúc)`, nên hai lịch 08:00–10:00 và 10:00–11:00 không chồng.
- Cho phép bắt đầu sớm nếu đã tới ngày đưa thiết bị vào sử dụng; không bắt buộc đợi giờ dự kiến. Việc kéo dài hoặc bắt đầu sớm vẫn không được làm thiết bị/kỹ thuật viên có hai việc đang thực hiện. Mỗi lần bắt đầu kiểm tra lại cả hai tài nguyên thực tế, kể cả khi lịch dự kiến không chồng. Lịch trước hiện tại được phép nhập để theo dõi việc quá hạn, nhưng không trước ngày sử dụng.
- Quá hạn khi **hiện tại > kết thúc dự kiến** và chưa hoàn thành/hủy, gồm cả việc chưa phân công. Mọi thời gian của module nhập, lưu DATETIME và hiển thị theo giờ Việt Nam; không phụ thuộc múi giờ máy chủ. Các module cũ giữ quy ước cũ.
- Khi sửa ngày đưa vào sử dụng, không cho đặt sau mốc lịch hoặc bắt đầu thực tế đã ghi của việc chưa hủy. Mã được viết hoa/bỏ khoảng trắng hai đầu, ký tự gồm chữ Latin không dấu, số, dấu chấm, gạch ngang/gạch dưới.
- Quyền ghi luôn được kiểm tra ở backend; tài khoản kỹ thuật viên phải hoạt động, đúng vai trò. Tất cả cập nhật lịch kiểm tra phiên bản để chặn ghi đè từ form cũ. Gửi lại hoàn thành không đổi kết quả đã ghi.

## Transaction, khóa và lịch sử

Mọi cập nhật dùng JDBC trên một kết nối, rollback khi lỗi nghiệp vụ hoặc SQL. Khi giao việc từ phản ánh, khóa phản ánh trước. Thứ tự tiếp theo là **thiết bị (nếu có) → công việc (nếu đã có) → các ID kỹ thuật viên tăng dần**. Khóa hàng thiết bị bảo vệ cả lịch đầu tiên. Khóa tài khoản tuần tự hóa lịch cùng kỹ thuật viên giữa nhiều thiết bị và yêu cầu dịch vụ. Kiểm tra chồng khoảng sau khi có khóa, ở READ COMMITTED. Ghi sự kiện, cập nhật công việc và trạng thái thiết bị cùng commit.

Người quản lý có thể giao việc trực tiếp từ **Cư trú → Phản ánh**. Mỗi phản ánh có tối đa một công việc đang mở. Yêu cầu dịch vụ có thể bỏ trống thiết bị, nhưng cần chọn kỹ thuật viên. Hoàn thành công việc lưu kết quả nội bộ để ban quản lý phản hồi trước khi đóng phản ánh. Các công việc đã hoàn thành hoặc đã hủy vẫn tra được trong **Công việc**.

V11 có FK, mã thiết bị duy nhất, CHECK khoảng thời gian/trạng thái/kết quả/lý do và chỉ mục theo tài nguyên/thời gian. Hai cột sinh duy nhất bảo vệ thiết bị/kỹ thuật viên đang chạy ở database. Nhật ký có khóa duy nhất `(cong_viec_id, phien_ban)` và giữ người thao tác, giờ Việt Nam, trạng thái trước/sau, chi tiết phân công/lịch. Không xóa nhật ký khi hủy hoặc ngừng thiết bị.

## Chạy kiểm thử

Tạo **hai schema thử trống**, tài khoản có quyền migration và ghi trong các schema đó. Các test không dùng và không sửa `bluemoon_dev`.

```powershell
$env:EQUIPMENT_TEST_DB_URL = 'jdbc:mysql://127.0.0.1:3306/bluemoon_equipment_test'
$env:EQUIPMENT_TEST_DB_USER = 'your_test_user'
$env:EQUIPMENT_TEST_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Test DB password' -AsSecureString)).Password
$env:EQUIPMENT_UPGRADE_TEST_DB_URL = 'jdbc:mysql://127.0.0.1:3306/bluemoon_equipment_upgrade_test'
$env:EQUIPMENT_UPGRADE_TEST_DB_USER = $env:EQUIPMENT_TEST_DB_USER
$env:EQUIPMENT_UPGRADE_TEST_DB_PASSWORD = $env:EQUIPMENT_TEST_DB_PASSWORD
mvn '-Dtest=MaintenanceRulesTest,MaintenanceControllerTest,EquipmentMaintenanceMySqlTest,EquipmentMigrationMySqlTest' test
mvn verify
```

Unit/MockMvc kiểm tra đầu vào, quá hạn, mọi nhóm quyền GET/POST, CSRF, ID người thao tác, route đăng nhập, cấp kỹ thuật viên và hồ sơ cá nhân. MySQL kiểm tra kịch bản KT01/KT02 và hai thiết bị, quan hệ người được giao, lịch liền nhau, tạo/đổi lịch/đổi người xung đột, lịch quá hạn, tài khoản khóa, ngừng thiết bị, đồng thời trên cùng thiết bị/cùng người, đồng thời bắt đầu/hoàn thành, rollback khi ghi nhật ký lỗi và nâng V10 → V11 giữ tài khoản cũ. Khi thiếu biến MySQL, JUnit đánh dấu bỏ qua; cần đọc số skipped trong báo cáo.

Phạm vi dừng ở module thiết bị, lịch và công việc. Không nối từ phản ánh cư dân; không mở rộng thẻ xe hoặc biên lai.

## Bàn giao và kết quả thực tế

- Nhánh làm việc: `feature/equipment-maintenance`. Đã thông báo trước khi rời nhánh gửi xe, tạo nhánh mới rồi `git pull --ff-only origin main` đến `8267d9e9198b36c069c7f5c51373f1767fc9298a`. Module được phát triển riêng trên nhánh tính năng để xem diff trước khi tích hợp. Bản checkout cũ và `.vscode/` chưa được theo dõi ở đó được giữ nguyên.
- Migration mới duy nhất: **V11__equipment_maintenance.sql**. V1–V10 không đổi. V11 bổ sung vai trò, thiết bị, một bảng lịch/công việc và nhật ký. Không sửa schema hoặc chạy ca ghi dữ liệu lên `bluemoon_dev`.
- Lượt cuối `mvn -B -ntp clean verify`: **BUILD SUCCESS**, hoàn tất **25/12/2026 01:14:03 +07:00**, mất **1 phút 18 giây**. JDK Temurin **17.0.16**, MySQL Community **8.0.46** trên instance thử riêng `127.0.0.1:33317`.
- **121 test / 27 lớp**, **0 failures, 0 errors, 0 skipped**. Bật đủ 14 nhóm schema MySQL riêng `bmverify_599bcfe0b5_0` đến `_13`; gồm 19 test mới của module (4 nghiệp vụ, 5 MVC/phân quyền, 9 tích hợp nghiệp vụ MySQL, 1 nâng cấp V10 → V11) cùng toàn bộ hồi quy hiện có. Spring Boot JAR đóng gói thành công; `git diff --check` sạch.
- Các ca nghiệm thu KT01/KT02, lịch 28/12 08:00–10:00, máy bơm 09:00–11:00 bị chặn/10:00–11:00 được phép, đổi người, form cũ trả 404, kết quả xử lý, hủy/đang thực hiện, quá hạn, ngừng thiết bị và tài khoản khóa đều đã chạy. Các ca đồng thời kiểm tra thiết bị, kỹ thuật viên, đổi phân công, bắt đầu và hoàn thành lặp. Gây lỗi SQL khi ghi nhật ký ở tạo lịch, bắt đầu và hoàn thành đã xác nhận rollback cả công việc, trạng thái thiết bị và nhật ký.
- Có một assertion cũ trên chính `origin/main` còn tìm chữ “Duyệt mô phỏng” trong khi template đã hiển thị “Duyệt”. Chỉ cập nhật assertion trong `ResidentPortalMySqlTest` để kiểm tra nút `decision=approve` hiện tại; không thay đổi xử lý hay template thanh toán. Ca hồi quy này đạt trong lượt cuối.
- Kiểm tra thêm JAR thật bằng trình duyệt, trên schema thử của module: đăng nhập quản trị, xem danh mục/chi tiết thiết bị/nhật ký KT01 → KT02 và kết quả; đăng nhập KT02 vào đúng **Công việc của tôi**, chỉ hiện công việc được giao và menu cá nhân. Chưa nghiệm thu toàn bộ luồng bằng thao tác thủ công trên trình duyệt, chưa thử trên MySQL 8.4 hoặc thiết bị di động. Không có ca JUnit bị bỏ qua.

| Nhóm tệp thay đổi | Nội dung |
| --- | --- |
| `maintenance/MaintenanceService.java` | Thiết bị, lịch/công việc, phạm vi tài khoản, transaction/khóa, nhật ký, đồng thời và múi giờ. |
| `web/MaintenanceController.java` | Các màn quản lý và kỹ thuật viên, xác thực đầu vào, thông báo và thao tác POST. |
| `account/AccountIdentity.java`, `AccountService.java`, `JdbcAccounts.java` | Thêm vai trò và duyệt cấp tài khoản kỹ thuật viên theo luồng kích hoạt cũ. |
| `web/SecurityConfiguration.java`, `WorkspaceController.java` | Quyền route, trang sau đăng nhập và nút cấp tài khoản kỹ thuật viên. |
| `billing/BillingSql.java` | Bind enum bằng tên khi dùng JDBC, giữ cách giao dịch hiện có. |
| `templates/equipment-list.html`, `equipment-form.html`, `equipment-detail.html` | Danh mục, biểu mẫu và lịch sử thiết bị. |
| `templates/maintenance-fragments.html`, `maintenance-jobs.html`, `maintenance-job-form.html`, `maintenance-job-detail.html` | Điều hướng, tra cứu lịch/công việc, phân công và nhật ký/kết quả. |
| `templates/workspace.html`, `residents.html`, `residence-fragments.html`, `payment-fragments.html`; `static/css/bluemoon.css` | Liên kết menu, hồ sơ kỹ thuật viên và bố cục chung. |
| `db/migration/V11__equipment_maintenance.sql` | Vai trò, ba bảng mới, chỉ mục, FK, CHECK và khóa duy nhất đang thực hiện. |
| `maintenance/MaintenanceRulesTest.java`, `EquipmentMaintenanceMySqlTest.java`, `EquipmentMigrationMySqlTest.java`; `web/MaintenanceControllerTest.java` | Bộ kiểm thử mới. |
| `billing/ResidentPortalMySqlTest.java` | Đồng bộ assertion nút duyệt với giao diện hiện có trên main. |
| `README.md`, `docs/erd.md`, `docs/equipment-maintenance.md` | Quyền/route, ERD, giả định, demo và nghiệm thu. |

Các đường dẫn Java chính tính từ `src/main/java/vn/edu/hust/it3180/bluemoon/`; Java test từ `src/test/java/vn/edu/hust/it3180/bluemoon/`; template/CSS/migration từ `src/main/resources/`.
