package com.minimydocs.document;

import com.fasterxml.jackson.databind.JsonNode;
import com.minimydocs.document.DocumentDtos.DocumentPage;
import com.minimydocs.document.DocumentDtos.DocumentPatch;
import com.minimydocs.document.DocumentDtos.DocumentResponse;
import lombok.RequiredArgsConstructor;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documents;

    /** Một file mỗi request (giao diện giới hạn 10 file mỗi lần chọn). */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    DocumentResponse upload(@AuthenticationPrincipal Jwt jwt, @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(defaultValue = "false") boolean allowDuplicate) {
        var document = documents.upload(Long.parseLong(jwt.getSubject()), file, categoryId, allowDuplicate);
        return DocumentResponse.of(document);
    }

    /** Danh sách tài liệu của người dùng: tìm theo tên, lọc danh mục/trạng thái/tag/yêu thích, sắp xếp, phân trang. */
    @GetMapping
    DocumentPage list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String q,
            @RequestParam(required = false) String categoryId, @RequestParam(required = false) String status,
            @RequestParam(required = false) String tagId, @RequestParam(required = false) String favorite,
            @RequestParam(required = false) String page, @RequestParam(required = false) String size,
            @RequestParam(required = false) String sort) {
        return documents.list(Long.parseLong(jwt.getSubject()),
                DocumentQuery.parse(q, categoryId, status, tagId, favorite, page, size, sort));
    }

    @GetMapping("/{id}")
    DocumentResponse show(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return documents.show(Long.parseLong(jwt.getSubject()), id);
    }

    @PatchMapping("/{id}")
    DocumentResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody JsonNode body) {
        return documents.update(Long.parseLong(jwt.getSubject()), id, DocumentPatch.parse(body));
    }

    @PostMapping("/{id}/reprocess")
    @ResponseStatus(HttpStatus.ACCEPTED)
    DocumentResponse reprocess(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return documents.reprocess(Long.parseLong(jwt.getSubject()), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        documents.delete(Long.parseLong(jwt.getSubject()), id);
    }

    /** Xem: bản PDF. `download=true`: file gốc (PDF hoặc Word). Spring tự xử lý HTTP Range (206/416) cho Resource. */
    @GetMapping("/{id}/file")
    ResponseEntity<Resource> file(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @RequestParam(defaultValue = "false") boolean download) {
        var file = documents.file(Long.parseLong(jwt.getSubject()), id, download);
        var disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(file.name(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header("Content-Security-Policy", "sandbox")
                .body(file.resource());
    }
}
