package com.puppyshome.backend.complaint;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComplaintImageStorageTests {

    @TempDir
    Path temporaryDirectory;

    @Test
    void storesByGeneratedKeyAndLoadsOnlyVerifiedPng() throws IOException {
        byte[] png = new byte[] {
                (byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 0
        };
        ComplaintImageStorage storage =
                new ComplaintImageStorage(temporaryDirectory.toString());

        ComplaintImageStorage.StoredImage stored = storage.store(
                new MockMultipartFile(
                        "file", "../../private.png", "image/png", png));

        assertTrue(stored.storageKey().matches(
                "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"));
        assertEquals(png.length, stored.sizeBytes());
        assertArrayEquals(png, storage.load(stored.storageKey()).getContentAsByteArray());
        storage.delete(stored.storageKey());
        assertTrue(Files.notExists(temporaryDirectory.resolve(stored.storageKey())));
    }

    @Test
    void rejectsMimeSpoofingAndUnsupportedSignatures() {
        ComplaintImageStorage storage =
                new ComplaintImageStorage(temporaryDirectory.toString());
        byte[] png = new byte[] {
                (byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a
        };
        assertThrows(ComplaintInputException.class, () -> storage.store(
                new MockMultipartFile("file", "image.png", "image/jpeg", png)));
        assertThrows(ComplaintInputException.class, () -> storage.store(
                new MockMultipartFile(
                        "file", "image.gif", "image/gif", new byte[] { 'G', 'I', 'F' })));
    }

    @Test
    void acceptsJpegAndWebpSignatures() {
        ComplaintImageStorage storage =
                new ComplaintImageStorage(temporaryDirectory.toString());
        var jpeg = storage.store(new MockMultipartFile(
                "file",
                "image.jpg",
                "image/jpeg",
                new byte[] { (byte) 0xff, (byte) 0xd8, (byte) 0xff }));
        var webp = storage.store(new MockMultipartFile(
                "file",
                "image.webp",
                "image/webp",
                new byte[] { 'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P' }));

        assertEquals("image/jpeg", jpeg.mimeType());
        assertEquals("image/webp", webp.mimeType());
        storage.delete(jpeg.storageKey());
        storage.delete(webp.storageKey());
    }

    @Test
    void acceptsExactLimitAndRejectsOneByteOver() {
        ComplaintImageStorage storage =
                new ComplaintImageStorage(temporaryDirectory.toString());

        ComplaintImageStorage.StoredImage stored = storage.store(
                imageOfSize(ComplaintImageStorage.MAX_FILE_SIZE));

        assertEquals(ComplaintImageStorage.MAX_FILE_SIZE, stored.sizeBytes());
        storage.delete(stored.storageKey());
        assertThrows(ComplaintInputException.class, () -> storage.store(
                imageOfSize(ComplaintImageStorage.MAX_FILE_SIZE + 1)));
    }

    @Test
    void reportsStorageIoFailures() throws IOException {
        Path occupied = temporaryDirectory.resolve("occupied");
        Files.writeString(occupied, "not a directory");
        ComplaintImageStorage storage = new ComplaintImageStorage(
                occupied.resolve("evidence").toString());

        assertThrows(ComplaintStorageException.class, () -> storage.store(
                new MockMultipartFile(
                        "file",
                        "image.png",
                        "image/png",
                        new byte[] {
                                (byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a
                        })));
    }

    private MultipartFile imageOfSize(long size) {
        return new MultipartFile() {
            private final byte[] signature = {
                    (byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a
            };

            @Override
            public String getName() {
                return "file";
            }

            @Override
            public String getOriginalFilename() {
                return "../../client.png";
            }

            @Override
            public String getContentType() {
                return "image/png";
            }

            @Override
            public boolean isEmpty() {
                return size == 0;
            }

            @Override
            public long getSize() {
                return size;
            }

            @Override
            public byte[] getBytes() {
                throw new UnsupportedOperationException();
            }

            @Override
            public InputStream getInputStream() {
                return new InputStream() {
                    private long position;

                    @Override
                    public int read() {
                        if (position >= size) {
                            return -1;
                        }
                        int value = position < signature.length
                                ? signature[(int) position] & 0xff
                                : 0;
                        position++;
                        return value;
                    }

                    @Override
                    public int read(byte[] bytes, int offset, int length) {
                        if (position >= size) {
                            return -1;
                        }
                        int count = (int) Math.min(length, size - position);
                        for (int index = 0; index < count; index++) {
                            bytes[offset + index] = position + index < signature.length
                                    ? signature[(int) (position + index)]
                                    : 0;
                        }
                        position += count;
                        return count;
                    }
                };
            }

            @Override
            public void transferTo(File destination) {
                throw new UnsupportedOperationException();
            }
        };
    }
}
