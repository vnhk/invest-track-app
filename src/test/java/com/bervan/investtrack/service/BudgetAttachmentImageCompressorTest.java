package com.bervan.investtrack.service;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.util.Iterator;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class BudgetAttachmentImageCompressorTest {
    private final BudgetAttachmentImageCompressor compressor = new BudgetAttachmentImageCompressor();

    @Test
    void nonImageFilesKeepTheirBytesAndMetadata() throws Exception {
        byte[] source = "receipt text".getBytes();
        MockMultipartFile file = new MockMultipartFile("files", "receipt.txt", "text/plain", source);

        BudgetAttachmentImageCompressor.CompressedFile result = compressor.compress(file);

        assertThat(result.fileName()).isEqualTo("receipt.txt");
        assertThat(result.contentType()).isEqualTo("text/plain");
        assertThat(result.content()).isEqualTo(source);
    }

    @Test
    void largeImageIsReencodedAsJpegNearTheTargetAndRemainsReadable() throws Exception {
        byte[] source = createNoisyJpeg(2000, 1500);
        MockMultipartFile file = new MockMultipartFile("files", "receipt.png", "image/png", source);

        BudgetAttachmentImageCompressor.CompressedFile result = compressor.compress(file);
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(result.content()));

        assertThat(result.fileName()).isEqualTo("receipt.jpg");
        assertThat(result.contentType()).isEqualTo("image/jpeg");
        assertThat(result.content()).isNotEmpty().isNotEqualTo(source);
        assertThat(result.content().length).isLessThanOrEqualTo(500_000);
        assertThat(decoded).isNotNull();
        assertThat(decoded.getWidth()).isGreaterThanOrEqualTo(720);
        assertThat(decoded.getHeight()).isGreaterThanOrEqualTo(540);
    }

    @Test
    void compressedReceiptPreservesReadableDarkTextOnLightPaper() throws Exception {
        BufferedImage receipt = new BufferedImage(1200, 1800, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = receipt.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, receipt.getWidth(), receipt.getHeight());
        graphics.setColor(Color.BLACK);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 44));
        graphics.drawString("GROCERY STORE", 80, 140);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 30));
        graphics.drawString("Bread          4.99", 80, 280);
        graphics.drawString("Milk           3.49", 80, 340);
        graphics.drawString("TOTAL          8.48", 80, 460);
        graphics.dispose();
        ByteArrayOutputStream sourceBytes = new ByteArrayOutputStream();
        ImageIO.write(receipt, "png", sourceBytes);
        MockMultipartFile file = new MockMultipartFile("files", "receipt.png", "image/png", sourceBytes.toByteArray());

        var result = compressor.compress(file);
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(result.content()));
        long darkPixels = 0;
        for (int y = 0; y < decoded.getHeight(); y++) {
            for (int x = 0; x < decoded.getWidth(); x++) {
                Color pixel = new Color(decoded.getRGB(x, y));
                if (pixel.getRed() < 90 && pixel.getGreen() < 90 && pixel.getBlue() < 90) darkPixels++;
            }
        }

        assertThat(decoded.getWidth()).isGreaterThanOrEqualTo(720);
        assertThat(decoded.getHeight()).isGreaterThanOrEqualTo(1000);
        assertThat(darkPixels).isGreaterThan(1_000);
    }

    private byte[] createNoisyJpeg(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(42);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, random.nextInt(0x1000000));
            }
        }

        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        ImageWriter writer = writers.next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ImageOutputStream output = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(output);
            ImageWriteParam parameters = writer.getDefaultWriteParam();
            parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            parameters.setCompressionQuality(0.95f);
            writer.write(null, new IIOImage(image, null, null), parameters);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }
}
