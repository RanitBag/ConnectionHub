package com.codingshuttle.linkedInProject.uploader_service.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Utilities;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AwsS3UploaderServiceTest {

    private S3Client s3Client;
    private AwsS3UploaderService uploaderService;

    @BeforeEach
    void setUp() {
        s3Client = mock(S3Client.class);
        when(s3Client.utilities()).thenReturn(S3Utilities.builder().region(Region.AP_SOUTH_1).build());
        uploaderService = new AwsS3UploaderService(s3Client);
        ReflectionTestUtils.setField(uploaderService, "bucketName", "test-bucket");
    }

    @Test
    void uploadPutsObjectAndReturnsUrl() {
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenReturn(PutObjectResponse.builder().build());
        MockMultipartFile file = new MockMultipartFile("file", "my photo.png", "image/png", new byte[]{1, 2, 3});

        String url = uploaderService.upload(file);

        ArgumentCaptor<PutObjectRequest> captor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(captor.capture(), any(RequestBody.class));
        PutObjectRequest request = captor.getValue();
        assertThat(request.bucket()).isEqualTo("test-bucket");
        assertThat(request.key()).endsWith("-my_photo.png");
        assertThat(request.contentType()).isEqualTo("image/png");
        assertThat(request.contentLength()).isEqualTo(3L);
        assertThat(url).isEqualTo("https://test-bucket.s3.ap-south-1.amazonaws.com/" + request.key());
    }

    @Test
    void uploadRejectsEmptyFile() {
        MockMultipartFile file = new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]);

        assertThatThrownBy(() -> uploaderService.upload(file)).isInstanceOf(IllegalArgumentException.class);
        verify(s3Client, never()).putObject(any(PutObjectRequest.class), any(RequestBody.class));
    }

    @Test
    void uploadWrapsS3Errors() {
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenThrow(S3Exception.builder().message("Access Denied").build());
        MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain", new byte[]{1});

        assertThatThrownBy(() -> uploaderService.upload(file))
                .isInstanceOf(RuntimeException.class)
                .hasCauseInstanceOf(S3Exception.class);
    }
}
