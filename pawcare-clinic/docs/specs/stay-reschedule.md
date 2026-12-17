# Đặc tả nghiệp vụ: Đổi lịch lưu trú & Lịch sử đổi lịch (`stay-reschedule`)

## 1. Mục tiêu
Cho phép đổi ngày nhận chuồng (`checkInDate`) cho đơn lưu trú đang ở trạng thái `BOOKED` theo đúng giới hạn số lần đổi, quy tắc kiểm tra sức chứa riêng từng loại chuồng và công thức tính phí đổi lịch; đồng thời lưu và hiển thị lịch sử đổi lịch bền vững trong MySQL.

---

## 2. Phạm vi chức năng
- **Backend**:
  - Tạo Entity `RescheduleLog` và `RescheduleLogRepository` lưu vào MySQL.
  - Thêm API đổi lịch cho đơn (`POST /api/stays/{id}/reschedule` hoặc `PATCH` — xem giả định).
  - Thêm API xem lịch sử đổi lịch của một đơn (`GET /api/stays/{id}/reschedules` hoặc `reschedule-history` — xem giả định).
- **Frontend**:
  - Bổ sung thao tác **Đổi lịch** (chọn `newDate`) cho đơn `BOOKED` và thao tác **Xem lịch sử** đổi lịch cho từng đơn trong [App.jsx](file:///c:/Users/PC/Desktop/ADV-K24/ss08/student-pack/starter-kit/starter-kit/pawcare-clinic/frontend/src/App.jsx).
  - Hiển thị thông báo kết quả (kèm phí đổi lịch) hoặc thông báo lỗi tiếng Việt.

---

## 3. Quy tắc nghiệp vụ
1. **Ngày hệ thống (`TODAY`)**: luôn lấy từ `StayService.getToday()` (`2026-12-20`), không tự thay đổi `TODAY`.
2. **Điều kiện hợp lệ của đơn & ngày mới**:
   - `newDate` phải đúng định dạng `YYYY-MM-DD` và là ngày lịch hợp lệ -> sai trả `400 Bad Request`.
   - `newDate` không được nhỏ hơn `TODAY` (`newDate.isBefore(today)`) -> sai trả `400 Bad Request`.
   - Không tìm thấy đơn theo `id` -> trả `404 Not Found`.
   - Chỉ đơn `BOOKED` mới được đổi lịch (`CANCELLED` hoặc `COMPLETED` -> trả `409 Conflict`).
   - `newDate` phải khác `checkInDate` hiện tại của đơn -> trùng ngày cũ trả `400 Bad Request`.
   - Đơn đã qua ngày nhận chuồng (`stay.getCheckInDate().isBefore(today)`, tức `daysBefore < 0`) -> trả `409 Conflict` (không được đổi lịch).
   - Giới hạn tối đa **2 lần đổi lịch** (`MAX_RESCHEDULE_COUNT = 2`): nếu `stay.getRescheduleCount() >= 2` -> trả `409 Conflict`.
3. **Kiểm tra sức chứa theo từng loại chuồng (`SMALL` và `LARGE` riêng biệt)**:
   - Đếm số đơn `BOOKED` có `checkInDate == newDate` và **`kennelType == stay.getKennelType()`**.
   - Nếu `usedCapacity >= 4` (`MAX_CAPACITY_PER_TYPE`) -> trả `409 Conflict` ("Không còn chuồng trống loại này vào ngày mới").
   - Lưu ý: không được đếm gộp `SMALL` và `LARGE`.
4. **Tính phí đổi lịch**:
   - Khoảng cách ngày tính từ `TODAY` đến ngày nhận chuồng **cũ** của đơn:
     `daysBefore = ChronoUnit.DAYS.between(today, stay.getCheckInDate())`.
   - Công thức mức phí trên `stay.getTotalPrice()`:
     - **[GIẢ ĐỊNH - CẦN XÁC NHẬN]**:
       - `daysBefore >= 3`: phí = `0%` (`0`).
       - `1 <= daysBefore <= 2`: phí = `15%` của `totalPrice` (kiểm chứng khớp với dữ liệu mẫu `init.sql`: đơn `#10` `totalPrice=400000`, `totalFee=60000` = 15%).
       - `daysBefore == 0` (đổi đúng ngày nhận chuồng `TODAY`): phí = `30%` của `totalPrice`.
     - Cần đối chiếu lại đúng ngưỡng ngày (`>= 3`, `1..2`, `0`) với đề thi Hackathon 01 trước khi code.
5. **Cập nhật dữ liệu & Lưu lịch sử**:
   - Cập nhật trên `Stay`: `checkInDate = newDate`, `rescheduleCount = rescheduleCount + 1`, `totalFee = totalFee + fee`.
   - Ghi 1 bản ghi mới vào bảng lịch sử đổi lịch trong MySQL gồm: `stayId`, `oldDate`, `newDate`, `daysBefore`, `fee`, `createdAt` (`today`).
   - Toàn bộ thao tác đổi lịch và ghi log phải chạy trong `@Transactional`.

---

## 4. API dự kiến
- `POST /api/stays/{id}/reschedule` *(hoặc `PATCH`)*
  - Request body: `{"newDate": "YYYY-MM-DD"}`
  - Response `200 OK`: `{"stay": {...}, "fee": <int>, "history": [...]}` (hoặc trả `stay` + `log`).
  - Response `400`, `404`, `409` với `{"error": "..."}`.
- `GET /api/stays/{id}/reschedules` *(hoặc `/api/stays/{id}/history`)*
  - **[GIẢ ĐỊNH - CẦN XÁC NHẬN]**: Đường dẫn endpoint xem lịch sử và cấu trúc JSON trả về (`{"history": [...]}`).
  - Response `200 OK`: danh sách lịch sử đổi lịch theo thứ tự thời gian/id tăng dần.
  - Response `404 Not Found` nếu `stayId` không tồn tại.

---

## 5. Dữ liệu MySQL cần lưu
- Bảng `stays` (cập nhật): `check_in_date`, `reschedule_count`, `total_fee`.
- Bảng mới `reschedule_logs` (tạo tự động qua JPA Entity `RescheduleLog` với `ddl-auto=update`, **không sửa `database/init.sql`**):
  - `id` (`BIGINT AUTO_INCREMENT PRIMARY KEY`)
  - `stay_id` (`BIGINT NOT NULL`)
  - `old_date` (`DATE NOT NULL`)
  - `new_date` (`DATE NOT NULL`)
  - `days_before` (`INT NOT NULL`)
  - `fee` (`INT NOT NULL`)
  - `created_at` (`DATE NOT NULL`)

---

## 6. Luồng xử lý
1. Client gửi yêu cầu đổi lịch kèm `newDate`.
2. Backend parse nghiêm ngặt `newDate` (`YYYY-MM-DD`) và kiểm tra `newDate >= today`.
3. Tìm `Stay` theo `id`; không thấy -> `404`.
4. Kiểm tra `status == BOOKED`, `newDate != oldDate`, `rescheduleCount < 2`, `oldDate >= today`.
5. Kiểm tra sức chứa `countByCheckInDateAndKennelTypeAndStatus(newDate, stay.getKennelType(), BOOKED) < 4`.
6. Tính `daysBefore = DAYS.between(today, oldDate)` và `fee`.
7. Cập nhật `Stay` và lưu `RescheduleLog` vào MySQL trong cùng transaction.
8. Trả về `200 OK` kèm thông tin đơn, phí đổi và lịch sử.

---

## 7. Trường hợp thành công
- **Phí 0%**: Đơn có `checkInDate >= 2026-12-23` (`daysBefore >= 3`, VD: `#1` `2026-12-25` hoặc `#11` `2026-12-23`) đổi sang ngày trống -> `fee = 0`, `rescheduleCount` tăng 1.
- **Phí 15%**: Đơn `#2` (`2026-12-22`, `daysBefore = 2`, `totalPrice = 600000`) hoặc `#15` (`2026-12-21`, `daysBefore = 1`, `totalPrice = 400000`) đổi sang ngày trống -> `fee` = 15% (`90000` / `60000`), `totalFee` cộng dồn.
- **Phí 30%**: Đơn `#3` (`2026-12-20`, `daysBefore = 0`, `totalPrice = 500000`) đổi sang ngày trống -> `fee = 150000` (30%).
- **Khác loại chuồng cùng ngày**: Đổi đơn `LARGE` sang `2026-12-26` (ngày đang có 4 đơn `SMALL` và 0 đơn `LARGE`) -> thành công vì `LARGE` vẫn còn 4 chỗ.

---

## 8. Trường hợp lỗi
- `newDate` sai định dạng (`"2026-02-30"`, `"abc"`) hoặc `< TODAY` (`"2026-12-19"`) hoặc trùng `checkInDate` hiện tại -> `400 Bad Request`.
- `stayId` không tồn tại -> `404 Not Found`.
- Đơn `#10` (`rescheduleCount = 2`) đổi tiếp lần 3 -> `409 Conflict`.
- Đơn `#16` (`checkInDate = 2026-12-17 < TODAY`) đã qua ngày nhận chuồng -> `409 Conflict`.
- Đơn `#4` (`CANCELLED`) hoặc `#5` (`COMPLETED`) -> `409 Conflict`.
- Đổi đơn `SMALL` sang `2026-12-26` (đã đủ 4 đơn `SMALL` `BOOKED`) -> `409 Conflict`.

---

## 9. Edge cases
- Các đơn mẫu trong `init.sql` như `#10`, `#16`, `#18` có `reschedule_count > 0` nhưng chưa có bản ghi trong `reschedule_logs` -> API xem lịch sử phải trả về mảng rỗng `[]` bình thường (`200 OK`), không báo lỗi.
- Đổi lịch 2 lần liên tiếp trên cùng 1 đơn: `totalFee` phải **cộng dồn** phí của cả 2 lần chứ không ghi đè.

---

## 10. Phạm vi KHÔNG thực hiện
- Không cho phép đổi `kennelType` hoặc `nights` trong thao tác đổi lịch.
- Không sửa `database/init.sql` để thêm bảng hay dữ liệu log mẫu.
- Không tự thay đổi `TODAY = 2026-12-20` hoặc công thức phí.

---

## 11. Acceptance Criteria (có thể kiểm thử được)
- [ ] Các ca phí `0%`, `15%`, `30%` tính đúng số tiền và lưu vào `total_fee` + `reschedule_logs`.
- [ ] Đổi quá 2 lần trả HTTP `409`.
- [ ] Đổi đơn đã qua ngày nhận chuồng (`checkInDate < TODAY`) trả HTTP `409`.
- [ ] Đổi đơn `LARGE` vào ngày đã đầy 4 đơn `SMALL` vẫn thành công; đổi đơn `SMALL` vào ngày đó trả HTTP `409`.
- [ ] `newDate` sai định dạng / quá khứ / trùng ngày cũ trả HTTP `400`.
- [ ] Xem lịch sử đổi lịch lấy dữ liệu trực tiếp từ MySQL (sau khi khởi động lại backend vẫn còn nguyên lịch sử).
