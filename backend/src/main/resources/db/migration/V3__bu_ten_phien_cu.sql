-- Phiên có trước V2: đặt tên từ câu hỏi đầu, và updated_at là lúc có tin nhắn cuối (trước đây không được cập nhật).
UPDATE chat_sessions s
SET s.title      = COALESCE(s.title, (SELECT LEFT(TRIM(REGEXP_REPLACE(m.content, '[[:space:]]+', ' ')), 100)
                                      FROM chat_messages m
                                      WHERE m.session_id = s.id AND m.role = 'USER'
                                      ORDER BY m.created_at, m.id
                                      LIMIT 1)),
    s.updated_at = COALESCE((SELECT MAX(m.created_at) FROM chat_messages m WHERE m.session_id = s.id), s.updated_at)
