package com.nhajc.server.storage;

import static org.assertj.core.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class ImageStorageTest {
    private final ImageStorage images = new ImageStorage(null, null);

    @Test
    void resizesImageAndStripsMetadata() throws Exception {
        var encoded = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1800, 900, BufferedImage.TYPE_INT_RGB), "png", encoded);
        var image =
                images.fromMultipart(new MockMultipartFile("avatar", "avatar.png", "image/png", encoded.toByteArray()));
        var decoded = ImageIO.read(new ByteArrayInputStream(image.bytes()));
        assertThat(decoded.getWidth()).isEqualTo(600);
        assertThat(decoded.getHeight()).isEqualTo(300);
        assertThat(image.contentType()).isEqualTo(MediaType.IMAGE_PNG);
    }

    @Test
    void nullImageIsOptionalButEmptyOrInvalidFileIsRejected() throws Exception {
        assertThat(images.fromMultipart(null)).isNull();
        assertThatThrownBy(() -> images.fromMultipart(new MockMultipartFile("avatar", new byte[0])))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() ->
                        images.fromMultipart(
                                new MockMultipartFile("avatar", "bad.png", "image/png", new byte[] {1, 2})))
                .isInstanceOf(ResponseStatusException.class);
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", bytes);
        assertThatThrownBy(() -> images.normalize(bytes.toByteArray(), "image/jpeg"))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void oversizedImageReturns413() {
        assertThatThrownBy(() -> images.normalize(new byte[5 * 1024 * 1024 + 1], "image/png"))
                .isInstanceOfSatisfying(
                        ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode().value()).isEqualTo(413));
    }
}
