# BlueMoon

Ứng dụng web quản lý chung cư BlueMoon dùng Java 17, Spring Boot, Thymeleaf và MySQL. Buổi 4 có đăng nhập, đăng xuất, cấp tài khoản nội bộ và bố cục điều hướng chung. Xem [yêu cầu](docs/requirements.md) và [thiết kế dữ liệu](docs/erd.md).

## Chuẩn bị

Cài JDK 17, Maven 3.9+ và MySQL 8.4. Kiểm tra `java -version`, `mvn -version` và bảo đảm Maven đang dùng JDK 17. Nếu dùng Windows, có thể chạy `mysql.exe` từ thư mục `bin` của bộ cài hoặc mở MySQL Workbench. Quy trình dưới đây đã được kiểm chứng với MySQL 8.4.9.

Từ phiên MySQL của quản trị viên, tạo database phát triển trống và tài khoản riêng. Thay mật khẩu mẫu bằng mật khẩu cục bộ của bạn.

```sql
CREATE DATABASE bluemoon_dev CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'bluemoon_dev'@'127.0.0.1' IDENTIFIED BY 'replace-with-your-local-password';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES, CREATE VIEW, SHOW VIEW
    ON bluemoon_dev.* TO 'bluemoon_dev'@'127.0.0.1';
```

## Chạy từ bản clone

Mở terminal ở thư mục gốc dự án. Đặt các biến trong cùng phiên terminal chạy Maven. [`.env.example`](.env.example) là tệp tham khảo. Khi bảng tài khoản còn trống, đặt thêm tên đăng nhập và mật khẩu của quản trị viên đầu tiên.

```powershell
$env:BLUEMOON_DB_URL = 'jdbc:mysql://127.0.0.1:3306/bluemoon_dev'
$env:BLUEMOON_DB_USER = 'bluemoon_dev'
$env:BLUEMOON_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL password' -AsSecureString)).Password
$env:BLUEMOON_ADMIN_USER = 'bluemoon_admin'
$env:BLUEMOON_ADMIN_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'BlueMoon admin password' -AsSecureString)).Password
mvn spring-boot:run
```

Trên Bash, dùng `export` cho URL và các tên người dùng. Đọc mật khẩu bằng `read -rsp 'MySQL password: ' BLUEMOON_DB_PASSWORD` và `read -rsp 'BlueMoon admin password: ' BLUEMOON_ADMIN_PASSWORD`, sau đó `export BLUEMOON_DB_PASSWORD BLUEMOON_ADMIN_PASSWORD`. Giữ mật khẩu ngoài mã nguồn. Có thể đặt `BLUEMOON_ADMIN_NAME` cho tên hiển thị và `BLUEMOON_PORT` nếu cần dùng cổng khác 8080.

Flyway áp dụng các migration trong `src/main/resources/db/migration` khi khởi động và lưu phiên bản trong `flyway_schema_history`. V2 thêm ba hồ sơ nhân khẩu giả để trình bày luồng TV02; định danh demo bắt đầu bằng `99000000000`. Mở [trang đăng nhập cục bộ](http://127.0.0.1:8080/dang-nhap) và dùng tài khoản vừa thiết lập. Mật khẩu mới phải có ít nhất 12 ký tự và tối đa 72 byte UTF-8. Khi bảng tài khoản đã có dữ liệu, ứng dụng bỏ qua lần khởi tạo tài khoản để giữ mật khẩu và quyền hiện tại. Các lần chạy sau có thể bỏ hai biến `BLUEMOON_ADMIN_*` dùng để thiết lập tên đăng nhập và mật khẩu.

## Bốn vai trò trong BlueMoon

| Vai trò | Mã lưu trong MySQL | Phạm vi |
| --- | --- | --- |
| Quản trị viên (ADMIN) | `CAP_TAI_KHOAN` | Cấp tài khoản Ban quản lý, khóa và mở khóa các tài khoản khác. Cấu hình lịch hệ thống. Xem thống kê, đối soát, đóng góp, lịch sử sinh phiếu, phiếu và biên lai ở chế độ chỉ đọc. |
| Ban quản lý (MANAGER) | `NGHIEP_VU` | Quản lý cư trú, duyệt tài khoản cư dân và kỹ thuật viên, xử lý phản ánh, gửi xe, thiết bị và bảo trì. Kiêm kế toán, thiết lập đơn giá, kỳ, quỹ và thu hộ, sinh và điều chỉnh phiếu, duyệt nộp tiền và xem báo cáo. |
| Kỹ thuật viên (TECHNICIAN) | `KY_THUAT_VIEN` | Xem thiết bị liên quan và công việc được giao, xác nhận bắt đầu và hoàn thành kèm kết quả. |
| Cư dân (RESIDENT) | `RESIDENT` | Tra cứu hộ, phiếu, biên lai, khai nộp tiền, đăng ký gửi xe, gửi phản ánh và xem thông báo trong phạm vi được cấp. |

Tất cả đều được quản lý hồ sơ và mật khẩu của chính mình. Chỉ Ban quản lý có thể xác nhận và duyệt giao dịch. Quyền được kiểm tra cả khi gọi URL trực tiếp.

**Nếu mới có tài khoản quản trị**, mở cửa sổ riêng tư và gửi đơn **Ban quản lý**. Quản trị viên vào **Quản lý tài khoản**, đặt tên đăng nhập (ví dụ `bql01`) rồi bấm **Duyệt vào Ban quản lý**. Dùng mã được cấp để kích hoạt và đăng nhập bằng tài khoản này.

Flyway V14 thay đổi đơn đăng ký. V15 bổ sung hủy yêu cầu nộp tiền, thông báo và góp quỹ chờ duyệt. Tài khoản đã cấp và các lần thu cũ vẫn được giữ. Với đơn cũ chưa phân loại hoặc thuộc nhóm Nhân viên, quản trị viên chỉ xếp vào Ban quản lý nếu đã xác minh đúng vai trò. Với đơn cư dân hoặc kỹ thuật viên thiếu định danh, từ chối kèm hướng dẫn gửi lại. Khóa tài khoản làm phiên trên máy chủ này hết hiệu lực ở yêu cầu kế tiếp.

Trong **Cấu hình hệ thống** (`/cau-hinh`), Quản trị viên có thể bật, tắt hoặc dùng mặc định của môi trường cho lịch sinh phiếu tháng và năm. Thay đổi được lưu trong MySQL và áp dụng ở lần chạy kế tiếp. Giờ chạy vẫn theo cấu hình cron. Mặc định ban đầu giữ nguyên giá trị của `BLUEMOON_SCHEDULE_MONTHLY_ENABLED` và `BLUEMOON_SCHEDULE_ANNUAL_ENABLED`.

## Nhân khẩu và cư trú

Mở **Cư trú** để tìm nhân khẩu theo họ tên, số định danh hoặc điện thoại; tạo và cập nhật hồ sơ; xem lịch sử hộ, vai trò, biến động và hồ sơ tạm trú/tạm vắng. Số định danh được chuẩn hóa chữ hoa và có ràng buộc duy nhất. Hồ sơ cư trú dùng khoảng ngày `[từ ngày, đến ngày)`, vì vậy ngày kết thúc phải sau ngày bắt đầu. Mở một nhân khẩu từ danh sách để ghi hồ sơ cư trú hoặc biến động có ngày hiệu lực.

Xem [checklist TV02 Buổi 5](docs/tv02-buoi-5-handoff.md) để lặp lại ca tra cứu, ngày biên tạm vắng và bàn giao bằng chứng cho TV03/TV01.

Trong **Cư trú → Căn hộ / Hộ khẩu**, tạo căn và ghi diện tích theo ngày, lập hộ kèm chủ hộ, quản lý thành viên và ghi chuyển đến, chuyển căn hoặc chuyển đi. Chi tiết căn và hộ cho phép tra cứu theo ngày. Xem [demo BM-H01 và dữ liệu đầu kỳ bàn giao TV05](docs/tv03-can-ho-va-ho-khau.md).

## Thu phí

Ban quản lý mở **Thu phí → Theo hộ** và chọn tháng. Tiến độ bằng tổng tiền đã nhận chia cho tổng tiền hiện hành của các phiếu phí và thu hộ trong tháng, gồm cả gửi xe. Bỏ qua phiếu hủy và góp quỹ. Hộ chưa có khoản phải nộp hiện **Chưa phát sinh**. Bấm mã hộ để xem phiếu, bấm **Biên lai** để xem từng lần thu.

- **Duyệt nộp tiền** nhận yêu cầu từ tài khoản cư dân, gồm cả thu hộ và góp quỹ. Mỗi phiếu chỉ có một yêu cầu chờ duyệt. Cư dân có thể hủy yêu cầu của mình khi còn chờ hoặc nộp cho phiếu khác. Tiền chỉ được ghi nhận sau khi duyệt.
- **Quản lý phiếu** dùng để sửa, hủy hoặc ghi sai lệch. Không sửa hoặc hủy phiếu đang chờ duyệt. Phiếu đã thu một phần không thể hủy.
- **Đóng góp tự nguyện** và **Thống kê đóng góp** hiển thị thực góp theo đợt. **Đối soát** so tổng kỳ với danh sách phiếu. Xem [quy tắc và ca thử](docs/tv06-thu-phi.md).

## Cấp tài khoản và kiểm thử

Luồng **Khoản thu → Sinh phiếu tháng** có [hướng dẫn TV05, dữ liệu thử và phiếu mẫu bàn giao TV06](docs/tv05-sinh-phieu.md). Flyway áp dụng thêm V3 để lưu đăng ký gửi xe, lịch sử giá và nguồn thu hộ.

1. Chọn **Yêu cầu cấp tài khoản**, vai trò, họ tên và email hoặc điện thoại. Cư dân và kỹ thuật viên nhập thêm số định danh. Người duyệt đặt tên đăng nhập.
2. Quản trị viên chỉ duyệt Ban quản lý. Ban quản lý vào **Duyệt tài khoản** để kiểm tra định danh kỹ thuật viên hoặc đối chiếu cư dân với đúng chủ hộ đang hiệu lực. Kỹ thuật viên không cần là cư dân. Gửi tên đăng nhập và mã kích hoạt qua kênh riêng. Mã hiển thị một lần và có hiệu lực 24 giờ.
3. Người đăng ký dùng **Kích hoạt tài khoản** để đặt mật khẩu. Sau khi kích hoạt, ứng dụng đưa tài khoản vào khu vực tương ứng với quyền đã cấp.

Chạy `mvn verify` để kiểm tra route nội bộ, đăng nhập, đăng xuất và CSRF bằng MockMvc. Để thử với MySQL, chạy ứng dụng và kiểm tra đăng nhập đúng, sai mật khẩu, tài khoản `KHOA`, truy cập route nội bộ khi chưa đăng nhập và sau khi đăng xuất.

Sau `mvn verify`, cũng có thể khởi động bằng `java -jar target/bluemoon-0.1.0-SNAPSHOT.jar` với cùng các biến môi trường.

## Demo cổng cư dân

Nếu tài khoản MySQL hiện có được cấp theo README cũ, dùng phiên quản trị MySQL để bổ sung quyền cho migration V8. Thay phần tên tài khoản và host bằng đúng tài khoản MySQL đang sử dụng.

```sql
GRANT CREATE VIEW, SHOW VIEW ON bluemoon_dev.* TO 'bluemoon_dev'@'127.0.0.1';
```

### Chuẩn bị dữ liệu

1. Chạy ứng dụng trên schema thử riêng để Flyway áp dụng V1–V15. Để có sẵn loại xe và giá gửi xe mẫu, chạy với profile `demo` theo phần bên dưới.
2. Dùng tài khoản Ban quản lý tạo hai căn `R-101` (75 m²), `R-102` (50 m²) và hai hộ `RES-A`, `RES-B`. Chọn ngày có hiệu lực từ 20/11/2026 hoặc sớm hơn ngày thử. Có thể chọn hai nhân khẩu mẫu theo số định danh `990000000001` và `990000000002`.
3. Đặt đơn giá quản lý `QL` là 7.000 đồng/m² từ 01/12/2026 và sinh riêng mã `QL` kỳ 12/2026. Hai hộ mẫu có phiếu **525.000 đồng** và **350.000 đồng**. Nếu dùng tháng khác, bảo đảm hộ, diện tích và giá đã có hiệu lực tại ngày đầu tháng đó.
4. Gửi hai đơn **Cư dân** bằng định danh của hai chủ hộ. Ban quản lý vào **Duyệt tài khoản → Đối chiếu chủ hộ**, kiểm tra họ tên, mã hộ và đặt tên `resident-a`, `resident-b`. Chuyển mã kích hoạt cho đúng người.
5. Kích hoạt rồi đăng nhập từng tài khoản trong các phiên trình duyệt riêng. Trang **Hộ của tôi** hiện đúng căn. Tại **Phiếu phí của tôi**, mở phiếu của hộ hiện tại và kiểm tra ID phiếu hộ kia trả 404.

### Nghiệm thu từng mốc

1. **Gửi xe.** Cư dân A mở **Gửi xe**, khai biển số `30A-51234`, chọn xe máy và ngày bắt đầu 05/12/2026. Ban quản lý vào **Cư trú → Yêu cầu gửi xe** và duyệt với ngày bắt đầu thực tế. A thấy mã `GX-…` đã duyệt, B chỉ thấy yêu cầu hộ B. Trong danh sách gửi xe nội bộ có đúng một đăng ký cho yêu cầu. Sinh phí gửi xe tháng 12 với đơn giá mẫu **70.000 đồng** để đối chiếu. Thử thêm một yêu cầu trùng biển số đang gửi và một yêu cầu bị từ chối có lý do.
2. **Hồ sơ và phản ánh.** A sửa tên hiển thị, email và điện thoại ở **Hồ sơ cá nhân**, tải lại và kiểm tra tên mới trong thanh trên. Đổi mật khẩu, rồi đăng nhập lại bằng mật khẩu mới. A gửi một phản ánh. Ban quản lý vào **Cư trú → Phản ánh**, phản hồi và đổi trạng thái. A mở **Thông báo**, bấm vào phản ánh rồi đánh dấu đã đọc. B không thấy thông báo của A.
3. **Nộp một phần.** Ban quản lý mở phiếu quản lý chưa thu của A, chỉnh số tiền hiện hành thành **100.000 đồng** với lý do thử. A mở phiếu, tạo mã QR mô phỏng cho **30.000 đồng** và gửi khai báo. Phiếu còn **100.000 đồng** khi chờ duyệt. Ban quản lý vào **Thu phí → Duyệt nộp tiền** và bấm **Duyệt**. Lúc này phiếu đã thu **30.000 đồng**, còn **70.000 đồng**. Cư dân gửi yêu cầu nộp 70.000 đồng còn lại và Ban quản lý duyệt lần hai. Phiếu chuyển đã thu đủ, lịch sử giữ hai lần thu và mở được biên lai riêng cho mỗi lần. Đối chiếu lại số đã thu và còn phải thu của cùng kỳ.
4. **Kiểm tra phạm vi sau khi rời hộ.** Sau khi hoàn thành ba mốc, giữ phiên A đang mở và ghi hộ A rời hẳn tại ngày nghiệp vụ thử. Khi tải lại, A mất quyền xem phiếu, yêu cầu gửi xe và phản ánh của hộ cũ. Khi B chuyển vào căn của A, B vẫn tra theo mã hộ `RES-B`.

Phiếu còn dư giữ trạng thái chưa thu hoặc quá hạn. Khi điều chỉnh, tổng tiền phải lớn hơn số đã nhận. Ngày ghi nhận là ngày duyệt theo giờ Việt Nam. Với quỹ tự nguyện, cư dân vào **Góp quỹ**, chọn đợt đang mở và gửi số tiền tự chọn bằng tiền mặt hoặc chuyển khoản mô phỏng. Chỉ ghi một khoản thực góp mỗi hộ mỗi đợt khi duyệt. Cư dân xem kết quả trong **Thông báo** và lịch sử.

### Thử mã QR chuyển khoản mô phỏng

Tại chi tiết phiếu phí bắt buộc hoặc thu hộ, cư dân chọn **Chuyển khoản**, nhập số tiền rồi bấm **Tạo mã QR**. BlueMoon hiển thị tài khoản mô phỏng `BLUE-MOON`. Quét mã bằng máy ảnh để xem mã tham chiếu và số tiền dưới dạng văn bản demo.

Cư dân nhập **Nội dung chuyển khoản** rồi bấm **Gửi**. Ban quản lý vào **Thu phí → Duyệt nộp tiền** để đối chiếu mã tham chiếu và nội dung cư dân đã nhập rồi bấm **Duyệt**. V9 liên kết mỗi mã với tối đa một khai báo. V10 lưu nội dung chuyển khoản. BlueMoon cập nhật số dư khi duyệt.

### Phản ánh dịch vụ, thẻ gửi xe và biên lai

- **Phản ánh.** Cư dân chọn **Kỹ thuật / Dịch vụ** khi báo vòi nước rò ở căn 302. Ban quản lý vào **Cư trú → Phản ánh**, kiểm tra phân loại rồi chọn **Giao việc**. Nhập lịch, chọn kỹ thuật viên đang hoạt động và để trống thiết bị nếu xử lý tại căn. Kỹ thuật viên mở **Công việc của tôi**, bắt đầu và ghi kết quả. Ban quản lý xem kết quả, gửi phản hồi và đánh dấu **Đã xử lý**. Cư dân đọc kết quả trong **Phản ánh** và nhận thông báo về phản hồi hoặc khi yêu cầu được đóng.
- **Thẻ gửi xe.** Sau khi duyệt yêu cầu, vào **Cư trú → Gửi xe**, tìm biển số và chọn **Cấp thẻ**. Mở thẻ `TX-…`, chọn **Khóa thẻ** với lý do «Mất thẻ», rồi **Cấp lại thẻ**. Lịch sử giữ mã cũ, lý do, người và thời điểm xử lý. Cư dân thấy mã hiện tại trong **Gửi xe**. Tính phí vẫn dựa trên khoảng đăng ký gửi xe.
- **Biên lai.** Trong chi tiết phiếu của cư dân hoặc ban quản lý, mở **Lịch sử nộp tiền → Biên lai**. Sau khi thu 30.000 đồng rồi thu nốt 70.000 đồng, hai biên lai thể hiện hai số tiền riêng. Chọn **In / Lưu PDF** để lưu qua hộp thoại in của trình duyệt. Khai báo chờ duyệt hoặc bị từ chối chưa có biên lai. Mã QR và tài khoản ngân hàng dùng dữ liệu mô phỏng.

Flyway tự chạy migration V12 khi khởi động để bổ sung liên kết phản ánh–công việc và lịch sử thẻ. Biên lai đọc từ giao dịch đã nhận tiền, kể cả các giao dịch được xác nhận trước V12.

Xem [kịch bản gửi xe, ranh giới giao dịch và kiểm thử MySQL](docs/resident-parking-request.md) để kiểm tra ngày mong muốn khác ngày duyệt thực tế, cư dân rời hộ, duyệt đồng thời và giữ phiếu đã sinh. Tính năng dùng bảng yêu cầu ở V6; không chỉnh sửa các migration đã áp dụng.

Để chạy hai ca MySQL riêng của cổng cư dân, tạo hai schema thử trống và trỏ `RESIDENT_PORTAL_TEST_DB_URL` và `RESIDENT_UPGRADE_TEST_DB_URL` tới từng schema, cùng các biến `_USER` và `_PASSWORD` tương ứng. Ca nâng cấp tạo phiếu đã thu ở V4 rồi chạy tiếp tới V10, kiểm tra số tiền và lịch sử thu.

```powershell
mvn "-Dtest=ResidentPortalMySqlTest,ResidentMigrationMySqlTest" test
```

## Thiết bị & bảo trì

Ban quản lý (`NGHIEP_VU`) mở **Thiết bị & bảo trì**: danh mục tại `/thiet-bi`, lịch tại `/thiet-bi/lich-bao-tri`, công việc tại `/thiet-bi/cong-viec`. V11 thêm thiết bị, một bảng lịch/công việc dùng chung và nhật ký xử lý; giữ nguyên V1–V10.

Người đăng ký chọn nhóm **Kỹ thuật viên** và cung cấp số định danh. Ban quản lý mở **Duyệt tài khoản**, xác minh, đặt tên đăng nhập và chọn **Duyệt làm kỹ thuật viên**. Gửi tên đăng nhập và mã kích hoạt cho người đăng ký. Sau khi kích hoạt, tài khoản `KY_THUAT_VIEN` vào `/ky-thuat/cong-viec`, chỉ thấy và xử lý việc của mình; tiếp tục dùng **Hồ sơ cá nhân** để sửa thông tin, đổi mật khẩu. Cư dân giữ cổng riêng.

Xem [hướng dẫn demo, quy tắc trạng thái, múi giờ và kiểm thử MySQL](docs/equipment-maintenance.md). Kiểm thử module dùng riêng `EQUIPMENT_TEST_DB_*` và `EQUIPMENT_UPGRADE_TEST_DB_*`; không trỏ các biến kiểm thử vào `bluemoon_dev`.

## Chạy demo Buổi 4

Sau khi đặt các biến kết nối như trên, khởi động với profile `demo` để tự nạp danh mục điện, nước, internet, loại xe và biểu phí gửi xe mẫu sau khi Flyway chạy.

```powershell
mvn spring-boot:run "-Dspring-boot.run.profiles=demo"
```

Dữ liệu được nạp vào database trong `BLUEMOON_DB_URL` và được theo dõi trong `flyway_demo_schema_history`. Lần nạp đầu bổ sung danh mục còn thiếu và giữ các đơn giá đang có. Sau khi đăng nhập, tạo hộ rồi nhập xe tại **Cư trú → Gửi xe** và thông báo tại **Khoản thu → Thiết lập khoản thu**. Nếu chạy từ JAR, dùng `java -jar target/bluemoon-0.1.0-SNAPSHOT.jar --spring.profiles.active=demo`.

Nếu báo thiếu biến, đặt biến trong cùng terminal chạy Maven. Nếu MySQL từ chối kết nối, kiểm tra địa chỉ, cổng, quyền và mật khẩu. Nếu cần đổi schema sau khi V1 đã áp dụng, tạo migration có phiên bản mới để Flyway giữ lịch sử.
