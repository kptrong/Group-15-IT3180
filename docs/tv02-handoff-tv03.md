# Bàn giao TV02 cho TV03 — tra cứu nhân khẩu

## API chọn nhân khẩu

- `GET /api/cu-tru/nhan-khau?q=<từ khóa>&householdId=<id>` trả tối đa 100 kết quả JSON, cần đăng nhập.
- Tìm theo ID (`1` hoặc `#1`), họ tên, số định danh hoặc điện thoại; chuỗi tìm kiếm bỏ khoảng trắng đầu/cuối.
- Mỗi kết quả có `id`, `displayName`, `label`, `identityNumber` và `eligibleForHousehold`.
- `label` có dạng `#<id> · <họ tên> · <số định danh>`; nếu chưa có số định danh, phần cuối được bỏ.
- Khi truyền `householdId`, cư dân không có liên kết thành viên hiệu lực ở hộ khác được đánh dấu đủ điều kiện. Liên kết cùng hộ vẫn có thể được chọn để TV03 xử lý đổi vai trò.
- `GET /api/cu-tru/nhan-khau/{id}` trả hồ sơ theo ID để kiểm tra lại trước khi ghi liên kết.

## Ví dụ với dữ liệu minh họa

Sau khi Flyway chạy V2, tra theo số định danh giả:

```http
GET /api/cu-tru/nhan-khau?q=990000000001
```

Kết quả mẫu (ID được cấp tự động nên thay đổi tùy cơ sở dữ liệu):

```json
[
  {
    "id": 1,
    "displayName": "Nguyễn Minh An",
    "label": "#1 · Nguyễn Minh An · 990000000001",
    "identityNumber": "990000000001",
    "eligibleForHousehold": true
  }
]
```

Mẫu demo chỉ dùng danh tính hư cấu. TV03 vẫn phải kiểm tra lại ID và ràng buộc trong giao dịch tạo/cập nhật liên kết; cờ đủ điều kiện là dữ liệu tra cứu tại thời điểm gọi, không thay thế kiểm tra ghi.

## Ràng buộc dữ liệu đã thống nhất với ERD

- `nhan_khau.id` là ID kỹ thuật ổn định; `so_dinh_danh` duy nhất khi có giá trị. Số định danh được trim và chuyển chữ hoa trước khi lưu.
- Họ tên là bắt buộc. Lịch sử hồ sơ, hộ và giao dịch tham chiếu không bị xóa cứng qua giao diện.
- `thanh_vien_ho` dùng khoảng `[tu_ngay, den_ngay)`; một cư dân không được có liên kết hiệu lực đồng thời ở hai hộ khác nhau. Vai trò chủ hộ/thành viên thuộc TV03.
- Hồ sơ tạm trú/tạm vắng dùng cùng quy ước ngày hiệu lực; ngày kết thúc phải lớn hơn ngày bắt đầu.
