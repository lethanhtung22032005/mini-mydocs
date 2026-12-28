package com.minimydocs.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minimydocs.auth.User;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.category.Category;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import com.minimydocs.common.OwnershipService;
import com.minimydocs.document.DocumentDtos.DocumentPatch;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.minimydocs.processing.DocumentProcessor;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** Test đơn vị luật tài liệu (upload, sửa, xóa), không cần DB hay đĩa. */
class DocumentServiceTest {

    static final long QUOTA = 1000;

    DocumentRepository documents = mock(DocumentRepository.class);
    UserRepository users = mock(UserRepository.class);
    OwnershipService ownership = mock(OwnershipService.class);
    StorageService storage = mock(StorageService.class);
    TransactionTemplate transaction = mock(TransactionTemplate.class);
    DocumentService service;
    User owner = new User();

    @BeforeEach
    void setUp() throws Exception {
        when(transaction.execute(any())).thenAnswer(i -> ((TransactionCallback<?>) i.getArgument(0)).doInTransaction(null));
        when(users.findByIdForUpdate(1L)).thenReturn(Optional.of(owner));
        when(storage.store(eq(1L), any())).thenReturn("1/abc.pdf");
        when(documents.saveAndFlush(any(Document.class))).thenAnswer(i -> {
            ReflectionTestUtils.setField((Object) i.getArgument(0), "id", 9L);
            return i.getArgument(0);
        });
        service = new DocumentService(documents, users, ownership, storage, transaction, QUOTA,
                mock(DocumentChunkRepository.class), mock(DocumentProcessor.class), mock(EntityManager.class), org.mockito.Mockito.mock(org.springframework.context.ApplicationEventPublisher.class),
                mock(com.minimydocs.tag.TagService.class));
    }

    private static MockMultipartFile pdf(String name, int size) {
        var bytes = new byte[size];
        var head = "%PDF-1.4".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(head, 0, bytes, 0, Math.min(head.length, size));
        return new MockMultipartFile("file", name, "application/pdf", bytes);
    }

    private static void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getCode()).isEqualTo(code));
    }

    private static Document document(String title) {
        var doc = new Document();
        doc.setTitle(title);
        doc.setStoragePath("1/old.pdf");
        ReflectionTestUtils.setField(doc, "id", 5L);
        return doc;
    }

    @Test
    void uploadLuuBanGhiVoiTieuDeBoDuoiPdfVaChecksum() {
        var doc = service.upload(1L, pdf("Báo cáo.PDF", 100), null, false);

        assertThat(doc.getTitle()).isEqualTo("Báo cáo");
        assertThat(doc.getOriginalName()).isEqualTo("Báo cáo.PDF");
        assertThat(doc.getSizeBytes()).isEqualTo(100);
        assertThat(doc.getChecksumSha256()).hasSize(64);
        assertThat(doc.getStoragePath()).isEqualTo("1/abc.pdf");
    }

    @Test
    void uploadSaiDuoiHoacSaiDauFileBaoInvalidFileTypeVaKhongGhiGi() {
        assertCode(() -> service.upload(1L, pdf("a.txt", 100), null, false), ErrorCode.INVALID_FILE_TYPE);
        var fake = new MockMultipartFile("file", "a.pdf", "application/pdf", "not a pdf".getBytes(StandardCharsets.US_ASCII));
        assertCode(() -> service.upload(1L, fake, null, false), ErrorCode.INVALID_FILE_TYPE);
        verify(documents, never()).saveAndFlush(any());
    }

    @Test
    void uploadQua20MbBaoFileTooLarge() {
        var big = mock(org.springframework.web.multipart.MultipartFile.class);
        try {
            when(big.getOriginalFilename()).thenReturn("lon.pdf");
            when(big.getInputStream()).thenAnswer(i -> new java.io.ByteArrayInputStream("%PDF-".getBytes()));
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        when(big.getSize()).thenReturn(DocumentService.MAX_BYTES + 1);

        assertCode(() -> service.upload(1L, big, null, false), ErrorCode.FILE_TOO_LARGE);
    }

    @Test
    void uploadVuotHanMucBaoQuotaExceededKemSoLieu() {
        when(documents.tongDungLuong(1L)).thenReturn(QUOTA - 50);

        assertThatThrownBy(() -> service.upload(1L, pdf("a.pdf", 100), null, false))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getCode()).isEqualTo(ErrorCode.STORAGE_QUOTA_EXCEEDED);
                    assertThat(e.getDetails()).containsEntry("usedBytes", QUOTA - 50).containsEntry("quotaBytes", QUOTA);
                });
        verify(storage, never()).store(anyLong(), any());
    }

    @Test
    void uploadDungBangHanMucVanDuoc() {
        when(documents.tongDungLuong(1L)).thenReturn(QUOTA - 100);

        assertThat(service.upload(1L, pdf("a.pdf", 100), null, false)).isNotNull();
    }

    @Test
    void uploadTrungNoiDungBaoDuplicateKemIdNhungAllowDuplicateBoQua() {
        var existing = document("Cũ");
        ReflectionTestUtils.setField(existing, "id", 9L);
        when(documents.findFirstByUserIdAndChecksumSha256(eq(1L), anyString())).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.upload(1L, pdf("a.pdf", 100), null, false))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getCode()).isEqualTo(ErrorCode.DUPLICATE_DOCUMENT);
                    assertThat(e.getDetails()).containsEntry("documentId", 9L).containsEntry("title", "Cũ");
                });
        assertThat(service.upload(1L, pdf("a.pdf", 100), null, true)).isNotNull();
    }

    @Test
    void uploadKhoaNguoiDungTruocKhiKiemTraHanMucVaGhiFile() {
        service.upload(1L, pdf("a.pdf", 100), null, false);

        var order = inOrder(users, documents, storage);
        order.verify(users).findByIdForUpdate(1L);
        order.verify(documents).tongDungLuong(1L);
        order.verify(storage).store(eq(1L), any());
    }

    @Test
    void uploadLuuBanGhiLoiThiXoaFileVuaGhi() {
        when(documents.saveAndFlush(any(Document.class))).thenThrow(new DataIntegrityViolationException("x"));

        assertThatThrownBy(() -> service.upload(1L, pdf("a.pdf", 100), null, false))
                .isInstanceOf(DataIntegrityViolationException.class);
        verify(storage).delete("1/abc.pdf");
    }

    @Test
    void uploadDanhMucCuaNguoiKhacBaoNotFoundVaKhongGhiFile() {
        when(ownership.category(7L, 1L)).thenThrow(new ApiException(ErrorCode.NOT_FOUND));

        assertCode(() -> service.upload(1L, pdf("a.pdf", 100), 7L, false), ErrorCode.NOT_FOUND);
        verify(storage, never()).store(anyLong(), any());
    }

    @Test
    void suaKhongGuiGiGiuNguyenVaBoDanhMucKhiNull() {
        var doc = document("Giữ");
        var category = new Category();
        ReflectionTestUtils.setField(category, "id", 3L);
        doc.setCategory(category);
        when(ownership.document(5L, 1L)).thenReturn(doc);

        service.update(1L, 5L, new DocumentPatch(null, false, null, null, null));
        assertThat(doc.getTitle()).isEqualTo("Giữ");
        assertThat(doc.getCategory()).isNotNull();

        service.update(1L, 5L, new DocumentPatch("Mới", true, null, null, null));
        assertThat(doc.getTitle()).isEqualTo("Mới");
        assertThat(doc.getCategory()).isNull();
    }

    @Test
    void suaDanhMucCuaNguoiKhacBaoNotFoundVaKhongDoiTieuDe() {
        var doc = document("Giữ");
        when(ownership.document(5L, 1L)).thenReturn(doc);
        when(ownership.category(7L, 1L)).thenThrow(new ApiException(ErrorCode.NOT_FOUND));

        assertCode(() -> service.update(1L, 5L, new DocumentPatch("Chiếm", true, 7L, null, null)), ErrorCode.NOT_FOUND);
        assertThat(doc.getTitle()).isEqualTo("Giữ");
    }

    @Test
    void xoaBanGhiTruocRoiMoiXoaFile() {
        var doc = document("X");
        when(ownership.document(5L, 1L)).thenReturn(doc);

        service.delete(1L, 5L);

        var order = inOrder(documents, storage);
        order.verify(documents).delete(doc);
        order.verify(storage).delete("1/old.pdf");
    }

    @Test
    void xoaFileLoiVanThanhCongVanBanGhiDaMat() {
        var doc = document("X");
        when(ownership.document(5L, 1L)).thenReturn(doc);
        doThrow(new java.io.UncheckedIOException(new java.io.IOException("disk"))).when(storage).delete("1/old.pdf");

        service.delete(1L, 5L);

        verify(documents).delete(doc);
    }

    @Test
    void xoaTaiLieuKhongPhaiCuaMinhBaoNotFoundVaKhongXoaFile() {
        when(ownership.document(9L, 1L)).thenThrow(new ApiException(ErrorCode.NOT_FOUND));

        assertCode(() -> service.delete(1L, 9L), ErrorCode.NOT_FOUND);
        verify(documents, never()).delete(any(Document.class));
        verify(storage, never()).delete(anyString());
    }

    private static long anyLong() {
        return org.mockito.ArgumentMatchers.anyLong();
    }
}
