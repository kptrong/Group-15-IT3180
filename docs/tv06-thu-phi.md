# TV06 · Thu phí và điều chỉnh phiếu

Nhánh: `feature/payment-collection`. Căn cứ: phiếu giao việc TV06, `QD-06`, `QD-07`, `QD-08` trong [đặc tả](requirements.md).

| Màn hình | Đường dẫn | Tuần |
| --- | --- | --- |
| Tra cứu phiếu (lọc hộ / kỳ / tình trạng) | `/thu-phi` | 1 |
| Chi tiết phiếu: thu, sửa, hủy, ghi sai lệch, lịch sử | `/thu-phi/{id}` | 2–3 |
| Đóng góp tự nguyện theo đợt | `/thu-phi/dong-gop` | 2 |
| Đối soát kỳ tháng và tổng đóng góp | `/thu-phi/doi-soat` | 4 |

Mã nguồn: `payment/PaymentSlips` (đọc, đối soát), `payment/PaymentActions` (thu, sửa, hủy, sai lệch), `payment/Contributions` (đóng góp), `web/PaymentController`.

## 1. Bảng chuyển trạng thái phiếu (đề xuất, cần TV05 và trưởng nhóm chốt)

Trạng thái lưu trong `phieu_thu.trang_thai` chỉ có `CHUA_THU`, `DA_THU`, `DA_HUY`. **Quá hạn không lưu**, được suy ra khi đọc: phiếu nhóm `BAT_BUOC`, `CHUA_THU` và `han_nop < ngày đối chiếu` (giờ Việt Nam; đúng ngày hạn vẫn trong hạn).

| Từ trạng thái | Thao tác | Sang | Ghi dữ liệu | Quyền |
| --- | --- | --- | --- | --- |
| *(chưa có)* | TV05 sinh phiếu | `CHUA_THU` | `phieu_thu` | Hệ thống / BQT |
| `CHUA_THU` (kể cả quá hạn) | Xác nhận thu đủ | `DA_THU` | 1 dòng `thanh_toan_phieu`: số tiền = `so_tien_hien_hanh`, `ngay_thu`, `xac_nhan_boi_id`, `ghi_luc` | Mọi tài khoản đã đăng nhập |
| `CHUA_THU` | Sửa số tiền / hạn / ghi chú | `CHUA_THU` | Cập nhật phiếu, **giữ `so_tien_goc`**; `dieu_chinh_phieu` loại `CHINH_SUA` với lý do, `truoc`, `sau` | `CAP_TAI_KHOAN` |
| `CHUA_THU` | Hủy (sai hộ / loại phí / kỳ) | `DA_HUY` | `dieu_chinh_phieu` loại `HUY` với lý do | `CAP_TAI_KHOAN` |
| `DA_THU` | Xác nhận thu lại | `DA_THU` | Không ghi; báo "đã thu trước đó" | — |
| `DA_THU` | Phát hiện sai sau thu | `DA_THU` | `dieu_chinh_phieu` loại `DOI_SOAT`; giữ nguyên tiền, trạng thái, giao dịch gốc | `CAP_TAI_KHOAN` |
| `DA_THU` | Sửa / hủy | — | **Từ chối (409)**, hướng dẫn dùng ghi sai lệch | — |
| `DA_HUY` | Thu / sửa / hủy | — | **Từ chối (409)**; phiếu hủy vẫn tra được | — |

**Chống ghi trùng.** Mỗi thao tác khóa dòng phiếu bằng `SELECT … FOR UPDATE` trong một giao dịch; `thanh_toan_phieu` có khóa chính `phieu_thu_id`. Đã thử 5 lần bấm đồng thời trên MySQL: đúng 1 lần thu được ghi, 4 lần còn lại trả "đã thu trước đó".

**Quyền (đề xuất).** Thu phí và ghi đóng góp: mọi tài khoản BQT. Sửa, hủy, ghi sai lệch: chỉ `CAP_TAI_KHOAN` (chặn ở `SecurityConfiguration`, tài khoản `NGHIEP_VU` nhận 403 và không thấy các form này).

**Cần chốt:** khôi phục phiếu hủy và hoàn tiền sau thu (ngoài v1.0, `CXN-04`); thu hộ quá hạn có được đánh dấu quá hạn không (hiện tại: không).

## 2. Ghi nhận đóng góp tự nguyện (cần TV04 xác nhận)

- Đợt do TV04 tạo (`ky_thu` loại `DOT` + `dot_dong_gop`). TV06 chỉ ghi khi hộ thực sự góp: một dòng `dong_gop` cho mỗi hộ–đợt (khóa `uq_dong_gop_ho_dot`), số tiền nguyên đồng > 0 do hộ quyết định.
- Từ chối khi đợt đã `DONG`, ngày nhận ngoài `[ngay_mo, ngay_ket_thuc]` hoặc sau hôm nay, hoặc mã hộ không tồn tại. Gửi lặp cho cùng hộ–đợt trả "đã có", không tạo dòng thứ hai.
- Không sinh `phieu_thu` cho đóng góp, nên hộ chưa góp không có công nợ hay quá hạn.

## 3. Bàn giao cho TV07

| Dữ liệu | Nguồn | Quy tắc |
| --- | --- | --- |
| Đã thu | `thanh_toan_phieu.so_tien_thuc_nhan` của phiếu `DA_THU` | Gắn kỳ theo `phieu_thu.ky_thu_id`, không theo ngày thu |
| Công nợ | `phieu_thu.so_tien_hien_hanh`, `CHUA_THU`, nhóm `BAT_BUOC` | Phiếu hủy không tính |
| Quá hạn | Như công nợ và `han_nop < ngày đối chiếu` | Suy ra khi đọc |
| Thu hộ chưa thu | Như công nợ nhưng nhóm `THU_HO` | Tách riêng |
| Đóng góp | `dong_gop` theo `dot_id` | Tổng thực nhận, số lượt, số hộ không trùng |
| Lịch sử điều chỉnh | `dieu_chinh_phieu` | `DOI_SOAT` là sai lệch cần TV07 duyệt |

`PaymentSlips.reconcile(kỳ, ngày)` tính các tổng này bằng SQL; trang `/thu-phi/doi-soat` so với tổng cộng từ danh sách phiếu và kiểm tra hai lỗi dữ liệu: phiếu `DA_THU` thiếu thanh toán, thanh toán gắn phiếu chưa thu/đã hủy. TV07 mở **Thống kê** cùng kỳ để đối chiếu.

## 4. Chạy thử với dữ liệu giả

1. Tạo database demo mới, chạy ứng dụng theo [README](../README.md).
2. Trong MySQL ở thư mục gốc repo: `USE <database_demo>;` rồi `SOURCE docs/demo/tv06-tuan1.sql;` và `SOURCE docs/demo/tv06-dong-gop.sql;` (mỗi file một lần).
3. Đăng nhập bằng tài khoản quản trị đầu tiên (`CAP_TAI_KHOAN`). Kết quả mong đợi khi đối chiếu ngày 08/12/2026, trước khi thao tác:

| Bộ lọc `/thu-phi` | Số phiếu | Đã thu | Bắt buộc còn phải thu | Thu hộ chưa thu | Hủy |
| --- | ---: | ---: | ---: | ---: | ---: |
| Không lọc | 5 | 525.000 | 945.000 | 450.000 | 1 |
| Kỳ `2026-12` | 3 | 0 | 525.000 | 450.000 | 1 |
| Tình trạng *Quá hạn* | 1 (TV06-H02, 11/2026) | 0 | 420.000 | 0 | 0 |
| Mã hộ `tv06-h01` | 2 | 525.000 | 525.000 | 0 | 0 |

## 5. Kịch bản trình bày (Tuần 4)

**Luồng xác nhận thu**
1. `/thu-phi` → lọc *Quá hạn* → mở phiếu TV06-H02 11/2026 (420.000 đ).
2. *Xác nhận đã thu* → thông báo "Đã ghi nhận thu đủ"; mục *Lần thu* hiện số tiền, ngày, người xác nhận, thời điểm ghi.
3. Bấm lại (hoặc F5 gửi lại form) → "Phiếu đã được thu trước đó"; `/thu-phi/doi-soat?ky=2026-11` vẫn đã thu 945.000 đ, không tăng.

**Ca điều chỉnh mẫu**
1. Mở phiếu TV06-H01 12/2026 → *Sửa phiếu*: 525.000 → 500.000, lý do "Ban quản trị giảm 25.000 đ theo biên bản". Lịch sử hiện trước/sau, số tiền gốc vẫn 525.000.
2. Mở phiếu TV06-H03 12/2026 (đã hủy) → không có nút thu/sửa.
3. Mở phiếu TV06-H01 11/2026 (đã thu) → *Hủy* không có; *Ghi nhận sai lệch* "Hộ báo nộp thừa" → tiền và trạng thái giữ nguyên.

**Đóng góp**: `/thu-phi/dong-gop` → đợt TV06-QUY-202612 → ghi TV06-H03 25.000 đ → tổng 125.000 đ, 2 lượt, 2 hộ. Ghi lại TV06-H03 → "đã có", không cộng thêm.

**Kiểm tra quyền và đăng xuất**
- Đăng nhập tài khoản `NGHIEP_VU` (cấp qua *Cấp tài khoản*): thu được, không thấy form sửa/hủy; gửi POST `/thu-phi/{id}/huy` trực tiếp → 403.
- Đăng xuất rồi bấm *Back* và gửi lại form thu → bị chuyển về trang đăng nhập, không ghi gì.

## 6. Kiểm thử

- `PaymentSlipsTest`: chuẩn hóa bộ lọc, tổng tiền, đối soát, kiểm tra số tiền và lý do.
- `PaymentControllerTest`: chưa đăng nhập; thiếu CSRF; thu và thu lặp; phiếu hủy không thu được (409); `NGHIEP_VU` bị 403 khi sửa/hủy/ghi sai lệch; quản trị sửa/hủy; phiếu không tồn tại (404); thao tác sau đăng xuất; trang đối soát.
- Đã chạy thử trên MySQL 8.0 (ngoài Maven) 28 ca nghiệm thu của service, gồm: thu đúng số tiền/ngày/người, thu lặp và 5 lần bấm đồng thời, sửa giữ số gốc kèm lịch sử, hủy, sai lệch giữ nguyên tiền, đối soát khớp danh sách, ví dụ đặc tả 4.2 (175.000 đ / 3 lượt / 2 hộ), đóng góp không làm tăng công nợ, đợt đã đóng.
