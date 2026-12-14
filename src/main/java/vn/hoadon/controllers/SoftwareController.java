package vn.hoadon.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.hoadon.entity.UserEntity;
import vn.hoadon.entity.SigningSoftwareEntity;
import vn.hoadon.repositories.SigningSoftwareRepository;
import vn.hoadon.security.UserRoles;
import vn.hoadon.util.UploadPath;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/v1")
public class SoftwareController {
    private static final long COMPANY_ID = 1L;
    private static final String SOFTWARE_DIRECTORY = "software";
    private static final long MAX_FILE_SIZE = 500L * 1024L * 1024L;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "exe", "msi", "zip", "rar", "7z", "dmg", "pkg", "deb", "rpm"
    );

    private final SigningSoftwareRepository repository;

    public SoftwareController(SigningSoftwareRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/software")
    public ResponseEntity<?> listForCustomer() {
        return ResponseEntity.ok(Map.of("items", repository
                .findByCompanyIdAndStatusOrderByCreatedAtDesc(COMPANY_ID, 1)
                .stream().map(this::toFileResponse).toList()));
    }

    @GetMapping("/administrator/software")
    public ResponseEntity<?> listForAdmin() {
        requireAdmin();
        return ResponseEntity.ok(Map.of("items", repository
                .findByCompanyIdOrderByCreatedAtDesc(COMPANY_ID)
                .stream().map(this::toFileResponse).toList()));
    }

    @PostMapping("/administrator/software/upload")
    public ResponseEntity<?> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("name") String name,
            @RequestParam(value = "version", required = false) String version,
            @RequestParam(value = "description", required = false) String description) throws IOException {
        UserEntity admin = requireAdmin();
        String displayName = trimToNull(name);
        if (displayName == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Vui lòng nhập tên phần mềm ký số"));
        }
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Vui lòng chọn file phần mềm ký số"));
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            return ResponseEntity.badRequest().body(Map.of("message", "File không được vượt quá 500 MB"));
        }

        String fileName = safeFileName(file.getOriginalFilename());
        if (fileName.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Tên file không hợp lệ"));
        }
        String extension = extension(fileName);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", "Định dạng file không được hỗ trợ. Vui lòng chọn EXE, MSI, ZIP, RAR, 7Z, DMG, PKG, DEB hoặc RPM"
            ));
        }

        Path directory = UploadPath.resolveCompanyTypeDir(COMPANY_ID, SOFTWARE_DIRECTORY);
        Path destination = directory.resolve(fileName).normalize();
        if (!destination.getParent().equals(directory)) {
            return ResponseEntity.badRequest().body(Map.of("message", "Tên file không hợp lệ"));
        }
        Path temporary = directory.resolve("." + fileName + "." + UUID.randomUUID() + ".upload");
        file.transferTo(temporary);
        Files.move(temporary, destination, java.nio.file.StandardCopyOption.REPLACE_EXISTING);

        SigningSoftwareEntity entity = repository.findByCompanyIdAndFileName(COMPANY_ID, fileName)
                .orElseGet(SigningSoftwareEntity::new);
        entity.setCompanyId(COMPANY_ID);
        entity.setName(displayName);
        entity.setSoftwareVersion(trimToNull(version));
        entity.setDescription(trimToNull(description));
        entity.setFileName(fileName);
        entity.setFileUrl(UploadPath.publicUrl(COMPANY_ID, SOFTWARE_DIRECTORY, fileName));
        entity.setFileExtension(extension.toUpperCase(Locale.ROOT));
        entity.setFileSize(file.getSize());
        entity.setStatus(1);
        entity.setCreatedBy(admin.getId());
        return ResponseEntity.ok(toFileResponse(repository.save(entity)));
    }

    @DeleteMapping("/administrator/software/{id}")
    public ResponseEntity<?> delete(@PathVariable Long id) throws IOException {
        requireAdmin();
        SigningSoftwareEntity entity = repository.findById(id).orElse(null);
        if (entity == null || !Long.valueOf(COMPANY_ID).equals(entity.getCompanyId())) {
            return ResponseEntity.status(404).body(Map.of("message", "Không tìm thấy phần mềm ký số"));
        }

        UploadPath.deletePublicUrl(entity.getFileUrl());
        repository.delete(entity);
        return ResponseEntity.ok(Map.of("message", "Đã xóa phần mềm ký số"));
    }

    private UserEntity requireAdmin() {
        org.springframework.security.core.Authentication authentication =
                org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        Object principal = authentication == null ? null : authentication.getPrincipal();
        if (!(principal instanceof UserEntity user) || !UserRoles.canAccessAdminArea(user.getRole())) {
            throw new AccessDeniedException("Chỉ quản trị viên hệ thống mới được quản lý phần mềm ký số");
        }
        return user;
    }

    private String safeFileName(String originalName) {
        String name = StringUtils.cleanPath((originalName == null ? "" : originalName).replace('\\', '/')).trim();
        if (name.isBlank() || ".".equals(name) || "..".equals(name)) {
            return "";
        }
        String fileName = Paths.get(name).getFileName().toString();
        return fileName.replaceAll("[^\\p{L}\\p{N}._()\\- ]", "_").trim();
    }

    private String extension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot >= 0 ? fileName.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private Map<String, Object> toFileResponse(SigningSoftwareEntity item) {
        return Map.of(
                "id", item.getId(),
                "name", item.getName(),
                "version", valueOrEmpty(item.getSoftwareVersion()),
                "description", valueOrEmpty(item.getDescription()),
                "fileName", item.getFileName(),
                "url", item.getFileUrl(),
                "size", item.getFileSize() == null ? 0L : item.getFileSize(),
                "updatedAt", item.getUpdatedAt(),
                "extension", item.getFileExtension(),
                "status", item.getStatus()
        );
    }

    private String valueOrEmpty(String value) {
        return value == null ? "" : value;
    }
}
