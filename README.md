# BlueMoon · Quản lý chung cư

**Nhóm 15 · IT3180 – Nhập môn Công nghệ phần mềm · Đại học Bách khoa Hà Nội (HUST)**

BlueMoon giúp Ban quản lý theo dõi cư trú, lập phiếu phí, đối soát tiền đã nhận và phân công bảo trì. Cư dân có thể xem phiếu của hộ mình, gửi yêu cầu nộp tiền, đăng ký gửi xe và theo dõi phản ánh. Kỹ thuật viên cập nhật tiến độ ngay trên công việc được giao.

[Chạy lần đầu](#lan-dau) · [Chạy lại](#chay-lai) · [Cấp tài khoản](#tai-khoan) · [Demo căn 302](#demo) · [Kiểm thử](#kiem-thu) · [Gỡ lỗi](#go-loi) · [Mã nguồn](#ma-nguon)

![Thống kê tháng 12/2026 của Ban quản lý với một hộ, đã thu 525.000 đồng, đạt 41% và còn 750.000 đồng](docs/evidence/thong-ke-bluemoon.png)

*Ảnh chụp từ [kịch bản căn 302](#demo). Bốn chỉ số hiện nằm tại **Tổng quan**. Chọn **Tổng đã thu** hoặc **Còn phải thu** để mở danh sách phiếu tương ứng trong cùng kỳ.*

> [!NOTE]
> BlueMoon mô phỏng chuyển khoản bằng QR. Mã chỉ chứa thông tin minh họa. Hãy dùng dữ liệu giả khi trình diễn và không chuyển tiền thật.

<a id="lan-dau"></a>
## 1. Chạy lần đầu

Dự án dùng **Java 17**, **Spring Boot 3.5.16**, **Thymeleaf**, **Spring Security**, **JDBC**, **MySQL** và **Flyway**. Maven đóng gói cả giao diện và máy chủ trong một ứng dụng. Bạn chỉ cần chạy một tiến trình Java bên cạnh MySQL.

### Bước 1 · Chuẩn bị môi trường

Cài Git, JDK 17, Maven 3.9.x và MySQL Server 8.0 hoặc 8.4. Có thể dùng MySQL Workbench để chạy các khối SQL. Kiểm tra dòng `Java version` của Maven cũng là 17.

```shell
java -version
mvn -version
git clone https://github.com/kptrong/Group-15-IT3180.git
cd Group-15-IT3180
```

Nếu đã có mã nguồn, chỉ cần mở terminal tại thư mục chứa [pom.xml](pom.xml). Lần chạy đầu cần kết nối đến Maven Central để tải thư viện.

### Bước 2 · Tạo cơ sở dữ liệu

**Nếu đã có `bluemoon_dev` và tài khoản MySQL sử dụng được**, chuyển sang bước 3. Với máy mới, mở phiên quản trị MySQL, thay mật khẩu mẫu bên dưới bằng mật khẩu riêng rồi chạy một lần.

```sql
CREATE DATABASE bluemoon_dev CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'bluemoon_dev'@'127.0.0.1' IDENTIFIED BY 'THAY_BANG_MAT_KHAU_MYSQL_CUA_BAN';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES, CREATE VIEW, SHOW VIEW
    ON bluemoon_dev.* TO 'bluemoon_dev'@'127.0.0.1';
```

Ứng dụng cần database có sẵn. Khi khởi động, Flyway tự tạo bảng và nâng cấp schema theo [các migration](src/main/resources/db/migration). Không cần nhập thủ công các tệp SQL trong `docs/demo`.

<a id="ket-noi"></a>
### Bước 3 · Kết nối MySQL và khởi động

Mở **PowerShell** ở thư mục dự án và chạy các lệnh dưới đây trong **cùng cửa sổ**. [`.env.example`](.env.example) liệt kê các biến để tham khảo. Ứng dụng đọc biến môi trường của tiến trình, không tự nạp tệp `.env`.

```powershell
$env:BLUEMOON_DB_URL = 'jdbc:mysql://127.0.0.1:3306/bluemoon_dev'
$env:BLUEMOON_DB_USER = 'bluemoon_dev'
$env:BLUEMOON_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Mat khau MySQL' -AsSecureString)).Password
```

**Chỉ khi bảng tài khoản trống**, đặt thêm hai biến để tạo quản trị viên đầu tiên. Mật khẩu BlueMoon phải có ít nhất **12 ký tự** và tối đa **72 byte UTF-8**.

```powershell
$env:BLUEMOON_ADMIN_USER = 'bluemoon_admin'
$env:BLUEMOON_ADMIN_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Mat khau admin BlueMoon moi' -AsSecureString)).Password
```

Khởi động với cấu hình `demo` để có sẵn loại xe, giá gửi xe, dịch vụ thu hộ và nhà cung cấp mẫu.

```powershell
mvn spring-boot:run "-Dspring-boot.run.profiles=demo"
```

<details>
<summary>Linux, macOS hoặc Git Bash</summary>

```bash
export BLUEMOON_DB_URL='jdbc:mysql://127.0.0.1:3306/bluemoon_dev'
export BLUEMOON_DB_USER='bluemoon_dev'
read -rsp 'Mat khau MySQL: ' BLUEMOON_DB_PASSWORD
echo
export BLUEMOON_DB_PASSWORD

# Bỏ qua khối này nếu đã có tài khoản BlueMoon.
export BLUEMOON_ADMIN_USER='bluemoon_admin'
read -rsp 'Mat khau admin BlueMoon moi: ' BLUEMOON_ADMIN_PASSWORD
echo
export BLUEMOON_ADMIN_PASSWORD

mvn spring-boot:run -Dspring-boot.run.profiles=demo
```

</details>

### Bước 4 · Đăng nhập

Chờ terminal hiện `Started BlueMoonApplication` và quá trình nạp dữ liệu mẫu hoàn tất. Giữ terminal đang chạy, mở **[http://127.0.0.1:8080/dang-nhap](http://127.0.0.1:8080/dang-nhap)** và đăng nhập bằng tài khoản đã tạo ở bước 3.

| Thông tin | Dùng ở đâu? |
| --- | --- |
| `bluemoon_dev` và mật khẩu MySQL | Ứng dụng dùng để kết nối database. Tên database và tên người dùng MySQL trong ví dụ được đặt giống nhau. |
| `bluemoon_admin` và mật khẩu BlueMoon | Bạn dùng để đăng nhập trang web. Đây là tên do bạn đặt ở bước 3. |
| Mã kích hoạt | Người được duyệt dùng một lần để đặt mật khẩu. Quản trị viên khởi tạo từ môi trường không cần mã này. |

**Quản trị viên có menu riêng.** Để mở Cư trú và Khoản thu, hãy [cấp tài khoản Ban quản lý](#tai-khoan).

<a id="chay-lai"></a>
## 2. Chạy lại khi đã có dữ liệu

Nếu vẫn ở terminal đã thiết lập kết nối, chạy lệnh dưới đây. Nếu vừa mở terminal mới, đặt lại [ba biến `BLUEMOON_DB_*` ở bước 3](#ket-noi) trước khi chạy.

```shell
mvn spring-boot:run
```

- **Dừng ứng dụng** bằng `Ctrl+C`. Dữ liệu vẫn nằm trong MySQL.
- **Đổi cổng** bằng `$env:BLUEMOON_PORT = '8081'` trong PowerShell trước khi chạy, sau đó truy cập `http://127.0.0.1:8081`.
- **Chạy bản đóng gói** bằng `mvn verify`, sau đó `java -jar target/bluemoon-0.1.0-SNAPSHOT.jar`. Thêm `--spring.profiles.active=demo` sau tên JAR nếu cần nạp danh mục mẫu.
- **Giữ tài khoản đã cấp.** Khi bảng `tai_khoan` đã có dữ liệu, các biến khởi tạo không đặt lại mật khẩu. Có thể bỏ cả hai biến bằng `Remove-Item Env:BLUEMOON_ADMIN_USER, Env:BLUEMOON_ADMIN_PASSWORD -ErrorAction SilentlyContinue`.

<details>
<summary>Dữ liệu nào được tạo tự động?</summary>

| Chế độ | Dữ liệu | Bảng theo dõi |
| --- | --- | --- |
| Mọi lần khởi động | Các migration chưa áp dụng. V2 có ba nhân khẩu hư cấu, gồm Nguyễn Minh An với định danh `990000000001`. | `flyway_schema_history` |
| Khi bật `demo` | [Điện, nước, internet và nhà cung cấp mẫu](docs/demo/tv04_buoi4_danh_muc.sql), [loại xe và biểu phí gửi xe](docs/demo/tv07_buoi4_bieu_phi.sql). | `flyway_demo_schema_history` |

Hai tệp demo chạy trên database trong `BLUEMOON_DB_URL`. Dữ liệu vẫn còn khi chuyển về chế độ thường. Bạn tự tạo căn hộ, hộ khẩu, đơn giá quản lý và dịch vụ, tài khoản người dùng và phiếu thu.

</details>

<a id="tai-khoan"></a>
## 3. Vai trò và cấp tài khoản

| Vai trò | Mã trong MySQL | Chức năng chính |
| --- | --- | --- |
| **Quản trị viên** | `CAP_TAI_KHOAN` | Duyệt Ban quản lý, khóa hoặc mở khóa tài khoản khác, cấu hình lịch sinh phiếu. Xem báo cáo, đối soát, phiếu, biên lai và lịch sử sinh phiếu ở chế độ chỉ đọc. |
| **Ban quản lý** | `NGHIEP_VU` | Duyệt cư dân và kỹ thuật viên. Quản lý cư trú, gửi xe, phản ánh, thiết bị và bảo trì. Kiêm kế toán, thiết lập khoản thu, sinh và điều chỉnh phiếu, duyệt nộp tiền, xem báo cáo. |
| **Kỹ thuật viên** | `KY_THUAT_VIEN` | Xem công việc được giao và thiết bị liên quan, xác nhận đang làm việc và ghi kết quả hoàn thành. |
| **Cư dân** | `RESIDENT` | Xem thông tin hộ, phiếu và biên lai, gửi yêu cầu nộp tiền hoặc góp quỹ, đăng ký gửi xe, gửi phản ánh và nhận thông báo. |

Mọi vai trò đều có **Hồ sơ cá nhân** để sửa thông tin liên hệ và đổi mật khẩu. Chỉ Ban quản lý được duyệt nộp tiền.

### Cấp tài khoản Ban quản lý

1. Mở cửa sổ riêng tư, vào [Yêu cầu cấp tài khoản](http://127.0.0.1:8080/dang-ky), chọn **Ban quản lý**, nhập họ tên và email hoặc điện thoại.
2. Trong phiên quản trị, mở **Quản lý tài khoản**, đặt tên đăng nhập, ví dụ `bql01`, rồi chọn **Duyệt vào Ban quản lý**.
3. Chuyển tên đăng nhập và mã kích hoạt cho người đăng ký qua kênh riêng. Mã chỉ hiển thị một lần, có hiệu lực **24 giờ**.
4. Người đăng ký mở [Kích hoạt tài khoản](http://127.0.0.1:8080/kich-hoat), nhập tên đăng nhập, mã và mật khẩu mới. Đăng nhập lại bằng `bql01` để tạo căn hộ và thiết lập khoản thu.

### Cấp tài khoản cư dân và kỹ thuật viên

Cả hai nhóm cần khai **số định danh** gồm 6–20 ký tự chữ cái không dấu, chữ số hoặc dấu gạch nối. Ban quản lý vào **Duyệt tài khoản** để xử lý, đặt tên đăng nhập và gửi mã kích hoạt như trên.

- **Cư dân** cần có hồ sơ nhân khẩu và là chủ hộ tại ngày duyệt. Chọn **Đối chiếu chủ hộ**, kiểm tra định danh, họ tên và mã hộ. Mỗi nhân khẩu được liên kết với tối đa một tài khoản cư dân.
- **Kỹ thuật viên** được Ban quản lý xác minh định danh trước khi duyệt. Người đăng ký có thể là người ngoài chung cư.

<a id="demo"></a>
## 4. Demo căn 302 từ lập hộ đến đối soát

Dùng database mới để số liệu khớp ảnh đầu trang. Nếu đã có dữ liệu riêng, hãy chọn mã hộ và mã căn chưa sử dụng. **Tổng quan** hiển thị bốn thẻ chỉ số, mặc định theo tháng hiện tại. Bên dưới, ban quản lý có khối **Việc cần xử lý** với số lượng và liên kết tới năm danh sách: duyệt gửi xe, duyệt tài khoản, duyệt nộp tiền (gồm góp quỹ), phản hồi kỹ thuật viên chưa đọc và phản ánh chưa xử lý xong. Số lượng dùng chung với mục **Thông báo**, tính các yêu cầu hiện tại trên toàn hệ thống và không phụ thuộc kỳ phí. Mục có số lượng bằng 0 được ẩn; khi không có yêu cầu, hiển thị thông báo trống. Trang **Thống kê** có bộ chọn kỳ và bảng chi tiết; chọn **Xem các chỉ số tại Tổng quan** để xem bốn thẻ cho kỳ đó.

### Lập hộ và sinh hai phiếu

Đăng nhập bằng tài khoản **Ban quản lý**. Ví dụ dùng kỳ **12/2026**. Nếu chạy trước tháng này, chọn một tháng đã bắt đầu và đổi đồng bộ các ngày hiệu lực.

| Bước | Màn hình | Dữ liệu nhập hoặc kết quả cần thấy |
| --- | --- | --- |
| 1 | Cư trú → Nhân khẩu | Tìm `990000000001` để kiểm tra hồ sơ Nguyễn Minh An đã có từ V2. |
| 2 | Cư trú → Căn hộ | Tạo căn `302`, tầng `3`, diện tích `75` m² từ `01/12/2026`. |
| 3 | Cư trú → Hộ khẩu | Tạo hộ `BM-H01`, chọn căn `302`, chọn Nguyễn Minh An làm chủ hộ từ `01/12/2026`. |
| 4 | Khoản thu → Thiết lập khoản thu | Lưu lần lượt đơn giá quản lý `QL` là `7000` và dịch vụ `DV` là `10000` đồng/m². Cả hai có hiệu lực từ `01/12/2026`. |
| 5 | Khoản thu → Theo tháng | Chọn tháng 12/2026, nhập `QL`, bấm **Xem trước** rồi **Sinh phiếu ngay**. Lặp lại với `DV`. |
| 6 | Thu phí → Theo hộ | Chọn kỳ 12/2026, bấm `BM-H01`. Hai phiếu lần lượt là **525.000 đồng** và **750.000 đồng**. |

**Thử sinh lại** cùng kỳ và mã `QL`. Kết quả phải là **Đã có 1**. Hệ thống giữ ID, số tiền và căn cứ tính của phiếu cũ. Nếu thiếu dữ liệu, sửa đúng mốc hiệu lực rồi sinh lại để bổ sung các phiếu còn thiếu.

### Nộp tiền, duyệt và xem biên lai

1. Đăng ký tài khoản **Cư dân** với số định danh `990000000001`. Ban quản lý đối chiếu hộ `BM-H01`, cấp tên `cd302` và chuyển mã kích hoạt.
2. Sau khi kích hoạt, cư dân vào **Phiếu phí của tôi**, mở phiếu quản lý và gửi yêu cầu nộp **30.000 đồng** bằng tiền mặt.
3. Ban quản lý vào **Thông báo → Duyệt nộp tiền**, kiểm tra yêu cầu rồi bấm **Duyệt**. Phiếu quản lý còn **495.000 đồng**.
4. Cư dân gửi tiếp **495.000 đồng**. Sau khi Ban quản lý duyệt, phiếu quản lý đã thu đủ. Mở **Biên lai** để xem từng lần thu và chọn **In / Lưu PDF**.
5. Ban quản lý vào **Thống kê**, chọn kỳ **12/2026**, bấm **Xem thống kê** rồi **Xem các chỉ số tại Tổng quan**. Đối chiếu với bảng dưới đây.

| Mốc | Tổng đã thu | Tỷ lệ thu | Còn phải thu |
| --- | ---: | ---: | ---: |
| Đã lập hai phiếu, chưa duyệt tiền | 0 đồng | 0% | 1.275.000 đồng |
| Đã duyệt lần đầu | 30.000 đồng | 2% | 1.245.000 đồng |
| Đã duyệt đủ phí quản lý | **525.000 đồng** | **41%** | **750.000 đồng** |

**Tỷ lệ thu** bằng số tiền đã nhận chia tổng phải thu của kỳ, làm tròn theo phần trăm. Tổng gồm phí bắt buộc, gửi xe và thu hộ, loại trừ phiếu hủy và góp quỹ. Thẻ **Hộ gia đình** đếm hộ và nhân khẩu đang cư trú vào ngày đầu tháng. Trong ví dụ này có **1 hộ và 1 nhân khẩu**.

<details>
<summary>Thử chuyển khoản, góp quỹ và điều chỉnh phiếu</summary>

- **Chuyển khoản trên phiếu phí.** Trên phiếu còn dư, chọn **Chuyển khoản**, nhập số tiền và bấm **Tạo mã QR**. Xem thông tin mô phỏng, nhập ghi chú nếu cần rồi bấm **Gửi yêu cầu xác nhận**; không phải nhập lại nội dung chuyển khoản. Hệ thống gắn mã tham chiếu với tài khoản, phiếu và số tiền để Ban quản lý đối chiếu ở **Thông báo → Duyệt nộp tiền**. Yêu cầu ở trạng thái chờ duyệt; chỉ thao tác duyệt mới làm giảm số dư. Gửi lại cùng mã hoặc duyệt lại không ghi nhận thêm tiền. Nội dung chuyển khoản của giao dịch cũ vẫn được giữ trong lịch sử và màn duyệt; giao dịch mới từ phiếu phí không ghi nội dung thủ công. Phần góp quỹ giữ luồng riêng hiện có.
- **Yêu cầu chờ duyệt.** Mỗi phiếu có tối đa một yêu cầu đang chờ. Cư dân có thể hủy yêu cầu của mình hoặc nộp cho phiếu khác. Khi bị từ chối, xem lý do trong lịch sử. Duyệt lại cùng yêu cầu không ghi thêm tiền.
- **Góp quỹ.** Ban quản lý vào **Đóng góp tự nguyện → Quỹ & đợt đóng góp** (`/dong-gop/thiet-lap`), bấm **Mở đợt đóng góp**. Chọn quỹ đã có hoặc **Tạo quỹ mới** để nhập mã `KHUYEN_HOC` và tên Khuyến học; mở đợt `KH-01` (Hỗ trợ học sinh) với khoảng ngày chứa ngày thử và mức gợi ý 50.000 đồng. Bấm **Lưu và mở đợt** để lưu quỹ mới cùng đợt trong một transaction. Phần quỹ/đợt đã tách khỏi **Khoản thu → Thiết lập khoản thu**. Cư dân vào **Góp quỹ** và gửi 50.000 đồng. Duyệt tại **Thông báo → Duyệt nộp tiền**, sau đó vào tab **Theo dõi đóng góp** (`/dong-gop`) để xem tổng thực nhận, số lượt, số hộ và chi tiết. Lọc theo quỹ, một hoặc nhiều đợt, ngày thu và mã hộ; chọn đợt để xem thời gian, mức gợi ý, trạng thái. Phần **Hộ chưa tham gia** có thể mở rộng và không phải công nợ. Mỗi hộ góp tối đa một lần mỗi đợt. Hai đường dẫn cũ `/thu-phi/dong-gop` và `/thu-phi/dong-gop/thong-ke` vẫn mở trang theo dõi và giữ bộ lọc. Quản trị viên chỉ xem báo cáo, không được mở đợt; kỹ thuật viên và cư dân không truy cập dữ liệu tổng hợp toàn chung cư.

</details>

<details>
<summary>Thử gửi xe, thẻ xe và thu hộ điện, nước, internet</summary>

Khởi động với `demo` ít nhất một lần trên database đang dùng. Thực hiện sau khi đối chiếu bảng trên vì các phiếu mới sẽ thay đổi tổng tháng.

- **Gửi xe.** Cư dân gửi yêu cầu, Ban quản lý vào **Thông báo → Duyệt gửi xe** để duyệt ngày bắt đầu thực tế. Có thể đăng ký trực tiếp ở mục **Gửi xe** trên thanh menu bên trái. Tại đây cũng có thể cấp, khóa, cấp lại thẻ và ngừng gửi. Mục **Cư trú** chỉ gồm **Nhân khẩu**, **Căn hộ**, **Hộ khẩu**.
- **Tính tiền.** Sinh mã `XE` kỳ 12/2026 cho hộ có hai xe máy và một ô tô đang gửi. Với giá mẫu, một phiếu có giá trị **2 × 70.000 + 1.200.000 = 1.340.000 đồng**. Xe có hiệu lực ít nhất một ngày trong tháng được tính đủ tháng theo đơn giá ngày 01. Xe có ngày cuối còn gửi là 30/11 được loại khỏi tháng 12.
- **Thu hộ.** Tại **Khoản thu → Thiết lập khoản thu**, nhập các thông báo dưới đây cho hộ `BM-H01`, kỳ 12/2026. Mỗi số tiền lấy từ thông báo của nhà cung cấp theo hộ và kỳ.

| Nhà cung cấp mẫu | Dịch vụ | Mã thông báo ví dụ | Số tiền |
| --- | --- | --- | ---: |
| `B4-NCC-DIEN` | `DIEN` | `D-302-1226` | 450.000 đồng |
| `B4-NCC-NUOC` | `NUOC` | `N-302-1226` | 120.000 đồng |
| `B4-NCC-NET` | `NET` | `I-302-1226` | 200.000 đồng |

Để thử sinh bù, nhập mã hộ chưa khớp cho dòng điện. Sinh phiếu tháng với ô mã phí để trống. Nước và internet được lập trước. Đối chiếu dòng điện với đúng hộ rồi sinh lại. Chỉ phát sinh thêm phiếu điện. Sau khi duyệt đủ tiền điện, mở mục **Đối soát** trên thanh bên trái để xem thu hộ đã nhận **450.000 đồng** và thu hộ còn lại **320.000 đồng**. Trang **Thống kê** chỉ giữ báo cáo chi tiết, không lặp lại liên kết Đóng góp tự nguyện trong vùng nội dung.

</details>

<details>
<summary>Thử phản ánh, bảo trì và thông báo</summary>

1. Cấp và kích hoạt một tài khoản kỹ thuật viên, ví dụ `kt01`.
2. Cư dân tạo phản ánh về vòi nước rò ở căn 302. Ban quản lý mở **Thông báo → Phản ánh**, phân loại và chọn **Giao việc**.
3. Nhập lịch và chọn kỹ thuật viên. Với bảo trì định kỳ, Ban quản lý có thể lập công việc cho thiết bị tại **Thiết bị & bảo trì**.
4. Kỹ thuật viên mở **Công việc của tôi**, bấm **Xác nhận đang làm việc**, nhập kết quả rồi **Xác nhận hoàn thành**.
5. Ban quản lý vào **Thông báo → Phản hồi kỹ thuật viên** để xem xác nhận bắt đầu và kết quả hoàn thành, mở chi tiết công việc để kiểm tra nhật ký, rồi phản hồi cho cư dân và đóng phản ánh. Cư dân xem kết quả trong **Phản ánh** và **Thông báo**.

Mục **Thông báo** (`/thong-bao`) mở thẳng **Duyệt gửi xe**; hàng nút phía trên cho chuyển giữa năm nhóm. Mỗi nhóm có số lượng, cạnh mục **Thông báo** trên menu là tổng của năm nhóm:

- **Duyệt gửi xe:** yêu cầu đang chờ duyệt.
- **Duyệt tài khoản:** đơn cư dân và kỹ thuật viên đang chờ; không tính đơn Ban quản lý do quản trị viên duyệt.
- **Duyệt nộp tiền:** tổng yêu cầu nộp phí và góp quỹ đang chờ, không tính bản nháp/đã hủy/đã xử lý. Đếm toàn bộ dù danh sách phiếu phí chỉ tải 100 yêu cầu mỗi lần.
- **Phản hồi kỹ thuật viên:** các xác nhận bắt đầu và kết quả hoàn thành chưa được tài khoản quản lý hiện tại đánh dấu đã đọc. Mỗi sự kiện tính một thông báo. Bấm **Đánh dấu đã đọc** để giảm số; vẫn xem được nội dung và lịch sử, không ảnh hưởng quản lý khác. Phản hồi cũ cũng được tính chưa đọc nếu chưa có dấu đọc.
- **Phản ánh:** mục mới và đang xử lý; kết thúc xử lý mới giảm số.

Số lượng cập nhật khi tải trang hoặc sau khi xử lý rồi chuyển về danh sách, chưa tự đẩy theo thời gian thực. Flyway tự chạy migration **V16** để lưu dấu đọc phản hồi kỹ thuật viên. Quản trị viên vẫn duyệt Ban quản lý tại **Quản lý tài khoản**.

</details>

<a id="kiem-thu"></a>
## 5. Kiểm thử

```shell
mvn verify
```

Maven biên dịch, chạy các bài kiểm thử đủ điều kiện và đóng gói JAR. Đọc cả dòng `Tests run` và cột `Skipped` ở cuối log. Khi chưa cấu hình các biến MySQL riêng, những bài kiểm thử tích hợp tương ứng sẽ được bỏ qua.

> [!IMPORTANT]
> Dùng schema thử **trống, riêng cho từng bộ kiểm thử**. Một số bài tạo dữ liệu cố định hoặc nâng cấp từ phiên bản cũ. Không trỏ biến kiểm thử vào `bluemoon_dev` hay database có dữ liệu cần giữ.

<details>
<summary>Ví dụ chạy kiểm thử gửi xe và đối soát trên MySQL</summary>

Trong phiên MySQL quản trị, tạo schema thử và cấp quyền cho tài khoản phát triển đã tạo ở bước 2.

```sql
CREATE DATABASE bluemoon_test_tv07 CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES, CREATE VIEW, SHOW VIEW
    ON bluemoon_test_tv07.* TO 'bluemoon_dev'@'127.0.0.1';
```

Trong PowerShell đã đặt ba biến kết nối ở bước 3, chạy các lệnh sau.

```powershell
$env:TV07_TEST_DB_URL = 'jdbc:mysql://127.0.0.1:3306/bluemoon_test_tv07'
$env:TV07_TEST_DB_USER = $env:BLUEMOON_DB_USER
$env:TV07_TEST_DB_PASSWORD = $env:BLUEMOON_DB_PASSWORD
mvn "-Dtest=ParkingDatabaseTest" test
```

Kết quả mong đợi là `Tests run: 1, Failures: 0, Errors: 0, Skipped: 0`. Dùng schema trống khác nếu chạy lại. Sau khi thử, đóng terminal hoặc bỏ ba biến `TV07_TEST_DB_*` để lần `mvn verify` sau không chạy lại trên dữ liệu cũ.

</details>

<details>
<summary>Các nhóm biến khi chạy toàn bộ kiểm thử MySQL</summary>

Mỗi tiền tố trong bảng cần đủ ba hậu tố `_DB_URL`, `_DB_USER`, `_DB_PASSWORD`. Mỗi URL trỏ tới một schema riêng. Sau khi cấu hình, chạy `mvn verify` và kiểm tra `Skipped: 0`.

| Phân hệ | Tiền tố |
| --- | --- |
| Nhân khẩu | `TV02_TEST` (cần thêm quyền `CREATE TEMPORARY TABLES` trên schema thử) |
| Căn hộ, hộ khẩu và cư trú | `TV03_TEST`, `TV03_DAY2_TEST`, `TV03_DAY4_TEST`, `TV03_DAY5_TEST` |
| Thông báo nhà cung cấp | `TV04_TEST` |
| Sinh phiếu | `TV05_TEST`, `TV05_INTEGRATION` |
| Gửi xe và đối soát | `TV07_TEST`, `PARKING_REQUEST_TEST` |
| Cổng cư dân và nâng cấp dữ liệu | `RESIDENT_PORTAL_TEST`, `RESIDENT_UPGRADE_TEST` |
| Thiết bị và bảo trì | `EQUIPMENT_TEST`, `EQUIPMENT_UPGRADE_TEST` |

</details>

<a id="go-loi"></a>
## 6. Gỡ lỗi nhanh

Khi Maven kết thúc bằng `BUILD FAILURE` hoặc `exit code: 1`, cuộn lên tìm dòng `Caused by` nêu nguyên nhân cụ thể. Khi chia sẻ log, che mật khẩu, mã kích hoạt và dữ liệu cá nhân.

| Dấu hiệu | Cách xử lý |
| --- | --- |
| `mvn` hoặc `java` không được nhận diện | Kiểm tra `JAVA_HOME`, thêm thư mục `bin` của JDK và Maven vào `PATH`, mở terminal mới rồi chạy `mvn -version`. |
| `No such host is known (repo.maven.apache.org)` | Kiểm tra mạng, DNS hoặc proxy. Khi kết nối lại, chạy `mvn -U verify` để Maven thử tải lại thư viện. |
| `Missing environment variable` | Đặt lại ba biến MySQL trong đúng terminal chạy ứng dụng. Nếu chạy bằng IDE, cấu hình trong phiên chạy của IDE. |
| `Access denied for user` hoặc MySQL `1045` | Thử `mysql -h 127.0.0.1 -P 3306 -u bluemoon_dev -p bluemoon_dev`. Kiểm tra đúng người dùng, host và mật khẩu MySQL, sau đó đặt lại `BLUEMOON_DB_PASSWORD`. |
| `Unknown database` hoặc `Communications link failure` | Kiểm tra MySQL Server đang chạy, cổng 3306, tên database và URL bắt đầu bằng `jdbc:mysql://`. |
| Lỗi mật khẩu khi khởi động | Nếu tạo admin, đặt đủ tên và mật khẩu hợp lệ. Nếu đã có tài khoản, bỏ cả hai biến khởi tạo. Mật khẩu MySQL và mật khẩu đăng nhập BlueMoon có quy tắc riêng. |
| `FlywayValidateException` hoặc migration V8 thất bại | Kiểm tra lịch sử và lỗi SQL gốc như hướng dẫn dưới đây. V8 cần quyền tạo view. |
| Không chọn được loại xe hoặc thiếu dịch vụ thu hộ | Kiểm tra đúng database và chạy với `demo`. Giá xe mẫu có hiệu lực từ 01/11/2026, dịch vụ thu hộ từ 01/12/2026. |
| Không tìm thấy chủ hộ khi duyệt | Kiểm tra định danh, vai trò chủ hộ, khoảng thành viên tại ngày duyệt và tài khoản đã cấp. |
| Phiếu thiếu diện tích hoặc đơn giá | Tra lịch sử ở **ngày 01 của kỳ**. Mốc kết thúc cư trú là ngày đầu tiên hết hiệu lực. Bổ sung mốc thiếu rồi sinh lại. |

<details>
<summary>Kiểm tra quyền và lịch sử Flyway bằng câu lệnh chỉ đọc</summary>

Đăng nhập bằng chính tài khoản MySQL mà ứng dụng đang dùng. Đổi tên database trong truy vấn nếu đã chọn tên khác.

```sql
SELECT CURRENT_USER();
SHOW GRANTS;
SELECT installed_rank, version, script, success
FROM bluemoon_dev.flyway_schema_history
ORDER BY installed_rank DESC;

SHOW FULL TABLES FROM bluemoon_dev
WHERE Tables_in_bluemoon_dev IN ('giao_dich_nop_tien', 'tong_thanh_toan_phieu');
```

V8 tạo bảng `giao_dich_nop_tien` và view `tong_thanh_toan_phieu`. Nếu thiếu quyền, quản trị viên MySQL cấp `CREATE VIEW` và `SHOW VIEW` cho đúng tài khoản và host. Khi migration đã chạy dở, sao lưu dữ liệu và đối chiếu các đối tượng hiện có với tệp SQL trước khi xử lý lịch sử Flyway. Tránh xóa bảng hoặc dòng lịch sử chỉ để bỏ qua lỗi.

</details>

<a id="ma-nguon"></a>
## 7. Mã nguồn và tài liệu

BlueMoon dựng HTML phía máy chủ bằng Thymeleaf. Ví dụ, khi người dùng chọn kỳ ở trang **Thống kê**, trình duyệt gửi `GET /thong-ke?ky=2026-12`. [WorkspaceController](src/main/java/vn/edu/hust/it3180/bluemoon/web/WorkspaceController.java) lấy dữ liệu từ [PaymentSlips](src/main/java/vn/edu/hust/it3180/bluemoon/payment/PaymentSlips.java), đưa kết quả vào model và trả về [workspace.html](src/main/resources/templates/workspace.html).

| Vị trí | Nội dung |
| --- | --- |
| [Mã Java](src/main/java/vn/edu/hust/it3180/bluemoon) | `web` nhận yêu cầu HTTP và kiểm soát truy cập. `account` quản lý tài khoản. `resident`, `household`, `billing`, `payment` và `maintenance` xử lý nghiệp vụ. `db` cấu hình MySQL và Flyway. |
| [Giao diện](src/main/resources/templates) · [CSS và JavaScript](src/main/resources/static) | Trang Thymeleaf, thành phần dùng chung, bố cục và tương tác trên trình duyệt. |
| [Cấu hình](src/main/resources/application.properties) · [Biến môi trường](.env.example) | Cổng HTTP, phiên đăng nhập, kết nối MySQL và lịch sinh phiếu. |
| [Migration](src/main/resources/db/migration) | Khi thay đổi schema, thêm phiên bản Flyway mới và giữ nguyên các tệp đã áp dụng. |
| [Kiểm thử](src/test/java/vn/edu/hust/it3180/bluemoon) | JUnit, MockMvc và kiểm thử tích hợp MySQL. |

Giao diện sau đăng nhập dùng chung [workspace.css](src/main/resources/static/css/workspace.css), [ui-fragments.html](src/main/resources/templates/ui-fragments.html) và [workspace.js](src/main/resources/static/js/workspace.js). Menu chia nhóm, biểu tượng và trạng thái đang chọn thống nhất cho quản trị viên, ban quản lý, kỹ thuật viên và cư dân; mỗi vai trò giữ đúng các đường dẫn được phép. Thanh trên lấy tên và vai trò thực của tài khoản; chuông thông báo dẫn đến danh sách tương ứng. Ô **Tìm chức năng** tìm trong menu hiện tại, hỗ trợ gõ không dấu; không phải tra cứu dữ liệu cư dân hoặc tìm kiếm toàn database.

Các danh sách **Nhân khẩu**, **Căn hộ**, **Hộ khẩu** và **Gửi xe** hiển thị trên toàn chiều ngang, có nút thêm mới ở đầu trang, bộ lọc và vùng kết quả riêng. Form thêm mới nằm tại `/cu-tru/nhan-khau/them`, `/cu-tru/can-ho/them`, `/cu-tru/ho-khau/them` và `/cu-tru/phuong-tien/them`. Tab **Quỹ & đợt đóng góp** có danh sách đợt và nút mở form riêng tại `/dong-gop/thiet-lap/them`. Khi nhập sai, form giữ dữ liệu đã nhập; khi lưu thành công, ứng dụng trở về danh sách hoặc chi tiết theo luồng nghiệp vụ. Đường POST lưu dữ liệu, CSRF và quyền ban quản lý được giữ nguyên. Ngày hiển thị theo `dd/MM/yyyy`; bảng tiền có cột căn phải. CSS dùng chung các trạng thái thành công, chờ xử lý, đang thực hiện và ngừng hoạt động, đồng thời giữ viền đỏ cho ô nhập có lỗi.

Trên màn hình nhỏ, bấm nút menu để mở thanh bên và nhấn **Esc** hoặc vùng nền để đóng. Bộ chọn đợt đóng góp cho phép đánh dấu nhiều đợt rồi áp dụng bộ lọc. CSS, JavaScript và biểu tượng đều lưu trong repo, không phụ thuộc CDN. Các trang đăng nhập/cấp tài khoản/kích hoạt vẫn dùng bộ giao diện công khai đã có; biên lai giữ chức năng in/PDF. Khi thay giao diện, dừng ứng dụng, chạy lại `mvn spring-boot:run` rồi **Ctrl+F5** để tránh template/CSS cũ.

Kiểm thử giao diện riêng: `mvn "-Dtest=WorkspacePresentationTest" test`. Có thể thêm `"-Dbluemoon.ui.preview=true"` để xuất các bản HTML dùng dữ liệu kiểm thử vào `target/ui-preview`, gồm bốn vai trò, đóng góp và danh sách/form Nhân khẩu, Gửi xe. Các trang thử chỉ có trong bộ kiểm thử, không tạo route hoặc dữ liệu demo trên ứng dụng thật. Kiểm thử giao diện này không thay thế nghiệm thu các luồng trên MySQL.

<details>
<summary>Cấu hình bổ sung và nâng cấp từ bản cũ</summary>

- `BLUEMOON_ADMIN_NAME` đặt tên hiển thị cho quản trị viên lúc khởi tạo. `BLUEMOON_PORT` có giá trị mặc định `8080`. Máy chủ mặc định lắng nghe tại `127.0.0.1`.
- `BLUEMOON_SCHEDULE_MONTHLY_ENABLED` và `BLUEMOON_SCHEDULE_ANNUAL_ENABLED` đặt trạng thái mặc định cho hai lịch. Đặt giờ chạy qua `BLUEMOON_SCHEDULE_MONTHLY_CRON` và `BLUEMOON_SCHEDULE_ANNUAL_CRON`.
- Trước khi nâng cấp database có dữ liệu, hãy sao lưu. Với đơn cũ chưa phân loại hoặc thuộc nhóm Nhân viên, quản trị viên chỉ xếp vào Ban quản lý sau khi xác minh vai trò. Với đơn cư dân hoặc kỹ thuật viên thiếu định danh, từ chối kèm hướng dẫn gửi lại.

</details>

**Lịch sinh phiếu** mặc định tắt. Quản trị viên vào **Cấu hình hệ thống** để bật, tắt hoặc dùng mặc định môi trường. Lịch tháng mặc định chạy lúc 00:05 ngày 01, lịch năm lúc 00:10 ngày 01/01 theo giờ Việt Nam. Ứng dụng cần đang chạy tại mốc này. Sinh phiếu năm chỉ áp dụng khi đã cấu hình loại phí năm.

- [Đặc tả yêu cầu](docs/requirements.md) · [ERD và ràng buộc dữ liệu](docs/erd.md)
- [Căn hộ và hộ khẩu](docs/tv03-can-ho-va-ho-khau.md) · [Đăng ký gửi xe](docs/resident-parking-request.md)
- [Sinh phiếu](docs/tv05-sinh-phieu.md) · [Thu phí và đối soát](docs/tv06-thu-phi.md)
- [Thiết bị, bảo trì và phân công kỹ thuật viên](docs/equipment-maintenance.md)
- [Checklist TV02 Buổi 5](docs/tv02-buoi-5-handoff.md)
