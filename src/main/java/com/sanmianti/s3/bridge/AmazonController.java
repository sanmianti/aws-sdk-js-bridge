package com.sanmianti.s3.bridge;


import cn.hutool.core.io.IoUtil;
import com.alibaba.fastjson.JSON;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.PartETag;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.IOUtils;
import org.springframework.web.bind.annotation.*;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.servlet.ServletInputStream;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 模拟 aws-sdk js 后端服务
 */
@RestController
@RequestMapping("/amazon/s3")
@Slf4j
public class AmazonController {

    @RequestMapping(path = "/{bucket}/{folder}/{fileName}.{fileType}", method = RequestMethod.OPTIONS)
    public void handleOptions(
            HttpServletRequest request,
            HttpServletResponse response) {
        response.setStatus(200);
        response.setHeader("Access-Control-Allow-Origin", "*");
        response.setHeader("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        response.setHeader("Access-Control-Allow-Headers", "*");
        log.info("amazon s3 handleOptions !");
    }

    /**
     * 分片初始化
     *
     * @param response
     * @throws Exception
     */
    @RequestMapping(path = "/{bucket}/{folder}/{fileName}.{fileType}", method = RequestMethod.POST)
    public void initiateMultipartUpload(
            HttpServletRequest request,
            HttpServletResponse response,
            @PathVariable("folder") String folder,
            @PathVariable("fileName") String fileName,
            @PathVariable("fileType") String fileType
    ) throws Exception {
        if (!AmazonUtils.verifyToken(request.getHeader("x-amz-security-token"))) {
            response.setStatus(403);
            return;
        }
        log.info("amazon s3 initiateMultipartUpload!");
        String bucketName = AmazonUtils.getAmazonProps().getBucketName();
        String key = String.format("%s/%s.%s", folder, fileName, fileType);
        String uploadId = AmazonUtils.initiateMultipartUpload(bucketName, key);
        log.info("amazon s3 initiateMultipartUpload bucketName:{}, key:{}", bucketName, key);
        log.info("amazon s3 initiateMultipartUpload uploadId:{}", uploadId);
        // XML 返回
        String xml = String.format(
                "<InitiateMultipartUploadResult xmlns=\"http://s3.amazonaws.com/doc/2006-03-01/\">" +
                        "<Bucket>%s</Bucket>" +
                        "<Key>%s</Key>" +
                        "<UploadId>%s</UploadId>" +
                        "</InitiateMultipartUploadResult>",
                bucketName, key, uploadId
        );
        response.setStatus(200);
        response.setContentType("application/xml");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("ETag", "1");
        response.setHeader("Access-Control-Allow-Origin", "*");
        response.setHeader("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        response.setHeader("Access-Control-Allow-Headers", "*");
        response.setHeader("Access-Control-Expose-Headers", "ETag");
        log.info("amazon s3 initiateMultipartUpload xlm:{}", xml);
        response.getWriter().write(xml);
    }

    /**
     * 上传分片。。
     */
    @RequestMapping(path = "/{bucket}/{folder}/{fileName}.{fileType}",
            method = RequestMethod.PUT,
            params = {"partNumber", "uploadId"})
    public void uploadPart(
            HttpServletRequest request,
            HttpServletResponse response,
            @PathVariable("folder") String folder,
            @PathVariable("fileName") String fileName,
            @PathVariable("fileType") String fileType,
            @RequestParam("partNumber") String partNumber,
            @RequestParam("uploadId") String uploadId) throws Exception {
        if (!AmazonUtils.verifyToken(request.getHeader("x-amz-security-token"))) {
            response.setStatus(403);
            return;
        }
        String bucketName = AmazonUtils.getAmazonProps().getBucketName();
        String key = String.format("%s/%s.%s", folder, fileName, fileType);
        byte[] data;
        try (InputStream input = request.getInputStream();) {
            data = IoUtil.readBytes(input);
        }
        PartETag partETag;
        try (InputStream repeatableInputStream = new ByteArrayInputStream(data)) {
            long contentLength = Long.parseLong(request.getHeader("content-length"));
            log.info("amazon s3 uploadPart contentLength :{}", contentLength);
            partETag = AmazonUtils.uploadPart(
                    bucketName,
                    key,
                    uploadId,
                    Integer.parseInt(partNumber),
                    repeatableInputStream, contentLength);
        }
        response.setStatus(200);
        response.setHeader("ETag", "\"" + partETag.getETag() + "\"");
        response.setHeader("Access-Control-Allow-Origin", "*");
        response.setHeader("Access-Control-Expose-Headers", "ETag");
        log.info("amazon s3 uploadPart bucketName:{}, key:{}", bucketName, key);
        log.info("amazon s3 uploadPart partNumber :{}", partNumber);
        log.info("amazon s3 uploadPart uploadId :{}", uploadId);

    }

    /**
     * 一次性上传。
     */
    @RequestMapping(path = "/{bucket}/{folder}/{fileName}.{fileType}",
            method = RequestMethod.PUT)
    public void uploadOneTime(
            HttpServletRequest request,
            HttpServletResponse response,
            @PathVariable("folder") String folder,
            @PathVariable("fileName") String fileName,
            @PathVariable("fileType") String fileType) throws Exception {
        if (!AmazonUtils.verifyToken(request.getHeader("x-amz-security-token"))) {
            response.setStatus(403);
            return;
        }
        String bucketName = AmazonUtils.getAmazonProps().getBucketName();
        String key = String.format("%s/%s.%s", folder, fileName, fileType);
        byte[] bytes;
        try (ServletInputStream inputStream = request.getInputStream();) {
            bytes = IOUtils.toByteArray(inputStream);
        }
        String url;
        try (ByteArrayInputStream newStream = new ByteArrayInputStream(bytes);) {
            long size = request.getContentLengthLong();
            log.info("amazon s3 uploadOneTime bucketName:{}, key:{}", bucketName, key);
            log.info("amazon s3 uploadOneTime getContentLengthLong :{}", size);
            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentLength(size);
            url = AmazonUtils.putObject(
                    bucketName,
                    key,
                    newStream,
                    size
            );
        }
        log.info("amazon s3 uploadOneTime url :{}", url);
        response.setStatus(200);
        response.setHeader("ETag", "\"" + url + "\"");
        response.setHeader("Access-Control-Allow-Origin", "*");
        response.setHeader("Access-Control-Expose-Headers", "ETag");


    }

    /**
     * 合并分片
     *
     * @param response
     * @throws Exception
     */
    @RequestMapping(path = "/{bucket}/{folder}/{fileName}.{fileType}",
            method = RequestMethod.POST,
            params = {"uploadId"})
    public void completeMultipartUpload(
            HttpServletRequest request,
            HttpServletResponse response,
            @PathVariable("folder") String folder,
            @PathVariable("fileName") String fileName,
            @PathVariable("fileType") String fileType,
            @RequestParam("uploadId") String uploadId) throws Exception {

        if (!AmazonUtils.verifyToken(request.getHeader("x-amz-security-token"))) {
            response.setStatus(403);
            return;
        }
        String bucketName = AmazonUtils.getAmazonProps().getBucketName();
        String key = String.format("%s/%s.%s", folder, fileName, fileType);
        List<PartETag> partETagList = new ArrayList<>();
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document doc = builder.parse(request.getInputStream());
        NodeList partList = doc.getElementsByTagName("Part");
        for (int i = 0; i < partList.getLength(); i++) {
            Element part = (Element) partList.item(i);
            String eTag = part.getElementsByTagName("ETag").item(0).getTextContent();
            String partNumberStr = part.getElementsByTagName("PartNumber").item(0).getTextContent();
            int partNumber = Integer.parseInt(partNumberStr);
            eTag = eTag.replace("\"", "");
            partETagList.add(new PartETag(partNumber, eTag));
        }
        partETagList.sort(Comparator.comparingInt(PartETag::getPartNumber));
        AmazonUtils.completeMultipartUpload(bucketName, key, uploadId, partETagList);

        log.info("amazon s3 completeMultipartUpload bucketName:{}, key:{}", bucketName, key);
        log.info("amazon s3 completeMultipartUpload uploadId :{}", uploadId);
        log.info("amazon s3 completeMultipartUpload partETagList :{}", JSON.toJSONString(partETagList));

        String resultXml = String.format(
                "<CompleteMultipartUploadResult>" +
                        "<Location>/tmp/%s</Location>" +
                        "<Bucket>%s</Bucket>" +
                        "<Key>%s</Key>" +
                        "<ETag>\"%s\"</ETag>" +
                        "</CompleteMultipartUploadResult>",
                key, bucketName, key, java.util.UUID.randomUUID()
        );
        response.setStatus(200);
        response.setContentType("application/xml");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Access-Control-Allow-Origin", "*");
        response.getWriter().write(resultXml);
    }

    /**
     * 上传失败。回滚。
     */
    @RequestMapping(path = "/{bucket}/{folder}/{fileName}.{fileType}",
            method = RequestMethod.DELETE,
            params = {"uploadId"})
    public void abortMultipartUpload(
            HttpServletRequest request,
            HttpServletResponse response,
            @PathVariable("folder") String folder,
            @PathVariable("fileName") String fileName,
            @PathVariable("fileType") String fileType,
            @RequestParam("uploadId") String uploadId) throws Exception {
        if (!AmazonUtils.verifyToken(request.getHeader("x-amz-security-token"))) {
            response.setStatus(403);
            return;
        }
        String bucketName = AmazonUtils.getAmazonProps().getBucketName();
        String key = String.format("%s/%s.%s", folder, fileName, fileType);
        AmazonUtils.abortMultipartUpload(bucketName, key, uploadId);
        log.info("amazon s3 abortMultipartUpload bucketName:{}, key:{}", bucketName, key);
        log.info("amazon s3 abortMultipartUpload uploadId :{}", uploadId);
        String resultXml = String.format(
                "<AbortMultipartUploadResult >" +
                        "<Location>/tmp/%s</Location>" +
                        "<Bucket>%s</Bucket>" +
                        "<Key>%s</Key>" +
                        "<ETag>\"%s\"</ETag>" +
                        "</AbortMultipartUploadResult >",
                key, bucketName, key, java.util.UUID.randomUUID()
        );
        response.setStatus(200);
        response.setContentType("application/xml");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Access-Control-Allow-Origin", "*");
        response.getWriter().write(resultXml);
    }

}