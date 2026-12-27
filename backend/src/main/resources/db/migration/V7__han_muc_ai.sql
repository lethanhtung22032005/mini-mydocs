-- FR-CHAT-13, AS-10: số lượt AI mỗi người dùng đã dùng trong ngày. Không đếm từ ai_usage_logs vì bảng đó ghi từng lần
-- gọi Gemini (tài liệu dài gọi nhiều lần cho một lượt tóm tắt). usage_date là ngày theo giờ Việt Nam (BR-10).
CREATE TABLE ai_daily_usage (
    user_id    BIGINT      NOT NULL,
    usage_date DATE        NOT NULL,
    operation  VARCHAR(20) NOT NULL,
    used       INT         NOT NULL,
    PRIMARY KEY (user_id, usage_date, operation),
    CONSTRAINT fk_ai_daily_usage_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;
