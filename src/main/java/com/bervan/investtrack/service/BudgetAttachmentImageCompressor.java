package com.bervan.investtrack.service;

import net.coobird.thumbnailator.Thumbnails;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;

@Component
public class BudgetAttachmentImageCompressor {
    private static final long TARGET_SIZE_BYTES = 500_000L;
    private static final int[] MAX_DIMENSIONS = {1600, 1200, 900, 720};
    private static final double[] QUALITIES = {0.82, 0.74, 0.66, 0.58, 0.5};

    public CompressedFile compress(MultipartFile file) throws IOException {
        String originalName = safeFileName(file.getOriginalFilename());
        String contentType = file.getContentType();
        byte[] source = file.getBytes();
        if (!isImage(contentType, originalName)) {
            return new CompressedFile(originalName, normalizedContentType(contentType), source);
        }

        byte[] best = null;
        for (int dimension : MAX_DIMENSIONS) {
            for (double quality : QUALITIES) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                Thumbnails.of(new ByteArrayInputStream(source))
                        .size(dimension, dimension)
                        .outputFormat("jpg")
                        .outputQuality(quality)
                        .keepAspectRatio(true)
                        .toOutputStream(output);
                byte[] candidate = output.toByteArray();
                best = candidate;
                if (candidate.length <= TARGET_SIZE_BYTES) {
                    return new CompressedFile(asJpegName(originalName), "image/jpeg", candidate);
                }
            }
        }

        // Preserve the best available image if reaching the target would require excessive quality loss.
        return new CompressedFile(asJpegName(originalName), "image/jpeg", best == null ? source : best);
    }

    private boolean isImage(String contentType, String fileName) {
        return (contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("image/"))
                || fileName.matches("(?i).*\\.(jpg|jpeg|png|gif|webp|bmp|tif|tiff|heic|heif)$");
    }

    private String normalizedContentType(String contentType) {
        return contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType;
    }

    private String safeFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) return "attachment";
        String normalized = fileName.replace('\\', '/');
        normalized = normalized.substring(normalized.lastIndexOf('/') + 1);
        normalized = normalized.replaceAll("[\\r\\n\\t]", "_");
        return normalized.length() > 255 ? normalized.substring(normalized.length() - 255) : normalized;
    }

    private String asJpegName(String fileName) {
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        return base + ".jpg";
    }

    public record CompressedFile(String fileName, String contentType, byte[] content) {
    }
}
