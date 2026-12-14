# T012 – Khởi tạo backend

**Goal:** Project Spring Boot trong `mini-mydocs/backend` build được và chạy test xanh, chưa cần MySQL.
**Spec:** SRS; `docs/03-kien-truc-backend.md`. **Cách làm:** trực tiếp trong phiên, từng task một.

## Ràng buộc
- Java 21, Spring Boot 3.5.16, package `com.minimydocs`. Spring AI thêm ở T033.
- Không secret trong file. Không commit, không tạo repo GitHub khi chưa được đồng ý.

## Review Focus
- Endpoint mới bị mở công khai do quên cấu hình: mặc định phải trả 401.
- Đường dẫn có dấu làm `mvn test` lỗi: phải chạy thật ở đúng thư mục này.

## Task 1
**Files:** `backend/pom.xml`, `MiniMyDocsApplication.java`, `common/SecurityConfig.java`, `application.yml`, `SmokeTest.java`, `.gitignore`, `.env.example`, `frontend/.gitkeep`.

- [x] pom: web, security, data-jpa, validation, actuator, flyway-mysql, mysql, springdoc, lombok, test, security-test.
- [x] Viết `SmokeTest` (tắt auto-config DB): `GET /actuator/health` → 200; `GET /api/documents` → 401.
- [x] Chạy `mvn test`: hai test trên xanh sẵn nhờ cấu hình mặc định, nên thêm test POST chưa đăng nhập → 401 và `/v3/api-docs` → 200; cả hai fail trước khi có `SecurityConfig`.
- [x] `SecurityConfig`: stateless, mở `/actuator/health`, `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html`; còn lại 401.
- [x] `mvn test` xanh, `mvn package` ra jar.
