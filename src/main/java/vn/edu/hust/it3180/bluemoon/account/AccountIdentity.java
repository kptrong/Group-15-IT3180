package vn.edu.hust.it3180.bluemoon.account;

public record AccountIdentity(long id, String username, String displayName, Role role) {
    public enum Role {
        // Giữ mã lưu trong MySQL để các tài khoản hiện có tiếp tục sử dụng được.
        CAP_TAI_KHOAN("Quản trị viên"),
        NGHIEP_VU("Ban quản lý"),
        RESIDENT("Cư dân"),
        KY_THUAT_VIEN("Kỹ thuật viên");

        private final String label;

        Role(String label) { this.label = label; }

        public String label() { return label; }
    }
}
