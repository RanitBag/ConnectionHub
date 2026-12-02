package com.ranit.connectionHub.postsService.service;

import com.ranit.connectionHub.postsService.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PostImageValidatorTest {

    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D};
    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F', 0, 1};
    static final byte[] GIF = "GIF89a......".getBytes(StandardCharsets.US_ASCII);
    static final byte[] WEBP = "RIFF\0\0\0\0WEBPVP8 ".getBytes(StandardCharsets.US_ASCII);

    private final PostImageValidator validator = new PostImageValidator();

    @Test
    void acceptsRealImages() {
        assertThatCode(() -> validator.validate(file("image/png", PNG))).doesNotThrowAnyException();
        assertThatCode(() -> validator.validate(file("image/jpeg", JPEG))).doesNotThrowAnyException();
        assertThatCode(() -> validator.validate(file("image/gif", GIF))).doesNotThrowAnyException();
        assertThatCode(() -> validator.validate(file("image/webp", WEBP))).doesNotThrowAnyException();
    }

    @Test
    void rejectsNonImageContentTypes() {
        assertThatThrownBy(() -> validator.validate(file("text/html", "<html></html>".getBytes())))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Only JPEG, PNG, GIF or WebP images are allowed");
        assertThatThrownBy(() -> validator.validate(file(null, PNG)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsHtmlDisguisedAsAnImage() {
        byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> validator.validate(file("image/png", html)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("The file content is not a valid PNG image");
    }

    @Test
    void rejectsADeclaredTypeThatDoesNotMatchTheContent() {
        assertThatThrownBy(() -> validator.validate(file("image/jpeg", PNG)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("The file content is not a valid JPEG image");
    }

    @Test
    void rejectsFilesOver5Mb() {
        byte[] big = new byte[(int) PostImageValidator.MAX_SIZE_BYTES + 1];
        System.arraycopy(PNG, 0, big, 0, PNG.length);
        assertThatThrownBy(() -> validator.validate(file("image/png", big)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Image must be at most 5 MB");
    }

    static MockMultipartFile file(String contentType, byte[] content) {
        return new MockMultipartFile("file", "upload", contentType, content);
    }
}
