package com.codingshuttle.linkedInProject.uploader_service.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetUrlRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "uploader.provider", havingValue = "s3", matchIfMissing = true)
public class AwsS3UploaderService implements UploaderService {

    private final S3Client s3Client;

    @Value("${aws.s3.bucket-name}")
    private String bucketName;

    @Override
    public String upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File must not be empty");
        }

        String key = buildObjectKey(file.getOriginalFilename());

        PutObjectRequest.Builder request = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .contentLength(file.getSize());
        if (StringUtils.hasText(file.getContentType())) {
            request.contentType(file.getContentType());
        }

        try (InputStream inputStream = file.getInputStream()) {
            s3Client.putObject(request.build(), RequestBody.fromInputStream(inputStream, file.getSize()));
        } catch (IOException | SdkException e) {
            log.error("Failed to upload file {} to S3 bucket {}", key, bucketName, e);
            throw new RuntimeException("Failed to upload file to S3", e);
        }

        String url = s3Client.utilities()
                .getUrl(GetUrlRequest.builder().bucket(bucketName).key(key).build())
                .toExternalForm();
        log.info("Uploaded file to S3: {}", url);
        return url;
    }

    private String buildObjectKey(String originalFilename) {
        String cleanName = StringUtils.hasText(originalFilename)
                ? StringUtils.getFilename(StringUtils.cleanPath(originalFilename))
                : "file";
        // Keep keys URL-friendly: replace anything other than letters, digits, dot, dash, underscore
        cleanName = cleanName.replaceAll("[^A-Za-z0-9._-]", "_");
        return UUID.randomUUID() + "-" + cleanName;
    }
}
