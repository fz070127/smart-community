package com.community.controller;

import com.community.common.BizException;
import com.community.common.Result;
import com.community.common.UserContext;
import com.community.config.UploadProperties;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class UploadController {

    private static final Set<String> IMAGE_EXT = Set.of(".jpg", ".jpeg", ".png", ".gif", ".webp");

    @Resource
    private UploadProperties uploadProperties;

    @PostMapping("/upload")
    public Result<?> upload(HttpServletRequest request) throws IOException {
        UserContext.require();
        MultipartFile file = firstImage(request);
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择图片");
        }
        String ext = extensionOf(file);
        if (!IMAGE_EXT.contains(ext)) {
            throw new BizException("仅支持 jpg、png、gif、webp 图片");
        }
        Path dir = uploadProperties.directory();
        Files.createDirectories(dir);
        String name = UUID.randomUUID().toString().replace("-", "") + ext;
        File dest = dir.resolve(name).toFile();
        file.transferTo(dest.getAbsoluteFile());
        return Result.success("/uploads/" + name);
    }

    private MultipartFile firstImage(HttpServletRequest request) {
        if (!(request instanceof MultipartHttpServletRequest)) {
            return null;
        }
        MultipartHttpServletRequest multipart = (MultipartHttpServletRequest) request;
        MultipartFile file = multipart.getFile("file");
        if (file == null || file.isEmpty()) {
            file = multipart.getFile("image");
        }
        if (file == null || file.isEmpty()) {
            Map<String, MultipartFile> files = multipart.getFileMap();
            for (MultipartFile item : files.values()) {
                if (item != null && !item.isEmpty()) {
                    return item;
                }
            }
        }
        return file;
    }

    private String extensionOf(MultipartFile file) {
        String original = file.getOriginalFilename();
        if (StringUtils.hasText(original) && original.contains(".")) {
            String ext = original.substring(original.lastIndexOf('.')).toLowerCase(Locale.ROOT);
            if (IMAGE_EXT.contains(ext)) {
                return ext;
            }
        }
        String contentType = file.getContentType();
        if (!StringUtils.hasText(contentType)) {
            return ".jpg";
        }
        String type = contentType.toLowerCase(Locale.ROOT);
        if (type.contains("png")) {
            return ".png";
        }
        if (type.contains("gif")) {
            return ".gif";
        }
        if (type.contains("webp")) {
            return ".webp";
        }
        if (type.contains("jpeg") || type.contains("jpg") || type.startsWith("image/")
                || type.contains("octet-stream")) {
            return ".jpg";
        }
        return "";
    }
}
