# Đặc tả nghiệp vụ: Hoàn tất đơn lưu trú & Báo cáo doanh thu (`stay-completion-report`)

## 1. Mục tiêu
Cho phép hoàn tất đơn lưu trú (`BOOKED` -> `COMPLETED`) có hỗ trợ mã giảm giá `PAW10`, tính toán chính xác số tiền giảm và tổng thanh toán cuối cùng; đồng thời cung cấp báo cáo doanh thu theo ngày/khoảng ngày từ dữ liệu MySQL.

---

## 2. Phạm vi chức năng
- **Backend**:
  - Thêm API hoàn tất đơn (`POST /api/stays/{id}/complete` hoặc `PATCH` — xem giả định).
  - Thêm API báo cáo doanh thu theo khoảng ngày (`from`, `to`).
- **Frontend**:
  - Bổ sung thao tác **Hoàn tất** (kèm ô nhập mã giảm giá tùy chọn) cho đơn `BOOKED` trong [App.jsx](file:///c:/Users/PC/Desktop/ADV-K24/ss08/student-pack/starter-kit/starter-kit/pawcare-clinic/frontend/src/App.jsx).
  - Bổ sung khu vực **Báo cáo doanh thu** (chọn `from`, `to`, xem thống kê và xử lý thông báo lỗi tiếng Việt).

---

## 3. Quy tắc nghiệp vụ
### 3.1. Hoàn tất đơn (`completeStay`)
1. Không tìm thấy đơn theo `id` -> trả `404 Not Found`.
2. Chỉ đơn `BOOKED` mới được hoàn tất (`CANCELLED` hoặc `COMPLETED` -> trả `409 Conflict`).
3. Chỉ được hoàn tất khi đã tới hoặc qua ngày nhận chuồng:
   - Nếu `stay.getCheckInDate().isAfter(today)` (`checkInDate > TODAY`) -> trả `409 Conflict` (chưa tới ngày nhận chuồng).
4. **Mã giảm giá (`promoCode`)**:
   - Không nhập mã (null/rỗng/khoảng trắng): `discount = 0`.
   - Mã `PAW10` (sau khi trim, so sánh đúng quy tắc):
     - Điều kiện áp dụng: đơn phải có `nights >= 2` (đơn 1 đêm không được giảm).
     - Mức giảm: `10%` của `stay.getTotalPrice()`, **tối đa `100.000 VND`** (`Math.min((int) (totalPrice * 0.1), 100000)`).
     - *(Kiểm chứng khớp `init.sql` đơn `#18`: `totalPrice = 400000`, `totalFee = 60000`, `discount = 40000` (10% của 400.000), `finalAmount = 420000`)*.
   - **[GIẢ ĐỊNH - CẦN XÁC NHẬN]**: Khi người dùng nhập **mã sai** (khác `PAW10`) hoặc dùng `PAW10` cho **đơn 1 đêm**: hệ thống trả lỗi `400 Bad Request` hay cho hoàn tất với `discount = 0`? Cần đối chiếu đề bài Hackathon 01 (theo `submission.md` mục 4.3: *"mã sai hoặc đơn 1 đêm"* là ca kiểm thử riêng).
5. **Tính tổng thanh toán & Lưu DB**:
   - `finalAmount = stay.getTotalPrice() + stay.getTotalFee() - discount`.
   - `completedDate = today` (`StayService.getToday()`).
   - `status = StayStatus.COMPLETED`.
   - Sau khi `COMPLETED`, đơn không thể bị huỷ hoặc đổi lịch nữa (`409 Conflict`).

### 3.2. Báo cáo doanh thu
1. Tham số bắt buộc: `from` và `to` (định dạng `YYYY-MM-DD`).
   - Thiếu `from` hoặc `to`, hoặc sai định dạng ngày -> trả `400 Bad Request`.
   - `from > to` (`from.isAfter(to)`) -> trả `400 Bad Request`.
   - `from == to`: hợp lệ (báo cáo cho một ngày duy nhất).
2. **Dữ liệu thống kê**:
   - Tính trên các đơn có `status == COMPLETED` và `completedDate` nằm trong đoạn `[from, to]` (bao gồm cả 2 đầu mút `from` và `to`).
   - **[GIẢ ĐỊNH - CẦN XÁC NHẬN]**: Các chỉ số trả về trong báo cáo gồm: số đơn hoàn tất (`completedCount`), tổng tiền lưu trú (`totalPrice`), tổng phí đổi lịch (`totalFee`), tổng giảm giá (`totalDiscount`), tổng doanh thu thực thu (`totalFinalAmount` = tổng `finalAmount`), và/hoặc danh sách đơn hoàn tất trong kỳ.

---

## 4. API dự kiến
- `POST /api/stays/{id}/complete` *(hoặc `PATCH`)*
  - Request body: `{"promoCode": "PAW10"}` (có thể rỗng `{}` hoặc `promoCode: null`).
  - Response `200 OK`: `{"stay": {...}}`
  - Response `400`, `404`, `409` với `{"error": "..."}`.
- `GET /api/reports/revenue?from=YYYY-MM-DD&to=YYYY-MM-DD`
  - **[GIẢ ĐỊNH - CẦN XÁC NHẬN]**: Đường dẫn endpoint báo cáo (`/api/reports/revenue` hoặc `/api/stays/report`).
  - Response `200 OK`: JSON chứa các số liệu tổng hợp (và danh sách đơn nếu cần).
  - Response `400 Bad Request`: khi thiếu `from`/`to`, sai định dạng, hoặc `from > to`.

---

## 5. Dữ liệu MySQL cần lưu
- Sử dụng các cột đã có sẵn trong bảng `stays` (`database/init.sql`):
  - `status` -> `'COMPLETED'`
  - `discount` -> số tiền giảm (`INT`)
  - `final_amount` -> `total_price + total_fee - discount` (`INT`)
  - `completed_date` -> `TODAY` (`DATE`)

---

## 6. Luồng xử lý
### 6.1. Luồng hoàn tất đơn
1. Client gửi yêu cầu hoàn tất kèm `promoCode` (tùy chọn).
2. Backend tìm `Stay` theo `id`; không thấy -> `404`.
3. Kiểm tra `status == BOOKED` và `!checkInDate.isAfter(today)`; vi phạm -> `409`.
4. Kiểm tra và tính `discount` theo `promoCode` và `nights`.
5. Tính `finalAmount = totalPrice + totalFee - discount`, gán `completedDate = today`, `status = COMPLETED`, lưu DB.
6. Trả `200 OK` với đơn đã cập nhật.

### 6.2. Luồng báo cáo
1. Client gọi API báo cáo với `from`, `to`.
2. Backend kiểm tra sự tồn tại và định dạng `YYYY-MM-DD` của cả `from` và `to`, kiểm tra `!from.isAfter(to)`; sai -> `400`.
3. Truy vấn các đơn `COMPLETED` có `completedDate` từ `from` đến `to`.
4. Tổng hợp số liệu và trả `200 OK`.

---

## 7. Trường hợp thành công
- Hoàn tất đơn `#16` (`checkInDate = 2026-12-17 <= TODAY`, `nights = 2`, `totalPrice = 400000`, `totalFee = 60000`) với `PAW10`: `discount = 40000`, `finalAmount = 420000`, `completedDate = 2026-12-20`.
- Hoàn tất đơn `#14` (`checkInDate = 2026-12-16 <= TODAY`, `nights = 5`, `totalPrice = 1250000`) với `PAW10`: 10% là `125000`, chạm trần nên `discount = 100000`, `finalAmount = 1150000`.
- Hoàn tất đơn `#3` (`checkInDate = 2026-12-20 == TODAY`) không nhập mã: `discount = 0`, `finalAmount = 500000`.
- Báo cáo một ngày `from=2026-12-19&to=2026-12-19`: khớp đúng 2 đơn mẫu `#18` (`420000`) và `#19` (`250000`), tổng `670000`.

---

## 8. Trường hợp lỗi
- Hoàn tất đơn `#1` (`checkInDate = 2026-12-25 > TODAY`, chưa tới ngày nhận chuồng) -> `409 Conflict`.
- Hoàn tất đơn `#4` (`CANCELLED`) hoặc `#5` (`COMPLETED`) -> `409 Conflict`.
- Hoàn tất đơn không tồn tại -> `404 Not Found`.
- Đổi lịch hoặc huỷ đơn sau khi đã hoàn tất (`COMPLETED`) -> `409 Conflict`.
- Báo cáo thiếu `from` hoặc thiếu `to`, hoặc `from > to` -> `400 Bad Request`.

---

## 9. Edge cases
- Đơn có `totalPrice = 1.250.000` (như `#14`): kiểm tra mức giảm bị chặn đúng tại `100.000`.
- Mã giảm giá có khoảng trắng thừa hoặc chữ thường (`" paw10 "`): cần xác nhận có chuẩn hóa `trim().toUpperCase()` hay yêu cầu khớp chính xác `"PAW10"`.
- Khoảng ngày báo cáo không có đơn `COMPLETED` nào: trả `200 OK` với các giá trị tổng bằng `0` (không lỗi).

---

## 10. Phạm vi KHÔNG thực hiện
- Không áp dụng nhiều mã giảm giá cùng lúc hoặc giảm giá trên `totalFee`.
- Không hoàn tất đơn khi `checkInDate > TODAY`.
- Không sửa `database/init.sql` hay `TODAY`.

---

## 11. Acceptance Criteria (có thể kiểm thử được)
- [ ] Hoàn tất đơn hợp lệ với `PAW10` tính đúng `10%` trên `totalPrice` và không vượt quá `100.000`.
- [ ] Hoàn tất đơn không nhập mã tính `discount = 0`, `finalAmount = totalPrice + totalFee`.
- [ ] Xử lý đúng ca mã sai / đơn 1 đêm theo quy tắc đã chốt.
- [ ] Hoàn tất đơn chưa tới `checkInDate` trả HTTP `409`.
- [ ] Đổi lịch hoặc huỷ đơn đã `COMPLETED` trả HTTP `409`.
- [ ] Báo cáo một ngày (`from == to`) trả đúng doanh thu ngày đó; thiếu `from` hoặc `to` trả HTTP `400`.
- [ ] Frontend hoàn tất đơn, hiển thị `discount`, `finalAmount`, `completedDate` và xem được báo cáo kèm thông báo lỗi tiếng Việt.
