# Phản biện mã agent (`sample-agent.diff`) – Hackathon 01

Tài liệu này tổng hợp **3 lỗi nghiệp vụ** trong `sample-agent.diff` khi đối chiếu với quy tắc của Hackathon 01 và 22 đơn mẫu trong `pawcare-clinic/database/init.sql` (với `TODAY = 2026-12-20`).

---

## Lỗi 1: Bỏ kiểm tra trạng thái `BOOKED` khi huỷ đơn (`cancelStay`)

### 1. Đoạn code có lỗi
(`sample-agent.diff`, dòng 15–23)

```java
public Stay cancelStay(Long stayId) {
  Stay stay = stayRepository.findById(stayId)
      .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));
- if (stay.getStatus() != StayStatus.BOOKED) {
-   throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled");
- }
  stay.setStatus(StayStatus.CANCELLED);
  return stayRepository.save(stay);
}
```

### 2. Vì sao sai quy tắc nghiệp vụ
- Quy tắc mục 4.1 yêu cầu **chỉ đơn `BOOKED` mới được huỷ**; đơn đã `CANCELLED` hoặc `COMPLETED` phải trả về **HTTP `409 Conflict`**.

### 3. Hậu quả khi chạy thực tế
- Hệ thống cho phép huỷ lại đơn đã huỷ, hoặc tệ hơn là **chuyển một đơn đã `COMPLETED` (đã thanh toán) về `CANCELLED`**, làm sai lệch hoàn toàn dữ liệu đơn và báo cáo doanh thu.

### 4. Ví dụ cụ thể với dữ liệu 22 đơn mẫu
- Gọi huỷ đơn `#4` (`Kiki`, đang `CANCELLED`) hoặc đơn `#5` (`Max`, đang `COMPLETED`, `final_amount = 500000`, `completed_date = 2026-12-17`): hệ thống vẫn trả `200 OK` và ghi đè `status = CANCELLED` thay vì trả `409`.

### 5. Cách sửa chính xác
```java
if (stay.getStatus() != StayStatus.BOOKED) {
  throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled");
}
```

---

## Lỗi 2: Tính sai `daysBefore` khi đổi lịch (`rescheduleStay`)

### 1. Đoạn code có lỗi
(`sample-agent.diff`, dòng 45–48)

```java
long daysBefore = ChronoUnit.DAYS.between(stay.getCheckInDate(), newDate);
if (daysBefore < 0) {
  throw new ApiException(HttpStatus.CONFLICT, "Cannot reschedule a stay whose check-in date has passed");
}
```

### 2. Vì sao sai quy tắc nghiệp vụ
- `daysBefore` (số ngày báo trước) phải là khoảng cách từ **`TODAY` đến ngày nhận chuồng cũ** (`stay.getCheckInDate()`), không phải từ ngày nhận cũ đến `newDate`.
- Kiểm tra đơn đã qua ngày nhận chuồng cũng phải so sánh `stay.getCheckInDate()` với `today`.

### 3. Hậu quả khi chạy thực tế
- **Cho phép đổi lịch đơn đã quá hạn**: chỉ cần `newDate >= checkInDate` thì `daysBefore >= 0`, nên đơn có `checkInDate < TODAY` vẫn đổi được thay vì bị chặn `409`.
- **Chặn nhầm đơn đổi lên ngày sớm hơn**: nếu dời ngày nhận từ xa về gần hơn (nhưng vẫn `>= TODAY`), `newDate < checkInDate` làm `daysBefore < 0` và bị báo lỗi sai là *"đã qua ngày nhận chuồng"*.
- **Tính sai hoàn toàn phí đổi lịch** (`0%`, `15%`, `30%`) và lưu sai `days_before` vào `reschedule_logs` vì đang tính theo độ lệch `newDate - oldDate`.

### 4. Ví dụ cụ thể với dữ liệu 22 đơn mẫu (`TODAY = 2026-12-20`)
- Đơn `#16` (`Pi`, `check_in_date = 2026-12-17 < TODAY`): đã qua ngày nhận chuồng, đúng ra phải trả `409`. Nếu đổi sang `2026-12-24`, code lỗi tính `daysBefore = 7 >= 0` nên cho đổi thành công với phí `0`.
- Đơn `#1` (`Milo`, `check_in_date = 2026-12-25`, cách `TODAY` 5 ngày → đúng ra phí `0%`): nếu đổi sang `2026-12-26`, code lỗi tính `daysBefore = 1` và thu nhầm phí `15%` (`60.000`); còn nếu đổi sang `2026-12-22`, code lỗi tính `daysBefore = -3` và trả nhầm `409`.

### 5. Cách sửa chính xác
```java
long daysBefore = ChronoUnit.DAYS.between(today, stay.getCheckInDate());
if (daysBefore < 0) {
  throw new ApiException(HttpStatus.CONFLICT, "Cannot reschedule a stay whose check-in date has passed");
}
```

---

## Lỗi 3: Kiểm tra sức chứa không phân biệt loại chuồng `SMALL` và `LARGE`

### 1. Đoạn code có lỗi
(`sample-agent.diff`, dòng 8 và dòng 50–53)

```java
long usedCapacity = stayRepository.countByCheckInDateAndStatus(newDate, StayStatus.BOOKED);
if (usedCapacity >= MAX_CAPACITY_PER_TYPE) {
  throw new ApiException(HttpStatus.CONFLICT, "No available kennels of this type on the new date");
}
```

### 2. Vì sao sai quy tắc nghiệp vụ
- Quy tắc nghiệp vụ quy định mỗi ngày có tối đa **4 chuồng `SMALL` và 4 chuồng `LARGE` riêng biệt** (`MAX_CAPACITY_PER_TYPE = 4`). Query `countByCheckInDateAndStatus` lại đếm **gộp cả 2 loại chuồng** trên `newDate`.

### 3. Hậu quả khi chạy thực tế
- Khi một loại chuồng (VD: `SMALL`) đã đủ 4 đơn `BOOKED` trong ngày, mọi đơn thuộc loại chuồng còn lại (`LARGE`) muốn đổi sang ngày đó đều bị từ chối oan với lỗi `409`, dù loại `LARGE` vẫn còn trống 4 chỗ.

### 4. Ví dụ cụ thể với dữ liệu 22 đơn mẫu
- Ngày `2026-12-26` hiện có **4 đơn `SMALL` đang `BOOKED`** (`#6 Su`, `#7 Bi`, `#8 Na`, `#9 Xoai`) và **0 đơn `LARGE`**.
- Nếu đổi đơn `#3` (`Lucky`, loại `LARGE`, `check_in_date = 2026-12-20`) sang `2026-12-26`, hàm `countByCheckInDateAndStatus` trả về `4 >= 4` và báo lỗi `409` *"No available kennels of this type on the new date"* — trong khi chuồng `LARGE` ngày `2026-12-26` thực tế vẫn trống hoàn toàn (`0/4`).

### 5. Cách sửa chính xác
Dùng query đếm theo đúng loại chuồng trong `StayRepository`:

```java
long usedCapacity = stayRepository.countByCheckInDateAndKennelTypeAndStatus(
    newDate, stay.getKennelType(), StayStatus.BOOKED);
```
