# Thiết kế cơ sở dữ liệu (T008)

```mermaid
erDiagram
    users ||--o{ refresh_tokens : has
    users ||--o{ categories : owns
    users ||--o{ documents : owns
    categories |o--o{ documents : groups
    documents ||--o{ document_chunks : split
    documents ||--o{ summaries : has
    documents |o--o{ chat_sessions : "phạm vi 1 tài liệu"
    categories |o--o{ chat_sessions : "phạm vi danh mục"
    users ||--o{ chat_sessions : owns
    chat_sessions ||--o{ chat_session_documents : "phạm vi nhiều tài liệu"
    documents ||--o{ chat_session_documents : in
    chat_sessions ||--o{ chat_messages : contains
    chat_messages ||--o{ message_citations : cites
    documents ||--o{ message_citations : cited
    users ||--o{ tags : owns
    documents ||--o{ document_tags : tagged
    tags ||--o{ document_tags : used
    users ||--o{ wiki_pages : owns
    documents |o--o| wiki_pages : described
    users ||--o{ ai_usage_logs : generates
    users ||--o{ ai_daily_usage : counts
    users ||--o{ flashcards : owns
    documents ||--o{ flashcards : asked
    users ||--o{ study_days : counts
```

Collation `utf8mb4_0900_as_ci`: không phân biệt hoa thường, có phân biệt dấu.

Mọi bảng dùng `id BIGINT AUTO_INCREMENT` (trừ `login_attempts`). Thời gian là `DATETIME(6)`, lưu UTC.

## users
| Cột | Kiểu | Ghi chú |
|---|---|---|
| email | VARCHAR(255) | NOT NULL, UNIQUE (collation không phân biệt hoa thường) |
| full_name | VARCHAR(100) | NOT NULL |
| password_hash | VARCHAR(100) | BCrypt |
| avatar_path | VARCHAR(255) | NULL |
| ai_language | VARCHAR(2) | NOT NULL, mặc định `vi` |
| created_at, updated_at | DATETIME(6) | |

## login_attempts
Khóa đăng nhập 15 phút sau 5 lần sai (FR-AUTH-07). Lưu theo email, kể cả email không tồn tại, để việc khóa không làm lộ email nào đã đăng ký.

| Cột | Kiểu | Ghi chú |
|---|---|---|
| email | VARCHAR(255) | PK |
| failed_count | INT | |
| locked_until | DATETIME(6) | NULL |

## refresh_tokens
| Cột | Kiểu | Ghi chú |
|---|---|---|
| user_id | BIGINT | FK users, CASCADE |
| token_hash | CHAR(64) | UNIQUE, chỉ lưu SHA-256 |
| expires_at | DATETIME(6) | |
| revoked_at | DATETIME(6) | NULL |

## categories
| Cột | Kiểu | Ghi chú |
|---|---|---|
| user_id | BIGINT | FK users, CASCADE |
| name | VARCHAR(50) | UNIQUE (user_id, name) |
| color | CHAR(7) | `#RRGGBB`; giao diện cho chọn 10 màu, API nhận mọi màu |
| created_at, updated_at | DATETIME(6) | |

## documents
| Cột | Kiểu | Ghi chú |
|---|---|---|
| user_id | BIGINT | FK users, CASCADE |
| category_id | BIGINT | NULL, FK categories, **SET NULL** |
| title | VARCHAR(255) | NOT NULL |
| original_name | VARCHAR(255) | |
| storage_path | VARCHAR(255) | không trả ra API |
| size_bytes | BIGINT | |
| checksum_sha256 | CHAR(64) | cảnh báo trùng |
| page_count | INT | NULL đến khi đọc được |
| status | VARCHAR(20) | `UPLOADED`, `PROCESSING`, `READY`, `FAILED` |
| error_code | VARCHAR(40) | NULL |
| error_message | VARCHAR(500) | NULL |
| processing_started_at, processed_at | DATETIME(6) | NULL |
| reprocess_count | INT | giới hạn 3 lần/giờ |
| reprocess_window_start | DATETIME(6) | NULL |
| created_at, updated_at | DATETIME(6) | |

Index: `(user_id, status, created_at)`, `(user_id, checksum_sha256)`, `(category_id)`.

## document_chunks
| Cột | Kiểu | Ghi chú |
|---|---|---|
| document_id | BIGINT | FK documents, CASCADE |
| page_number | INT | NOT NULL, bắt đầu từ 1 |
| chunk_index | INT | UNIQUE (document_id, chunk_index) |
| content | TEXT | |
| token_count | INT | |
| embedding | BLOB | float32, 768 chiều; NULL trong lúc xử lý |
| embedding_model | VARCHAR(60) | không trộn hai model trong một truy vấn |

FULLTEXT `ft_chunks_content (content)` với bộ tách `ngram`, không stopword (V9), cho tìm kiếm kết hợp.

## summaries
| Cột | Kiểu | Ghi chú |
|---|---|---|
| document_id | BIGINT | FK documents, CASCADE |
| style | VARCHAR(12) | `KEY_POINTS`, `BRIEF`, `DETAILED`, `QUIZ` |
| page_from, page_to | INT | 0 và 0 là cả tài liệu; UNIQUE (document_id, style, page_from, page_to) |
| language | VARCHAR(2) | |
| overview | TEXT | |
| key_points | JSON | `[{point, pages[], answer?}]` (`answer` chỉ có ở câu hỏi ôn tập) |
| keywords | JSON | |
| model, prompt_version | VARCHAR(60) | |
| created_at | DATETIME(6) | |

## chat_sessions
| Cột | Kiểu | Ghi chú |
|---|---|---|
| user_id | BIGINT | FK users, CASCADE |
| scope | VARCHAR(10) | `DOCUMENT`, `MULTI` (bảng `chat_session_documents`), `CATEGORY`, `LIBRARY` |
| document_id | BIGINT | FK documents, CASCADE; chỉ có ở `DOCUMENT` |
| category_id | BIGINT | FK categories, SET NULL; chỉ có ở `CATEGORY` |
| title | VARCHAR(100) | NULL khi chưa hỏi và chưa đặt tên |
| created_at, updated_at | DATETIME(6) | |

## chat_messages
| Cột | Kiểu | Ghi chú |
|---|---|---|
| session_id | BIGINT | FK chat_sessions, CASCADE |
| role | VARCHAR(10) | `USER`, `ASSISTANT` |
| content | TEXT | |
| not_found | BOOLEAN | mặc định false |
| created_at | DATETIME(6) | index (session_id, created_at) |

## message_citations
| Cột | Kiểu | Ghi chú |
|---|---|---|
| message_id | BIGINT | FK chat_messages, CASCADE |
| source_no | INT | số [n] trong câu trả lời |
| document_id | BIGINT | FK documents, CASCADE |
| page_number | INT | bản sao lúc trả lời |
| excerpt | VARCHAR(300) | bản sao lúc trả lời |
| score | DOUBLE | |

Không trỏ tới `document_chunks`, vì xử lý lại sẽ xóa chunk mà trích dẫn cũ vẫn phải hiển thị.

## ai_usage_logs
| Cột | Kiểu | Ghi chú |
|---|---|---|
| user_id | BIGINT | FK users, CASCADE |
| document_id | BIGINT | NULL, FK documents, **SET NULL** để thống kê không mất khi xóa tài liệu |
| operation | VARCHAR(20) | `SUMMARY`, `CHAT`, `EMBEDDING` |
| model | VARCHAR(60) | |
| input_tokens, output_tokens, latency_ms | INT | |
| status | VARCHAR(10) | `SUCCESS`, `ERROR` |
| error_code | VARCHAR(40) | NULL |
| created_at | DATETIME(6) | index (user_id, created_at) |

## ai_daily_usage (V7, FR-CHAT-13)
| Cột | Kiểu | Ghi chú |
|---|---|---|
| user_id | BIGINT | PK, FK users, CASCADE |
| usage_date | DATE | PK, ngày theo giờ Việt Nam |
| operation | VARCHAR(20) | PK; `CHAT`, `SUMMARY`, `WIKI` |
| used | INT | số lượt đã dùng; không đếm từ `ai_usage_logs` vì bảng đó ghi từng lần gọi Gemini |

## wiki_pages (V6, FR-WIKI-01..03)
| Cột | Kiểu | Ghi chú |
|---|---|---|
| user_id | BIGINT | FK users, CASCADE |
| document_id | BIGINT NULL | FK documents, CASCADE, UNIQUE; NULL là trang mục lục |
| slug | VARCHAR(100) | UNIQUE (user_id, slug); trang tài liệu kết thúc bằng `-{documentId}`, mục lục là `muc-luc` |
| title | VARCHAR(255) | tên tài liệu lúc sinh (khi đọc lấy tên hiện tại) |
| body | MEDIUMTEXT NULL | chỉ phần thân Gemini viết; tiêu đề, liên kết ghép khi đọc/xuất |
| status | VARCHAR(10) | READY, FAILED (lỗi lần gần nhất, body cũ vẫn giữ) |
| error_code | VARCHAR(40) NULL | AI_UNAVAILABLE, NO_TEXT, INTERNAL |
| language, model, prompt_version | | đổi ngôn ngữ hoặc prompt thì sinh lại |
| source_processed_at | DATETIME(6) | `documents.processed_at` lúc sinh; khác là tài liệu đã xử lý lại |
| generated_at | DATETIME(6) NULL | |

File: `storage/{userId}/wiki/{slug}.md`, ghi lại sau mỗi lần cập nhật (file của trang đã xóa bị dọn ở lần cập nhật sau).

## tags, document_tags, documents.favorite (V8, FR-DOC-07)
- `tags`: `user_id`, `name` VARCHAR(30), UNIQUE (`user_id`, `name`), không phân biệt hoa thường, có phân biệt dấu.
- `document_tags`: khóa chính (`document_id`, `tag_id`), CASCADE cả hai phía; ứng dụng giới hạn 10 tag mỗi tài liệu.
- Tag tự sinh khi gắn; tag không còn tài liệu nào dùng thì ứng dụng xóa.
- `documents.favorite` BOOLEAN, mặc định FALSE.

## flashcards, study_days (V10, FR-STU)
- `flashcards`: `user_id`, `document_id` (CASCADE cả hai), `question` VARCHAR(500), `answer` VARCHAR(2000), `page_number` NULL, `ease` (phần trăm, 130–350), `interval_days`, `reviews`, `due_on` DATE. `reviews` cũng là số phiên bản: gửi trùng một lượt chấm thì chỉ tính một lần.
- `study_days`: khóa chính (`user_id`, `study_date`), `reviews`. Tách riêng để chuỗi ngày học không mất khi xóa thẻ hay tài liệu.
- `due_on`, `study_date` là ngày theo giờ Việt Nam (BR-10).

## documents.ocr (V11, FR-PRC-09)
`TRUE` khi chữ do máy nhận dạng từ bản scan. File gốc ở `storage_path`; bản có lớp chữ để xem và trích chữ là `{storage_path}.ocr.pdf`, bị xóa cùng tài liệu.
