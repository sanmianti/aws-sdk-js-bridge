package com.sanmianti.s3.bridge;

import cn.hutool.core.util.StrUtil;
import com.amazonaws.*;
import com.amazonaws.auth.BasicAWSCredentials;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.S3ClientOptions;
import com.amazonaws.services.s3.model.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;

import java.io.*;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * OSS实际操作工具类
 */
@Slf4j
public class AmazonUtils {


    private volatile static AmazonS3 amazonS3;

    private volatile static AmazonProps amazonProps;

    public static AmazonProps getAmazonProps() {
        if (amazonProps != null) {
            return amazonProps;
        }
        Environment environment = SpringUtils.getBean(Environment.class);
        String accessKey = environment.getProperty("spring.aws.accessKey");
        String secretKey = environment.getProperty("spring.aws.secretKey");
        String endpoint = environment.getProperty("spring.aws.endpoint");
        String region = environment.getProperty("spring.aws.region");
        String protocol = environment.getProperty("spring.aws.protocol");
        String bucketName = environment.getProperty("spring.aws.bucketName");

        amazonProps = new AmazonProps();
        amazonProps.setAccessKey(accessKey);
        amazonProps.setSecretKey(secretKey);
        amazonProps.setEndpoint(endpoint);
        amazonProps.setRegion(region);
        amazonProps.setProtocol(protocol);
        amazonProps.setBucketName(bucketName);
        return amazonProps;
    }

    public static AmazonS3 getAmazonS3() {

        if (amazonS3 != null) {
            return amazonS3;
        }
        if (amazonProps == null) {
            amazonProps = getAmazonProps();
        }
        if (StrUtil.isBlankIfStr(amazonProps.getSecretKey())) {
            return new AmazonS3Client();
        }
        System.setProperty(SDKGlobalConfiguration.DISABLE_CERT_CHECKING_SYSTEM_PROPERTY, "true");
        BasicAWSCredentials cred = new BasicAWSCredentials(amazonProps.getAccessKey(), amazonProps.getSecretKey());
        ClientConfiguration clientConfiguration = new ClientConfiguration();
        if (amazonProps.getProtocol() == null || amazonProps.getProtocol().equals("https")) {
            clientConfiguration.setProtocol(Protocol.HTTPS);
        } else {
            clientConfiguration.setProtocol(Protocol.HTTP);
        }
        amazonS3 = new AmazonS3Client(cred, clientConfiguration);
        S3ClientOptions options = S3ClientOptions.builder().setPathStyleAccess(false).setPayloadSigningEnabled(true).disableChunkedEncoding().build();
        amazonS3.setS3ClientOptions(options);
        amazonS3.setEndpoint(amazonProps.getEndpoint());
        return amazonS3;
    }

    public static List<String> getBucketList() {
        List<String> list = new ArrayList<>();
        try {
            List<Bucket> buckets = getAmazonS3().listBuckets();
            for (Bucket b : buckets) {
                list.add(b.getName());
            }
        } catch (AmazonS3Exception e) {
            log.info(e.getErrorMessage());
        }
        return list;
    }

    public static boolean createBucket(String bucketName) {
        if (getAmazonS3().doesBucketExist(bucketName)) {
            log.info("Bucket %s already exists.\n", bucketName);
        } else {
            try {

                getAmazonS3().createBucket(bucketName);
                return true;
            } catch (AmazonS3Exception e) {
                log.info(e.getErrorMessage());
            }
        }
        return false;
    }

    public static void deleteBucket(String bucketName) {
        try {
            getAmazonS3().deleteBucket(bucketName);
        } catch (Exception e) {
            log.error("Error: %s \n", e);
        }
    }

    public static String putObject(String bucketName, String key, InputStream inputStream, Long size) throws IOException {
        try {
            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentLength(size);
            getAmazonS3().putObject(bucketName, key, inputStream, metadata);
            getAmazonS3().setObjectAcl(bucketName, key, CannedAccessControlList.PublicRead);
            GeneratePresignedUrlRequest urlRequest = new GeneratePresignedUrlRequest(bucketName, key);
            URL url = getAmazonS3().generatePresignedUrl(urlRequest);

            return url.toString().substring(0, url.toString().indexOf("?"));
        } catch (Exception e) {
            e.printStackTrace();
            log.error(e.getMessage());
        } finally {
            inputStream.close();
        }
        System.out.println("Done!");
        return "";
    }

    public static String putObject(String bucketName, String key, File file) {
        try {
            getAmazonS3().putObject(bucketName, key, file);
            getAmazonS3().setObjectAcl(bucketName, key, CannedAccessControlList.PublicRead);
            GeneratePresignedUrlRequest urlRequest = new GeneratePresignedUrlRequest(bucketName, key);
            URL url = getAmazonS3().generatePresignedUrl(urlRequest);
            return url.toString().substring(0, url.toString().indexOf("?"));
        } catch (Exception e) {
            log.error(e.getMessage());
        }
        System.out.println("Done!");
        return "";
    }

    public static boolean delObject(String bucketName, String keyName) {
        try {
            getAmazonS3().deleteObject(bucketName, keyName);
            return true;
        } catch (AmazonServiceException e) {
            log.error(e.getErrorMessage());
        }
        System.out.println("Done!");
        return false;
    }

    public static void getObject(String bucketName, String key) {
        try {
            S3Object o = getAmazonS3().getObject(bucketName, key);
            System.out.println(o);
            S3ObjectInputStream s3is = o.getObjectContent();
            FileOutputStream fos = new FileOutputStream(new File("G://qq.json"));
            byte[] read_buf = new byte[1024];
            int read_len = 0;
            while ((read_len = s3is.read(read_buf)) > 0) {
                fos.write(read_buf, 0, read_len);
            }
            s3is.close();
            fos.close();
        } catch (AmazonServiceException e) {
            log.error(e.getErrorMessage());
        } catch (FileNotFoundException e) {
            log.error(e.getMessage());
        } catch (IOException e) {
            log.error(e.getMessage());
        }
        System.out.println("Done!");
    }


    public static List<String> listObjects(String bucketName) {
        List<String> list = new ArrayList<>();
        try {
            ListObjectsV2Result result = getAmazonS3().listObjectsV2(bucketName);
            List<S3ObjectSummary> objects = result.getObjectSummaries();
            for (S3ObjectSummary os : objects) {
                list.add(os.getKey());
            }
        } catch (AmazonServiceException e) {
            log.error(e.getErrorMessage());
        }
        System.out.println("Done!");
        return list;
    }


    public static void testGetBucketAcl(String bucketName) {
        try {
            AccessControlList acl = amazonS3.getBucketAcl(bucketName);
            List<Grant> grants = acl.getGrantsAsList();
            for (Grant grant : grants) {
                log.info("%s\n", grant.getPermission().toString());
                log.info("%s\n", amazonS3.getBucketPolicy(bucketName).getPolicyText());
            }
        } catch (AmazonServiceException e) {
            log.error(e.getErrorMessage());
        }
        System.out.println("Done!");
    }


    public static List<String> getObjectAcl(String bucketName, String key) {
        List<String> list = new ArrayList<>();
        try {
            AccessControlList acl = getAmazonS3().getObjectAcl(bucketName, key);
            List<Grant> grants = acl.getGrantsAsList();
            for (Grant grant : grants) {
                list.add(grant.getPermission().toString());
                log.info("%s\n", grant.getPermission().toString());
            }
        } catch (AmazonServiceException e) {
            log.error(e.getErrorMessage());
        }
        System.out.println("Done!");
        return list;
    }


    public static boolean setObjectAcl(String bucketName, String key) {
        try {

            getAmazonS3().setObjectAcl(bucketName, key, CannedAccessControlList.Private);
            return true;
        } catch (AmazonServiceException e) {
            log.error(e.getErrorMessage());
        }
        System.out.println("Done!");
        return false;
    }


    /**
     * 分片上传初始化。
     */
    public static String initiateMultipartUpload(String bucketName, String key) {
        InitiateMultipartUploadRequest request = new InitiateMultipartUploadRequest(bucketName, key);
        InitiateMultipartUploadResult result = getAmazonS3().initiateMultipartUpload(request);
        return result.getUploadId();
    }

    /**
     * 分片上传。
     */
    public static PartETag uploadPart(String bucketName, String key, String uploadId, int partNumber, InputStream inputStream, long partSize) {
        // 使用 try-with-resources 自动关闭流，防止句柄泄露
        try (InputStream is = inputStream) {
            UploadPartRequest uploadRequest = new UploadPartRequest().withBucketName(bucketName).withKey(key).withUploadId(uploadId).withPartNumber(partNumber).withInputStream(is).withPartSize(partSize);

            UploadPartResult uploadResult = getAmazonS3().uploadPart(uploadRequest);
            return uploadResult.getPartETag();
        } catch (IOException e) {
            throw new RuntimeException("读取分片流失败", e);
        } catch (AmazonClientException e) {
            throw e;
        }
    }

    /**
     * 批量上传完成。
     */
    public static void completeMultipartUpload(String bucketName, String key, String uploadId, List<PartETag> partETags) {

        CompleteMultipartUploadRequest compRequest = new CompleteMultipartUploadRequest(bucketName, key, uploadId, partETags);
        getAmazonS3().completeMultipartUpload(compRequest);
        getAmazonS3().setObjectAcl(bucketName, key, CannedAccessControlList.PublicRead);
    }

    /**
     * 批量上传失败后撤回上传。如果上传中途失败，未完成的分片会一直存在，S3 会计费，必须调用 AbortMultipartUpload 来撤回
     */
    public static void abortMultipartUpload(String bucketName, String key, String uploadId) {
        AbortMultipartUploadRequest compRequest = new AbortMultipartUploadRequest(bucketName, key, uploadId);
        getAmazonS3().abortMultipartUpload(compRequest);

    }

    public static boolean verifyToken(String token) {
        //todo 自己实现token校验逻辑
        return true;
    }

}
