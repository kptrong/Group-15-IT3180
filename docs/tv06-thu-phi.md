# TV06 · Thu phí và điều chỉnh phiếu

Căn cứ: phiếu giao việc TV06, `QD-06`, `QD-07`, `QD-08`, mục 4.2 và UC-03 trong [đặc tả](requirements.md), dữ liệu chung ở issue #2.

| Màn hình | Đường dẫn | Tuần |
| --- | --- | --- |
| Tra cứu phiếu (lọc hộ / kỳ / loại khoản thu / tình trạng) | `/thu-phi` | 1 |
| Chi tiết phiếu: thu, sửa, hủy, ghi sai lệch, lịch sử | `/thu-phi/{id}` | 2–3 |
| Ghi nhận đóng góp tự nguyện theo đợt | `/thu-phi/dong-gop` | 2 |
| Thống kê đóng góp (quỹ, nhiều đợt, khoảng ngày, hộ) | `/thu-phi/dong-gop/thong-ke` | 3 |
| Đối soát kỳ tháng và tổng đóng góp | `/thu-phi/doi-soat` | 4 |

Mã nguồn: `payment/PaymentSlips` (đọc, đối soát), `payment/PaymentActions` (thu, sửa, hủy, sai lệch), `payment/Contributions` (ghi và thống kê đóng góp), `web/PaymentController`.

## 1. Các mục đã chốt và căn cứ

| Mục | Kết quả | Căn cứ |
| --- | --- | --- |
| Chuyển trạng thái phiếu | Theo bảng ở mục 2 | `QD-06`, `QD-07`, `QD-08` trong đặc tả do trưởng nhóm viết. Trưởng nhóm sửa trực tiếp code TV06 ở PR #13 và #14 (khóa đồng thời khi ghi đóng góp, bộ lọc *Còn phải thu*, đối soát đọc cùng một thời điểm) và giữ nguyên các chuyển trạng thái |
| Mẫu phiếu từ TV05 | TV06 lấy số phải thu từ `so_tien_hien_hanh`, giữ `so_tien_goc` và `can_cu_goc` làm bản chụp. TV05 mở phiếu bên TV06 qua `/thu-phi/{id}` và `/thu-phi?ky=YYYY-MM` | `docs/tv05-sinh-phieu.md`, PR #11 và `MonthlyChargesIntegrationTest` (TV03 → TV04 → TV05 → TV06) |
| Đợt tự nguyện từ TV04 | Đợt là `ky_thu` loại `DOT` cùng `dot_dong_gop`, nhóm `TU_NGUYEN`, cách tính `THUC_GOP`. TV06 dùng mã đợt `TV04-QUY-202612` để đối chiếu | PR #10 của TV04 |
| Đối soát với TV07 | Màn **Thống kê** của TV07 dùng chung `PaymentSlips.reconcile()` với trang đối soát của TV06 | PR #6 và `docs/demo/tv07-day1.md` |
| Dữ liệu nghiệm thu chung | Hộ `BM-H01`, căn `302`, 75 m². Thu phiếu QL 525.000 đồng, giữ DV 750.000 đồng chưa thu, hộ chưa góp đợt tự nguyện. Kết quả: **đã thu 525.000**, **còn phải thu 750.000** | Issue #2. Đã chạy lại đúng luồng này với phiếu thật do TV05 sinh (mục 5) |

**Còn mở, cần trưởng nhóm xác nhận khi duyệt PR:**
- Quyền sửa, hủy và ghi sai lệch đang dành cho `CAP_TAI_KHOAN`. Trưởng nhóm giữ nguyên quy tắc này khi sửa `SecurityConfiguration` ở PR #13, nhưng chưa xác nhận bằng văn bản.
- Khôi phục phiếu hủy và hoàn tiền sau thu nằm ngoài v1.0 (`CXN-04`).
- Phiếu thu hộ quá hạn hiện không được đánh dấu quá hạn, theo `QD-08` chỉ áp dụng cho phiếu bắt buộc.

## 2. Bảng chuyển trạng thái phiếu

Trạng thái lưu trong `phieu_thu.trang_thai` chỉ có `CHUA_THU`, `DA_THU`, `DA_HUY`. **Quá hạn không lưu**, được suy ra khi đọc: phiếu nhóm `BAT_BUOC`, `CHUA_THU` và `han_nop < ngày đối chiếu` (giờ Việt Nam; đúng ngày hạn vẫn trong hạn).

| Từ trạng thái | Thao tác | Sang | Ghi dữ liệu | Quyền |
| --- | --- | --- | --- | --- |
| *(chưa có)* | TV05 sinh phiếu | `CHUA_THU` | `phieu_thu` | Hệ thống / BQT |
| `CHUA_THU` (kể cả quá hạn) | Xác nhận thu đủ | `DA_THU` | Phiếu chưa nhận đồng nào: 1 dòng `thanh_toan_phieu` (số tiền = `so_tien_hien_hanh`, `ngay_thu`, `xac_nhan_boi_id`, `ghi_luc`). Phiếu đã nhận một phần qua khai nộp (V8): 1 dòng `giao_dich_nop_tien` `NOI_BO`, `DA_DUYET` cho phần còn thiếu | Mọi tài khoản đã đăng nhập |
| `CHUA_THU` | Sửa số tiền / hạn / ghi chú | `CHUA_THU` | Cập nhật phiếu, **giữ `so_tien_goc`**; `dieu_chinh_phieu` loại `CHINH_SUA` với lý do, `truoc`, `sau` | `CAP_TAI_KHOAN` |
| `CHUA_THU` | Hủy (sai hộ / loại phí / kỳ) | `DA_HUY` | `dieu_chinh_phieu` loại `HUY` với lý do | `CAP_TAI_KHOAN` |
| `DA_THU` | Xác nhận thu lại | `DA_THU` | Không ghi; báo "đã thu trước đó" | — |
| `DA_THU` | Phát hiện sai sau thu | `DA_THU` | `dieu_chinh_phieu` loại `DOI_SOAT`; giữ nguyên tiền, trạng thái, giao dịch gốc | `CAP_TAI_KHOAN` |
| `DA_THU` | Sửa / hủy | — | **Từ chối (409)**, hướng dẫn dùng ghi sai lệch | — |
| `DA_HUY` | Thu / sửa / hủy | — | **Từ chối (409)**; phiếu hủy vẫn tra được | — |

**Chống ghi trùng.** Mỗi thao tác khóa dòng phiếu bằng `SELECT … FOR UPDATE` trong một giao dịch; `thanh_toan_phieu` có khóa chính `phieu_thu_id`. Từ V8, số đã nhận đọc qua view `tong_thanh_toan_phieu` (gộp `thanh_toan_phieu` và `giao_dich_nop_tien` đã duyệt), nên khi kiểm "đúng một giao dịch" phải đếm cả hai bảng. Thử 5 lần bấm đồng thời trên MySQL: đúng 1 lần thu được ghi, 4 lần còn lại trả "đã thu trước đó".

**Quyền.** Thu phí và ghi đóng góp: mọi tài khoản BQT. Sửa, hủy, ghi sai lệch: chỉ `CAP_TAI_KHOAN` (chặn ở `SecurityConfiguration`, tài khoản `NGHIEP_VU` nhận 403 và không thấy các form này).

## 3. Đóng góp tự nguyện

**Ghi nhận** (`/thu-phi/dong-gop`)
- TV06 chỉ ghi khi hộ thực sự góp: một dòng `dong_gop` cho mỗi hộ–đợt (khóa `uq_dong_gop_ho_dot`), số tiền nguyên đồng > 0 do hộ quyết định.
- Từ chối khi đợt đã `DONG`, ngày nhận ngoài `[ngay_mo, ngay_ket_thuc]` hoặc sau hôm nay, hoặc mã hộ không tồn tại. Gửi lặp cho cùng hộ–đợt trả "đã có", không tạo dòng thứ hai.
- Không sinh `phieu_thu` cho đóng góp, nên hộ chưa góp không có công nợ hay quá hạn.

**Thống kê** (`/thu-phi/dong-gop/thong-ke`, mục 4.2)
- Lọc theo quỹ, một hoặc nhiều đợt, khoảng ngày thu và hộ. Trường để trống là không lọc.
- Hiện tổng thực nhận, số lượt, số hộ đóng góp không trùng và chi tiết hộ, đợt, số tiền, ngày thu, người ghi nhận. Ba số tổng được cộng từ đúng danh sách chi tiết đang hiển thị.
- **Hộ chưa tham gia** là hộ đang ở tại mốc đối chiếu (hôm nay, hoặc ngày kết thúc lọc nếu sớm hơn) mà không có khoản góp trong phạm vi lọc. Danh sách chỉ phản ánh mức tham gia, không phải nợ.

## 4. Bàn giao cho TV07

| Dữ liệu | Nguồn | Quy tắc |
| --- | --- | --- |
| Đã thu | `tong_thanh_toan_phieu.so_tien_thuc_nhan` (gộp `thanh_toan_phieu` và `giao_dich_nop_tien` đã duyệt) | Gắn kỳ theo `phieu_thu.ky_thu_id`, không theo ngày thu |
| Công nợ | `phieu_thu.so_tien_hien_hanh`, `CHUA_THU`, nhóm `BAT_BUOC` | Phiếu hủy không tính |
| Quá hạn | Như công nợ và `han_nop < ngày đối chiếu` | Suy ra khi đọc. `reconcile()` trả về `overdue` và `overdueCount` |
| Thu hộ chưa thu | Như công nợ nhưng nhóm `THU_HO` | Tách riêng |
| Đóng góp | `dong_gop` theo `dot_id` | `Contributions.stats()`: tổng thực nhận, số lượt, số hộ không trùng |
| Lịch sử điều chỉnh | `dieu_chinh_phieu` | `DOI_SOAT` là sai lệch cần TV07 duyệt |

Trang `/thu-phi/doi-soat` so tổng tính bằng SQL với tổng cộng từ danh sách phiếu cùng kỳ (đọc trong cùng một thời điểm) và kiểm tra hai lỗi dữ liệu: phiếu `DA_THU` thiếu thanh toán, thanh toán gắn phiếu chưa thu hoặc đã hủy. TV07 mở **Thống kê** cùng kỳ để đối chiếu.

## 5. Chạy thử theo dữ liệu chung (issue #2)

Dùng phiếu thật do TV05 sinh, không cần SQL giả của TV06:

1. Chuẩn bị dữ liệu và sinh phiếu tháng 12/2026 theo `docs/tv05-sinh-phieu.md` (luồng TV03 → TV04 → TV05, hoặc nạp `src/test/resources/billing/tv05-december.sql`). Sinh mã `QL` và `DV`.
2. `/thu-phi?ky=2026-12&loai=QL` → mở phiếu `BM-H01 · QL` 525.000 đồng → **Xác nhận đã thu**. Bấm lại thì báo "đã thu trước đó".
3. `/thu-phi?ky=2026-12&trangThai=CON_PHAI_THU` → còn phiếu `DV` 750.000 đồng.
4. `/thu-phi/doi-soat?ky=2026-12` → **đã thu 525.000**, **còn phải thu 750.000**, báo *Khớp*. Màn **Thống kê** của TV07 cùng kỳ cho cùng hai số.
5. `/thu-phi/dong-gop/thong-ke` → hộ `BM-H01` nằm trong *Hộ chưa tham gia*, tổng thực nhận 0, công nợ ở bước 4 không đổi.

Kết quả trên đã được chạy lại trên MySQL 8 với code TV05 và TV06 hiện tại.

### Dữ liệu giả riêng của TV06 (tùy chọn)

`docs/demo/tv06-tuan1.sql` và `docs/demo/tv06-dong-gop.sql` dùng mã `TV06-H01…03`, `TV06_QL`, `TV06_DIEN`, `TV06_QUY` để tái hiện nhanh các ca quá hạn, hủy và thu hộ. Script của TV04 (`tv04_buoi1.sql`) và TV07 (`tv07-day1.sql`) đều tạo kỳ 12/2026 bằng `INSERT` thường, nên hai script này không chạy chung một database được, và cũng báo trùng kỳ nếu chạy sau TV06. Script TV06 bỏ qua kỳ đã có, nên hãy chạy **sau** script của TV04 hoặc TV07, hoặc chạy trên database riêng.

Kết quả mong đợi khi chỉ có dữ liệu giả TV06, đối chiếu ngày 08/12/2026:

| Bộ lọc `/thu-phi` | Số phiếu | Đã thu | Bắt buộc còn phải thu | Thu hộ chưa thu | Hủy |
| --- | ---: | ---: | ---: | ---: | ---: |
| Mã hộ `tv06-h01` | 2 | 525.000 | 525.000 | 0 | 0 |
| Mã hộ `TV06-H02` | 2 | 0 | 420.000 | 450.000 | 0 |
| Loại `TV06_QL`, tình trạng *Quá hạn* | 1 (TV06-H02, 11/2026) | 0 | 420.000 | 0 | 0 |

## 6. Kịch bản trình bày (Tuần 4)

**Luồng xác nhận thu**: làm theo mục 5, bước 2 đến 4.

**Ca điều chỉnh mẫu** (đăng nhập `CAP_TAI_KHOAN`)
1. Mở phiếu `BM-H01 · DV` → *Sửa phiếu*: 750.000 → 700.000, lý do "Ban quản trị giảm 50.000 đồng theo biên bản". Lịch sử hiện trước/sau, số tiền gốc vẫn 750.000. Đối soát còn phải thu 700.000.
2. Mở phiếu `BM-H01 · QL` (đã thu) → không có *Hủy*; *Ghi nhận sai lệch* "Hộ báo nộp thừa" → tiền và trạng thái giữ nguyên.
3. Với dữ liệu giả TV06: phiếu `TV06-H03` 12/2026 đã hủy không có nút thu hoặc sửa.

**Đóng góp**: `/thu-phi/dong-gop` → đợt `TV04-QUY-202612` → ghi `BM-H01` 50.000 đồng. Ghi lại thì báo "đã có". Sang **Thống kê đóng góp**: tổng 50.000, 1 lượt, 1 hộ, `BM-H01` không còn trong *Hộ chưa tham gia*, còn phải thu không đổi.

**Kiểm tra quyền và đăng xuất**
- Đăng nhập tài khoản `NGHIEP_VU` (cấp qua *Cấp tài khoản*): thu được, không thấy form sửa/hủy; gửi POST `/thu-phi/{id}/huy` trực tiếp → 403.
- Đăng xuất rồi bấm *Back* và gửi lại form thu → bị chuyển về trang đăng nhập, không ghi gì.

## 7. Kiểm thử

- `PaymentSlipsTest`: chuẩn hóa bộ lọc (gồm loại khoản thu và *Còn phải thu*), tổng tiền, đối soát, kiểm tra số tiền và lý do.
- `ContributionStatsTest`: ví dụ 4.2 (175.000 đồng / 3 lượt / 2 hộ), chuẩn hóa bộ lọc, khoảng ngày ngược.
- `PaymentControllerTest`: chưa đăng nhập; thiếu CSRF; thu và thu lặp; phiếu hủy không thu được (409); `NGHIEP_VU` bị 403 khi sửa/hủy/ghi sai lệch; quản trị sửa/hủy; phiếu không tồn tại (404); thao tác sau đăng xuất; đối soát; bộ lọc loại khoản thu; thống kê đóng góp.
- Đã chạy trên MySQL 8 (ngoài Maven): 28 ca của service ở bản đầu, và 19 ca tích hợp với code TV05 hiện tại, gồm luồng issue #2, bộ lọc loại khoản thu, ví dụ 4.2 qua `Contributions.stats()`, lọc quỹ, khoảng ngày, hộ, hộ chưa tham gia, đóng góp không làm tăng công nợ.
