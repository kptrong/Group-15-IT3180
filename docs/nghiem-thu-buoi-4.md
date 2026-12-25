# Nghiệm thu BlueMoon Buổi 4

## Bản kiểm thử

- Nhánh tích hợp `feature/buoi4-hoan-thien`, mã nguồn kiểm thử `179f289ca0019756ee587cb8256d27e567bcb93a`.
- Nền Buổi 3 ở `edcb657`. Nhánh tích hợp chứa [PR #17 của TV05](https://github.com/kptrong/Group-15-IT3180/pull/17) qua `75d5246`, phần chọn hộ của TV04 ở `b9b7cbd` và phần gửi xe, đối soát của TV07 ở `a110adf`.
- Kiểm thử ngày 19/12/2026 bằng JDK 17.0.21.1, Maven 3.9.16 và MySQL 8.0.46. `mvn verify` đạt **86/86**, không có lỗi hoặc ca bị bỏ qua. Đã cấp schema MySQL thử riêng cho từng bộ test yêu cầu MySQL.
- Kiểm tra nghiệp vụ qua các biểu mẫu và điểm truy cập HTTP thực của ứng dụng, dùng MySQL thử tách riêng cho V1.0, V2.0 và nâng cấp Flyway. Các ID dưới đây do database thử cấp.

## V2.0 · Kỳ 12/2026

Mở ứng dụng với profile `demo` để nạp danh mục TV04 và biểu phí TV07. Tạo nhân khẩu thử `990000009004` qua giao diện. Kết quả tra cứu trả ID **4**, tên **Nguyen An B4**. Dùng ID này làm chủ hộ `BM-B4-A` (**ID 1**) tại căn `B4-402` từ 20/11/2026.

| Nguồn | ID dòng thông báo | ID phiếu | Số tiền | Sau nghiệm thu |
| --- | ---: | ---: | ---: | --- |
| Nước `B4-NUOC-1226` | 2 | 1 | 120.000 đồng | Chưa thu |
| Internet `B4-NET-1226` | 3 | 2 | 200.000 đồng | Chưa thu |
| Gửi xe `XE` | | 3 | 1.340.000 đồng | Chưa thu |
| Điện `B4-DIEN-1226` | 1 | 4 | 450.000 đồng | Đã thu |

| Ca | Kết quả thực tế |
| --- | --- |
| Xem trước | Hiện dòng điện chưa đối chiếu. Số hàng kỳ thu, phiếu, lần sinh và chi tiết gửi xe giữ nguyên. |
| Sinh lần đầu | Tạo đúng ba phiếu hợp lệ cho nước, internet và gửi xe. Dòng điện với mã nguồn `CT-CHUA-KHOP` được báo cần xử lý. |
| Đối chiếu rồi sinh bù | Chọn `BM-B4-A` cho dòng điện. Giữ ID dòng, mã thông báo, mã hộ nguồn, kỳ và số tiền. Chỉ tạo phiếu điện ID 4. Ba phiếu trước giữ ID, số tiền, căn cứ và trạng thái. |
| Thu điện lặp | Gửi hai lần xác nhận thu ngày 01/12/2026. Lần hai trả đã thu trước đó. MySQL có đúng **một giao dịch 450.000 đồng**. Chi tiết phiếu sau thu còn mã `B4-DIEN-1226` và dòng nguồn ID 1. |
| Sinh lại sau khi cập nhật xe | Vẫn có bốn phiếu với cùng ID, số tiền, căn cứ và trạng thái trước lần sinh lại. |
| Đối soát | Trang báo **Khớp** với **450.000 đồng đã thu hộ**, **320.000 đồng thu hộ chưa thu** và **1.340.000 đồng phí gửi xe chưa thu**. |

### Các ca biên

- **TV02.** Hồ sơ được tạo qua giao diện với số định danh thử `990000009004`; tra cứu trả ID **4**, tên **Nguyen An B4**. TV03 dùng cư dân này làm chủ hộ của `BM-B4-A` (ID **1**). Hồ sơ tạm vắng từ 02/12 đến trước 05/12/2026: ngày 04/12 hiện hồ sơ hiệu lực, ngày 05/12 hết hiệu lực; cả hai ngày vẫn hiện liên kết chủ hộ và bản ghi còn trong lịch sử.
  - Biên bản hiện ghi nhận việc tạo và tra cứu cư dân, kết quả chọn chủ hộ và hai mốc tạm vắng. Lần tải lại màn hình sau khi lưu chưa được ghi riêng; ảnh chi tiết theo yêu cầu Buổi 5 cũng chưa được lưu trong repo. Cần bổ sung các bằng chứng này trên commit nghiệm thu trước khi đánh dấu đủ điều kiện bàn giao TV01.
- **TV03.** `HouseholdDayFourDatabaseTest` xác nhận hộ `BM-B4-B` rời căn `B4-403` ngày 01/01/2027. Tra trước ngày đó trả căn cũ. Sau khi `BM-B4-C` vào cùng căn, phiếu và thông báo đã phát hành vẫn thuộc `BM-B4-B`. [Dữ liệu bàn giao TV03](tv03-buoi-4.md)
- **TV04.** Nhập lại `B4-DIEN-1226` bị từ chối và chỉ còn một dòng nguồn của thông báo. Dòng ID 5 `B4-DIEN-TRUNG` vẫn chờ đối chiếu khi thử chọn cùng hộ, dịch vụ và kỳ. Dòng nước ID 4 `B4-NUOC-ZERO-0127` được lưu 0 đồng và được ghi kết quả `MIEN` khi sinh kỳ 01/2027.
- **TV07.** Hai xe máy `29B1-000.01`, `29B1-000.02` và ô tô `29A-000.03` bắt đầu gửi lần lượt 20/11, 05/12 và 10/12/2026. Xe `29B1-000.04` ngừng ngày 30/11 nên được loại. Khoảng chồng lấn và ngày ngừng trước ngày bắt đầu bị từ chối. Ngừng xe `29B1-000.02` ngay ngày bắt đầu vẫn tra được lịch sử và phiếu giữ nguyên căn cứ. `ParkingDatabaseTest` kiểm tra thêm mốc giá ngày 01, đăng ký đồng thời và ca đổi hộ hoặc loại xe trong tháng.

## V1.0 · Kỳ 12/2026

Tạo hộ `BM-H01` (**ID 1**) ở căn `302`, diện tích 75 m². Thiết lập giá và đợt góp quỹ trên giao diện, chạy trong schema thử riêng.

| Khoản | Kết quả thực tế |
| --- | --- |
| Phí quản lý `QL` | Phiếu ID 1, 75 × 7.000 = **525.000 đồng**, đã thu. |
| Phí dịch vụ `DV` | Phiếu ID 2, 75 × 10.000 = **750.000 đồng**, còn phải thu. |
| Đóng góp tự nguyện | Đợt `BM-B4-QUY-1226` **ID 2**, đúng một lượt thực góp **50.000 đồng**, hiển thị trong Thống kê đóng góp. |

Ca tài khoản TV01 trên schema V1.0 đạt qua luồng đăng ký, duyệt và kích hoạt tài khoản nghiệp vụ. Tài khoản này nhận HTTP 403 khi mở Cấp tài khoản và Thiết lập khoản thu. Sau khi sửa hồ sơ, tải lại thấy dữ liệu đã lưu. Mật khẩu hiện tại sai bị từ chối. Đổi mật khẩu hợp lệ, đăng xuất và đăng nhập lại bằng mật khẩu mới thành công. Mật khẩu cũ bị từ chối.

## Flyway

| Ca | Kết quả thực tế |
| --- | --- |
| Database trống | Lịch sử schema ghi thành công V1, V2, V3 và V4. Profile `demo` nạp hai tệp danh mục vào database thử và ghi lịch sử trong `flyway_demo_schema_history`. |
| Nâng cấp từ V3 | Chạy ứng dụng tại `45e5ced` để tạo V1–V3, rồi tạo hộ `BM-V3-A` ID 1 ở căn `V3-402` ID 1 từ 20/11/2026. Khởi động commit nghiệm thu trên cùng schema. Flyway áp dụng V4 thành công và API tại ngày 01/12/2026 vẫn trả căn V3-402 cho hộ cũ. |

## Kết luận

Các ca V1.0, V2.0 và nâng cấp Flyway đã đạt trên mã nguồn `179f289`. Ca kiểm thử tự động trên MySQL có đủ cấu hình và không có ca bị bỏ qua. Bản tích hợp sẵn sàng để TV01 review và merge. Commit ghi biên bản chỉ bổ sung tài liệu.
