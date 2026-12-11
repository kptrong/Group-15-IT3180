# Bàn giao TV02 cho TV07 — số liệu cư trú

TV02 cung cấp API đã đăng nhập để TV07 đọc số liệu tổng hợp theo ngày:

```http
GET /api/cu-tru/tong-quan?asOf=2026-12-08
```

Bỏ `asOf` để dùng ngày hiện tại theo giờ Việt Nam. Kết quả JSON có các trường:

| Trường | Cách đếm |
| --- | --- |
| `totalResidentProfiles` | Tổng hồ sơ nhân khẩu đang lưu, gồm cả người đã rời hộ vì hồ sơ lịch sử được giữ lại. Không phải số người đang cư trú tại ngày lọc. |
| `activeHouseholdLinks` | Số liên kết hộ–nhân khẩu hiệu lực tại ngày lọc; gồm chủ hộ và thành viên. |
| `activeHeads` | Số liên kết có vai trò `CHU_HO` hiệu lực tại ngày lọc. |
| `residentsInOccupiedHouseholds` | Số nhân khẩu riêng biệt có liên kết hộ hiệu lực và hộ đó có khoảng ở hiệu lực trên một căn tại cùng ngày. |
| `activeTemporaryResidenceRecords` | Số hồ sơ tạm trú hiệu lực tại ngày lọc. Đếm hồ sơ, không đếm người duy nhất. |
| `activeTemporaryAbsenceRecords` | Số hồ sơ tạm vắng hiệu lực tại ngày lọc. Đếm hồ sơ, không đếm người duy nhất. |
| `residentsWithActiveResidenceRecord` | Số nhân khẩu riêng biệt có ít nhất một hồ sơ tạm trú/tạm vắng hiệu lực tại ngày lọc. |

Tất cả khoảng ngày dùng `[tu_ngay, den_ngay)`: ngày bắt đầu được tính, ngày kết thúc không được tính. `den_ngay = null` nghĩa là chưa kết thúc. Tạm vắng không làm mất liên kết hộ hoặc loại người khỏi số liên kết hộ, theo QD-02.

Chi tiết lịch sử một người lấy tại `GET /api/cu-tru/nhan-khau/{id}` để đọc hồ sơ và `GET /cu-tru/nhan-khau/{id}?asOf=YYYY-MM-DD` để xem trạng thái tại mốc ngày trong giao diện. Giao diện tra được vai trò chủ hộ/thành viên, căn hộ hộ đang ở và hồ sơ tạm trú/tạm vắng hiệu lực tại ngày đó.

Các số liệu dashboard là số liệu báo cáo. TV07 nên dùng API tổng hợp để hiển thị tổng; không tự cộng danh sách phân trang hoặc cộng các số đếm có thể trùng người.
