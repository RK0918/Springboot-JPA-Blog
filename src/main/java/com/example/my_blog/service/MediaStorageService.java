package com.example.my_blog.service;

import com.example.my_blog.dto.MediaPresignRequestDto;
import com.example.my_blog.dto.MediaPresignResponseDto;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class MediaStorageService {

    public static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024; // 10MB (JPG/PNG/GIF/WebP)
    public static final long MAX_VIDEO_BYTES = 30L * 1024 * 1024; // 30MB (MP4/WebM/MOV)
    private static final Duration PRESIGN_TTL = Duration.ofMinutes(5);
    private static final DateTimeFormatter YEAR_MONTH_FMT = DateTimeFormatter.ofPattern("yyyy/MM");

    // XSS 위험이 있는 SVG·HTML 등은 제외하고 안전한 이미지/영상 MIME만 화이트리스트 허용
    private static final Map<String, String> IMAGE_MIME_TO_EXT = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/gif", "gif",
            "image/webp", "webp"
    );

    private static final Map<String, String> VIDEO_MIME_TO_EXT = Map.of(
            "video/mp4", "mp4",
            "video/webm", "webm",
            "video/quicktime", "mov"
    );

    private static final Map<String, String> EXT_FALLBACK_MIME = Map.of(
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "gif", "image/gif",
            "webp", "image/webp",
            "mp4", "video/mp4",
            "webm", "video/webm",
            "mov", "video/quicktime"
    );

    private final String endpoint;
    private final String accessKey;
    private final String secretKey;
    private final String bucket;
    private final String publicUrl;

    private volatile S3Presigner presigner;

    public MediaStorageService(
            @Value("${r2.endpoint:}") String endpoint,
            @Value("${r2.access-key:}") String accessKey,
            @Value("${r2.secret-key:}") String secretKey,
            @Value("${r2.bucket:cocomi-media}") String bucket,
            @Value("${r2.public-url:}") String publicUrl) {
        this.endpoint = endpoint;
        this.accessKey = accessKey;
        this.secretKey = secretKey;
        this.bucket = bucket;
        this.publicUrl = publicUrl;
    }

    public MediaPresignResponseDto createPresignedUpload(MediaPresignRequestDto request) {
        if (request == null) {
            throw new IllegalArgumentException("업로드 요청 정보가 비어 있습니다.");
        }
        if (!isConfigured()) {
            throw new IllegalArgumentException("미디어 스토리지(R2) 환경변수가 설정되지 않았습니다.");
        }

        String mime = resolveMimeType(request.getContentType(), request.getFileName());
        boolean isImage = IMAGE_MIME_TO_EXT.containsKey(mime);
        boolean isVideo = VIDEO_MIME_TO_EXT.containsKey(mime);
        if (!isImage && !isVideo) {
            throw new IllegalArgumentException("지원하지 않는 파일 형식입니다. (이미지: JPG·PNG·GIF·WebP / 영상: MP4·WebM·MOV)");
        }

        long fileSize = request.getFileSize();
        if (fileSize <= 0) {
            throw new IllegalArgumentException("올바른 파일 크기가 아닙니다.");
        }
        if (isImage && fileSize > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("이미지·GIF·WebP는 최대 10MB까지 업로드할 수 있습니다.");
        }
        if (isVideo && fileSize > MAX_VIDEO_BYTES) {
            throw new IllegalArgumentException("영상은 최대 30MB까지 업로드할 수 있습니다.");
        }

        String ext = isImage ? IMAGE_MIME_TO_EXT.get(mime) : VIDEO_MIME_TO_EXT.get(mime);
        String objectKey = "uploads/" + LocalDate.now().format(YEAR_MONTH_FMT) + "/"
                + UUID.randomUUID().toString().replace("-", "") + "." + ext;

        // Content-Length는 브라우저 CORS preflight(OPTIONS) 충돌 방지를 위해 서명에서 제외하고 Content-Type만 서명
        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                .bucket(bucket.trim())
                .key(objectKey)
                .contentType(mime)
                .build();

        PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(PRESIGN_TTL)
                .putObjectRequest(putObjectRequest)
                .build();

        PresignedPutObjectRequest presigned = getPresigner().presignPutObject(presignRequest);
        String cleanPublicBase = stripTrailingSlash(publicUrl.trim());

        return new MediaPresignResponseDto(
                presigned.url().toString(),
                cleanPublicBase + "/" + objectKey,
                mime,
                isImage ? "image" : "video"
        );
    }

    private boolean isConfigured() {
        return isNotBlank(endpoint) && isNotBlank(accessKey)
                && isNotBlank(secretKey) && isNotBlank(bucket) && isNotBlank(publicUrl);
    }

    private boolean isNotBlank(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private String resolveMimeType(String rawContentType, String fileName) {
        String normalized = (rawContentType == null) ? "" : rawContentType.trim().toLowerCase(Locale.ROOT);
        int semi = normalized.indexOf(';');
        if (semi >= 0) {
            normalized = normalized.substring(0, semi).trim();
        }
        if ("image/jpg".equals(normalized)) {
            normalized = "image/jpeg";
        }
        if (!normalized.isEmpty() && !"application/octet-stream".equals(normalized)) {
            return normalized;
        }
        if (fileName != null) {
            int dot = fileName.lastIndexOf('.');
            if (dot >= 0 && dot < fileName.length() - 1) {
                String ext = fileName.substring(dot + 1).trim().toLowerCase(Locale.ROOT);
                return EXT_FALLBACK_MIME.getOrDefault(ext, "");
            }
        }
        return "";
    }

    private S3Presigner getPresigner() {
        S3Presigner current = this.presigner;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (this.presigner == null) {
                String cleanBucket = bucket.trim();
                String cleanEndpoint = stripTrailingSlash(endpoint.trim());
                // 버킷 경로가 포함된 R2 엔드포인트를 붙여넣은 경우 중복 경로(/bucket/bucket/...) 방지
                if (cleanEndpoint.endsWith("/" + cleanBucket)) {
                    cleanEndpoint = cleanEndpoint.substring(0, cleanEndpoint.length() - cleanBucket.length() - 1);
                }

                AwsBasicCredentials credentials = AwsBasicCredentials.create(accessKey.trim(), secretKey.trim());
                S3Configuration s3Config = S3Configuration.builder()
                        .pathStyleAccessEnabled(true)
                        .chunkedEncodingEnabled(false)
                        .build();

                this.presigner = S3Presigner.builder()
                        .endpointOverride(URI.create(cleanEndpoint))
                        .region(Region.of("auto"))
                        .credentialsProvider(StaticCredentialsProvider.create(credentials))
                        .serviceConfiguration(s3Config)
                        .build();
            }
            return this.presigner;
        }
    }

    private String stripTrailingSlash(String value) {
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    @PreDestroy
    public void close() {
        if (this.presigner != null) {
            this.presigner.close();
        }
    }
}
