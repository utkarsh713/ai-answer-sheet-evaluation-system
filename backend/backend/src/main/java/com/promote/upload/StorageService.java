package com.promote.upload;

import com.promote.common.ApiException;
import com.promote.config.PromoteProperties;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Local-disk file storage. Files get server-generated names (UUID); the client's filename is never used as a path.
 * Uploads are streamed to a temp file (hashing as they go) so a large PDF is never held fully in memory.
 */
@Service
public class StorageService {
    public record Stored(String key, String mime, long size, String sha256) { }

    private final Path root;
    private final long maxBytes;

    public StorageService(PromoteProperties props) throws IOException {
        this.root = Path.of(props.uploadDir()).toAbsolutePath().normalize();
        this.maxBytes = props.maxUploadMb() * 1024 * 1024;
        Files.createDirectories(root.resolve("tmp"));
    }

    /** Validates by file CONTENT (magic bytes + end marker), not by filename, extension or browser MIME type. */
    public Stored store(MultipartFile file, String subdir) {
        Path tmp = null;
        try {
            tmp = Files.createTempFile(root.resolve("tmp"), "up", ".part");
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            long size = 0;
            try (InputStream in = file.getInputStream(); var out = Files.newOutputStream(tmp)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) {
                    size += n;
                    if (size > maxBytes) throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "File exceeds the " + (maxBytes / 1024 / 1024) + " MB limit");
                    digest.update(buf, 0, n);
                    out.write(buf, 0, n);
                }
            }
            if (size == 0) throw ApiException.unprocessable("Uploaded file is empty");
            String[] kind = sniff(tmp, size);   // {mime, extension}
            String key = subdir + "/" + UUID.randomUUID().toString().replace("-", "") + kind[1];
            Path dest = root.resolve(key).normalize();
            Files.createDirectories(dest.getParent());
            Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING);
            tmp = null;
            return new Stored(key, kind[0], size, HexFormat.of().formatHex(digest.digest()));
        } catch (IOException | NoSuchAlgorithmException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not store the file");
        } finally {
            if (tmp != null) try { Files.deleteIfExists(tmp); } catch (IOException ignored) { }
        }
    }

    private String[] sniff(Path p, long size) throws IOException {
        try (RandomAccessFile f = new RandomAccessFile(p.toFile(), "r")) {
            byte[] head = new byte[8];
            f.readFully(head, 0, (int) Math.min(8, size));
            byte[] tail = new byte[(int) Math.min(2048, size)];
            f.seek(size - tail.length);
            f.readFully(tail);
            if (starts(head, "%PDF-".getBytes(StandardCharsets.ISO_8859_1))) {
                if (!new String(tail, StandardCharsets.ISO_8859_1).contains("%%EOF")) throw ApiException.unprocessable("PDF appears truncated or malformed (no end-of-file marker)");
                return new String[]{"application/pdf", ".pdf"};
            }
            if (starts(head, new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A})) {
                String t = new String(tail, Math.max(0, tail.length - 32), Math.min(32, tail.length), StandardCharsets.ISO_8859_1);
                if (!t.contains("IEND")) throw ApiException.unprocessable("PNG appears truncated or malformed");
                return new String[]{"image/png", ".png"};
            }
            if (starts(head, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) {
                if (tail.length < 2 || tail[tail.length - 2] != (byte) 0xFF || tail[tail.length - 1] != (byte) 0xD9) throw ApiException.unprocessable("JPEG appears truncated or malformed");
                return new String[]{"image/jpeg", ".jpg"};
            }
        }
        throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported or corrupted file. Only PDF, PNG and JPEG are accepted");
    }

    private static boolean starts(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) if (data[i] != prefix[i]) return false;
        return true;
    }

    /** Turns a stored key back into a file path, refusing anything that escapes the storage root. */
    public Path resolve(String key) {
        Path p = root.resolve(key).normalize();
        if (!p.startsWith(root) || !Files.isRegularFile(p)) throw ApiException.notFound("File");
        return p;
    }

    public void remove(String key) {
        try { Files.deleteIfExists(resolve(key)); } catch (IOException | ApiException ignored) { }
    }
}
