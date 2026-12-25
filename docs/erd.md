# BlueMoon — Thiết kế cơ sở dữ liệu, Buổi 2

## 1. Phạm vi và quy ước

Thiết kế dựa trên [đặc tả BlueMoon](requirements.md), nhất là các quy tắc QD-01 đến QD-08. v1.0 gồm tài khoản, cư trú, phí bắt buộc và đóng góp. v2.0 bổ sung phương tiện, gửi xe và thu hộ điện, nước, internet. Phí năm và sinh theo lịch dùng chung mô hình kỳ và phiếu khi bật phần mở rộng.

- **Nền tảng thiết kế** là MySQL 8.4 với InnoDB và `utf8mb4`. Mã nghiệp vụ như mã hộ, mã căn, biển số và tên đăng nhập được chuẩn hóa trước khi so sánh và lưu. Dùng cùng quy tắc đối chiếu cho cột và khóa tương ứng.
- **Quy ước từ điển.** `PK` là khóa chính, `FK` là khóa ngoại, `UQ(...)` là ràng buộc duy nhất. `?` đánh dấu cột cho phép `NULL`; các cột khác là `NOT NULL`. Dùng `BIGINT UNSIGNED` cho khóa định danh và các khóa ngoại cùng loại. Cột `id` được cấp tự động; khóa dùng chung với bảng cha nhận giá trị từ bảng cha.
- **Đơn vị.** Số tiền phải thu và thực nhận dùng `DECIMAL(16,0)` theo VND. Diện tích dùng `DECIMAL(10,2)` theo m². Đơn giá thông thường dùng `DECIMAL(17,4)`. Làm tròn kết quả tính phí đến đồng ở bước lập phiếu. Dùng `DATE` cho mốc ngày nghiệp vụ theo `Asia/Ho_Chi_Minh` và `DATETIME(3)` theo UTC cho thời điểm thao tác.
- **Thời gian hiệu lực.** Khoảng cư trú, thành viên, diện tích và giá dùng `[tu_ngay, den_ngay)`. `den_ngay = NULL` biểu thị chưa kết thúc. Đăng ký gửi xe tính cả ngày cuối còn gửi và cho phép gửi đúng một ngày. Đợt đóng góp dùng ngày mở và ngày kết thúc tính cả hai đầu. Khóa ngoại bảo vệ lịch sử thu và cư trú bằng `RESTRICT` khi xóa hoặc đổi khóa được tham chiếu.
- **Phân chia kiểm tra.** Cột “MySQL” mô tả PK, FK, UQ và `CHECK` thực thi trong CSDL. Cột “Nghiệp vụ” mô tả các quy tắc lớp dịch vụ Java phải thực hiện, gồm kiểm tra liên dòng, khoảng thời gian và quyền trong giao dịch ghi có liên quan. Các trường cần có giá trị dùng `NOT NULL` cùng `CHECK` vì một biểu thức `CHECK` có thể chấp nhận kết quả `UNKNOWN` khi có `NULL`. [MySQL 8.4 — CHECK](https://dev.mysql.com/doc/refman/8.4/en/create-table-check-constraints.html) · [MySQL 8.4 — Khóa và UNIQUE](https://dev.mysql.com/doc/refman/8.4/en/create-table.html)

## 2. ERD Mermaid

Các sơ đồ là những phần của cùng một mô hình. Tên bảng lặp lại giữa các sơ đồ chỉ cùng một bảng vật lý. Cạnh thể hiện khóa ngoại, số lượng và tính tùy chọn. Từ điển ở mục 3 ghi đầy đủ các khóa ghép và kiểu dữ liệu. [Cú pháp ERD Mermaid](https://mermaid.js.org/syntax/entityRelationshipDiagram.html)

| Quan hệ cần đọc khi viết schema | Bội số và bảng liên kết |
| --- | --- |
| Căn hộ và hộ khẩu | `N–N` theo lịch sử qua `khoang_o`. Mỗi căn và mỗi hộ có thể có nhiều khoảng ở qua thời gian. Mỗi khoảng gắn đúng một căn và một hộ. Lớp dịch vụ Java bảo đảm một căn có tối đa một hộ tại cùng ngày xét. |
| Hộ khẩu và nhân khẩu | `N–N` theo lịch sử qua `thanh_vien_ho`. Chủ hộ là một dòng thành viên có `vai_tro = CHU_HO`. Mỗi hộ đang cư trú có đúng một dòng chủ hộ hiệu lực tại ngày xét. |
| Hộ, loại phí, kỳ và phiếu phải thu | Mỗi bảng cha có quan hệ `1–N` đến `phieu_thu`. Mỗi phiếu gắn đúng một hộ, một loại phí và một kỳ tháng hoặc năm phù hợp. MySQL bảo đảm tổ hợp ba khóa là duy nhất. |
| Quỹ, đợt và đóng góp | Một loại quỹ có nhiều đợt. Hộ và đợt có quan hệ `N–N` qua `dong_gop`, tối đa một dòng thực nhận mỗi hộ–đợt ở v1.0. Loại đóng góp xác định qua đợt. |
| Phiếu và xác nhận đã thu | Một phiếu có `0..1` dòng `thanh_toan_phieu`. Mỗi xác nhận thu thuộc đúng một phiếu. |
| Phiếu và khai báo nộp tiền | Một phiếu có `0..N` dòng `giao_dich_nop_tien` (V8). Tổng thực nhận lấy từ view `tong_thanh_toan_phieu` trên giao dịch đã duyệt và bản ghi thu đủ nội bộ. |

### 2.1. Tài khoản, căn hộ và nhân khẩu

```mermaid
erDiagram
    yeu_cau_dang_ky |o..o| tai_khoan : "duoc cap"
    tai_khoan |o..o{ yeu_cau_dang_ky : "duyet"
    nhan_khau |o..o| tai_khoan : "lien ket cu dan"
    can_ho ||..o{ dien_tich_can_ho : "co dien tich theo ky"
    can_ho ||..o{ khoang_o : "co lich su o"
    ho_khau ||..o{ khoang_o : "cu tru"
    ho_khau ||..o{ thanh_vien_ho : "co thanh vien"
    nhan_khau ||..o{ thanh_vien_ho : "thuoc ho theo thoi gian"
    ho_khau |o..o{ bien_dong_nhan_khau : "lien quan"
    nhan_khau |o..o{ bien_dong_nhan_khau : "bien dong"
    tai_khoan ||..o{ bien_dong_nhan_khau : "ghi nhan"
    nhan_khau ||..o{ tam_tru_tam_vang : "khai bao"
    ho_khau |o..o{ tam_tru_tam_vang : "ho lien quan"
    tai_khoan ||..o{ tam_tru_tam_vang : "ghi nhan"

    tai_khoan {
        bigint id PK
        bigint yeu_cau_id FK
        bigint nhan_khau_id FK "V5, duy nhat khi co"
        enum quyen
        enum trang_thai
    }
    khoang_o {
        bigint id PK
        bigint can_ho_id FK
        bigint ho_khau_id FK
        date tu_ngay
        date den_ngay
    }
    thanh_vien_ho {
        bigint id PK
        bigint ho_khau_id FK
        bigint nhan_khau_id FK
        enum vai_tro
        date tu_ngay
        date den_ngay
    }
    dien_tich_can_ho {
        bigint id PK
        bigint can_ho_id FK
        decimal dien_tich_m2
        date tu_ngay
        date den_ngay
    }
```

### 2.2. Loại khoản, kỳ, phiếu và đóng góp

```mermaid
erDiagram
    loai_khoan_thu ||..o{ don_gia_phi : "co don gia hieu luc"
    loai_khoan_thu ||..o{ phieu_thu : "phan loai"
    ky_thu ||..o{ phieu_thu : "phat sinh trong ky"
    ho_khau ||..o{ phieu_thu : "phai thu cua ho"
    khoang_o |o..o{ phieu_thu : "can cu cu tru"
    tai_khoan |o..o{ phieu_thu : "lap thu cong"
    ky_thu ||--o| dot_dong_gop : "chi tiet dot"
    loai_khoan_thu ||..o{ dot_dong_gop : "quy"
    tai_khoan ||..o{ dot_dong_gop : "mo dot"
    ho_khau ||..o{ yeu_cau_gop_quy : "gui"
    dot_dong_gop ||..o{ yeu_cau_gop_quy : "nhan yeu cau"
    tai_khoan ||..o{ yeu_cau_gop_quy : "khai"
    tai_khoan |o..o{ yeu_cau_gop_quy : "xu ly"
    yeu_cau_gop_quy |o..o| dong_gop : "duyet"
    dot_dong_gop ||..o{ dong_gop : "nhan dong gop"
    ho_khau ||..o{ dong_gop : "thuc gop"
    tai_khoan ||..o{ dong_gop : "xac nhan"
    phieu_thu ||--o| thanh_toan_phieu : "xac nhan thu"
    tai_khoan ||..o{ thanh_toan_phieu : "ghi thu"
    phieu_thu ||..o{ giao_dich_nop_tien : "co lan nop"
    tai_khoan |o..o{ giao_dich_nop_tien : "gui khai bao"
    tai_khoan |o..o{ giao_dich_nop_tien : "duyet hoac tu choi"
    phieu_thu ||..o{ dieu_chinh_phieu : "co lich su"
    tai_khoan ||..o{ dieu_chinh_phieu : "dieu chinh"

    ky_thu {
        bigint id PK
        enum loai_ky
        smallint nam
        tinyint thang
        varchar ma_dot UK
    }
    dot_dong_gop {
        bigint ky_thu_id PK, FK
        bigint loai_khoan_thu_id FK
        date ngay_mo
        date ngay_ket_thuc
    }
    phieu_thu {
        bigint id PK
        bigint ho_khau_id FK
        bigint loai_khoan_thu_id FK
        bigint ky_thu_id FK
        decimal so_tien_goc
        decimal so_tien_hien_hanh
        json can_cu_goc
        enum trang_thai
        date han_nop
    }
    dong_gop {
        bigint id PK
        bigint ho_khau_id FK
        bigint dot_id FK
        decimal so_tien
        date ngay_thu
    }
```

### 2.3. Sinh phiếu và mức phí nhập tay

```mermaid
erDiagram
    ky_thu ||..o{ lan_sinh_phieu : "co lan sinh"
    tai_khoan |o..o{ lan_sinh_phieu : "kich hoat tay"
    lan_sinh_phieu ||--o{ ket_qua_sinh_phieu : "ghi ket qua"
    ho_khau ||--o{ ket_qua_sinh_phieu : "ket qua theo ho"
    loai_khoan_thu ||--o{ ket_qua_sinh_phieu : "ket qua theo loai"
    phieu_thu |o..o{ ket_qua_sinh_phieu : "phieu da co hoac tao moi"
    ky_thu ||..o{ muc_phi_nhap_tay : "gia tri theo ky"
    ho_khau ||..o{ muc_phi_nhap_tay : "gia tri theo ho"
    loai_khoan_thu ||..o{ muc_phi_nhap_tay : "phi nhap tay"
    tai_khoan ||..o{ muc_phi_nhap_tay : "cap nhat"
```

### 2.4. Phương tiện, gửi xe và thu hộ — v2.0

```mermaid
erDiagram
    phuong_tien ||..o{ dang_ky_gui_xe : "co lich su dang ky"
    ho_khau ||..o{ dang_ky_gui_xe : "dang ky gui"
    loai_xe ||..o{ dang_ky_gui_xe : "loai tai moc gui"
    loai_xe ||..o{ don_gia_gui_xe : "co gia hieu luc"
    phieu_thu ||--o{ chi_tiet_phi_gui_xe : "gom cac xe"
    dang_ky_gui_xe ||--o{ chi_tiet_phi_gui_xe : "duoc tinh phi"
    don_gia_gui_xe ||..o{ chi_tiet_phi_gui_xe : "gia duoc dung"
    nha_cung_cap ||..o{ thong_bao_thu_ho : "phat hanh"
    loai_khoan_thu ||..o{ thong_bao_thu_ho : "dich vu"
    ky_thu ||..o{ thong_bao_thu_ho : "thong bao theo thang"
    thong_bao_thu_ho ||..o{ dong_thong_bao_thu_ho : "co dong thong bao"
    ho_khau |o..o{ dong_thong_bao_thu_ho : "duoc doi chieu"
    dong_thong_bao_thu_ho |o..o{ dong_thong_bao_thu_ho : "duoc dinh chinh"
    dong_thong_bao_thu_ho |o..o| phieu_thu : "nguon goc cua phieu"

    dang_ky_gui_xe {
        bigint id PK
        bigint phuong_tien_id FK
        bigint ho_khau_id FK
        bigint loai_xe_id FK
        date tu_ngay
        date den_ngay
    }
    thong_bao_thu_ho {
        bigint id PK
        bigint nha_cung_cap_id FK
        bigint loai_khoan_thu_id FK
        bigint ky_thu_id FK
        varchar ma_thong_bao
        int phien_ban
    }
    dong_thong_bao_thu_ho {
        bigint id PK
        bigint thong_bao_id FK
        bigint ho_khau_id FK
        decimal so_tien_nguon
        enum trang_thai
    }
```

## 3. Từ điển bảng và ràng buộc

Kiểu chung của các cột `id` và `*_id` là `BIGINT UNSIGNED` theo mục 1. Các giá trị trong `ENUM` biểu diễn trạng thái hoặc phân loại nghiệp vụ.

### 3.1. Tài khoản và cư trú — v1.0

| Bảng và mục đích | Cột chính | MySQL | Nghiệp vụ |
| --- | --- | --- | --- |
| `tai_khoan` — Xác thực và phân quyền | `id`, `yeu_cau_id?`, `nhan_khau_id?` (V5), `ten_dang_nhap VARCHAR(64)`, `mat_khau_bam VARCHAR(255)`, `quyen ENUM(CAP_TAI_KHOAN,NGHIEP_VU,RESIDENT,KY_THUAT_VIEN)`, `trang_thai ENUM(CHO_KICH_HOAT,HOAT_DONG,KHOA)`, `ho_ten VARCHAR(120)`, `email VARCHAR(254)?`, `dien_thoai VARCHAR(20)?`, `tao_luc DATETIME(3)`, `doi_mat_khau_luc DATETIME(3)?` | PK `id`. FK `yeu_cau_id → yeu_cau_dang_ky.id`, FK `nhan_khau_id → nhan_khau.id`. UQ tên đăng nhập, yêu cầu và nhân khẩu. CHECK quyền `RESIDENT` đi cùng liên kết nhân khẩu và tài khoản nội bộ có liên kết trống. | Duyệt và cấp tài khoản trong một giao dịch. Cấp quyền `RESIDENT` khi nhân khẩu có đúng một liên kết hộ đang hiệu lực. Phạm vi tra cứu dùng quan hệ thành viên hiện tại, được tính lại theo ID tài khoản. Tài khoản đầu tiên lấy cấu hình ngoài mã nguồn. Chỉ tài khoản hoạt động đăng nhập được. |
| `yeu_cau_dang_ky` — Yêu cầu cấp tài khoản | `id`, `nhom ENUM(NHAN_VIEN,CU_DAN,BAN_QUAN_LY,KY_THUAT_VIEN)?`, `so_dinh_danh VARCHAR(20)?`, `ten_dang_nhap VARCHAR(64)?`, `ten_dang_nhap_cho` (cột sinh), họ tên, email, điện thoại, trạng thái, ngày gửi, người duyệt, ngày duyệt, lý do | PK `id`, FK `duyet_boi_id → tai_khoan.id`. UQ tên chờ cũ. CHECK có ít nhất một cách liên hệ. | V14 yêu cầu định danh cho cư dân và kỹ thuật viên. Khóa yêu cầu, kiểm tra nhóm và quyền, đối chiếu chủ hộ khi cấp cho cư dân. Người duyệt đặt tên duy nhất. Nhóm NHAN_VIEN chỉ dành cho dữ liệu cũ. |
| `cau_hinh_lich` (V13) | `id TINYINT`, `thang BOOLEAN?`, `nam BOOLEAN?`, `cap_nhat_boi?`, `cap_nhat_luc DATETIME(3)?` | PK `id`, CHECK `id = 1`, FK `cap_nhat_boi → tai_khoan.id` | Quản trị viên cập nhật. Mỗi giá trị NULL dùng mặc định môi trường. |
| `can_ho` — Danh mục căn hộ | `id`, `ma_can VARCHAR(32)`, `tang SMALLINT?`, `vi_tri VARCHAR(120)?`, `ghi_chu VARCHAR(255)?` | PK `id`. UQ `(ma_can)`. | Mã căn duy nhất trong chung cư. Diện tích của căn được đọc từ lịch sử theo ngày yêu cầu. |
| `dien_tich_can_ho` — Diện tích tính phí có hiệu lực | `id`, `can_ho_id`, `dien_tich_m2 DECIMAL(10,2)`, `tu_ngay DATE`, `den_ngay DATE?` | PK `id`. FK `can_ho_id → can_ho.id`. UQ `(can_ho_id, tu_ngay)`. CHECK diện tích dương và ngày kết thúc sau ngày bắt đầu nếu có. | Các khoảng của một căn không chồng lấn. Căn thiếu diện tích tại mốc xét làm phát sinh lỗi cho khoản tính theo diện tích. |
| `ho_khau` — Định danh hộ và tra cứu lịch sử thu | `id`, `ma_ho VARCHAR(32)`, `tao_luc DATETIME(3)`, `ghi_chu VARCHAR(255)?` | PK `id`. UQ `(ma_ho)`. | Khi lập hộ, lưu khoảng ở và chủ hộ cùng giao dịch. Trạng thái ở tại một ngày suy từ lịch sử khoảng ở. Giữ mã hộ và hồ sơ cũ khi chuyển đi. |
| `nhan_khau` — Hồ sơ cá nhân của cư dân | `id`, `ho_ten VARCHAR(120)`, `so_dinh_danh VARCHAR(20)?`, `ngay_sinh DATE?`, `dien_thoai VARCHAR(20)?`, `ghi_chu VARCHAR(255)?` | PK `id`. UQ `(so_dinh_danh)` khi có giá trị. | Chuẩn hóa số định danh, biểu diễn thiếu bằng `NULL`. Kiểm tra ngày sinh và giữ hồ sơ nếu đã có quan hệ lịch sử. |
| `khoang_o` — Lịch sử hộ ở một căn | `id`, `can_ho_id`, `ho_khau_id`, `tu_ngay DATE`, `den_ngay DATE?` | PK `id`. FK `can_ho_id → can_ho.id`, `ho_khau_id → ho_khau.id`. UQ `(can_ho_id, tu_ngay)`, UQ `(ho_khau_id, tu_ngay)`. CHECK ngày kết thúc sau ngày bắt đầu nếu có. | Chặn chồng lấn theo cả căn và hộ. Chuyển căn đóng khoảng cũ và mở khoảng mới trên cùng hộ. Kết thúc cư trú ghi ngày ra và giữ phiếu cũ. |
| `thanh_vien_ho` — Lịch sử thành viên và chủ hộ | `id`, `ho_khau_id`, `nhan_khau_id`, `vai_tro ENUM(CHU_HO,THANH_VIEN)`, `quan_he VARCHAR(40)?`, `tu_ngay DATE`, `den_ngay DATE?` | PK `id`. FK `ho_khau_id → ho_khau.id`, `nhan_khau_id → nhan_khau.id`. UQ `(nhan_khau_id, tu_ngay)`. CHECK ngày kết thúc sau ngày bắt đầu nếu có. | Mỗi nhân khẩu có tối đa một hộ tại cùng mốc. Hộ đang ở có đúng một chủ hộ hiệu lực. Đổi chủ bằng cách kết thúc các đoạn vai trò cũ và tạo đoạn mới tại cùng ngày. Thao tác chuyển đi kết thúc khoảng ở của hộ trong `khoang_o`. Thao tác ghi thành viên rời hộ kết thúc liên kết tương ứng trong `thanh_vien_ho`. |
| `bien_dong_nhan_khau` — Nhật ký sự kiện theo ngày hiệu lực | `id`, `ho_khau_id?`, `nhan_khau_id?`, `loai ENUM(CHUYEN_DEN,CHUYEN_DI,CHUYEN_CAN,THEM_THANH_VIEN,ROI_HO,DOI_CHU_HO)`, `ngay_hieu_luc DATE`, `ly_do VARCHAR(255)?`, `ghi_boi_id`, `ghi_luc DATETIME(3)` | PK `id`. FK `ho_khau_id → ho_khau.id`, `nhan_khau_id → nhan_khau.id`, `ghi_boi_id → tai_khoan.id`. CHECK có ít nhất một chủ thể. UQ bổ sung — không có. | Ghi nhật ký cùng giao dịch cập nhật khoảng ở hoặc thành viên. Dùng các khoảng hiệu lực để tái hiện danh sách theo ngày. Hồ sơ tạm trú/tạm vắng được truy xuất cùng nhật ký khi xem biến động. |
| `tam_tru_tam_vang` — Hồ sơ khai báo | `id`, `nhan_khau_id`, `ho_khau_id?`, `loai ENUM(TAM_TRU,TAM_VANG)`, `tu_ngay DATE`, `den_ngay DATE?`, `ly_do VARCHAR(255)`, `ghi_boi_id`, `ghi_luc DATETIME(3)` | PK `id`. FK `nhan_khau_id → nhan_khau.id`, `ho_khau_id → ho_khau.id`, `ghi_boi_id → tai_khoan.id`. CHECK ngày kết thúc sau ngày bắt đầu nếu có. UQ bổ sung — không có. | BQT chọn hộ liên quan khi biết. Có thể tra căn từ khoảng ở của hộ tại ngày khai báo. Tạm vắng giữ nguyên liên kết thành viên và nghĩa vụ phí theo giả định hiện tại. |

### 3.2. Danh mục thu, phí, đóng góp và ghi nhận thu

| Bảng và mục đích | Cột chính | MySQL | Nghiệp vụ |
| --- | --- | --- | --- |
| `loai_khoan_thu` — Phí, quỹ và dịch vụ thu hộ | `id`, `ma_loai VARCHAR(32)`, `ten VARCHAR(120)`, `nhom ENUM(BAT_BUOC,TU_NGUYEN,THU_HO)`, `chu_ky ENUM(THANG,NAM,DOT)`, `cach_tinh ENUM(DIEN_TICH,CO_DINH,THANH_VIEN,NHAP_TAY,GUI_XE,THONG_BAO,THUC_GOP)`, `tu_ngay DATE`, `den_ngay DATE?` | PK `id`. UQ `(ma_loai)`. CHECK khoảng ngày hợp lệ. CHECK tổ hợp nhóm, chu kỳ và cách tính theo quy tắc dưới bảng. | Duy trì hai loại phí tháng theo diện tích cho v1.0. Giữ nhóm, chu kỳ và cách tính của loại đã sử dụng trong lịch sử. Khi đổi chính sách phân loại, tạo loại mới theo ngày hiệu lực và chốt loại cũ. |
| `ky_thu` — Định danh tháng, năm và đợt | `id`, `loai_ky ENUM(THANG,NAM,DOT)`, `nam SMALLINT UNSIGNED?`, `thang TINYINT UNSIGNED?`, `ma_dot VARCHAR(40)?` | PK `id`. UQ `(loai_ky, nam, thang)`, UQ `(ma_dot)`. CHECK với `THANG`: năm hợp lệ, tháng 1–12 và mã đợt rỗng. Với `NAM`: năm hợp lệ, `thang = 0` và mã đợt rỗng. Với `DOT`: năm/tháng là `NULL` và mã đợt bắt buộc. Nhánh tháng/năm bắt buộc cả hai số. | Tạo hoặc lấy cùng bản ghi kỳ khi chạy lại. Năm hợp lệ trong thiết kế là 1000–9999. Tháng 0 là giá trị lưu riêng cho kỳ năm. Mỗi kỳ đợt được tạo cùng bản ghi `dot_dong_gop`. |
| `don_gia_phi` — Mức áp dụng cho phí cố định, diện tích hoặc thành viên | `id`, `loai_khoan_thu_id`, `don_gia DECIMAL(17,4)`, `tu_ngay DATE`, `den_ngay DATE?` | PK `id`. FK `loai_khoan_thu_id → loai_khoan_thu.id`. UQ `(loai_khoan_thu_id, tu_ngay)`. CHECK giá dương và khoảng ngày hợp lệ. | Chặn chồng lấn giá cùng loại. Chọn giá ở mốc của kỳ. Đơn vị suy từ cách tính là đồng, đồng/m² hoặc đồng/người. Phí gửi xe và thu hộ lấy đầu vào qua các bảng v2.0. |
| `dot_dong_gop` — Khoảng vận hành của một đợt | `ky_thu_id`, `loai_khoan_thu_id`, `ten_dot VARCHAR(120)`, `muc_dich VARCHAR(255)?`, `ngay_mo DATE`, `ngay_ket_thuc DATE`, `muc_goi_y DECIMAL(16,0)?`, `trang_thai ENUM(MO,DONG)`, `tao_boi_id`, `tao_luc DATETIME(3)` | PK/FK `ky_thu_id → ky_thu.id`. FK `loai_khoan_thu_id → loai_khoan_thu.id`, `tao_boi_id → tai_khoan.id`. CHECK ngày kết thúc ≥ ngày mở và mức gợi ý dương nếu có. Mã đợt duy nhất qua `ky_thu`. | Kỳ phải là `DOT` và loại khoản thuộc nhóm `TU_NGUYEN`. Một quỹ có nhiều đợt. Xác định đợt có thể nhận theo trạng thái và khoảng ngày. |
| `dong_gop` — Sổ tiền đóng góp thực nhận | `id`, `ho_khau_id`, `dot_id`, `so_tien DECIMAL(16,0)`, `ngay_thu DATE`, `ghi_boi_id`, `ghi_luc DATETIME(3)` | PK `id`. FK `ho_khau_id → ho_khau.id`, `dot_id → dot_dong_gop.ky_thu_id`, `ghi_boi_id → tai_khoan.id`. UQ `(ho_khau_id, dot_id)`. CHECK số tiền dương. | Tạo bản ghi khi thực nhận ở đợt hợp lệ. Loại quỹ lấy qua đợt. Tổng hợp số tiền, số lượt và số hộ theo các dòng thực nhận. Phần công nợ dùng dữ liệu từ phiếu phải thu. |
| `phieu_thu` — Phiếu phải thu của một hộ, một loại và một kỳ | `id`, `ho_khau_id`, `loai_khoan_thu_id`, `ky_thu_id`, `khoang_o_id?`, `dong_thong_bao_id?` (v2.0), `ngay_xet DATE?`, `so_tien_goc DECIMAL(16,0)`, `so_tien_hien_hanh DECIMAL(16,0)`, `can_cu_goc JSON`, `han_nop DATE`, `trang_thai ENUM(CHUA_THU,DA_THU,DA_HUY)`, `ghi_chu VARCHAR(255)?`, `tao_boi_id?`, `tao_luc DATETIME(3)` | PK `id`. FK `ho_khau_id → ho_khau.id`, `loai_khoan_thu_id → loai_khoan_thu.id`, `ky_thu_id → ky_thu.id`, `khoang_o_id → khoang_o.id`, `tao_boi_id → tai_khoan.id`. v2.0 thêm FK `dong_thong_bao_id → dong_thong_bao_thu_ho.id`. UQ `(ho_khau_id, loai_khoan_thu_id, ky_thu_id)`, v2.0 thêm UQ `(dong_thong_bao_id)` khi có nguồn. CHECK hai số tiền dương. | Chỉ lập phiếu cho nhóm bắt buộc hoặc thu hộ, với kỳ khớp chu kỳ và nguồn. Khoảng ở phải thuộc đúng hộ và chứa mốc xét khi dùng để tính. Phiếu thu hộ dùng đúng dòng nguồn của hộ, dịch vụ và kỳ. `tao_boi_id` trống cho tác vụ tự động. Lưu căn cứ và giá trị gốc cố định. Chỉ cập nhật số hiện hành của phiếu chưa thu qua quy trình điều chỉnh. |
| `thanh_toan_phieu` — Xác nhận thu đủ | `phieu_thu_id`, `so_tien_thuc_nhan DECIMAL(16,0)`, `ngay_thu DATE`, `xac_nhan_boi_id`, `ghi_luc DATETIME(3)` | PK/FK `phieu_thu_id → phieu_thu.id`. FK `xac_nhan_boi_id → tai_khoan.id`. CHECK số tiền dương. PK bảo đảm tối đa một giao dịch. | Khóa phiếu, kiểm tra chưa thu và tiền nhận bằng số hiện hành. Lưu giao dịch và đổi trạng thái cùng nhau. Gửi lại truy xuất giao dịch gốc. |
| `yeu_cau_gop_quy` (V15) | `id`, `ho_khau_id`, `dot_id`, `nguoi_khai_id`, `so_tien DECIMAL(16,0)`, phương thức, mã tham chiếu, nội dung, trạng thái, ngày gửi, người và thời điểm xử lý, lý do, `dong_gop_id?` | PK id, FK hộ, đợt, tài khoản và khoản góp. UQ mã tham chiếu, khoản góp và (hộ, đợt chờ) qua cột sinh. | QR ở trạng thái NHAP. Gửi chuyển CHO_DUYET. Chỉ DA_DUYET ghi thực góp. TU_CHOI và DA_HUY giữ lịch sử. |
| `giao_dich_nop_tien` — Khai báo và thu phần còn thiếu (V8) | `id`, `phieu_thu_id`, `nguoi_khai_id?`, `so_tien DECIMAL(16,0)`, `phuong_thuc`, `ghi_chu?`, `trang_thai`, `tao_luc`, `xu_ly_boi?`, `xu_ly_luc?`, `ngay_thu?`, `ly_do?` | PK `id`, FK phiếu, người khai và người xử lý. CHECK số tiền dương và dữ liệu duyệt tương ứng với trạng thái. | V15 cho người khai rút yêu cầu chờ duyệt (DA_HUY). Khóa phiếu trước khi gửi, duyệt, rút, chỉnh tiền hoặc hủy. So số khai với số dư tại lúc duyệt. View `tong_thanh_toan_phieu` cộng dòng đã duyệt với lần thu bên luồng cũ. |
| `dieu_chinh_phieu` — Lịch sử sửa, hủy và đối soát | `id`, `phieu_thu_id`, `thuc_hien_boi_id`, `loai ENUM(CHINH_SUA,HUY,DOI_SOAT)`, `ly_do VARCHAR(255)`, `truoc JSON?`, `sau JSON?`, `ghi_luc DATETIME(3)` | PK `id`. FK `phieu_thu_id → phieu_thu.id`, `thuc_hien_boi_id → tai_khoan.id`. CHECK có dữ liệu trước/sau khi sửa hoặc hủy. UQ bổ sung — không có. | Kiểm soát quyền và trạng thái. Sửa/hủy phiếu chưa thu cùng nhật ký trong một giao dịch. Sau thu chỉ thêm ghi nhận đối soát theo phạm vi hiện tại. |

Các tổ hợp của `loai_khoan_thu`. `TU_NGUYEN` đi với `DOT` và `THUC_GOP`. `THU_HO` đi với `THANG` và `THONG_BAO`. `BAT_BUOC` đi với `THANG` hoặc `NAM` và một trong `DIEN_TICH`, `CO_DINH`, `THANH_VIEN`, `NHAP_TAY`. `GUI_XE` thuộc `BAT_BUOC` và chỉ theo `THANG`. Với `ky_thu`, hai thành phần của khóa tháng/năm có giá trị để MySQL chặn trùng. Các dòng đợt dùng khóa mã đợt vì `UNIQUE` cho phép nhiều giá trị `NULL`. [MySQL 8.4 — UNIQUE](https://dev.mysql.com/doc/refman/8.4/en/create-table.html)

`can_cu_goc` lưu các giá trị đã dùng khi lập phiếu. Với phí theo diện tích, ghi `cach_tinh = DIEN_TICH`, `ma_can`, `dien_tich_m2` và `don_gia_vnd_m2`. Lưu ngày lấy dữ liệu ở `phieu_thu.ngay_xet` và số tiền lúc lập ở `phieu_thu.so_tien_goc`. Với phí tính theo người, chép số thành viên và đơn giá. Với phí cố định hay nhập tay, chép mức áp dụng. Phí xe giữ tổng và các dòng theo xe ở mục 3.4. Thu hộ chép số tham chiếu, phiên bản, dịch vụ, số tiền và kỳ của thông báo. Nghiệp vụ Java kiểm tra các trường cần có theo cách tính. Khi tra căn cứ gốc, đọc giá trị trên phiếu. Khi sinh bù phiếu chưa có, đọc `khoang_o`, `dien_tich_can_ho`, `don_gia_phi` và dữ liệu liên quan tại mốc xét của kỳ cần lập.

### 3.3. Theo dõi lần sinh và phí nhập tay

| Bảng và mục đích | Cột chính | MySQL | Nghiệp vụ |
| --- | --- | --- | --- |
| `lan_sinh_phieu` — Một lần chạy cho một kỳ | `id`, `ky_thu_id`, `nguon ENUM(THU_CONG,LICH)`, `pham_vi ENUM(TAT_CA,GUI_XE)`, `kich_hoat_boi_id?`, `bat_dau_luc DATETIME(3)`, `ket_thuc_luc DATETIME(3)?`, `trang_thai ENUM(DANG_CHAY,HOAN_TAT,CO_LOI,THAT_BAI)` | PK `id`. FK `ky_thu_id → ky_thu.id`, `kich_hoat_boi_id → tai_khoan.id`. CHECK thời điểm kết thúc ≥ bắt đầu nếu có và người kích hoạt có mặt khi chạy tay. UQ bổ sung — không có. | Một kỳ có thể chạy nhiều lần. Chỉ chạy kỳ năm khi có cấu hình năm. Nếu bật lịch, dùng cùng quy trình với chạy tay. Tổng hợp kết quả từ bảng chi tiết. |
| `ket_qua_sinh_phieu` — Kết quả theo khoản của một lần chạy | `lan_sinh_id`, `ho_khau_id`, `loai_khoan_thu_id`, `phieu_thu_id?`, `ket_qua ENUM(TAO_MOI,DA_CO,THIEU_DU_LIEU,MIEN,NGOAI_DIEN,LOI)`, `chi_tiet VARCHAR(500)?`, `ghi_luc DATETIME(3)` | PK `(lan_sinh_id, ho_khau_id, loai_khoan_thu_id)`. FK `lan_sinh_id → lan_sinh_phieu.id`, `ho_khau_id → ho_khau.id`, `loai_khoan_thu_id → loai_khoan_thu.id`, `phieu_thu_id → phieu_thu.id`. CHECK có phiếu cho `TAO_MOI` và `DA_CO`. | Phiếu tham chiếu phải khớp hộ, loại và kỳ của lần chạy. Ghi rõ dữ liệu thiếu. Lưu kết quả của từng khoản để lỗi một khoản không cản khoản khác. |
| `muc_phi_nhap_tay` — Đầu vào cho công thức nhập tay, phần mở rộng | `id`, `ho_khau_id`, `loai_khoan_thu_id`, `ky_thu_id`, `so_tien DECIMAL(16,0)`, `ghi_boi_id`, `ghi_luc DATETIME(3)` | PK `id`. FK `ho_khau_id → ho_khau.id`, `loai_khoan_thu_id → loai_khoan_thu.id`, `ky_thu_id → ky_thu.id`, `ghi_boi_id → tai_khoan.id`. UQ `(ho_khau_id, loai_khoan_thu_id, ky_thu_id)`. CHECK số tiền dương. | Dùng cho loại phí có cách tính `NHAP_TAY` và kỳ phù hợp. Chép số tiền đã dùng lên phiếu. Mức mới phục vụ khoản còn thiếu; phiếu đã lập dùng quy trình điều chỉnh. |

### 3.4. Phương tiện, gửi xe và thu hộ — v2.0

| Bảng và mục đích | Cột chính | MySQL | Nghiệp vụ |
| --- | --- | --- | --- |
| `loai_xe` — Danh mục xe tính phí | `id`, `ma_loai VARCHAR(24)`, `ten VARCHAR(80)` | PK `id`. UQ `(ma_loai)`. | Dữ liệu ban đầu gồm xe máy và ô tô. Loại và mức mở rộng theo quyết định `CXN-05`. |
| `phuong_tien` — Hồ sơ nhận diện xe | `id`, `bien_so VARCHAR(24)`, `mo_ta VARCHAR(255)?` | PK `id`. UQ `(bien_so)`. | Chuẩn hóa biển số. Tra hộ sử dụng, loại xe và trạng thái gửi qua đăng ký theo thời gian. |
| `dang_ky_gui_xe` — Lịch sử xe gửi theo hộ và loại | `id`, `phuong_tien_id`, `ho_khau_id`, `loai_xe_id`, `tu_ngay DATE`, `den_ngay DATE?` | PK `id`. FK `phuong_tien_id → phuong_tien.id`, `ho_khau_id → ho_khau.id`, `loai_xe_id → loai_xe.id`. UQ `(phuong_tien_id, tu_ngay)`. CHECK khoảng ngày hợp lệ. | Chặn đăng ký chồng lấn của một xe. Ngừng gửi hoặc đổi hộ/loại kết thúc khoảng cũ, mở khoảng mới nếu còn gửi. `den_ngay` là ngày cuối cùng còn gửi (tính cả ngày này, để trống nếu đang gửi). Khi sinh phí, lấy đăng ký giao với kỳ tháng và tính một lần theo `phuong_tien_id`. |
| `don_gia_gui_xe` — Lịch sử biểu giá theo loại xe | `id`, `loai_xe_id`, `gia_thang DECIMAL(16,0)`, `tu_ngay DATE`, `den_ngay DATE?` | PK `id`. FK `loai_xe_id → loai_xe.id`. UQ `(loai_xe_id, tu_ngay)`. CHECK giá dương và khoảng ngày hợp lệ. | Chặn chồng lấn giá của cùng loại xe. Lấy giá có hiệu lực tại ngày 01 của kỳ cần lập. |
| `chi_tiet_phi_gui_xe` — Căn cứ theo từng xe trên phiếu gửi xe | `phieu_thu_id`, `dang_ky_gui_xe_id`, `don_gia_gui_xe_id`, `bien_so_goc VARCHAR(24)`, `ma_loai_xe_goc VARCHAR(24)`, `gia_goc DECIMAL(16,0)` | PK `(phieu_thu_id, dang_ky_gui_xe_id)`. FK `phieu_thu_id → phieu_thu.id`, `dang_ky_gui_xe_id → dang_ky_gui_xe.id`, `don_gia_gui_xe_id → don_gia_gui_xe.id`. CHECK giá dương. | Kiểm tra đúng phiếu gửi xe, hộ, loại xe và mốc hiệu lực. Lập phiếu và toàn bộ chi tiết trong một giao dịch. Tổng giá của các dòng bằng số tiền gốc trên phiếu. |
| `nha_cung_cap` — Danh mục đơn vị gửi thông báo | `id`, `ma_nha_cung_cap VARCHAR(32)`, `ten VARCHAR(150)` | PK `id`. UQ `(ma_nha_cung_cap)`. | Chọn dịch vụ tương ứng với thông báo của nhà cung cấp. Một nhà cung cấp có thể gửi nhiều thông báo. |
| `thong_bao_thu_ho` — Đầu thông báo của một dịch vụ và kỳ | `id`, `nha_cung_cap_id`, `loai_khoan_thu_id`, `ky_thu_id`, `ma_thong_bao VARCHAR(64)`, `phien_ban INT UNSIGNED`, `ngay_phat_hanh DATE?`, `tep_tham_chieu VARCHAR(255)?`, `nhan_luc DATETIME(3)` | PK `id`. FK `nha_cung_cap_id → nha_cung_cap.id`, `loai_khoan_thu_id → loai_khoan_thu.id`, `ky_thu_id → ky_thu.id`. UQ `(nha_cung_cap_id, loai_khoan_thu_id, ky_thu_id, ma_thong_bao, phien_ban)`. CHECK phiên bản > 0. | Chỉ dùng loại thu hộ điện/nước/internet và kỳ tháng. Dùng số tham chiếu nguồn, hoặc gán mã nội bộ khi nguồn thiếu mã. Bản đính chính được lưu thành phiên bản mới, giữ thông báo gốc. |
| `dong_thong_bao_thu_ho` — Mức nguồn theo hộ, gồm cả dòng chờ xử lý | `id`, `thong_bao_id`, `so_dong INT UNSIGNED`, `ma_doi_chieu VARCHAR(100)?`, `ho_khau_id?`, `so_tien_nguon DECIMAL(16,0)?`, `han_nop_nguon DATE?`, `trang_thai ENUM(CHO_DOI_CHIEU,DA_CHON,XUNG_DOT,DA_THAY_THE)`, `thay_the_dong_id?`, `ghi_chu VARCHAR(255)?` | PK `id`. FK `thong_bao_id → thong_bao_thu_ho.id`, `ho_khau_id → ho_khau.id`, `thay_the_dong_id → dong_thong_bao_thu_ho.id`. UQ `(thong_bao_id, so_dong)`. CHECK số dòng > 0, tiền nguồn ≥ 0 nếu có, dòng đã chọn có hộ và số tiền. | BQT đối chiếu đúng hộ của kỳ thông báo. Chọn tối đa một dòng áp dụng theo hộ–dịch vụ–kỳ, chặn dòng mâu thuẫn và kiểm tra quan hệ đính chính cùng phạm vi. Số tiền 0 được lưu để đối chiếu. Khi dòng áp dụng có số tiền dương, lập phiếu lấy hạn từ nguồn nếu có, mặc định cuối tháng nếu thiếu. Bản đính chính vẫn tra được cùng phiếu đã phát hành qua nguồn gốc và lịch sử điều chỉnh. |

## 4. Bảo toàn dữ liệu khi ghi và khi tra cứu

| Quy tắc | CSDL bảo đảm | Cách xử lý nghiệp vụ |
| --- | --- | --- |
| Chuyển hộ, đổi chủ hộ và thêm dữ liệu có hiệu lực | FK giữ các tham chiếu. CHECK chặn khoảng thời gian đảo ngược. UQ chặn trùng mốc bắt đầu trong phạm vi đã nêu. | Khóa các bản ghi cha bằng khóa đọc InnoDB trong cùng giao dịch, gồm căn/hộ, nhân khẩu, loại phí, loại xe hoặc xe tùy thao tác. Khi có nhiều cha, khóa theo thứ tự bảng và ID cố định. So sánh với các khoảng đang có bằng lượt đọc khóa, rồi ghi nếu không chồng lấn. Khi đổi vai trò, kiểm tra đúng một chủ hộ trên các đoạn cư trú bị ảnh hưởng. |
| Sinh phiếu lặp và chạy đồng thời | UQ của kỳ bảo đảm định danh kỳ tháng/năm. UQ hộ–loại–kỳ bảo đảm tối đa một phiếu và vẫn áp dụng khi phiếu đã hủy. | Mỗi khoản ghi độc lập với lỗi của khoản khác. Nếu ghi gặp trùng khóa, đọc lại phiếu đúng bộ khóa, ghi kết quả `DA_CO` và giữ dữ liệu đã phát hành. Lưu phiếu, chi tiết gửi xe nếu có và kết quả thành công cùng giao dịch của khoản đó. |
| Thu, sửa và hủy phiếu | FK lưu người khai và người duyệt. CHECK số tiền dương, trạng thái và thông tin xử lý. | Khóa phiếu trước khi gửi, rút, duyệt, sửa hoặc hủy. Một yêu cầu chờ mỗi phiếu. Kiểm tra số dư khi duyệt, chỉ tất toán khi đã đủ. Giữ nguyên số tiền gốc và căn cứ gốc. |
| Nguồn thu hộ và dữ liệu lịch sử | Các phiên bản nguồn, dòng nguồn và phiếu được giữ bằng khóa và FK. FK trên phiếu lưu nguồn thực tế đã dùng. | Khi chọn hoặc đính chính dòng nguồn, khóa hộ và đọc các dòng đang áp dụng theo hộ–dịch vụ–kỳ. Kiểm tra cùng phạm vi, phiên bản và số tiền. Nguồn cũ vẫn tra được. Phiếu đã phát hành dùng quy trình đối soát và điều chỉnh của phiếu. |
| Công nợ, quá hạn và thống kê đóng góp | Phiếu và đóng góp thực nhận nằm ở bảng riêng. UQ hộ–đợt chặn ghi trùng theo quy tắc v1.0. | Tổng công nợ phí bắt buộc lấy `so_tien_hien_hanh` của phiếu `CHUA_THU` thuộc nhóm `BAT_BUOC`. Quá hạn là tập con có `han_nop` trước ngày đối chiếu; đúng ngày hạn còn trong hạn. Thu hộ tổng hợp riêng. Thống kê quỹ lấy từ `dong_gop`. Danh sách và dashboard áp dụng cùng bộ lọc. |

Với các khoảng nửa mở, hai bản ghi chồng lấn nếu mỗi mốc bắt đầu nằm trước mốc kết thúc của bản ghi kia, coi ngày kết thúc trống là chưa kết thúc. Hai khoảng nối tiếp tại đúng ngày ra được phép. Các thao tác ghi cùng phạm vi phải tuân theo cùng quy tắc khóa bản ghi cha. Kiểm tra ở phạm vi khóa vẫn cần thiết khi bảng con chưa có dòng. [MySQL 8.4 — Đọc có khóa trong InnoDB](https://dev.mysql.com/doc/refman/8.4/en/innodb-locking-reads.html)

Chỉ mục tra cứu ưu tiên theo `phieu_thu(ky_thu_id, trang_thai, han_nop)`, `thanh_vien_ho(ho_khau_id, tu_ngay)`, `dong_gop(dot_id, ngay_thu)` và `dong_thong_bao_thu_ho(ho_khau_id, trang_thai)`. Các khóa duy nhất có cột căn, hộ hoặc loại đứng đầu cũng phục vụ tìm lịch sử theo mốc. Các chỉ mục tra cứu này hỗ trợ đọc dữ liệu, còn việc chặn chồng lấn dùng quy trình giao dịch ở trên.

## 5. Đối chiếu bốn tình huống

| Tình huống | Kiểm tra trên mô hình | Kết quả mong đợi |
| --- | --- | --- |
| Hộ A rời căn 302, hộ B chuyển vào | Từ `can_ho.ma_can = 302`, tra `khoang_o` và thấy A ở từ 01/03 đến 15/06, B ở từ 20/06. Tra các phiếu đã lập theo `phieu_thu.ho_khau_id` của A, dùng `khoang_o_id` để đối chiếu thời gian ở và căn trên phiếu. | Xem được cả hai khoảng ở và phiếu cũ của A. Mốc 01/06 xét A. Mốc 01/07 xét B nếu B còn cư trú. |
| Hộ chưa đóng phí quản lý và chưa góp quỹ | Phiếu quản lý trong `phieu_thu` có trạng thái `CHUA_THU` và số phải thu 350.000 đồng. Đợt đã có trong `dot_dong_gop`. Tra theo `dong_gop(ho_khau_id, dot_id)`, hộ chưa có dòng thực nhận. | Công nợ từ phí quản lý là 350.000 đồng. Thống kê quỹ hiện **Chưa đóng góp**, số thực nhận và công nợ từ đợt đều bằng 0. |
| Sinh phiếu hai lần cùng hộ, loại và kỳ | Cả hai lần dùng cùng `ky_thu.id` cho tháng 06/2026. Lần đầu tạo phiếu quản lý và ghi `THIEU_DU_LIEU` cho phí dịch vụ vì thiếu giá. Sau khi bổ sung giá tháng 6, lần hai gặp khóa đã có của phí quản lý và ghi `DA_CO`, đồng thời tạo phiếu dịch vụ còn thiếu và ghi `TAO_MOI` trong `ket_qua_sinh_phieu`. | Cuối kỳ có đúng một phiếu quản lý và một phiếu dịch vụ cho hộ. Số tiền, trạng thái và giao dịch đã thu của phiếu quản lý giữ nguyên. Nếu hai lần chạy đồng thời, khóa duy nhất vẫn chặn tạo trùng. |
| Đơn giá thay đổi sau khi phát hành | Tại ngày 01/06, `dien_tich_can_ho` có 75 m² và `don_gia_phi` có 7.000 đồng/m². Lập phiếu với **75 m² × 7.000 đồng/m² = 525.000 đồng**. `phieu_thu.so_tien_goc` giữ 525.000 đồng, `can_cu_goc` giữ 75 m² và 7.000 đồng/m². Đơn giá mới 8.000 đồng/m² hiệu lực từ 01/07. | Phiếu tháng 6 vẫn hiện **525.000 đồng** và căn cứ gốc. Sinh bù một phiếu tháng 6 lấy đơn giá cũ. Phiếu tháng 7 dùng giá mới và là 600.000 đồng nếu diện tích và điều kiện cư trú giữ nguyên. |

## 6. Giả định thiết kế cho các điểm còn mở

| Điểm trong đặc tả | Giả định dùng để vẽ ERD | Bảng thay đổi nếu chọn phương án khác |
| --- | --- | --- |
| `CXN-01` — Nền tảng và cấp tài khoản | Đã chốt Web Spring Boot + Thymeleaf. Phiên đăng nhập do Spring Security quản lý. Một yêu cầu được duyệt dẫn đến tối đa một tài khoản và một nhóm quyền trên mỗi tài khoản. Khi đang chờ kích hoạt, `mat_khau_bam` chứa mã kích hoạt đã băm và hạn 24 giờ tính từ `tao_luc`. Sau khi kích hoạt, cột chứa mật khẩu mới đã băm. | Nếu cần lưu phiên web hoặc lịch sử cấp lại mã trong CSDL, bổ sung bảng phiên/mã liên kết `tai_khoan`. Nếu cần một tài khoản có nhiều quyền, tách danh mục vai trò và bảng liên kết tài khoản–vai trò. |
| `CXN-02` — Mốc xét phí năm, hạn và lịch | `ky_thu` hỗ trợ năm. Chỉ triển khai sinh phiếu khi có loại phí năm hiệu lực và đã chốt chính sách xét hộ. Có thể dùng 01/01 và hạn 31/12 cho dữ liệu thử. | Đổi một mốc hoặc hạn chung dùng cùng `phieu_thu.ngay_xet` và `han_nop`. Nếu mỗi loại có mốc riêng, bổ sung cấu hình phí năm theo `loai_khoan_thu`. Nếu tính theo số ngày ở, cần các dòng phân bổ từ `khoang_o` theo phiếu. Lịch có thể cấu hình bên ngoài, `lan_sinh_phieu` ghi nhận kết quả. |
| `CXN-03` — Chuyển căn, tạm trú/tạm vắng và phí theo người | Giữ mã hộ khi chuyển căn. Hồ sơ tạm trú/tạm vắng có thể liên kết hộ để suy căn theo ngày. Phí theo thành viên đếm người có liên kết hiệu lực, gồm người tạm vắng. | Nếu chuyển căn cấp mã khác, tạo `ho_khau` mới, thêm liên kết hộ trước–hộ sau nếu cần tra nối và mở `khoang_o` mới. Nếu cần lưu căn trên giấy khai báo, thêm FK `can_ho_id` vào `tam_tru_tam_vang`. Nếu tạm vắng làm giảm phí theo người, thay điều kiện chọn từ `thanh_vien_ho` và `tam_tru_tam_vang`, mở rộng căn cứ gốc của `phieu_thu` để lưu số người đủ điều kiện. |
| `CXN-04` — Thu một phần, thực góp nhiều lần, biên lai và chỉnh sau thu | v1.0 ghi thu đủ một lần mỗi phiếu, một khoản thực góp mỗi hộ–đợt. Sửa số tiền phiếu chưa thu có nhật ký. Phiếu đã hủy giữ khóa, sai lệch sau thu ghi để đối soát. Thu một phần, biên lai riêng, hoàn tiền và khôi phục thuộc phần mở rộng. | Thu nhiều lần hoặc hoàn tiền cần khóa giao dịch riêng cho `thanh_toan_phieu`, liên kết nhiều dòng về phiếu và tính số dư từ giao dịch. Đóng góp nhiều lần cần chuyển UQ hộ–đợt từ bảng ghi tiền sang bảng tổng hợp nếu sử dụng, hoặc bổ sung bảng chi tiết giao dịch. Biên lai riêng cần bảng chứng từ và liên kết giao dịch được in. Khôi phục phiếu cần thêm chuyển trạng thái có nhật ký tại `dieu_chinh_phieu`, vẫn dùng khóa gốc. |
| `CXN-05` — Mức phí xe và định dạng nguồn thu hộ | Xét giao giữa đăng ký và cả tháng. Lấy giá theo loại xe có hiệu lực tại ngày 01 để sinh phiếu hoặc sinh bù. Mức ô tô của repo mẫu dùng cho dữ liệu thử, chờ xác nhận trước khi cấu hình thật. Cần chốt hộ và loại tính phí nếu xe đổi hộ hoặc loại trong cùng tháng. Thu hộ đối chiếu theo hộ hoặc mã nguồn. | Đổi mức phí hoặc thêm loại xe chỉ thay dữ liệu trong `loai_xe` và `don_gia_gui_xe`. Nếu nhà cung cấp dùng mã khách hàng/công tơ lặp lại qua các kỳ, bổ sung bảng ánh xạ có hiệu lực theo nhà cung cấp, dịch vụ, mã và hộ, rồi liên kết dòng thông báo. |
| `CXN-06` — Hiệu chỉnh dữ liệu lịch sử, khóa kỳ và chạy bù | Chọn dữ liệu tại ngày hiệu lực của kỳ, sinh bù thủ công mặc định. Điều chỉnh hiệu lực hồi tố cần xác nhận riêng. Mọi thay đổi giữ bản chụp của phiếu đã lập. | Nếu cho hồi tố và cần truy lại dữ liệu từng biết ở một thời điểm, thêm phiên bản hoặc nhật ký thay đổi cho `dien_tich_can_ho`, `don_gia_phi` và `don_gia_gui_xe`. Nếu cần khóa kỳ, thêm trạng thái khóa, thời điểm và tài khoản khóa trên `ky_thu`. Nếu tự chạy bù, bổ sung cấu hình lịch khi cần và dùng `lan_sinh_phieu` cùng khóa phiếu hiện có. |

## 7. Ánh xạ schema Buổi 3

[Migration V1](../src/main/resources/db/migration/V1__initial_schema.sql) tạo 20 bảng nghiệp vụ v1.0. Bao gồm `lan_sinh_phieu` và `ket_qua_sinh_phieu` để dùng chung khi lập phiếu thủ công. `muc_phi_nhap_tay`, các bảng v2.0 và cột `phieu_thu.dong_thong_bao_id` thuộc các migration sau. Kiểu kỳ và các giá trị phân loại chung giữ theo ERD để dùng tiếp khi mở rộng.

- Migration tạo `yeu_cau_dang_ky` trước, tạo `tai_khoan`, sau đó mới thêm FK trỏ tới người duyệt. Các FK dùng hành vi mặc định của InnoDB để bảo toàn bản ghi được tham chiếu.
- Các cột mã và tên đăng nhập dùng đối chiếu nhị phân. Dịch vụ Java cần lưu đúng dạng chuẩn hóa trước khi ghi, chẳng hạn mã hộ viết hoa và bỏ khoảng trắng hai đầu. Cột `can_cu_goc` yêu cầu một đối tượng JSON. Từng trường trong đối tượng và giá trị bất biến của phiếu được kiểm tra ở nghiệp vụ.
- Các cột thời điểm hiện có nhận thời điểm UTC do bên ghi truyền vào. Ngoại lệ của module bảo trì V11 được mô tả ở mục 8: lịch, thực tế và nhật ký lưu giờ Việt Nam. Migration khởi tạo cấu trúc; danh mục, đơn giá và tài khoản được tạo khi triển khai nghiệp vụ tương ứng.
- Các kiểm tra chồng lấn khoảng hiệu lực, chủ hộ hiện hành, loại phiếu khớp kỳ và tính nhất quán giữa phiếu và giao dịch thu thuộc giao dịch nghiệp vụ ở mục 4.

## 8. Thiết bị, lịch bảo trì và kỹ thuật viên — V11

```mermaid
erDiagram
    thiet_bi ||..o{ cong_viec_bao_tri : "co lich va lich su"
    tai_khoan |o..o{ cong_viec_bao_tri : "duoc phan cong"
    tai_khoan ||..o{ cong_viec_bao_tri : "tao lich"
    cong_viec_bao_tri ||..o{ lich_su_bao_tri : "ghi tung phien ban"
    tai_khoan ||..o{ lich_su_bao_tri : "thao tac"
    thiet_bi {
        bigint id PK
        varchar ma_thiet_bi UK
        varchar ten
        varchar loai
        varchar vi_tri
        date ngay_su_dung
        enum trang_thai
        bigint phien_ban
    }
    cong_viec_bao_tri {
        bigint id PK
        bigint thiet_bi_id FK
        bigint ky_thuat_vien_id FK "nullable khi chua phan cong"
        datetime bat_dau_du_kien
        datetime ket_thuc_du_kien
        enum trang_thai
        datetime bat_dau_thuc_te
        datetime ket_thuc_thuc_te
        varchar ket_qua
        varchar ly_do_huy
        bigint tao_boi FK
        bigint phien_ban
    }
    lich_su_bao_tri {
        bigint id PK
        bigint cong_viec_id FK
        bigint phien_ban "unique cung cong_viec_id"
        enum hanh_dong
        varchar trang_thai_truoc
        varchar trang_thai_sau
        varchar chi_tiet
        bigint nguoi_thao_tac_id FK
        datetime thoi_diem
    }
```

`tai_khoan.quyen` bổ sung `KY_THUAT_VIEN`; ràng buộc V5 vẫn yêu cầu nhân khẩu chỉ khi là `RESIDENT`, nên kỹ thuật viên là tài khoản nội bộ có `nhan_khau_id` trống. Không tạo bảng tài khoản riêng.

`thiet_bi.ma_thiet_bi` duy nhất sau chuẩn hóa chữ hoa/bỏ khoảng trắng hai đầu. Trạng thái thiết bị là `DANG_HOAT_DONG`, `DANG_BAO_TRI`, `NGUNG_SU_DUNG`. Mỗi lịch chính là một dòng `cong_viec_bao_tri`, không có bản sao công việc. Các khoảng dự kiến dùng `[bắt đầu, kết thúc)`; dịch vụ khóa thiết bị rồi công việc, tiếp theo các ID tài khoản kỹ thuật viên theo thứ tự tăng dần, để kiểm tra chồng lịch trong cùng transaction ở mức READ COMMITTED, kể cả lịch đầu tiên chưa có bản ghi để khóa.

Khóa ngoại giữ lịch sử; không có luồng xóa. CHECK bảo đảm kết thúc dự kiến sau bắt đầu, trạng thái phù hợp phân công, mốc thực tế, kết quả và lý do hủy. Hai cột sinh `thiet_bi_dang_lam`, `ky_thuat_dang_lam` nhận ID chỉ khi đang thực hiện, có khóa duy nhất để bảo đảm tối đa một công việc đang chạy cho mỗi tài nguyên. Chỉ mục theo thiết bị/kỹ thuật viên/trạng thái/thời gian phục vụ lọc và phát hiện xung đột. `phien_ban` bảo vệ form cũ; nhật ký duy nhất theo công việc–phiên bản.

Trong ba bảng V11, mọi `DATETIME(3)` dùng giờ dân sự `Asia/Ho_Chi_Minh` (UTC+7), cả lịch nhập, mốc thực tế và nhật ký; Java lấy thời gian qua `Clock` cùng múi giờ. Các bảng tài khoản, thu phí và cư trú hiện có giữ quy ước thời gian cũ. Chi tiết trạng thái và giả định: [module bảo trì](equipment-maintenance.md).

## 9. Phản ánh, thẻ gửi xe và biên lai

- **Công việc dịch vụ (V12).** `cong_viec_bao_tri.phan_anh_id` là FK tùy chọn về `phan_anh_cu_dan.id`. Công việc phải có thiết bị, phản ánh hoặc cả hai. Quan hệ phản ánh–công việc là 1–N theo lịch sử. Cột sinh `phan_anh_dang_mo` có khóa duy nhất để mỗi phản ánh chỉ có một việc mở. Loại phản ánh thêm `KY_THUAT`.
- **Thẻ gửi xe (V12).** `the_gui_xe.id` là PK và tạo mã hiển thị `TX-<id>`. `dang_ky_id` là FK về `dang_ky_gui_xe`, quan hệ 1–N qua các lần cấp. Cột sinh `dang_ky_hien_tai` có khóa duy nhất. Thẻ lưu thời điểm cấp, khóa, thay thế theo UTC, lý do khóa và FK đến tài khoản cấp hoặc khóa. Cấp lại đánh dấu thẻ đã khóa là đã thay thế rồi ghi thẻ mới trong cùng giao dịch.
- **Biên lai.** Dùng `NT-<giao_dich_nop_tien.id>` cho từng giao dịch đã duyệt và `PT-<phieu_thu.id>` cho lần thu trực tiếp lưu ở `thanh_toan_phieu`. Số tiền trên biên lai lấy từ lần thu tương ứng, còn số dư và trạng thái tổng vẫn lấy theo phiếu.

