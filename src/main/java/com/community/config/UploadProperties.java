package com.community.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.nio.file.Paths;

@Component
public class UploadProperties {

    @Value("${community.upload-dir:uploads}")
    private String uploadDir;

    public Path directory() {
        return Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    public String resourceLocation() {
        String uri = directory().toUri().toString();
        return uri.endsWith("/") ? uri : uri + "/";
    }
}
