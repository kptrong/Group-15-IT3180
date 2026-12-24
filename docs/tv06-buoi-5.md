# TV06 · Buổi 5 · Thu phí và truy vết nguồn

Căn cứ: phiếu giao việc TV06 Buổi 5 (trang 9), kịch bản trang 3, [biên bản Buổi 4](nghiem-thu-buoi-4.md), [quy tắc thu phí](tv06-thu-phi.md). Truy vấn bằng chứng: [`docs/demo/tv06-buoi-5-bang-chung.sql`](demo/tv06-buoi-5-bang-chung.sql).

## Bản kiểm thử

| Mục | Giá trị |
| --- | --- |
| SHA nghiệm thu (TV01 gửi) | `________` |
| Máy, JDK, Maven, MySQL | `________` |
| Migration cuối (`flyway_schema_history`) | `V8` hoặc `________` |
| Người chạy | Hồng Nguyễn (TV06) |

**Lưu ý so với Buổi 4.** Buổi 4 nghiệm thu ở `179f289`. Sau đó `main` thêm V5–V8 (cổng cư dân, khai nộp tiền). Từ V8, số đã nhận đọc qua view `tong_thanh_toan_phieu`, gộp `thanh_toan_phieu` và `giao_dich_nop_tien` đã duyệt; `PaymentActions.confirm()` ghi vào `giao_dich_nop_tien` khi phiếu đã nhận một phần. Vì vậy ca "đúng một giao dịch" phải đếm cả hai bảng (truy vấn 2), không chỉ `thanh_toan_phieu`.

## V2.0 · Kỳ 12/2026 · Hộ `BM-B4-A`

Đầu vào nhận từ TV04 (mã thông báo, ID dòng nguồn) và TV05 (ID phiếu). Thu ngày `__/12/2026`.

| Bước | Thao tác | Mong đợi | Thực tế | Trạng thái |
| --- | --- | --- | --- | --- |
| 1 | `/thu-phi?ky=2026-12&ho=BM-B4-A` trước khi thu | 4 phiếu `CHUA_THU`: điện 450.000, nước 120.000, internet 200.000, gửi xe 1.340.000 | | |
| 2 | Mở phiếu điện | 450.000 đồng, mã `B4-DIEN-1226`, dòng nguồn ID `__` | | |
| 3 | **Xác nhận đã thu** | Phiếu `DA_THU`, đã nhận 450.000, có ngày và người ghi nhận | | |
| 4 | Gửi lại form xác nhận lần hai | Báo "đã thu trước đó", không ghi thêm | | |
| 5 | Truy vấn 2 | Phiếu điện: `so_giao_dich = 1`, `tong_thu = 450000`; ba phiếu còn lại 0 | | |
| 6 | Mở lại chi tiết phiếu điện | Vẫn còn mã thông báo và dòng nguồn | | |
| 7 | `/thu-phi/doi-soat?ky=2026-12` | Đã thu hộ 450.000; thu hộ chưa thu 320.000; phí xe chưa thu 1.340.000; **Khớp** | | |

| ID phiếu | Loại | Số tiền | Trạng thái sau thu | ID giao dịch |
| ---: | --- | ---: | --- | --- |
| | Điện | 450.000 | Đã thu | `PT-__` |
| | Nước | 120.000 | Chưa thu | |
| | Internet | 200.000 | Chưa thu | |
| | Gửi xe | 1.340.000 | Chưa thu | |

## V1.0 · Kỳ 12/2026 · Hộ `BM-H01` (schema riêng)

| Bước | Thao tác | Mong đợi | Thực tế | Trạng thái |
| --- | --- | --- | --- | --- |
| 1 | Thu phiếu `QL` | 525.000 đồng, `DA_THU` | | |
| 2 | `/thu-phi/dong-gop` → đợt quỹ → ghi `BM-H01` 50.000 | Ghi được; ghi lại báo "đã có" | | |
| 3 | `/thu-phi/doi-soat?ky=2026-12` | Đã thu 525.000; còn phải thu 750.000 (`DV`) | | |
| 4 | **Thống kê đóng góp** | 50.000 / 1 lượt / 1 hộ, tách khỏi công nợ | | |

## Bàn giao

- **TV07:** kỳ 12/2026, `BM-B4-A`, ID phiếu điện, thực nhận 450.000, ngày thu, danh sách phiếu còn phải thu, ảnh lần thu lặp; ba số V1.0 (525.000 / 750.000 / 50.000).
- **TV01:** bảng trên, ảnh trước/sau, kết quả truy vấn 2 và 3, SHA.

## Khi số liệu lệch

Lọc đúng hộ và kỳ, lần ngược: dòng thông báo (TV04) → phiếu (TV05) → giao dịch thu (TV06). Ghi bước đầu tiên sai lệch và giao đúng người sửa.
