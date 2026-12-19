# BlueMoon

Ứng dụng web quản lý chung cư BlueMoon dùng Java 17, Spring Boot, Thymeleaf và MySQL. Buổi 4 có đăng nhập, đăng xuất, cấp tài khoản nội bộ và bố cục điều hướng chung. Xem [yêu cầu](docs/requirements.md) và [thiết kế dữ liệu](docs/erd.md).

## Chuẩn bị

Cài JDK 17, Maven 3.9+ và MySQL 8.4. Kiểm tra `java -version`, `mvn -version` và bảo đảm Maven đang dùng JDK 17. Nếu dùng Windows, có thể chạy `mysql.exe` từ thư mục `bin` của bộ cài hoặc mở MySQL Workbench. Quy trình dưới đây đã được kiểm chứng với MySQL 8.4.9.

Từ phiên MySQL của quản trị viên, tạo database phát triển trống và tài khoản riêng. Thay mật khẩu mẫu bằng mật khẩu cục bộ của bạn.

```sql
CREATE DATABASE bluemoon_dev CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'bluemoon_dev'@'127.0.0.1' IDENTIFIED BY 'replace-with-your-local-password';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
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

## Nhân khẩu và cư trú

Mở **Cư trú** để tìm nhân khẩu theo họ tên, số định danh hoặc điện thoại; tạo và cập nhật hồ sơ; xem lịch sử hộ, vai trò, biến động và hồ sơ tạm trú/tạm vắng. Số định danh được chuẩn hóa chữ hoa và có ràng buộc duy nhất. Hồ sơ cư trú dùng khoảng ngày `[từ ngày, đến ngày)`, vì vậy ngày kết thúc phải sau ngày bắt đầu. Mở một nhân khẩu từ danh sách để ghi hồ sơ cư trú hoặc biến động có ngày hiệu lực.

Xem [checklist TV02 Buổi 5](docs/tv02-buoi-5-handoff.md) để lặp lại ca tra cứu, ngày biên tạm vắng và bàn giao bằng chứng cho TV03/TV01.

Trong **Cư trú → Căn hộ / Hộ khẩu**, tạo căn và ghi diện tích theo ngày, lập hộ kèm chủ hộ, quản lý thành viên và ghi chuyển đến, chuyển căn hoặc chuyển đi. Chi tiết căn và hộ cho phép tra cứu theo ngày. Xem [demo BM-H01 và dữ liệu đầu kỳ bàn giao TV05](docs/tv03-can-ho-va-ho-khau.md).

## Thu phí

Mở **Thu phí** để tra phiếu theo mã hộ, kỳ tháng, loại khoản thu và tình trạng (chưa thu, quá hạn, đã thu, đã hủy, còn phải thu), mở phiếu để xác nhận thu đủ, và xem lịch sử điều chỉnh. Tài khoản `CAP_TAI_KHOAN` có thêm sửa, hủy phiếu chưa thu và ghi sai lệch sau thu. Tab **Đóng góp tự nguyện** ghi khoản thực góp theo đợt; tab **Thống kê đóng góp** lọc theo quỹ, đợt, khoảng ngày và hộ; tab **Đối soát** so tổng kỳ với danh sách phiếu. Chạy thử với phiếu thật do TV05 sinh theo dữ liệu chung ở issue #2. Quy tắc trạng thái, quyền và kịch bản trình bày xem [docs/tv06-thu-phi.md](docs/tv06-thu-phi.md).

## Cấp tài khoản và kiểm thử

Luồng **Khoản thu → Sinh phiếu tháng** có [hướng dẫn TV05, dữ liệu thử và phiếu mẫu bàn giao TV06](docs/tv05-sinh-phieu.md). Flyway áp dụng thêm V3 để lưu đăng ký gửi xe, lịch sử giá và nguồn thu hộ.

1. Người đăng ký chọn **Yêu cầu cấp tài khoản** trên màn hình đăng nhập và gửi thông tin liên hệ.
2. Người có quyền mở **Cấp tài khoản** để duyệt hoặc từ chối. Khi duyệt, gửi mã kích hoạt hiển thị một lần cho người đăng ký qua kênh nội bộ. Mã có hiệu lực 24 giờ.
3. Người đăng ký dùng **Kích hoạt tài khoản** để đặt mật khẩu. Sau khi kích hoạt mới có thể đăng nhập với quyền nghiệp vụ.

Chạy `mvn verify` để kiểm tra route nội bộ, đăng nhập, đăng xuất và CSRF bằng MockMvc. Để thử với MySQL, chạy ứng dụng và kiểm tra đăng nhập đúng, sai mật khẩu, tài khoản `KHOA`, truy cập route nội bộ khi chưa đăng nhập và sau khi đăng xuất.

Sau `mvn verify`, cũng có thể khởi động bằng `java -jar target/bluemoon-0.1.0-SNAPSHOT.jar` với cùng các biến môi trường.

## Chạy demo Buổi 4

Sau khi đặt các biến kết nối như trên, khởi động với profile `demo` để tự nạp danh mục điện, nước, internet, loại xe và biểu phí gửi xe mẫu sau khi Flyway chạy.

```powershell
mvn spring-boot:run "-Dspring-boot.run.profiles=demo"
```

Dữ liệu được nạp vào database trong `BLUEMOON_DB_URL` và được theo dõi trong `flyway_demo_schema_history`. Lần nạp đầu bổ sung danh mục còn thiếu và giữ các đơn giá đang có. Sau khi đăng nhập, tạo hộ rồi nhập xe tại **Cư trú → Gửi xe** và thông báo tại **Khoản thu → Thiết lập khoản thu**. Nếu chạy từ JAR, dùng `java -jar target/bluemoon-0.1.0-SNAPSHOT.jar --spring.profiles.active=demo`.

Nếu báo thiếu biến, đặt biến trong cùng terminal chạy Maven. Nếu MySQL từ chối kết nối, kiểm tra địa chỉ, cổng, quyền và mật khẩu. Nếu cần đổi schema sau khi V1 đã áp dụng, tạo migration có phiên bản mới để Flyway giữ lịch sử.
