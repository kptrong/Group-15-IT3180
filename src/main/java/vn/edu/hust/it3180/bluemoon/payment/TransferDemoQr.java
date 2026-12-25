package vn.edu.hust.it3180.bluemoon.payment;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import javax.imageio.ImageIO;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.qrcode.QRCodeWriter;

public final class TransferDemoQr {
    private TransferDemoQr() {}

    public static byte[] png(BigDecimal amount, String reference) throws IOException {
        try {
            String text = "BLUEMOON DEMO | KHONG THANH TOAN | " + reference + " | " + amount.toPlainString() + " VND";
            var matrix = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 320, 320);
            var image = new BufferedImage(matrix.getWidth(), matrix.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
            for (int y = 0; y < matrix.getHeight(); y++) {
                for (int x = 0; x < matrix.getWidth(); x++) {
                    image.setRGB(x, y, matrix.get(x, y) ? 0x000000 : 0xFFFFFF);
                }
            }
            var output = new ByteArrayOutputStream();
            if (!ImageIO.write(image, "PNG", output)) throw new IOException("Không thể ghi ảnh QR mô phỏng.");
            return output.toByteArray();
        } catch (WriterException invalid) {
            throw new IOException("Không thể tạo ảnh QR mô phỏng.", invalid);
        }
    }

}
