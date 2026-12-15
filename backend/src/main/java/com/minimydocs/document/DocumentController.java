package com.minimydocs.document;

import com.minimydocs.document.DocumentDtos.DocumentPage;
import com.minimydocs.document.DocumentDtos.DocumentResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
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

    /** Danh sách tài liệu của người dùng: tìm theo tên, lọc danh mục/trạng thái, sắp xếp, phân trang. */
    @GetMapping
    DocumentPage list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String q,
            @RequestParam(required = false) String categoryId, @RequestParam(required = false) String status,
            @RequestParam(required = false) String page, @RequestParam(required = false) String size,
            @RequestParam(required = false) String sort) {
        return documents.list(Long.parseLong(jwt.getSubject()), DocumentQuery.parse(q, categoryId, status, page, size, sort));
    }
}
