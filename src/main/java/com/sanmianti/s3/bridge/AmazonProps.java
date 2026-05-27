package com.sanmianti.s3.bridge;

import lombok.Data;

/**
 * OSS相关配置
 */
@Data
public class AmazonProps {

    private String accessKey;

    private String secretKey;

    private String endpoint;

    private String region;

    private String protocol;

    private String bucketName;

}
