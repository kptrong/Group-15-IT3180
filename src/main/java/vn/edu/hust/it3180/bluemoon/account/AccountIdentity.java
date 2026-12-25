package vn.edu.hust.it3180.bluemoon.account;

public record AccountIdentity(long id, String username, String displayName, Role role) {
    public enum Role {
        CAP_TAI_KHOAN,
        NGHIEP_VU,
        RESIDENT,
        KY_THUAT_VIEN
    }
}
