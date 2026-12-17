# Đặc tả nghiệp vụ: Lọc đơn theo tên & Huỷ đơn (`stay-filter-cancel`)

## 1. Mục tiêu
Bổ sung khả năng tìm kiếm/lọc danh sách đơn lưu trú theo tên (kết hợp với lọc theo trạng thái hiện có và chuẩn hóa lỗi trạng thái không hợp lệ) và cho phép huỷ đơn lưu trú đang ở trạng thái `BOOKED` mà không xóa dữ liệu khỏi MySQL.

---

## 2. Phạm vi chức năng
- **Backend**:
  - Mở rộng `GET /api/stays` để hỗ trợ lọc theo từ khóa tên (ngoài tham số `status` hiện có) và trả `400 Bad Request` khi `status` không hợp lệ.
  - Thêm endpoint huỷ đơn lưu trú (`POST /api/stays/{id}/cancel` hoặc `PATCH` — xem giả định).
- **Frontend**:
  - Bổ sung ô nhập từ khóa tìm kiếm theo tên cạnh bộ lọc trạng thái trong [App.jsx](file:///c:/Users/PC/Desktop/ADV-K24/ss08/student-pack/starter-kit/starter-kit/pawcare-clinic/frontend/src/App.jsx).
  - Bổ sung nút **Huỷ đơn** cho từng dòng đơn có trạng thái `BOOKED` và hiển thị thông báo thành công/lỗi bằng tiếng Việt.

---

## 3. Quy tắc nghiệp vụ
1. **Lọc theo trạng thái (`status`)**:
   - Nếu `status` rỗng hoặc không truyền: lấy tất cả trạng thái.
   - Nếu `status` có giá trị: chỉ chấp nhận `BOOKED`, `CANCELLED`, `COMPLETED`. Nếu không thuộc các giá trị này (VD: `UNKNOWN`) -> trả `400 Bad Request`.
2. **Lọc theo tên**:
   - Trim khoảng trắng đầu/cuối từ khóa trước khi lọc (VD: `" milo "` -> `"milo"`).
   - Nếu sau khi trim là chuỗi rỗng -> coi như không lọc theo tên.
   - **[GIẢ ĐỊNH - CẦN XÁC NHẬN]**: Tìm kiếm không phân biệt hoa/thường theo chuỗi con (`contains`) trên cả `petName` và `ownerName` (hoặc chỉ `petName` — cần đối chiếu đề bài).
   - Có thể kết hợp đồng thời lọc theo `status` và lọc theo tên, giữ nguyên thứ tự sắp xếp theo `id` tăng dần (`OrderByIdAsc`).
3. **Huỷ đơn lưu trú**:
   - Chỉ đơn có `status == BOOKED` mới được phép huỷ.
   - Nếu không tìm thấy `stay` theo `id` -> trả `404 Not Found`.
   - Nếu đơn đang ở trạng thái `CANCELLED` hoặc `COMPLETED` -> trả `409 Conflict` (không cho phép huỷ lại).
   - Khi huỷ thành công: cập nhật `status = CANCELLED` và lưu lại vào MySQL; **tuyệt đối không xóa bản ghi** khỏi bảng `stays`.
   - Đơn đã `CANCELLED` sẽ không còn chiếm chỗ trong sức chứa (`MAX_CAPACITY_PER_TYPE = 4` chỉ đếm đơn `BOOKED`).

---

## 4. API dự kiến
- `GET /api/stays?status={status}&q={keyword}`
  - **[GIẢ ĐỊNH - CẦN XÁC NHẬN]**: Tên query param lọc theo tên là `q` (hoặc `name` / `search` theo đề bài).
  - Response `200 OK`: `{"stays": [...]}`
  - Response `400 Bad Request`: `{"error": "..."}` khi `status` không hợp lệ.
- `POST /api/stays/{id}/cancel` *(hoặc `PATCH /api/stays/{id}/cancel`)*
  - **[GIẢ ĐỊNH - CẦN XÁC NHẬN]**: Method HTTP là `POST` (khớp `CorsConfig` hiện tại) hay `PATCH` (nếu dùng `PATCH` phải bổ sung vào `CorsConfig`).
  - Response `200 OK`: `{"stay": {...}}`
  - Response `404 Not Found`: `{"error": "..."}` khi `id` không tồn tại.
  - Response `409 Conflict`: `{"error": "..."}` khi `status != BOOKED`.

---

## 5. Dữ liệu MySQL cần lưu
- Sử dụng bảng `stays` hiện có (không sửa `database/init.sql`, không thêm bảng mới):
  - Cập nhật cột `status` thành `'CANCELLED'` cho bản ghi tương ứng.
  - Các cột khác (`pet_name`, `owner_name`, `total_price`, `reschedule_count`, `total_fee`, ...) giữ nguyên.

---

## 6. Luồng xử lý
### 6.1. Luồng lọc danh sách
1. Client gọi `GET /api/stays` kèm `status` và/hoặc `q`.
2. Backend kiểm tra `status` (nếu có): parse sang `StayStatus`; nếu sai -> ném `ApiException(HttpStatus.BAD_REQUEST, ...)`.
3. Backend trim từ khóa `q` (nếu có).
4. Truy vấn danh sách `stays` theo `id` tăng dần, áp dụng điều kiện lọc `status` và tên.
5. Trả về `200 OK` cùng `{"stays": [...]}`.

### 6.2. Luồng huỷ đơn
1. Người dùng nhấn nút **Huỷ đơn** trên dòng đơn `BOOKED` ở Frontend (hoặc gọi API trực tiếp).
2. Backend tìm `Stay` theo `id`; không thấy -> ném `ApiException(HttpStatus.NOT_FOUND, ...)`.
3. Kiểm tra `stay.getStatus() == StayStatus.BOOKED`; nếu khác -> ném `ApiException(HttpStatus.CONFLICT, ...)`.
4. Đặt `stay.setStatus(StayStatus.CANCELLED)` và `stayRepository.save(stay)`.
5. Trả `200 OK` với đơn đã cập nhật; Frontend hiển thị thông báo tiếng Việt và tải lại danh sách.

---

## 7. Trường hợp thành công
- Lọc với `q=" milo "` trả về đơn `#1` (`Milo`).
- Kết hợp `status=BOOKED` và `q="milo"` trả về đúng đơn khớp cả hai điều kiện.
- Huỷ đơn `#1` (`BOOKED`) thành công: trả `200 OK`, `status` chuyển thành `CANCELLED`, bản ghi vẫn tồn tại trong bảng `stays`.

---

## 8. Trường hợp lỗi
- `GET /api/stays?status=UNKNOWN` -> `400 Bad Request` (`{"error": "..."}`), không trả `500`.
- `POST /api/stays/9999/cancel` (ID không tồn tại) -> `404 Not Found`.
- `POST /api/stays/4/cancel` (đơn `#4` đã `CANCELLED`) -> `409 Conflict`.
- `POST /api/stays/5/cancel` (đơn `#5` đã `COMPLETED`) -> `409 Conflict`.

---

## 9. Edge cases
- Từ khóa chỉ toàn khoảng trắng (`"   "`) -> sau khi trim thành rỗng, trả về toàn bộ danh sách (theo `status` nếu có).
- Truyền `status` chữ thường (`booked`) -> **[GIẢ ĐỊNH - CẦN XÁC NHẬN]**: từ chối với `400 Bad Request` (strict enum) hoặc chuẩn hóa `toUpperCase()`.
- Huỷ một đơn `BOOKED` trên ngày đang đầy 4/4 chỗ (VD: `SMALL` ngày `2026-12-26`) -> sau khi huỷ, số đơn `BOOKED` giảm còn 3/4, cho phép đặt mới hoặc đổi lịch sang ngày đó.

---

## 10. Phạm vi KHÔNG thực hiện
- Không xóa vật lý (`DELETE`) bản ghi trong bảng `stays`.
- Không cho phép khôi phục đơn đã `CANCELLED` về `BOOKED`.
- Không thay đổi cấu trúc bảng `stays` hoặc `database/init.sql`.
- Không làm phân trang/sắp xếp đa cột ngoài thứ tự `id` tăng dần hiện có.

---

## 11. Acceptance Criteria (có thể kiểm thử được)
- [ ] `GET /api/stays?status=UNKNOWN` trả HTTP `400` với JSON `{"error": "..."}`.
- [ ] `GET /api/stays?q=%20milo%20` trả về đơn có tên khớp `"Milo"` (đã trim khoảng trắng).
- [ ] Huỷ một đơn `BOOKED` trả HTTP `200`, `status` trong DB là `CANCELLED`, tổng số dòng trong bảng `stays` không giảm.
- [ ] Huỷ đơn không tồn tại trả HTTP `404`.
- [ ] Huỷ đơn đã `CANCELLED` hoặc `COMPLETED` trả HTTP `409`.
- [ ] Giao diện Frontend lọc được theo tên + trạng thái, có nút huỷ cho đơn `BOOKED` và hiển thị thông báo lỗi bằng tiếng Việt khi API trả lỗi.
