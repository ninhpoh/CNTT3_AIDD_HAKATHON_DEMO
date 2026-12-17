# Kế hoạch triển khai Hackathon 01 – PawCare Clinic

Tài liệu này chia nhỏ lộ trình triển khai thành **10 task tuần tự** dựa trên [AGENTS.md](../AGENTS.md) và 3 tài liệu đặc tả trong `docs/specs/`:
- [stay-filter-cancel.md](specs/stay-filter-cancel.md)
- [stay-reschedule.md](specs/stay-reschedule.md)
- [stay-completion-report.md](specs/stay-completion-report.md)

**Nguyên tắc chung**:
- Java 17, Spring Boot 3, MySQL 8, React + Vite.
- Không sửa `database/init.sql`, không sửa `TODAY = 2026-12-20`.
- Làm xong từng task phải kiểm thử đạt mới chuyển sang task tiếp theo.
- Không tự ý commit.

---

## Task 1: Kiểm tra và chuẩn bị Backend

- **Mục tiêu**: Đảm bảo môi trường Backend, kết nối MySQL (`pawcare_db`), dữ liệu mẫu từ `database/init.sql` và các API hiện có hoạt động ổn định trước khi thêm tính năng mới.
- **Các file dự kiến sửa**: Không sửa file nào (chỉ đọc/kiểm tra cấu hình).
- **Công việc cụ thể**:
  - Kiểm tra tệp `.env` (không commit) có đủ `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `PAWCARE_TODAY=2026-12-20`.
  - Kiểm tra `CorsConfig.java` (nếu các API mới dùng `PATCH` thì lên kế hoạch bổ sung `PATCH` vào `allowedMethods`, hoặc thống nhất dùng `POST`).
  - Khởi động Backend và kiểm tra `GET /api/health`, `GET /api/stays`, `POST /api/stays` hoạt động bình thường.
- **Điều kiện hoàn thành**:
  - Backend build và chạy không lỗi trên Java 17.
  - `GET /api/health` trả `{"ok": true, "today": "2026-12-20"}`.
  - `GET /api/stays` trả về đủ 22 bản ghi mẫu từ MySQL.
- **Lệnh hoặc phương pháp kiểm thử**:
  - Chạy trong `backend/`: `./gradlew bootRun` (hoặc `.\gradlew.bat bootRun` trên Windows).
  - Kiểm tra API bằng `curl.exe` hoặc PowerShell `Invoke-RestMethod`:
    - `GET http://localhost:8080/api/health`
    - `GET http://localhost:8080/api/stays`
- **Task phụ thuộc**: Không có.

---

## Task 2: Lọc tên thú cưng và xử lý `status` không hợp lệ

- **Mục tiêu**: Cho phép lọc danh sách đơn theo tên thú cưng (có trim khoảng trắng, không phân biệt hoa/thường) kết hợp với `status`, đồng thời xử lý `status` không hợp lệ trả `400 Bad Request` thay vì `500`.
- **Các file dự kiến sửa**:
  - `backend/src/main/java/com/pawcare/controller/StayController.java`
  - `backend/src/main/java/com/pawcare/service/StayService.java`
- **Công việc cụ thể**:
  - Trong `StayController.listStays`: nhận thêm `@RequestParam(required = false) String q` (hoặc tên param theo spec đã chốt).
  - Trong `StayService.listStays`:
    - Parse `statusFilter` bằng `try { StayStatus.valueOf(statusFilter); } catch (IllegalArgumentException ex)` và ném `ApiException(HttpStatus.BAD_REQUEST, "Invalid status")`.
    - Trim từ khóa tìm kiếm; nếu không rỗng thì lọc theo `petName` (không phân biệt hoa/thường, chứa chuỗi con), giữ nguyên thứ tự `OrderByIdAsc`.
- **Điều kiện hoàn thành**:
  - Lọc theo `" milo "` trả về đơn `#1` (`Milo`).
  - Lọc theo `status=UNKNOWN` trả HTTP `400` với JSON `{"error": "..."}`.
  - Lọc `status=BOOKED` và không truyền `q` vẫn hoạt động như cũ.
- **Lệnh hoặc phương pháp kiểm thử**:
  - `GET http://localhost:8080/api/stays?q=%20milo%20` -> `200 OK`, có `Milo`.
  - `GET http://localhost:8080/api/stays?status=BOOKED&q=milo` -> `200 OK`.
  - `GET http://localhost:8080/api/stays?status=UNKNOWN` -> `400 Bad Request`.
- **Task phụ thuộc**: Task 1.

---

## Task 3: Huỷ đơn

- **Mục tiêu**: Cung cấp API huỷ đơn lưu trú đang ở trạng thái `BOOKED` (chuyển sang `CANCELLED`, không xóa dữ liệu khỏi MySQL) và trả đúng mã lỗi `404`/`409`.
- **Các file dự kiến sửa**:
  - `backend/src/main/java/com/pawcare/controller/StayController.java`
  - `backend/src/main/java/com/pawcare/service/StayService.java`
  - `backend/src/main/java/com/pawcare/config/CorsConfig.java` (nếu dùng `PATCH`)
- **Công việc cụ thể**:
  - Thêm endpoint `POST /api/stays/{id}/cancel` (hoặc `PATCH`) trong `StayController`.
  - Thêm `cancelStay(Long stayId)` trong `StayService`:
    - Tìm `Stay` theo `id`; không thấy -> `ApiException(HttpStatus.NOT_FOUND, ...)`.
    - Kiểm tra `stay.getStatus() == StayStatus.BOOKED`; nếu khác -> `ApiException(HttpStatus.CONFLICT, ...)`.
    - Cập nhật `stay.setStatus(StayStatus.CANCELLED)` và lưu DB.
- **Điều kiện hoàn thành**:
  - Huỷ đơn `BOOKED` trả `200 OK`, `status` trong MySQL là `CANCELLED`, bản ghi vẫn còn nguyên.
  - Huỷ đơn không tồn tại trả `404`.
  - Huỷ đơn đã `CANCELLED` hoặc `COMPLETED` trả `409`.
- **Lệnh hoặc phương pháp kiểm thử**:
  - `POST http://localhost:8080/api/stays/1/cancel` -> `200 OK` (`status: CANCELLED`).
  - Gọi lại `POST http://localhost:8080/api/stays/1/cancel` -> `409 Conflict`.
  - `POST http://localhost:8080/api/stays/5/cancel` (đơn `COMPLETED`) -> `409 Conflict`.
  - `POST http://localhost:8080/api/stays/9999/cancel` -> `404 Not Found`.
- **Task phụ thuộc**: Task 1.

---

## Task 4: Đổi lịch và tính phí

- **Mục tiêu**: Triển khai logic đổi ngày nhận chuồng (`checkInDate`), kiểm tra đầy đủ ràng buộc nghiệp vụ, kiểm tra sức chứa riêng theo `kennelType` (`SMALL`/`LARGE`) và tính đúng phí đổi lịch (`0%`, `15%`, `30%`).
- **Các file dự kiến sửa**:
  - `backend/src/main/java/com/pawcare/controller/StayController.java`
  - `backend/src/main/java/com/pawcare/service/StayService.java`
  - **Thêm mới**: `backend/src/main/java/com/pawcare/dto/RescheduleStayRequest.java`
- **Công việc cụ thể**:
  - Tạo DTO `RescheduleStayRequest` với trường `newDate`.
  - Thêm endpoint `POST /api/stays/{id}/reschedule` trong `StayController`.
  - Trong `StayService.rescheduleStay(Long stayId, RescheduleStayRequest request)`:
    - Validate `newDate` bằng `parseStrictDate`, kiểm tra `!newDate.isBefore(getToday())` (`400`).
    - Tìm `Stay` (`404` nếu không có), kiểm tra `status == BOOKED` (`409`), `newDate != oldDate` (`400`), `rescheduleCount < 2` (`409`), `!oldDate.isBefore(today)` (`409`).
    - Kiểm tra sức chứa: `stayRepository.countByCheckInDateAndKennelTypeAndStatus(newDate, stay.getKennelType(), StayStatus.BOOKED) < 4` (`409` nếu đầy).
    - Tính `daysBefore = ChronoUnit.DAYS.between(today, oldDate)` và phí đổi lịch (`0%` / `15%` / `30%` trên `totalPrice`).
    - Cập nhật `checkInDate`, `rescheduleCount + 1`, `totalFee + fee` và lưu `Stay`.
- **Điều kiện hoàn thành**:
  - Các ca phí `0%`, `15%`, `30%` tính chính xác.
  - Kiểm tra sức chứa phân biệt `SMALL` và `LARGE`.
  - Trả đúng `400`, `404`, `409` cho các ca lỗi.
- **Lệnh hoặc phương pháp kiểm thử**:
  - Ca phí 0% (đơn `#11` `2026-12-23`), phí 15% (đơn `#2` `2026-12-22`), phí 30% (đơn `#3` `2026-12-20`).
  - Ca đổi quá 2 lần (đơn `#10` -> `409`), qua ngày nhận chuồng (đơn `#16` -> `409`).
  - Ca hết chỗ `SMALL` ngày `2026-12-26` (`409`) vs đơn `LARGE` đổi sang `2026-12-26` (`200`).
  - Ca `newDate` sai định dạng / quá khứ / trùng ngày cũ (`400`).
- **Task phụ thuộc**: Task 1.

---

## Task 5: Lưu lịch sử đổi lịch MySQL

- **Mục tiêu**: Lưu vết mỗi lần đổi lịch thành công vào bảng `reschedule_logs` trong MySQL và cung cấp API xem lịch sử đổi lịch theo đơn.
- **Các file dự kiến sửa**:
  - `backend/src/main/java/com/pawcare/service/StayService.java`
  - `backend/src/main/java/com/pawcare/controller/StayController.java`
  - **Thêm mới**:
    - `backend/src/main/java/com/pawcare/model/RescheduleLog.java`
    - `backend/src/main/java/com/pawcare/repository/RescheduleLogRepository.java`
- **Công việc cụ thể**:
  - Tạo Entity `RescheduleLog` ánh xạ bảng `reschedule_logs` (`id`, `stayId`, `oldDate`, `newDate`, `daysBefore`, `fee`, `createdAt`).
  - Tạo `RescheduleLogRepository` với `findByStayIdOrderByIdAsc(Long stayId)`.
  - Đánh dấu `@Transactional` cho `rescheduleStay` và lưu `RescheduleLog` mỗi khi đổi lịch thành công.
  - Thêm endpoint `GET /api/stays/{id}/reschedules` trả về lịch sử (kiểm tra `stayId` tồn tại -> `404` nếu không có).
- **Điều kiện hoàn thành**:
  - Sau khi đổi lịch, bảng `reschedule_logs` trong MySQL có bản ghi mới khớp `oldDate`, `newDate`, `daysBefore`, `fee`, `createdAt`.
  - `GET /api/stays/{id}/reschedules` trả danh sách theo thứ tự tăng dần (trả `[]` nếu đơn chưa có log).
- **Lệnh hoặc phương pháp kiểm thử**:
  - Thực hiện đổi lịch 1 đơn, gọi `GET http://localhost:8080/api/stays/{id}/reschedules`, đối chiếu dữ liệu trả về và khởi động lại Backend kiểm tra dữ liệu vẫn còn.
- **Task phụ thuộc**: Task 4.

---

## Task 6: Hoàn tất đơn và mã `PAW10`

- **Mục tiêu**: Cung cấp API hoàn tất đơn lưu trú (`BOOKED` -> `COMPLETED`), xử lý mã giảm giá `PAW10` (10% trên `totalPrice`, tối đa `100.000`, áp dụng cho đơn từ 2 đêm trở lên), tính `finalAmount` và ghi `completedDate = TODAY`.
- **Các file dự kiến sửa**:
  - `backend/src/main/java/com/pawcare/controller/StayController.java`
  - `backend/src/main/java/com/pawcare/service/StayService.java`
  - **Thêm mới**: `backend/src/main/java/com/pawcare/dto/CompleteStayRequest.java`
- **Công việc cụ thể**:
  - Tạo DTO `CompleteStayRequest` với trường `promoCode`.
  - Thêm endpoint `POST /api/stays/{id}/complete` trong `StayController`.
  - Trong `StayService.completeStay(Long stayId, CompleteStayRequest request)`:
    - Tìm `Stay` (`404`), kiểm tra `status == BOOKED` (`409`), kiểm tra `!stay.getCheckInDate().isAfter(getToday())` (`409` nếu chưa tới ngày nhận chuồng).
    - Tính `discount` theo quy tắc `PAW10` (xử lý không nhập mã, mã `PAW10` chạm trần `100.000`, và ca mã sai / đơn 1 đêm theo spec).
    - Tính `finalAmount = totalPrice + totalFee - discount`, gán `completedDate = today`, `status = COMPLETED`, lưu DB.
- **Điều kiện hoàn thành**:
  - Đơn hợp lệ có `PAW10` tính đúng `discount` (không vượt `100.000`) và `finalAmount`.
  - Đơn không nhập mã có `discount = 0`.
  - Đơn chưa tới ngày nhận chuồng (`checkInDate > TODAY`) trả `409`.
  - Đơn đã `COMPLETED` không thể huỷ hoặc đổi lịch (`409`).
- **Lệnh hoặc phương pháp kiểm thử**:
  - Hoàn tất đơn `#16` (`PAW10`) -> `discount = 40000`, `finalAmount = 420000`.
  - Hoàn tất đơn `#14` (`PAW10`, `totalPrice = 1250000`) -> `discount = 100000`, `finalAmount = 1150000`.
  - Hoàn tất đơn `#3` (không nhập mã) -> `discount = 0`.
  - Hoàn tất đơn `#1` (`2026-12-25 > TODAY`) -> `409 Conflict`.
  - Thử `cancel` hoặc `reschedule` đơn vừa hoàn tất -> `409 Conflict`.
- **Task phụ thuộc**: Task 1, Task 3, Task 4.

---

## Task 7: Báo cáo theo ngày

- **Mục tiêu**: Cung cấp API thống kê doanh thu của các đơn đã `COMPLETED` trong khoảng ngày `[from, to]`.
- **Các file dự kiến sửa**:
  - `backend/src/main/java/com/pawcare/repository/StayRepository.java`
  - `backend/src/main/java/com/pawcare/service/StayService.java`
  - `backend/src/main/java/com/pawcare/controller/StayController.java` (hoặc thêm `ReportController.java` / DTO báo cáo)
- **Công việc cụ thể**:
  - Thêm query `findByCompletedDateBetweenAndStatusOrderByIdAsc(LocalDate from, LocalDate to, StayStatus status)` trong `StayRepository`.
  - Validate `from` và `to` bắt buộc, đúng định dạng `YYYY-MM-DD`, và `!from.isAfter(to)` (sai -> `400 Bad Request`).
  - Tổng hợp các chỉ số doanh thu từ các đơn `COMPLETED` trong khoảng ngày và trả về JSON.
- **Điều kiện hoàn thành**:
  - Báo cáo một ngày (`from == to`, VD: `2026-12-19`) trả đúng số liệu của ngày đó.
  - Thiếu `from` hoặc `to`, sai định dạng, hoặc `from > to` trả `400 Bad Request`.
- **Lệnh hoặc phương pháp kiểm thử**:
  - `GET http://localhost:8080/api/reports/revenue?from=2026-12-19&to=2026-12-19` -> `200 OK` (khớp đơn `#18`, `#19`).
  - `GET http://localhost:8080/api/reports/revenue?from=2026-12-19` (thiếu `to`) -> `400 Bad Request`.
  - `GET http://localhost:8080/api/reports/revenue?from=2026-12-20&to=2026-12-18` -> `400 Bad Request`.
- **Task phụ thuộc**: Task 6.

---

## Task 8: Tích hợp các API vào React

- **Mục tiêu**: Kết nối toàn bộ API mới từ Backend vào giao diện React (`staysApi.js` và `App.jsx`), hiển thị đầy đủ thông tin và thông báo lỗi tiếng Việt rõ ràng, không dùng dữ liệu giả.
- **Các file dự kiến sửa**:
  - `frontend/src/api/staysApi.js`
  - `frontend/src/App.jsx`
  - `frontend/src/styles.css`
- **Công việc cụ thể**:
  - Trong `staysApi.js`: bổ sung `q` vào `fetchStays`, thêm `cancelStay`, `rescheduleStay`, `fetchRescheduleHistory`, `completeStay`, `fetchRevenueReport`.
  - Trong `App.jsx`:
    - Thêm ô tìm kiếm tên thú cưng cạnh bộ lọc `status`.
    - Thêm cột/nút thao tác trên mỗi dòng: **Huỷ**, **Đổi lịch** (chọn `newDate`), **Hoàn tất** (nhập `promoCode`) cho đơn `BOOKED`, và **Lịch sử** để xem `RescheduleLog`.
    - Hiển thị các cột `discount`, `finalAmount`, `completedDate` trong bảng.
    - Thêm khu vực **Báo cáo doanh thu** (chọn `from`, `to`, hiển thị kết quả).
    - Hiển thị thông báo thành công/lỗi rõ ràng bằng tiếng Việt qua `banner`.
- **Điều kiện hoàn thành**:
  - Mọi thao tác trên UI gọi trực tiếp Backend API thật và cập nhật dữ liệu sau khi thao tác.
  - Khi Backend trả `400`, `404`, `409`, UI hiển thị thông báo lỗi tiếng Việt dễ hiểu.
- **Lệnh hoặc phương pháp kiểm thử**:
  - Chạy `npm run dev` trong `frontend/`, mở `http://localhost:5173` và thao tác thử từng chức năng trên trình duyệt.
- **Task phụ thuộc**: Task 2, Task 3, Task 4, Task 5, Task 6, Task 7.

---

## Task 9: Kiểm thử toàn bộ luồng

- **Mục tiêu**: Chạy kiểm thử end-to-end toàn bộ các ca thành công, lỗi và biên tương ứng với mục 4.1, 4.2, 4.3 trong `submission.md`.
- **Các file dự kiến sửa**: Không sửa source code (chỉ ghi nhận kết quả kiểm thử).
- **Công việc cụ thể**:
  - Nạp lại `database/init.sql` sạch (dừng Backend -> chạy `init.sql` -> bật lại Backend) để kiểm thử trên dữ liệu chuẩn.
  - Thực hiện lần lượt tất cả các ca trong `submission.md`:
    - Lọc `" milo "`, lọc `status=UNKNOWN`, huỷ đơn thành công, huỷ đơn đã huỷ, huỷ đơn không tồn tại.
    - Đổi lịch phí `0%`, `15%`, `30%`, đổi quá 2 lần, đổi ngày mới đủ chỗ vs hết chỗ, ngày mới sai, đơn đã qua ngày nhận chuồng, xem lịch sử đổi lịch.
    - Hoàn tất đơn với `PAW10`, giảm chạm trần `100.000`, không nhập mã, mã sai / đơn 1 đêm, chưa tới ngày nhận chuồng, đổi/huỷ sau khi hoàn tất.
    - Báo cáo một ngày, báo cáo thiếu ngày.
- **Điều kiện hoàn thành**:
  - Tất cả các ca kiểm thử đều cho kết quả đúng với spec và không làm hỏng chức năng tạo/liệt kê đơn ban đầu.
- **Lệnh hoặc phương pháp kiểm thử**:
  - Chạy kiểm thử API bằng `curl.exe` / PowerShell và kiểm tra trực tiếp trên UI React.
- **Task phụ thuộc**: Task 8.

---

## Task 10: Build và kiểm tra Git

- **Mục tiêu**: Đảm bảo Frontend và Backend build sạch, kiểm tra phạm vi các tệp đã sửa theo đúng quy tắc bảo mật trong `AGENTS.md`.
- **Các file dự kiến sửa**: Không sửa source code (chỉ kiểm tra).
- **Công việc cụ thể**:
  - Chạy `npm run build` trong `pawcare-clinic/frontend/`.
  - Chạy `./gradlew test` (hoặc `.\gradlew.bat test`) trong `pawcare-clinic/backend/`.
  - Kiểm tra `git status` và `git diff --stat`: xác nhận không sửa `database/init.sql`, không sửa `TODAY`, không lộ `.env`, `build/`, `.gradle/`, `node_modules/`.
- **Điều kiện hoàn thành**:
  - `npm run build` thoát với mã `0`.
  - Backend compile/test không lỗi.
  - Không có tệp nhạy cảm hoặc tệp ngoài phạm vi bị sửa/theo dõi nhầm.
- **Lệnh hoặc phương pháp kiểm thử**:
  - `npm run build` (trong `pawcare-clinic/frontend/`).
  - `.\gradlew.bat test` (trong `pawcare-clinic/backend/`).
  - `git status` và `git diff --stat`.
- **Task phụ thuộc**: Task 9.
