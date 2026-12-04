package com.puppyshome.backend.complaint;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Component
public class ComplaintImageStorage {

    static final long MAX_FILE_SIZE = 100_000_000L;

    private final Path directory;

    public ComplaintImageStorage(
            @Value("${complaint.storage.directory:./data/complaint-evidence}")
            String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    public StoredImage store(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > MAX_FILE_SIZE) {
            throw new ComplaintInputException("VALIDATION_ERROR");
        }

        Path temporaryFile = null;
        try {
            Files.createDirectories(directory);
            temporaryFile = Files.createTempFile(directory, ".complaint-", ".tmp");
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, temporaryFile, StandardCopyOption.REPLACE_EXISTING);
            }

            long actualSize = Files.size(temporaryFile);
            if (actualSize == 0
                    || actualSize > MAX_FILE_SIZE
                    || actualSize != file.getSize()) {
                throw new ComplaintInputException("VALIDATION_ERROR");
            }

            String mimeType = detectImageType(temporaryFile);
            if (!mimeType.equals(file.getContentType())) {
                throw new ComplaintInputException("VALIDATION_ERROR");
            }

            String storageKey = UUID.randomUUID().toString();
            Path storedFile = resolve(storageKey);
            try {
                Files.move(temporaryFile, storedFile, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporaryFile, storedFile);
            }
            return new StoredImage(storageKey, mimeType, actualSize);
        } catch (ComplaintInputException exception) {
            removeTemporaryFile(temporaryFile);
            throw exception;
        } catch (IOException exception) {
            removeTemporaryFile(temporaryFile);
            throw new ComplaintStorageException(
                    "Không thể lưu evidence image.", exception);
        }
    }

    public Resource load(String storageKey) {
        Path path = resolve(storageKey);
        if (!Files.isRegularFile(path)) {
            throw new ComplaintStorageException(
                    "Không tìm thấy evidence image trong private storage.",
                    new IOException("Evidence image file is missing."));
        }
        return new FileSystemResource(path);
    }

    public void delete(String storageKey) {
        Path path = resolve(storageKey);
        try {
            if (!Files.deleteIfExists(path)) {
                throw new IOException("Evidence image file is missing.");
            }
        } catch (IOException exception) {
            throw new ComplaintStorageException(
                    "Không thể xóa evidence image.", exception);
        }
    }

    private Path resolve(String storageKey) {
        if (storageKey == null || !storageKey.matches(
                "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
            throw new ComplaintStorageException(
                    "Storage key không hợp lệ.", new IllegalArgumentException());
        }
        Path path = directory.resolve(storageKey).normalize();
        if (!directory.equals(path.getParent())) {
            throw new ComplaintStorageException(
                    "Storage key không hợp lệ.", new IllegalArgumentException());
        }
        return path;
    }

    private String detectImageType(Path path) throws IOException {
        byte[] signature;
        try (InputStream input = Files.newInputStream(path)) {
            signature = input.readNBytes(12);
        }
        int count = signature.length;
        if (count >= 3
                && (signature[0] & 0xff) == 0xff
                && (signature[1] & 0xff) == 0xd8
                && (signature[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        if (count >= 8
                && (signature[0] & 0xff) == 0x89
                && signature[1] == 'P'
                && signature[2] == 'N'
                && signature[3] == 'G'
                && (signature[4] & 0xff) == 0x0d
                && (signature[5] & 0xff) == 0x0a
                && (signature[6] & 0xff) == 0x1a
                && (signature[7] & 0xff) == 0x0a) {
            return "image/png";
        }
        if (count >= 12
                && signature[0] == 'R'
                && signature[1] == 'I'
                && signature[2] == 'F'
                && signature[3] == 'F'
                && signature[8] == 'W'
                && signature[9] == 'E'
                && signature[10] == 'B'
                && signature[11] == 'P') {
            return "image/webp";
        }
        throw new ComplaintInputException("VALIDATION_ERROR");
    }

    private void removeTemporaryFile(Path temporaryFile) {
        if (temporaryFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(temporaryFile);
        } catch (IOException exception) {
            throw new ComplaintStorageException(
                    "Không thể dọn temporary evidence image.", exception);
        }
    }

    public record StoredImage(String storageKey, String mimeType, long sizeBytes) {
    }
}
