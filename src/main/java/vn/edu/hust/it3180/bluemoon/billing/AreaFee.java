package vn.edu.hust.it3180.bluemoon.billing;

enum AreaFee {
    MANAGEMENT("QL", "TV04_QL", "Phí quản lý"),
    SERVICE("DV", "TV04_DV", "Phí dịch vụ");

    final String code;
    final String demoCode;
    final String label;

    AreaFee(String code, String demoCode, String label) {
        this.code = code;
        this.demoCode = demoCode;
        this.label = label;
    }

    static AreaFee find(String code) {
        for (var type : values()) {
            if (type.code.equals(code) || type.demoCode.equals(code)) return type;
        }
        return null;
    }
}
