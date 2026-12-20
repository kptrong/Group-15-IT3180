# BlueMoon — Đặc tả yêu cầu

## 1. Căn cứ, phạm vi và tác nhân

Nguồn chính là **20261 - Chu de BTL.pdf**. Trang 1 mô tả phí dịch vụ, phí quản lý và đóng góp tự nguyện. Trang 2 và đầu trang 3 nêu phạm vi v1.0. Trang 3 nêu phạm vi v2.0, công nghệ dự kiến và bốn luồng nghiệp vụ cần xử lý. Hình 1-1 ở trang 2 minh họa sổ đóng góp theo hộ và theo quỹ.

**Theo đề** đánh dấu yêu cầu hoặc nội dung được nêu trong PDF. **Quy tắc dự án** ghi các quyết định đã có trong đặc tả BlueMoon và các phương án cụ thể hóa để triển khai. Những phương án mới hoặc lựa chọn chưa chốt được ghi là **Đề xuất** hoặc **Cần xác nhận**. Repo mẫu là nguồn đối chiếu chức năng tại commit `54c75344f99c86e2bfd9f16649a95d1740ec322f`. [README repo mẫu][sample-readme] · [Cây mã nguồn đã đối chiếu][sample-tree]

**Tác nhân.** Ban quản trị (**BQT**) lập khoản thu, ghi nhận thu, tra cứu, thống kê và quản lý cư trú. Người được BQT phân quyền cấp tài khoản tiếp nhận và duyệt đăng ký. Người đăng ký là thành viên BQT cần tài khoản. Hộ gia đình là đối tượng thu và nhận thông báo. Nhà cung cấp là nguồn thông báo số tiền thu hộ ở v2.0. Hệ thống thực hiện tác vụ theo lịch khi bật phần mở rộng.

**Nền tảng.** Đề dự kiến ứng dụng desktop Java với dữ liệu lưu tập trung trên MySQL (tr. 3). Buổi 4 đã chốt phương án **Web Java 17 với Spring Boot, Thymeleaf và MySQL** (`CXN-01`). [README repo mẫu][sample-readme]

## 2. Yêu cầu theo phiên bản

### 2.1. v1.0 — Phạm vi theo đề

| Mã | Chức năng | Tác nhân | Căn cứ | Điều kiện nghiệm thu chính |
| --- | --- | --- | --- | --- |
| V1-01 | Quản lý phí dịch vụ và phí quản lý bắt buộc theo tháng | BQT | Theo đề, tr. 1–2 | Cấu hình được hai loại phí và mức áp dụng. Tạo được danh sách khoản phải thu theo hộ và tháng, lưu căn cứ tính và mở được thông báo để BQT gửi cho hộ. |
| V1-02 | Tạo và quản lý đợt đóng góp tự nguyện | BQT | Theo đề, tr. 1–3 | Mở được đợt theo quỹ hoặc mục đích, tìm được đợt và xem các hộ đã đóng góp. Có thể mở lại cùng một loại quỹ trong đợt khác. Hộ chưa đóng góp có công nợ và quá hạn bằng 0 đối với đợt. |
| V1-03 | Thu phí và ghi nhận đóng góp của các hộ | BQT | Theo đề, tr. 2–3 | Tra đúng hộ và khoản, xác nhận tiền đã nhận và tra lại ngày thu. Với đóng góp, lưu số tiền hộ thực góp theo đợt. |
| V1-04 | Tra cứu và tìm kiếm | BQT | Theo đề, tr. 2 | Tra được hộ, nhân khẩu và lịch sử cư trú. Lọc khoản phải thu theo hộ, loại phí, kỳ, tình trạng. Tra đóng góp theo hộ, quỹ và đợt. |
| V1-05 | Thống kê cơ bản về khoản thu | BQT | Theo đề, tr. 2 | Số phiếu và tổng tiền đã thu, chưa thu, quá hạn khớp với danh sách phiếu cùng kỳ và bộ lọc. |
| V1-06 | Thống kê các khoản đóng góp | BQT | Theo đề, tr. 2–3 và Hình 1-1 | Xem tổng tiền thực nhận, số lượt và số hộ đã đóng góp theo đợt, quỹ hoặc khoảng ngày. Mở được danh sách hộ và giao dịch dùng để tính tổng. |
| V1-07 | Hồ sơ căn hộ, hộ khẩu, nhân khẩu và thành viên | BQT | Theo đề, tr. 2–3 cho hộ và nhân khẩu. Tách căn hộ là quy tắc dự án. | Thêm, cập nhật và xem chi tiết hộ, nhân khẩu, thành viên. Tạo hộ có chủ hộ đã tồn tại. Tra được căn hiện tại, các hộ từng ở một căn và phiếu của hộ cũ. |
| V1-08 | Biến động nhân khẩu, tạm trú và tạm vắng | BQT | Theo đề, tr. 2–3 | Ghi nhận ngày hiệu lực và xem lịch sử thêm/rời hộ, chuyển đến/chuyển đi, tạm trú/tạm vắng. Tra được nhân khẩu thuộc hộ ở một mốc cũ. Hồ sơ tạm trú/tạm vắng có khoảng ngày và lý do. |
| V1-09 | Đăng ký và cấp tài khoản | Người đăng ký, BQT có quyền cấp | Theo đề, tr. 3. Phê duyệt và vòng đời là đề xuất. | Yêu cầu đăng ký vào trạng thái chờ duyệt. Người có quyền duyệt hoặc từ chối. Tài khoản được cấp và kích hoạt mới đăng nhập được. |
| V1-10 | Đăng nhập, đăng xuất và kiểm soát truy cập | BQT | Theo đề, tr. 3 cho đăng nhập bằng tài khoản đã cấp. Đăng xuất là yêu cầu dự án. | Tài khoản hợp lệ vào được chức năng có quyền. Phiên chưa đăng nhập hoặc đã đăng xuất bị từ chối truy cập dữ liệu nghiệp vụ. |
| V1-11 | Quản lý thông tin cá nhân và đổi mật khẩu | BQT | Theo đề, tr. 3 | Xem, sửa thông tin liên hệ của chính mình. Đổi mật khẩu cần mật khẩu hiện tại và xác nhận khớp. Lần đăng nhập tiếp theo dùng được mật khẩu mới. |

### 2.2. v2.0 — Phạm vi theo đề

| Mã | Chức năng | Tác nhân | Căn cứ | Điều kiện nghiệm thu chính |
| --- | --- | --- | --- | --- |
| V2-01 | Quản lý đăng ký phương tiện và phí gửi xe tháng | BQT | Theo đề, tr. 3 | Tra xe theo biển số, hộ, loại và kỳ đăng ký. Tạo một phiếu phí gửi xe tháng cho mỗi hộ có xe đủ điều kiện, cộng mức tháng theo từng xe. Lịch sử xe ngừng gửi vẫn xem được. |
| V2-02 | Thu hộ điện, nước, internet theo tháng | BQT, nhà cung cấp là nguồn dữ liệu | Theo đề, tr. 3 | Ghi số tiền trên thông báo của nhà cung cấp theo hộ, dịch vụ và kỳ. Lập và tra khoản thu hộ theo đúng số tiền nguồn, lưu được thông tin đối chiếu thông báo. Ba dịch vụ có thể cùng phát sinh cho một hộ và một tháng. |

### 2.3. Mở rộng dựa trên repo mẫu

- **Sinh phí năm.** Chỉ áp dụng khi có loại phí năm được cấu hình và có hiệu lực. Có thể chạy thủ công cho kỳ năm; lịch đầu năm được bật riêng khi có chính sách xác định hộ phải đóng. Quy tắc mốc xét, hộ chuyển đến/chuyển đi giữa năm và hạn nộp cần xác nhận (`CXN-02`).
- **Sinh phí theo lịch.** Có thể bật lịch sinh tháng và lịch sinh năm độc lập. Đề xuất theo mẫu là 00:05 ngày 01 hằng tháng và 00:10 ngày 01/01 (giờ Việt Nam). Cả lịch và thao tác tay dùng chung xử lý tạo phiếu, chống trùng và ghi kết quả. Khi chưa bật lịch, BQT lập phí tháng bằng thao tác thủ công. [Lịch repo mẫu][sample-schedule]
- **Công thức và tổng quan nâng cao.** Tham khảo phí cố định, tính theo số thành viên, nhập tay định kỳ, biểu đồ xu hướng và ước tính gửi xe. Phí dịch vụ/quản lý theo diện tích và thống kê cơ bản đủ cho v1.0. Khoản đóng góp sử dụng số tiền thực nhận; v2.0 lấy số tiền thu hộ từ thông báo. [Xử lý phiếu mẫu][sample-fee] · [Dashboard mẫu][sample-dashboard]

## 3. Đối chiếu độ đầy đủ với repo mẫu

| Nhóm | Hiện trạng nhánh `main` | Áp dụng cho BlueMoon |
| --- | --- | --- |
| Tài khoản | **Một phần.** Có tài khoản khởi tạo, đăng nhập, đăng xuất, đổi mật khẩu. Chưa có luồng đăng ký/cấp tài khoản hoặc trang quản lý hồ sơ cá nhân ở bản đã đọc. [Cấu hình bảo mật][sample-security] · [Controller tài khoản][sample-auth] | Giữ chức năng đã có và bổ sung đăng ký, duyệt/cấp, kích hoạt, chỉnh thông tin cá nhân trong v1.0. |
| Nhân khẩu, hộ, thành viên | **Đã triển khai.** Có quản lý hồ sơ, chọn/đổi chủ hộ, thêm/gỡ thành viên. Diện tích nằm trên hồ sơ hộ; xóa hộ có thể xóa phiếu liên quan. [Nhân khẩu][sample-resident] · [Hộ khẩu][sample-household] · [Thành viên][sample-member] | v1.0 giữ quản lý hồ sơ, tách căn hộ và lưu lịch sử ở, thành viên, chủ hộ. Chuyển đi vẫn tra được phiếu. Danh mục diện tích riêng mới được mô tả trong README của mẫu. |
| Biến động cư trú | **Một phần.** Có trạng thái hồ sơ và CRUD tạm trú/tạm vắng, tìm theo tên. Chưa có luồng lịch sử thành viên theo khoảng hiệu lực đầy đủ. [Tạm trú/tạm vắng][sample-temporary] · [Thành viên][sample-member] | v1.0 xử lý chuyển đến/đi, thêm/rời hộ, đổi chủ hộ, tạm trú/tạm vắng và tra tại mốc cũ. |
| Loại phí, tạo và thu phiếu | **Đã triển khai.** Có loại phí, kỳ tháng/năm/không lặp, nhiều công thức, tạo/sửa/hủy và ghi ngày thu. [Loại phí][sample-feetype] · [Phiếu thu][sample-fee] | v1.0 ưu tiên hai phí tháng của đề. Dùng các quy tắc lịch sử, sinh bù, điều chỉnh và xác nhận thu ở mục 4. |
| Đợt và thống kê đóng góp | **Một phần.** Có loại phí phát sinh và nhập tay. Chưa có quản lý đợt, bản ghi thực góp hoặc thống kê tự nguyện với quy tắc riêng. [Loại phí][sample-feetype] · [Dashboard][sample-dashboard] | Bổ sung đầy đủ ở v1.0. Đóng góp tự nguyện có sổ thực nhận và thống kê riêng. |
| Tra cứu và dashboard | **Một phần.** Có tìm theo màn hình và dashboard. Tìm tập trung/báo cáo riêng được mô tả trong README. Dashboard đọc trạng thái quá hạn đã lưu, luồng phí hiện chưa suy ra từ hạn nộp. [README][sample-readme] · [Dashboard][sample-dashboard] · [Phiếu thu][sample-fee] | v1.0 giữ tra cứu theo màn hình, thống kê cơ bản, nhận diện quá hạn và đối soát danh sách. Biểu đồ nâng cao thuộc phần mở rộng. |
| Phương tiện và gửi xe | **Đã triển khai.** Có xe, lọc tìm và sinh phí gửi xe tháng. Mẫu có thêm xe đạp/xe đạp điện. [Tìm xe][sample-vehicle] · [Loại xe][sample-vehicle-type] · [Phiếu thu][sample-fee] | v2.0 hỗ trợ xe máy và ô tô theo đề. Xe đạp/xe đạp điện là mở rộng sau khi chốt biểu phí. |
| Thu hộ tiện ích | **Chỉ README** ở cấp module điện, nước và phí sinh hoạt. Phần nhập tay của mẫu hỗ trợ ghi số tiền chung. [README][sample-readme] · [Phiếu thu][sample-fee] | v2.0 thêm nguồn thông báo và số tiền theo hộ, dịch vụ, kỳ cho cả điện, nước, internet. |
| Sinh phí tháng/năm và lịch | **Đã triển khai.** Có nút sinh tháng/năm và lịch tự chạy. [Điều khiển thu phí][sample-fee-controller] · [Lịch][sample-schedule] | Lập khoản tháng là v1.0. Lịch tự động và sinh năm là mở rộng, vẫn dùng cùng khóa phiếu và cơ chế sinh bù. |

[sample-readme]: https://github.com/khanh201104/Bai_tap_lon_IT3180_nhom_4/blob/54c75344f99c86e2bfd9f16649a95d1740ec322f/README.md
[sample-tree]: https://github.com/khanh201104/Bai_tap_lon_IT3180_nhom_4/tree/54c75344f99c86e2bfd9f16649a95d1740ec322f
[sample-security]: https://github.com/khanh201104/Bai_tap_lon_IT3180_nhom_4/blob/54c75344f99c86e2bfd9f16649a95d1740ec322f/src/main/java/com/bluemoon/apartment/config/SecurityConfig.java
[sample-auth]: https://github.com/khanh201104/Bai_tap_lon_IT3180_nhom_4/blob/54c75344f99c86e2bfd9f16649a95d1740ec322f/src/main/java/com/bluemoon/apartment/controller/AuthController.java
[sample-resident]: https://github.com/khanh201104/Bai_tap_lon_IT3180_nhom_4/blob/54c75344f99c86e2bfd9f16649a95d1740ec322f/src/main/java/com/bluemoon/apartment/service/impl/ResidentServiceImpl.java
[sample-household]: https://github.com/khanh201104/Bai_tap_lon_IT3180_nhom_4/blob/54c75344f99c86e2bfd9f16649a95d1740ec322f/src/main/java/com/bluemoon/apartment/service/impl/HouseholdServiceImpl.java
[sample-member]: https://github.com/khanh201104/Bai_tap_lon_IT3180_nhom_4/blob/54c75344f99c86e2bfd9f16649a95d1740ec322f/src/main/java/com/bluemoon/apartment/service/impl/HouseholdMemberServiceImpl.java
[sample-temporary]: https://github.com/khanh201104/Bai_tap_lon_IT3180_nhom_4/blob/54c75344f99c86e2bfd9f16649a95d1740ec322f/src/main/java/com/bluemoon/apartment/service/impl/TemporaryResidenceServiceImpl.java
[sample-fee]: https://github.com/khanh201104/Bai_tap_lon_IT3180_nhom_4/blob/54c75344f99c86e2bfd9f16649a95d1740ec322f/src/main/java/com/bluemoon/apartment/service/impl/FeePaymentServiceImpl.java
[sample-feetype]: https://github.com/khanh201104/Bai_tap_lon_IT3180_nhom_4/blob/54c75344f99c86e2bfd9f16649a95d1740ec322f/src/main/java/com/bluemoon/apartment/service/impl/FeeTypeServiceImpl.java
[sample-dashboard]: https://github.com/khanh201104/Bai_tap_lon_IT3180_nhom_4/blob/54c75344f99c86e2bfd9f16649a95d1740ec322f/src/main/java/com/bluemoon/apartment/controller/DashboardController.java
[sample-vehicle]: https://github.com/khanh201104/Bai_tap_lon_IT3180_nhom_4/blob/54c75344f99c86e2bfd9f16649a95d1740ec322f/src/main/java/com/bluemoon/apartment/service/impl/VehicleServiceImpl.java
[sample-vehicle-type]: https://github.com/khanh201104/Bai_tap_lon_IT3180_nhom_4/blob/54c75344f99c86e2bfd9f16649a95d1740ec322f/src/main/java/com/bluemoon/apartment/constant/VehicleType.java
[sample-fee-controller]: https://github.com/khanh201104/Bai_tap_lon_IT3180_nhom_4/blob/54c75344f99c86e2bfd9f16649a95d1740ec322f/src/main/java/com/bluemoon/apartment/controller/FeeController.java
[sample-schedule]: https://github.com/khanh201104/Bai_tap_lon_IT3180_nhom_4/blob/54c75344f99c86e2bfd9f16649a95d1740ec322f/src/main/java/com/bluemoon/apartment/scheduler/FeePaymentScheduler.java

## 4. Quy tắc dự án áp dụng cho dữ liệu và thu phí

| Mã | Chủ đề | Quy tắc áp dụng |
| --- | --- | --- |
| QD-01 | Căn hộ, hộ khẩu và lịch sử | Diện tích thuộc căn hộ. Mỗi căn có tối đa một hộ đang ở tại một thời điểm. Lưu các khoảng `[ngày vào, ngày ra)`; ngày ra là ngày đầu tiên hết cư trú. Khi chuyển đi, kết thúc khoảng ở và giữ hộ, thành viên lịch sử, phiếu và giao dịch. Đề xuất giữ mã hộ khi chuyển căn và ghi khoảng mới; mỗi hộ có tối đa một khoảng ở hiệu lực tại một ngày (`CXN-03`). |
| QD-02 | Mã hộ, thành viên và biến động nhân khẩu | Mã hộ duy nhất cả với hộ cũ; chuẩn hóa khoảng trắng hai đầu và chữ hoa. Chủ hộ phải có hồ sơ nhân khẩu và được thêm vào hộ khi tạo. Lưu ngày hiệu lực của liên kết và vai trò để tái hiện danh sách tại mốc cũ. Đề xuất một người có tối đa một hộ hiệu lực và mỗi hộ đang ở có đúng một chủ hộ. Hồ sơ biến động gồm chuyển đến/đi, thêm/rời thành viên, đổi chủ hộ và tạm trú/tạm vắng. Có thể ghi lý do như sinh, tử theo dữ liệu thực tế. Tạm vắng mặc định giữ nguyên liên kết hộ và nghĩa vụ phí (`CXN-03`). |
| QD-03 | Phân loại khoản và định danh kỳ | Hỗ trợ kỳ **tháng** (năm + tháng), kỳ **năm** (năm) và **đợt đóng góp** (mã đợt). Kỳ có loại riêng và giá trị chuẩn hóa. Phiếu phải thu duy nhất theo hộ–loại phí–kỳ, có kiểm tra ở tầng dữ liệu. Thu hộ có loại riêng theo từng dịch vụ. Khoản đóng góp thực nhận gắn hộ, loại đóng góp và đợt. Vì mỗi đợt thuộc đúng một loại đóng góp, khóa hộ–đợt đủ để bảo đảm tính duy nhất ở v1.0. |
| QD-04 | Phí tháng và dữ liệu có hiệu lực | Xét hộ tại ngày đầu tháng đối với phí quản lý và dịch vụ. Hộ bắt đầu ở đúng ngày đó được tính, hộ ra đúng ngày đó được loại. Hộ bắt đầu ở sau ngày 01 được xét từ kỳ sau. Hộ chuyển đi sau ngày 01 vẫn thuộc kỳ đó. Lấy căn, diện tích và đơn giá có hiệu lực tại mốc xét. Phí gửi xe v2.0 xét hiệu lực đăng ký trong toàn bộ kỳ tháng theo mục 4.3 và lấy mức giá theo loại xe tại ngày 01. Thu hộ dùng hộ và số tiền từ thông báo đã đối chiếu của đúng dịch vụ và kỳ. Hạn phí tháng mặc định cuối tháng, ngày tính và ngày thu theo giờ Việt Nam. |
| QD-05 | Sinh bù và thiếu dữ liệu | Khi sinh bù, dùng lịch sử cư trú, diện tích và đơn giá tại mốc xét của kỳ cũ. Với tính phí theo thành viên hoặc gửi xe, dùng lịch sử thành viên hoặc đăng ký gửi, loại xe và mức giá tương ứng. Thu hộ giữ thông báo gốc và các lần đính chính. Nếu thiếu dữ liệu của một hộ–loại phí–kỳ, báo đúng khoản đó và tiếp tục với các khoản hợp lệ. Sinh lại chỉ thêm phiếu thiếu. Phiếu đã lập giữ số tiền gốc, số tiền phải thu hiện hành và trạng thái. Lịch và thao tác tay chạy trùng vẫn chỉ lưu một phiếu mỗi khóa. |
| QD-06 | Căn cứ tính và điều chỉnh phiếu | Phiếu lưu số tiền gốc, cách tính, dữ liệu đã dùng, hạn và thời điểm lập. **Đề xuất áp dụng ở v1.0.** Nếu phiếu chưa thu ghi sai hạn, ghi chú hoặc số tiền, BQT có quyền sửa trên cùng phiếu. Khi sửa tiền, lưu số tiền phải thu hiện hành và giữ số tiền gốc. Mỗi lần sửa ghi người, thời điểm, lý do, giá trị trước/sau. Nếu sai hộ, loại phí hoặc kỳ, hủy phiếu sai có lý do và lập phiếu đúng khi tổ hợp đúng còn thiếu. Phiếu hủy giữ khóa kỳ, tra được và bị từ chối khi thu. Nếu phát hiện sai sau khi đã thu, ghi nhận sai lệch để đối soát và giữ nguyên số tiền, trạng thái và giao dịch gốc. Khôi phục phiếu hủy và xử lý tài chính sau thu cần chốt riêng (`CXN-04`). |
| QD-07 | Ghi nhận thu và phạm vi v1.0 | BQT xác nhận thu đủ một lần theo số phải thu hiện hành, kể cả phiếu quá hạn. Lưu số tiền nhận, ngày thu và người xác nhận. Xác nhận lại giữ nguyên lần thu gốc. Với đóng góp, ghi một khoản thực nhận theo hộ–đợt, số tiền do hộ tự quyết. **Thu một phần và biên lai riêng để ở phạm vi mở rộng.** v1.0 lưu bản ghi và cho tra cứu xác nhận thu trên phiếu. Có thể xem xét ghi đóng góp nhiều lần, hoàn tiền hoặc cấp biên lai ở giai đoạn sau (`CXN-04`). |
| QD-08 | Công nợ và quá hạn | Phiếu bắt buộc còn chưa thu và hạn nhỏ hơn ngày đối chiếu là quá hạn; đúng ngày hạn vẫn trong hạn. Phiếu đã thu và đã hủy có trạng thái riêng. BQT đối soát thu hộ theo nhóm riêng ở v2.0. Hộ chưa đóng góp tự nguyện được thể hiện là chưa tham gia, với công nợ và quá hạn bằng 0. Báo cáo công nợ chỉ cộng phiếu phải thu hợp lệ thuộc nhóm được chọn. |

### 4.1. Cách tính phí bắt buộc và chức năng mở rộng

- **Theo đề (tr. 1).** Phí dịch vụ bắt buộc theo tháng, tính theo diện tích, mức tham khảo 2.500–16.500 đồng/m²/tháng. Phí quản lý cũng bắt buộc theo tháng, đề nêu mức từ 7.000 đồng/m² tại BlueMoon. **Quy tắc dự án** dùng diện tích căn × đơn giá hiệu lực cho mỗi loại, cấu hình độc lập. Dùng số thập phân cho phép tính, làm tròn tiền đến đồng gần nhất, nửa đồng làm tròn lên. Các đơn giá dùng để kiểm thử là dữ liệu mẫu.
- **Mở rộng theo mẫu.** Cố định lấy mức tiền có hiệu lực. Theo số thành viên lấy số liên kết còn hiệu lực tại mốc xét (kể cả chủ hộ, mỗi người một lần) × mức tiền/người. Nhập tay lấy số tiền dương đã cung cấp theo hộ–loại–kỳ. Hồ sơ hộ thiếu thành viên hoặc thiếu mức tiền được báo theo từng phiếu. Giữ chung quy tắc lưu căn cứ tính, sinh bù và tra lịch sử. [Mã tính phí mẫu][sample-fee]
- **Kỳ năm — mở rộng.** Chạy tay nhận năm được chọn; nếu bật lịch, tác vụ dùng năm tại thời điểm kích hoạt. Chỉ lấy loại phí định kỳ năm đang có hiệu lực. Nếu chưa cấu hình loại phí năm, kết quả tạo 0 phiếu. Kiểm thử có thể dựng ví dụ ngày 01/01 để kiểm tra cơ chế; chính sách xét nghĩa vụ thật cần chốt riêng. Kỳ năm độc lập với kỳ tháng chứa cùng năm.

### 4.2. Đợt đóng góp và thống kê thực nhận

- **Theo đề (tr. 1–3).** BQT quản lý và thu các quỹ tự nguyện theo từng đợt, có thể thống kê tình hình đóng góp theo hộ và quỹ từ mẫu sổ.
- **Đề xuất dự án.** Một đợt thuộc một loại quỹ và có mã duy nhất, tên/mục đích, ngày mở/kết thúc, trạng thái và người lập. Một quỹ có nhiều đợt. Có thể lưu mức gợi ý để thông tin cho hộ. Lập đợt tạo thông tin để tra cứu và ghi nhận thực góp; hệ thống chỉ tạo bản ghi tiền khi nhận đóng góp. BQT xem đợt đã đóng trong lịch sử.
- **Thống kê.** Chọn quỹ, một hoặc nhiều đợt, khoảng ngày thu, hoặc hộ. Hiển thị tổng thực nhận, số lượt nhận, số hộ đóng góp không trùng, và chi tiết hộ, số tiền, ngày thu, người ghi nhận. Nếu một hộ tham gia hai đợt, số lượt là hai và số hộ là một khi tổng hợp cả hai đợt. Danh sách hộ chưa tham gia chỉ phản ánh mức tham gia, tách khỏi danh sách nợ phí và quá hạn.
- **Nghiệm thu.** Đợt A có hộ H01 góp 100.000 đồng và hộ H02 chưa góp; đợt B có H01 góp 50.000 đồng, H03 góp 25.000 đồng. Tổng hợp cả hai đợt cho 175.000 đồng, ba lượt và hai hộ. H02 không phát sinh khoản nợ hoặc quá hạn từ đóng góp khi hết ngày đợt. Chi tiết theo từng đợt cộng lại đúng số trên bảng thống kê.

### 4.3. Phí gửi xe và thu hộ ở v2.0

- **Gửi xe.** Xe có đăng ký hiệu lực ít nhất một ngày trong tháng chịu đủ phí tháng, một lần cho mỗi xe (kể cả khi đăng ký lại). TV07 cung cấp ID hộ, loại xe, biển số, ngày bắt đầu gửi và ngày cuối cùng còn gửi. Hai ngày đều được tính vào thời gian gửi. Ngày cuối để trống nếu xe vẫn đang gửi. TV05 xét toàn bộ kỳ tháng, áp mức tháng theo loại xe tại ngày 01 và cộng phí các xe đủ điều kiện theo từng hộ. Hộ không có xe đủ điều kiện được miễn phát sinh phiếu gửi xe. Mức xe máy là 70.000 đồng/xe/tháng. Mức 1.200.000 đồng/xe/tháng cho ô tô lấy từ repo mẫu để kiểm thử, chờ xác nhận trước khi cấu hình chính thức (`CXN-05`). [Biểu phí repo mẫu][sample-vehicle-type]
- **Thu hộ tiện ích.** Mỗi thông báo ghi nhà cung cấp, dịch vụ điện/nước/internet, kỳ tháng, số tham chiếu hoặc tệp nguồn nếu có. Chi tiết ghi hộ, số tiền VND theo thông báo và hạn nếu nguồn cung cấp. Nếu thông báo nhận diện theo mã khách hàng hoặc công tơ thì BQT đối chiếu với hộ trước khi lập. Dùng danh sách hộ/mức tiền từ thông báo cho khoản thu hộ; kiểm tra lại thông tin khi hộ đã chuyển đi để tránh gán sang hộ mới đang ở cùng căn. Lưu căn cứ nguồn trên phiếu và đối soát tiền thu hộ theo dịch vụ.
- **Đề xuất xử lý dữ liệu nguồn.** Báo rõ hộ hoặc mã tham chiếu chưa đối chiếu được, số tiền thiếu/sai, hoặc hai thông báo đang có giá trị mâu thuẫn cho cùng hộ–dịch vụ–kỳ. Vẫn xử lý các dòng hợp lệ. Lưu dòng thông báo có số tiền 0 để đối chiếu và miễn phát sinh phiếu phải thu. Khi nguồn đính chính phiếu đã lập, giữ số tiền ban đầu và áp dụng quy trình điều chỉnh đã chốt theo `QD-06`.
- **Nghiệm thu.** Thông báo tháng 2026-12 cho một hộ có tiền điện 450.000 đồng, nước 120.000 đồng và internet 200.000 đồng tạo ba phiếu đúng số tiền và nguồn. Một dòng điện của hộ khác thiếu số tiền vẫn cho phép lập phiếu nước hợp lệ. Nạp lại thông báo giữ duy nhất mỗi phiếu. Trường hợp hai xe máy và một ô tô có đăng ký hợp lệ tạo phí gửi xe 1.340.000 đồng với biểu phí kiểm thử.

### 4.4. Tra cứu, dashboard và đối soát

Danh sách phiếu cho lọc theo hộ, loại phí, kỳ và trạng thái. Khoản đóng góp tra được theo quỹ, đợt và hộ. Với cùng kỳ, bộ lọc và ngày đối chiếu, thống kê phí và danh sách phiếu dùng chung quy tắc đếm và cộng tiền. Tiền đã thu lấy từ giao dịch. Tiền còn phải thu là tổng số tiền phải thu hiện hành của các phiếu chưa thu trong hạn và quá hạn. Phiếu hủy được đếm riêng. v2.0 hiển thị tổng thu hộ riêng theo dịch vụ. Tổng đóng góp chỉ gồm tiền đã nhận. Hộ đã chuyển đi vẫn xuất hiện khi lọc lịch sử. Có thể mở danh sách chi tiết từ mỗi tổng.

## 5. Bốn luồng theo đề và nghiệp vụ hộ khẩu

1. **Đăng ký tài khoản** — tiếp nhận và cấp tài khoản ở mục 5.1.
2. **Tạo khoản thu** — tạo phí tháng hoặc mở đợt đóng góp ở UC-02.
3. **Thu phí** — xác nhận thu phí hoặc ghi nhận thực góp ở UC-03.
4. **Thống kê các khoản đóng góp** — chọn quỹ, đợt hoặc khoảng ngày và đối soát tiền thực nhận ở mục 4.2.

### 5.1. Đăng ký, cấp tài khoản và quản lý thông tin cá nhân

**Theo đề (tr. 3)** có luồng đăng ký, đăng nhập bằng tài khoản đã cung cấp, quản lý thông tin cá nhân và đổi mật khẩu. **Đề xuất dự án** dùng quy trình cấp nội bộ:

1. Thành viên BQT gửi yêu cầu với họ tên, thông tin liên hệ và tên đăng nhập đề nghị. Hệ thống ghi yêu cầu chờ duyệt. Yêu cầu trùng tên đã cấp hoặc đang chờ duyệt được báo để xử lý.
2. Người có quyền cấp kiểm tra yêu cầu rồi duyệt hoặc từ chối. Lưu người xử lý, thời điểm và lý do khi từ chối. Khi duyệt, hệ thống tạo tài khoản, cấp quyền nghiệp vụ phù hợp và cung cấp cách thiết lập mật khẩu ban đầu.
3. Người được cấp kích hoạt tài khoản và đăng nhập. Người đang đăng nhập xem/sửa họ tên, số điện thoại hoặc email của mình. Đổi mật khẩu kiểm tra mật khẩu hiện tại và xác nhận mới. Sửa hồ sơ cá nhân giữ nguyên quyền đã cấp.
4. Nghiệm thu bằng một yêu cầu được duyệt, một yêu cầu bị từ chối, trường hợp tên trùng và người dùng thường thử cấp quyền. Sau khi sửa hồ sơ, đăng nhập lại vẫn truy xuất đúng dữ liệu. Đổi mật khẩu thành công; mật khẩu cũ bị từ chối ở lần đăng nhập tiếp theo.

Buổi 4 áp dụng hai quyền `CAP_TAI_KHOAN` và `NGHIEP_VU`. Tài khoản đầu tiên được cấp từ biến môi trường khi bảng trống. Tài khoản cấp qua yêu cầu nhận mã kích hoạt dùng một lần có hiệu lực 24 giờ. Người duyệt chuyển mã qua kênh nội bộ. Việc kích hoạt đổi giá trị băm sang mật khẩu do người dùng đặt.

### 5.2. Cổng cư dân và thao tác tự phục vụ

Cổng cư dân là phần mở rộng sau Buổi 4. Người có quyền `CAP_TAI_KHOAN` duyệt đơn và chọn hồ sơ nhân khẩu có đúng một liên kết hộ tại ngày duyệt. Khi liên kết đã chọn hết hiệu lực hoặc thay đổi trước lúc xác nhận, người duyệt tra cứu lại. Tài khoản `RESIDENT` liên kết duy nhất với nhân khẩu và dùng chung quy trình kích hoạt. Quy trình duyệt tài khoản nghiệp vụ vẫn cấp `NGHIEP_VU`.

- **Hộ của tôi** hiện mã hộ, căn hiện tại nếu có, họ tên chủ hộ, họ tên và vai trò hoặc quan hệ của thành viên đang hiệu lực.
- **Phiếu phí của tôi** hiện tên khoản, kỳ, tiền phải thu hiện hành, tiền đã nhận, hạn và trạng thái. Phiếu đã hủy xuất hiện trong lịch sử với số phải thu để trống.
- Hệ thống xác định hộ tại mỗi yêu cầu theo ID tài khoản và khoảng thành viên `[từ ngày, đến ngày)` của ngày nghiệp vụ Việt Nam. Cư dân xem các kỳ cũ của hộ đang thuộc về. Từ ngày rời hộ, phiên đang đăng nhập mất quyền đọc phiếu của hộ cũ. Đổi hộ ở cùng căn vẫn giữ ranh giới dữ liệu theo ID hộ.
- **Trang chủ và gửi xe.** Hiện tối đa năm phiếu cần nộp và năm yêu cầu gửi xe mới nhất. Nhân viên duyệt hoặc từ chối có lý do. Phí chỉ xét đăng ký gửi xe đã tạo. Khi duyệt, lưu đăng ký và kết quả trong cùng giao dịch.
- **Hồ sơ, phản ánh và thông báo.** Cư dân đổi tên hiển thị, email, điện thoại và mật khẩu của chính tài khoản. Thông tin nhân khẩu và quyền cấp qua luồng quản trị. Cư dân xem phản ánh mình gửi và thông báo gửi đích danh, theo hộ hiện tại. Quyết định gửi xe và phản hồi mới sinh thông báo có liên kết tới nội dung được phép đọc.
- **Khai báo nộp tiền.** Tài khoản `RESIDENT` khai tiền mặt hoặc chuyển khoản đã thực hiện bên ngoài BlueMoon cho phiếu phí bắt buộc thuộc hộ hiện tại. `CAP_TAI_KHOAN` duyệt hoặc từ chối có lý do. Duyệt theo số còn thiếu tại thời điểm xử lý, lưu ngày duyệt làm ngày ghi nhận. Chỉ khoản đã duyệt được tính vào đã thu. Phiếu chuyển `DA_THU` khi nhận đủ. Nhân viên có thể xác nhận thu phần còn thiếu qua luồng nội bộ.
- **Điều chỉnh và đối soát.** Phí bắt buộc còn phải thu và tổng quá hạn dùng số dư sau các lần thu. Phiếu đã thu một phần giữ lịch sử, không hủy và chỉ được điều chỉnh số phải thu lên mức lớn hơn số đã nhận. Khoản đã khai hợp lệ vẫn thuộc phiếu của hộ gốc khi người khai đổi hộ. Đóng góp tự nguyện và thu hộ giữ luồng riêng.

### UC-01 — Tạo hộ khẩu và ghi nhận biến động

**Tiền điều kiện và đầu vào.** BQT đã đăng nhập. Dùng mã hộ duy nhất, mã căn có trong danh mục, ngày bắt đầu ở, hồ sơ nhân khẩu đã có để làm chủ hộ và ghi chú tùy chọn. Khi tính phí, diện tích lấy từ căn hộ theo mốc của kỳ.

**Luồng chính.** Kiểm tra mã hộ, khoảng ở và liên kết nhân khẩu; lưu cùng nhau hồ sơ hộ, khoảng ở và thành viên chủ hộ. BQT thêm/rời thành viên, đổi chủ hộ hoặc ghi nhận chuyển đi bằng ngày hiệu lực. Tạm trú/tạm vắng lưu loại, người, khoảng ngày và lý do. Khi cần cung cấp thông tin cho cơ quan chức năng, BQT tra được chi tiết hộ, danh sách nhân khẩu tại mốc yêu cầu và các biến động theo khoảng ngày.

**Ngoại lệ và nghiệm thu.** Mã đã dùng, chủ hộ chưa có hồ sơ và khoảng ở chồng lấn đều bị từ chối, dữ liệu giữ nguyên. Hộ cũ ra ngày 01/12 thì hộ mới có thể vào cùng căn ngày 01/12; cả hai khoảng ở và phiếu của hộ cũ vẫn tra được. Khi thành viên rời ngày 05/12, danh sách tại 04/12 có người đó và tại 05/12 đã phản ánh lần rời hộ.

## 6. Chất lượng và điểm cần xác nhận

**Tiêu chí chất lượng của dự án**

- README hướng dẫn từ bản clone sạch, gồm JDK/công cụ build, MySQL, thiết lập schema và cấu hình, tạo tài khoản đầu tiên, dữ liệu mẫu, chạy ứng dụng và kiểm thử. Một người có MySQL trống làm theo README có thể đăng nhập, lập khoản thu và ghi nhận thu. Khởi tạo lại tránh nhân đôi dữ liệu mẫu và giữ mật khẩu đã đổi.
- Đưa bí mật kết nối và thông tin cấp tài khoản đầu tiên ra cấu hình ngoài mã nguồn. Lưu mật khẩu dạng băm. Kiểm thử từ chối người chưa đăng nhập hoặc thiếu quyền đối với thao tác ghi. Nếu chọn web, bật kiểm tra CSRF trên thao tác ghi từ trình duyệt, gồm đăng xuất, đổi mật khẩu, duyệt tài khoản và lập phiếu.
- Kiểm thử tự động ít nhất cho công thức phí v1.0, biên vào/ra ở ngày 01, giữ lịch sử phiếu sau chuyển đi, tạo lại/đồng thời, sinh bù từng phiếu, ngày hạn, xác nhận đã thu, thống kê đóng góp và cấp tài khoản. Khi triển khai v2.0 hoặc chức năng mở rộng, bổ sung ca giá xe, nguồn tiện ích, kỳ năm và tác vụ theo lịch tương ứng.

| Mã | Điểm cần xác nhận |
| --- | --- |
| CXN-01 | **Đã chốt trong Buổi 4.** Web Spring Boot + Thymeleaf. Quy trình cấp nội bộ và nhóm quyền được ghi ở mục 5.1. |
| CXN-02 | Nếu bật phí năm, dùng mốc nào để xác định hộ chịu phí và dữ liệu tính? Có tính theo thời gian thực ở hoặc xử lý chuyển đi giữa năm? Hạn mặc định có dùng 31/12 và có bật lịch đầu năm? |
| CXN-03 | Hộ chuyển căn giữ mã theo phương án hiện tại hay cần nghiệp vụ khác? Hồ sơ tạm trú/tạm vắng có cần lưu căn trực tiếp? Trạng thái tạm vắng có ảnh hưởng đến phí theo thành viên khi bật mở rộng? |
| CXN-04 | Khi nào cần mở rộng sang thu một phần, đóng góp nhiều lần, biên lai riêng, hoàn tiền hoặc khôi phục phiếu hủy? v1.0 dùng quy tắc điều chỉnh phiếu chưa thu, thu đủ một lần và lưu dấu vết ở `QD-06` và `QD-07`. |
| CXN-05 | Xác nhận mức phí ô tô và các loại xe bổ sung. Chốt hộ chịu phí và loại xe dùng để tính nếu lịch sử cùng một xe có thay đổi hộ hoặc loại trong một tháng. Nhà cung cấp gửi thông báo theo trường định danh và định dạng nào? |
| CXN-06 | Khi hiệu chỉnh diện tích hay đơn giá, ngày hiệu lực có thể lùi về kỳ cũ nào? Có cần khóa kỳ hay chạy bù theo lịch? Khi chưa có quy tắc bổ sung, giữ cách dùng dữ liệu lịch sử và chạy bù thủ công ở `QD-04` và `QD-05`. |

## 7. Đặc tả và nghiệm thu hai luồng thu

### UC-02 — Tạo khoản thu và sinh phiếu phí tháng

**Tác nhân và tiền điều kiện.** BQT có quyền lập khoản thu. Với phí tháng, có kỳ hợp lệ và cấu hình loại phí. Với đợt đóng góp, có loại quỹ hoặc tên mục đích và khoảng thời gian. Ở v2.0, có đăng ký xe hoặc thông báo nhà cung cấp cho nhánh tương ứng.

**Dữ liệu đầu vào.** Với phí tháng, nhập tháng/năm và chọn loại phí để lập. Hệ thống tra hộ, khoảng ở, căn, diện tích và đơn giá có hiệu lực. Với đóng góp, nhập mã đợt, quỹ, tên hoặc mục đích, ngày mở/kết thúc và mức gợi ý nếu có. v2.0 lấy thêm lịch sử đăng ký và giá gửi xe hoặc thông báo nhà cung cấp đã đối chiếu. Tác vụ theo lịch, khi bật, dùng cùng xử lý và tự xác định kỳ chạy.

**Luồng chính**

1. BQT chọn lập phí tháng hoặc mở đợt đóng góp. Hệ thống kiểm tra các trường bắt buộc, loại kỳ và loại khoản thu.
2. Với phí tháng, hệ thống xét hộ ở ngày 01 rồi tìm phiếu theo khóa hộ–loại phí–kỳ. Với từng phiếu còn thiếu, lấy diện tích và đơn giá tại mốc đó, tính riêng phí dịch vụ và phí quản lý rồi lưu phiếu chưa thu với số tiền gốc, căn cứ tính và hạn. v2.0 áp dụng thêm quy tắc gửi xe và thu hộ ở mục 4.3. Phần mở rộng sinh năm chỉ chạy cho loại phí năm có cấu hình hiệu lực.
3. Với đóng góp, hệ thống mở đợt theo quỹ và hiển thị sổ thực nhận ban đầu trống. Khi hộ tự nguyện góp, tiền được ghi ở UC-03.
4. BQT xem số phiếu mới, phiếu đã có và danh sách lỗi. Từ kết quả, BQT có thể mở danh sách phí để lập thông báo cho hộ hoặc xem thông tin đợt mới.

**Ngoại lệ.** Kỳ sai, loại khoản không ứng với kỳ hoặc mã đợt đã dùng bị từ chối trước khi lập. Thiếu dữ liệu ở một hộ–loại phí–kỳ được báo cùng lý do, các khoản hợp lệ khác vẫn được lưu. Khi chạy lại hoặc chạy đồng thời, khóa duy nhất bảo đảm chỉ thêm phiếu còn thiếu và giữ phiếu đã có.

**Hậu điều kiện.** Phiếu đã lập tra được theo hộ và kỳ. Đợt đã mở nhận đóng góp theo UC-03 và công nợ của các hộ giữ nguyên.

| Ca | Điều kiện nghiệm thu |
| --- | --- |
| TK-01 | Hộ ở căn 50 m² tại mốc tháng, giá dịch vụ 5.000 và giá quản lý 7.000 đồng/m², tạo đúng hai phiếu 250.000 và 350.000 đồng. Thông báo của hộ nêu đúng loại phí, kỳ, số tiền và hạn. |
| TK-02 | Hộ ra ngày 01 hoặc vào ngày 02 có 0 phiếu tháng trong kỳ đó. Hộ vào ngày 01 hoặc ra ngày 02 vẫn được xét. Các phiếu trước khi chuyển đi vẫn tra được. |
| TK-03 | Một khoản thiếu đơn giá được báo theo hộ–loại–kỳ. Khoản khác đủ dữ liệu của cùng hộ vẫn được lập. Sau khi bổ sung giá có hiệu lực, sinh bù chỉ tạo khoản thiếu. Chạy lại hoặc chạy đồng thời giữ duy nhất mỗi phiếu và giữ nguyên giá trị lúc lập. |
| TK-04 | Tạo hai đợt khác mã cho cùng một quỹ. Tra được từng đợt, số tiền thực nhận ban đầu là 0 và công nợ của hộ không đổi, kể cả sau ngày kết thúc đợt. Ngày kết thúc trước ngày mở bị từ chối. |
| TK-05 | Khi triển khai mở rộng, kỳ tháng và năm cùng năm có định danh khác nhau. Với kỳ năm chưa có cấu hình phí năm hiệu lực, tạo 0 phiếu. Khi cấu hình hợp lệ, chỉ tạo phiếu năm cho hộ thuộc chính sách năm đã chốt. |
| TK-06 | Khi triển khai v2.0, phí xe dùng đăng ký hiệu lực; điện, nước, internet dùng đúng mức từ từng thông báo. Dòng lỗi/mâu thuẫn được báo, dòng hợp lệ vẫn tạo và nạp lại nguồn giữ một phiếu cho mỗi khóa. |
| TK-07 | Khi sinh bù tháng 6, căn có 50 m² và giá 5.000 đồng/m² tại ngày 01/06. Các giá trị hiện tại đã đổi thành 60 m² và 6.000 đồng/m². Phiếu còn thiếu của tháng 6 được lập với 250.000 đồng và lưu đúng căn cứ lịch sử. |
| TK-08 | Trong v2.0, xe máy gửi từ 05/12 đến hết 31/12 tính 70.000 đồng cho tháng 12 và 0 đồng cho tháng 1. Xe chỉ gửi đúng ngày đầu hoặc ngày cuối kỳ vẫn tính đủ tháng. Khi sinh bù, mức giá lấy tại ngày 01 của kỳ cần lập. |

### UC-03 — Thu phí

**Tác nhân và tiền điều kiện.** BQT có quyền ghi nhận thu. Xác định đúng hộ và phiếu phải thu còn hiệu lực, hoặc xác định đợt đang nhận đóng góp.

**Dữ liệu đầu vào.** Chọn hộ và mã phiếu hoặc mã đợt. Nhập số tiền thực nhận. Hệ thống ghi ngày thu và tài khoản xác nhận.

**Luồng chính**

1. BQT tra theo hộ, loại khoản thu, kỳ hoặc đợt và mở khoản cần ghi nhận.
2. Với phiếu phí, BQT đối chiếu số phải thu hiện hành và xác nhận đã nhận đủ. Hệ thống lưu một giao dịch và chuyển phiếu sang đã thu trong cùng thao tác.
3. Với đợt đóng góp đang mở, BQT xác nhận số tiền dương do hộ tự chọn. Hệ thống ghi số thực nhận theo hộ và đợt vào sổ đóng góp.
4. BQT xem xác nhận trên lịch sử của hộ và đối chiếu tổng tiền trên thống kê tương ứng.

**Ngoại lệ.** Từ chối xác nhận nếu phiếu đã hủy, tiền phí nhận khác số phải thu hiện hành, đóng góp có số tiền không hợp lệ hoặc đợt đã đóng. Gửi lại xác nhận cho phiếu đã thu giữ giao dịch gốc; ghi lần hai vào cùng hộ–đợt được báo trùng. Nếu phát hiện sai trên phiếu chưa thu, áp dụng điều chỉnh ở `QD-06` trước khi xác nhận. Sai lệch phát hiện sau thu được ghi để đối soát.

**Hậu điều kiện.** Với phí, công nợ được cập nhật theo trạng thái đã thu. Với đóng góp, tổng thực nhận tăng đúng số tiền đã ghi và công nợ giữ nguyên. Danh sách, thống kê và lịch sử hộ cùng phản ánh kết quả.

| Ca | Điều kiện nghiệm thu |
| --- | --- |
| TP-01 | Phiếu 250.000 đồng chưa thu có hạn hôm nay thuộc trong hạn, sang ngày tiếp theo thuộc quá hạn. Xác nhận nhận đủ 250.000 đồng cập nhật đã thu, ngày thu và người ghi nhận, đồng thời loại khoản này khỏi công nợ quá hạn. |
| TP-02 | Gửi lại hoặc gửi đồng thời xác nhận cùng một phiếu chỉ ghi một lần thu, giữ nguyên ngày và người xác nhận đầu tiên. Phiếu hủy bị từ chối. Sửa hạn/ghi chú trước khi thu có lịch sử và giữ số tiền gốc. |
| TP-03 | Hộ góp 50.000 đồng vào đợt có mức gợi ý 100.000 đồng. Hệ thống ghi nhận 50.000 đồng thực nhận, công nợ của hộ giữ nguyên. Hộ chưa góp vẫn có 0 đồng nợ và 0 đồng quá hạn từ đợt. |
| TP-04 | Thống kê đợt và danh sách thực góp cho cùng số lượt, số hộ và tổng tiền. Lọc phiếu phí cùng kỳ và trạng thái cho tổng đúng với dashboard. Tra được giao dịch trên phiếu của hộ đã chuyển đi. |
| TP-05 | Khi triển khai v2.0, xác nhận thu tiền điện lưu giao dịch theo đúng phiếu và nguồn thông báo. Số liệu thu hộ dịch vụ tăng đúng số tiền nhận; thống kê đóng góp giữ nguyên. |
| TP-06 | Phiếu chưa thu có số gốc 250.000 đồng được điều chỉnh còn 220.000 đồng khi có lý do. Tra lại đủ giá trị trước/sau, người và thời điểm sửa. Sinh lại giữ nguyên hai giá trị. Xác nhận 100.000 đồng bị từ chối, xác nhận đủ 220.000 đồng thành công. Phát hiện sai lệch sau thu ghi được nội dung đối soát và giữ giao dịch đã xác nhận. |
| TP-07 | Hủy phiếu sai hộ, loại phí hoặc kỳ giữ lại phiếu sai cùng lý do và khóa của nó. Nếu tổ hợp đúng chưa có, lập được phiếu theo tổ hợp đúng. Sinh lại tổ hợp đã hủy chỉ ghi nhận phiếu hiện hữu, thao tác thu phiếu hủy bị từ chối. |

## 8. Các thay đổi ảnh hưởng đến ERD

| Nhóm đối tượng | Dữ liệu, quan hệ và ràng buộc cần thể hiện |
| --- | --- |
| Căn hộ, hộ khẩu, khoảng ở | Căn có mã duy nhất và diện tích. Hộ có mã duy nhất. Căn và hộ liên kết qua **Khoảng ở** có ngày vào/ra; một căn có nhiều khoảng theo lịch sử và tối đa một khoảng hiệu lực tại một mốc. Phiếu tham chiếu hộ để tra được kể cả khi kết thúc khoảng ở. |
| Nhân khẩu, thành viên, biến động | **Thành viên hộ** liên kết hộ và nhân khẩu, có hiệu lực và vai trò/chủ hộ. **Biến động** lưu loại, người/hộ liên quan, ngày hiệu lực, người ghi và lý do. **Tạm trú/tạm vắng** lưu khoảng thời gian và lý do, có thể dùng loại biến động chuyên biệt. Cần hỗ trợ tra hộ và chủ hộ tại ngày trong quá khứ. |
| Lịch sử diện tích và cấu hình giá | Một căn có nhiều phiên bản diện tích theo thời gian. Đơn giá được lập theo loại phí hoặc loại xe và có hiệu lực theo khoảng `[từ ngày, đến ngày)`. Các khoảng của cùng căn hoặc cùng cấu hình giá không chồng lấn. Khi sinh bù, chọn bản ghi tại mốc xét của kỳ. Phiếu lưu bản chụp dữ liệu đã dùng và số tiền lúc tạo. |
| Loại khoản, kỳ hoặc đợt và phiếu thu | Loại khoản phân biệt phí bắt buộc, đóng góp tự nguyện và thu hộ. Kỳ có loại tháng/năm/đợt cùng định danh duy nhất theo loại. Mỗi **phiếu phải thu** gắn đúng một hộ, một loại phí và một kỳ. Tổ hợp ba khóa là duy nhất, kể cả khi hủy. Phiếu lưu hạn, trạng thái, căn cứ tính, số tiền gốc và số tiền phải thu hiện hành. Quá hạn có thể suy từ hạn và trạng thái phiếu. |
| Quỹ, đợt và đóng góp | Một **quỹ** có nhiều **đợt**; đợt có mã, ngày mở/kết thúc, trạng thái. **Đóng góp thực nhận** liên kết hộ–đợt, số tiền, người và ngày thu. Theo đề xuất v1.0, một bản ghi thực nhận mỗi hộ–đợt. Dữ liệu này phục vụ thống kê tham gia và tổng thực góp riêng với phiếu công nợ. |
| Thanh toán, điều chỉnh, lần sinh | Một phiếu có tối đa một **ghi nhận thanh toán** với số tiền thực nhận, ngày và người xác nhận. Một phiếu có thể có nhiều bản ghi **điều chỉnh hoặc đối soát**, gồm loại thao tác, lý do, người và thời điểm. Khi sửa hoặc hủy, lưu thêm trường đổi và giá trị trước/sau. **Lần sinh** và chi tiết lỗi lưu kỳ, nguồn tay/lịch, hộ, loại phí, kết quả, nguyên nhân và phiếu nếu có. |
| Đăng ký, tài khoản, hồ sơ cá nhân | **Yêu cầu đăng ký** có trạng thái duyệt và thông tin người xử lý, có thể dẫn đến một tài khoản. **Tài khoản BQT** có tên đăng nhập duy nhất, mật khẩu băm, trạng thái, quyền và hồ sơ cá nhân có thể chỉnh sửa. Các lần lập, thu và điều chỉnh tham chiếu tài khoản thực hiện. |
| Đăng ký xe và thông báo nhà cung cấp — v2.0 | Xe liên kết hộ qua các lần đăng ký có ngày bắt đầu/ngừng. Giữ loại xe cùng hiệu lực của đăng ký để tính lại theo tháng. **Thông báo nhà cung cấp** gắn dịch vụ và kỳ, có chi tiết hộ, mã đối chiếu và số tiền nguồn. Mỗi phiếu thu hộ tham chiếu chi tiết thông báo đã dùng và vẫn tra được nguồn gốc khi có bản đính chính. |

