# Bàn giao TV02 — Buổi 4

## Phạm vi theo hướng dẫn

TV02 chuẩn bị cư dân giả để TV03 tạo hộ BM-B4-A, kiểm tra tra cứu theo số định danh, hồi quy tạm vắng tại ngày hiệu lực và phối hợp xác nhận lịch sử thành viên hộ. Vai trò chủ hộ và việc tạo hộ thuộc TV03.

## Hồ sơ giả có sẵn

Migration `V2__resident_demo_data.sql` nạp ba cư dân giả bằng `INSERT IGNORE`:

| Vai trò gợi ý | Họ tên | Số định danh giả | Ghi chú |
|---|---|---|---|
| Chủ hộ BM-B4-A | Nguyễn Minh An | `990000000001` | Hồ sơ đầy đủ để chọn làm chủ hộ |
| Dự phòng | Trần Thu Hà | `990000000002` | Hồ sơ giả độc lập |
| Ca thiếu dữ liệu tùy chọn | Lê Gia Bảo | `990000000003` | Không có số điện thoại; chỉ dùng nếu TV03 xác nhận đây là dữ liệu thiếu phù hợp với biểu mẫu hộ |

ID nhân khẩu do database tự cấp, không cố định giữa các database. TV03 phải dùng ID được trả về lúc tra cứu, không dựa vào ID ví dụ trong tài liệu.

## Ca TV02 cần thực hiện trên database thử

1. Chạy ứng dụng để Flyway áp dụng migration, đăng nhập và mở **Cư trú**.
2. Tìm `990000000001`; mở kết quả và ghi lại ID cùng tên hiển thị. Tải lại trang rồi tra lại để xác nhận hồ sơ còn trong database.
3. Gửi ID thật, tên Nguyễn Minh An và số định danh giả cho TV03 để tạo BM-B4-A ở căn B4-402, hiệu lực từ `2026-11-20`.
4. Sau khi TV03 tạo hộ và thành viên, ghi nhận ID hộ thật. Trên hồ sơ Nguyễn Minh An, tạo một hồ sơ **Tạm vắng** từ `2026-12-02` đến `2026-12-05`, lý do `Ca kiểm thử TV02 Buổi 4`, liên kết BM-B4-A nếu biểu mẫu cho phép.
5. Tra lịch sử tại `2026-12-04`: hồ sơ tạm vắng phải xuất hiện; thành viên/hộ BM-B4-A vẫn phải xuất hiện.
6. Tra đúng ngày kết thúc `2026-12-05`: hồ sơ tạm vắng không còn hiệu lực; liên kết thành viên hộ vẫn còn hiệu lực. Danh sách lịch sử đầy đủ vẫn giữ bản ghi tạm vắng đã kết thúc.
7. Mở lại hồ sơ sau tải lại trang để xác nhận tên, ID, hộ, vai trò và lịch sử vẫn tra được.

> Khoảng ngày là `[từ ngày, đến ngày)`: ngày bắt đầu được tính, ngày kết thúc không được tính. Tạm vắng không tự kết thúc hoặc xóa liên kết hộ.

## Đầu ra cần ghi khi bàn giao

- Tên cư dân giả, số định danh giả, ID nhân khẩu thực tế và đường dẫn hồ sơ.
- ID/mã hộ BM-B4-A do TV03 cung cấp, căn và ngày bắt đầu cư trú.
- Ngày tra trong khoảng và ngày kết thúc; kết quả tạm vắng và liên kết hộ tại từng ngày.
- Lỗi hoặc phần chưa xác nhận, đặc biệt nếu luồng tạo hộ của TV03 chưa có trong nhánh tích hợp.

## Đối chiếu repo hiện tại

- `GET /api/cu-tru/nhan-khau?q=990000000001` hỗ trợ tra theo ID, họ tên, số định danh hoặc điện thoại và trả `id`, `displayName`, `label`, `identityNumber`, `eligibleForHousehold`.
- `GET /api/cu-tru/nhan-khau/{id}` cho phép TV03 kiểm tra hồ sơ theo ID.
- Giao diện chi tiết cư dân có phần ghi hồ sơ tạm trú/tạm vắng và tra lịch sử tại ngày.
- `historyAt` áp dụng điều kiện ngày nửa mở cho cả hồ sơ cư trú lẫn thành viên hộ. Trạng thái tạm vắng được truy vấn riêng, không loại thành viên khỏi hộ.
- Giao diện tạo hộ và chọn chủ hộ của TV03 hiện đã có trên `main`. Có thể chạy các bước đầu-cuối trên cùng database thử; ID hộ và ID cư dân phải lấy từ lần chạy thực tế, không lấy ví dụ cố định trong tài liệu.
- Biên bản [nghiệm thu Buổi 4](nghiem-thu-buoi-4.md) ghi lại một lần chạy MySQL cụ thể, bao gồm cư dân được TV03 chọn và ca tạm vắng. Hướng dẫn [TV02 Buổi 5](tv02-buoi-5-handoff.md) tiếp tục ca tìm lại sau tải trang và yêu cầu bàn giao ảnh/log.
