# AGENTS.md — Quy ước dự án PawCare Clinic

Tài liệu này quy định các nguyên tắc kỹ thuật, nghiệp vụ và quy trình làm việc bắt buộc cho các coding agent khi tham gia phát triển dự án **PawCare Clinic (Hackathon 01)**.

---

## 1. Công nghệ và tương thích

- **Backend**: Java 17, Spring Boot 3 (`3.3.5`), Spring Web, Spring Data JPA, Gradle. **Mọi thay đổi ở Backend phải tương thích hoàn toàn với Java 17.**
- **Database**: MySQL 8 (`pawcare_db`), driver `mysql-connector-j`.
- **Frontend**: React (`18.3.1`) + Vite (`5.4.10`), chạy cổng `5173` và proxy `/api` tới `http://localhost:8080`.
- **Cấu hình môi trường**: đọc từ `pawcare-clinic/.env` thông qua `application.properties` (`spring.config.import=optional:file:../.env[.properties]`).

---

## 2. Quy tắc code & Kiến trúc

- **Đặt tên**: mọi tên file, class, method, biến, DTO, enum và bảng/cột database mới phải dùng **tiếng Anh có nghĩa** (ví dụ: `Stay`, `StayController`, `RescheduleLog`, `reschedule_logs`).
- **Bảo toàn chức năng hiện có**: không thay đổi chức năng hiện có (`GET /api/health`, `GET /api/stays?status=...`, `POST /api/stays`) nếu không cần thiết.
- **Tôn trọng kiến trúc hiện tại**:
  - Backend giữ cấu trúc phân tầng `controller` -> `service` -> `repository`, kết hợp `model`, `dto`, `exception`, `config`.
  - Xử lý lỗi nghiệp vụ thông qua `ApiException(HttpStatus, message)` và `GlobalExceptionHandler` trả JSON chuẩn `{"error": "..."}` (`ApiErrorResponse`).
  - Frontend gom lời gọi API tại `frontend/src/api/staysApi.js` và giao diện tại `frontend/src/`.
- **Không dùng dữ liệu giả**: không sử dụng mock data / dữ liệu giả để thay thế Backend API.
- **Không sửa tệp nền tảng**: không sửa `database/init.sql` và không sửa `TODAY = 2026-12-20`.

---

## 3. Quy tắc nghiệp vụ & API

- **Ngày hệ thống (`TODAY`)**: luôn giữ cố định `2026-12-20` (cấu hình qua `PAWCARE_TODAY` / `pawcare.today`). Mọi kiểm tra ngày hiện tại phải dùng `StayService.getToday()`, không dùng `LocalDate.now()`.
- **Bảng giá chuồng (`KennelType`)**:
  - `SMALL`: `200.000 VND/đêm`.
  - `LARGE`: `250.000 VND/đêm`.
- **Sức chứa**: tối đa **4** đơn ở trạng thái `BOOKED` cho **mỗi loại chuồng trên mỗi ngày nhận chuồng** (`checkInDate` + `kennelType` + `BOOKED`).
- **Chuẩn HTTP status**: API phải xử lý đúng:
  - `400 Bad Request`: dữ liệu đầu vào sai định dạng, thiếu trường bắt buộc, giá trị enum/ngày/số đêm không hợp lệ.
  - `404 Not Found`: không tìm thấy bản ghi (`stayId` không tồn tại).
  - `409 Conflict`: vi phạm trạng thái hoặc quy tắc nghiệp vụ (hết chỗ, sai trạng thái chuyển đổi, vượt quá số lần đổi lịch, đã qua ngày nhận chuồng, v.v.).
- **Huỷ đơn**: không xóa đơn khi huỷ, chỉ chuyển `status` sang `CANCELLED`.
- **Lịch sử đổi lịch**: mọi lần đổi lịch thành công phải được **lưu bền vững trong MySQL** (không lưu tạm trong bộ nhớ) và truy xuất được theo đơn.
- **Thông báo lỗi trên Frontend**: Frontend phải bắt lỗi từ API và hiển thị thông báo lỗi **rõ ràng bằng tiếng Việt** cho người dùng (qua banner/UI thông báo).

---

## 4. Quy tắc làm việc

- **Đọc tài liệu trước khi code**: phải đọc `AGENTS.md`, `spec` và `plan` tương ứng trước khi sửa code.
- **Đúng phạm vi task**: chỉ thực hiện task được giao, không tự ý mở rộng phạm vi hoặc cài thêm thư viện ngoài kế hoạch.
- **Kiểm thử sau mỗi task**: sau mỗi task phải chạy kiểm thử phù hợp để xác nhận tính năng mới hoạt động đúng và không làm hỏng chức năng cũ.
- **Báo cáo đầy đủ**: sau khi làm xong phải báo cáo rõ **các file đã sửa/thêm**, **kết quả kiểm thử thực tế**, và **các vấn đề còn tồn tại** (nếu có).
- **Không tự ý commit**: không chạy `git commit` hay `git push` nếu chưa được yêu cầu.

---

## 5. Quy tắc bảo mật

- **Không commit tệp nhạy cảm và tệp sinh ra**: tuyệt đối không commit `.env`, `build/`, `.gradle/`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`, `*.log`, `.idea/`, `*.iml`.
- **Không hardcode bí mật**: không ghi mật khẩu database, token hay thông tin nhạy cảm vào source code.

---

## 6. Quy tắc kiểm thử

- **Kiểm tra đủ 2 chiều**: kiểm thử cả trường hợp thành công và trường hợp lỗi/biên (`400`, `404`, `409`), không chỉ dựa vào suy đoán hoặc báo cáo lại.
- **Build Frontend bắt buộc**: phải chạy `npm run build` trong thư mục `frontend/` và đảm bảo build thành công.
