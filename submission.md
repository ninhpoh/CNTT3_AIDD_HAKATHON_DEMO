# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 01
- **Họ và tên:** (Điền họ và tên sinh viên)
- **Lớp:** (Điền lớp)
- **Link repository GitHub:** (Điền link repository GitHub)
- **Hệ điều hành:** Windows
- **Phiên bản Java, Node.js:** Java 17 (Gradle toolchain) / OpenJDK 21.0.12.1 (runtime hệ thống), Node.js v22.18.0

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này):

```text
pawcare-clinic/AGENTS.md
pawcare-clinic/docs/specs/stay-filter-cancel.md
pawcare-clinic/docs/specs/stay-reschedule.md
pawcare-clinic/docs/specs/stay-completion-report.md
pawcare-clinic/docs/plan.md
pawcare-clinic/docs/sample-agent-review.md
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Lọc theo tên, huỷ đơn)

Ghi đầu vào và kết quả chạy thật: ca thành công và ca lỗi (VD: lọc `" milo "`, trạng thái `UNKNOWN`, huỷ đơn đã huỷ, huỷ đơn không tồn tại).

```shell
# Lọc theo tên có khoảng trắng 2 đầu (" milo ")
curl.exe -i "http://localhost:8080/api/stays?q=%20milo%20"

# Lọc với status không hợp lệ (UNKNOWN)
curl.exe -i "http://localhost:8080/api/stays?status=UNKNOWN"

# Tạo đơn #24 rồi huỷ -> huỷ lại lần 2 -> huỷ đơn không tồn tại #9999
curl.exe -i -X POST http://localhost:8080/api/stays/24/cancel
curl.exe -i -X POST http://localhost:8080/api/stays/24/cancel
curl.exe -i -X POST http://localhost:8080/api/stays/9999/cancel
```

```text
FILTER_MILO: 200 {"stays":[{"id":1,"petName":"Milo","ownerName":"Nguyen Minh Anh","kennelType":"SMALL","checkInDate":"2026-12-25","nights":2,"totalPrice":400000,"status":"CANCELLED","rescheduleCount":0,"totalFee":0,"discount":0,"finalAmount":0,"completedDate":null}]}
FILTER_UNKNOWN: 400 {"error":"status must be BOOKED, CANCELLED, or COMPLETED"}
CANCEL_OK: 200 {"stay":{"id":24,"petName":"TestCancel","ownerName":"Tester","kennelType":"SMALL","checkInDate":"2026-12-29","nights":1,"totalPrice":200000,"status":"CANCELLED","rescheduleCount":0,"totalFee":0,"discount":0,"finalAmount":0,"completedDate":null}}
CANCEL_AGAIN: 409 {"error":"Only BOOKED stays can be cancelled"}
CANCEL_404: 404 {"error":"Stay not found"}
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Đổi lịch và lịch sử)

Ghi các ca: phí 0, phí 15%, phí 30%, đổi quá 2 lần, ngày mới đủ chỗ, ngày mới sai, đơn đã qua ngày nhận chuồng, xem lịch sử.

```shell
# Phí 0% (đơn #11 ngày 2026-12-23, báo trước 3 ngày)
curl.exe -i -X POST http://localhost:8080/api/stays/11/reschedule -H "Content-Type: application/json" -d "{\"newDate\":\"2026-12-27\"}"

# Phí 15% (đơn #15 ngày 2026-12-21, báo trước 1 ngày)
curl.exe -i -X POST http://localhost:8080/api/stays/15/reschedule -H "Content-Type: application/json" -d "{\"newDate\":\"2026-12-28\"}"

# Phí 30% & kiểm tra ngày mới 2026-12-26 đủ chỗ LARGE (dù SMALL đã 4/4) trên đơn #25 (2026-12-20, LARGE)
curl.exe -i -X POST http://localhost:8080/api/stays/25/reschedule -H "Content-Type: application/json" -d "{\"newDate\":\"2026-12-26\"}"

# Đổi quá 2 lần (#10), ngày mới sai (#17), đơn đã qua ngày nhận chuồng (#16)
curl.exe -i -X POST http://localhost:8080/api/stays/10/reschedule -H "Content-Type: application/json" -d "{\"newDate\":\"2026-12-29\"}"
curl.exe -i -X POST http://localhost:8080/api/stays/17/reschedule -H "Content-Type: application/json" -d "{\"newDate\":\"2026-02-30\"}"
curl.exe -i -X POST http://localhost:8080/api/stays/16/reschedule -H "Content-Type: application/json" -d "{\"newDate\":\"2026-12-29\"}"

# Xem lịch sử đổi lịch đơn #15 từ MySQL
curl.exe -i http://localhost:8080/api/stays/15/reschedules
```

```text
RESCHED_0: 200 {"history":[{"id":1,"stayId":11,"oldDate":"2026-12-23","newDate":"2026-12-27","daysBefore":3,"fee":0,"createdAt":"2026-12-20"}],"fee":0,"stay":{"id":11,"petName":"Mun","ownerName":"Ly Hoang Yen","kennelType":"SMALL","checkInDate":"2026-12-27","nights":1,"totalPrice":200000,"status":"BOOKED","rescheduleCount":1,"totalFee":0,"discount":0,"finalAmount":0,"completedDate":null}}
RESCHED_15: 200 {"history":[{"id":2,"stayId":15,"oldDate":"2026-12-21","newDate":"2026-12-28","daysBefore":1,"fee":60000,"createdAt":"2026-12-20"}],"fee":60000,"stay":{"id":15,"petName":"Lu","ownerName":"Phan Ngoc Han","kennelType":"SMALL","checkInDate":"2026-12-28","nights":2,"totalPrice":400000,"status":"BOOKED","rescheduleCount":1,"totalFee":60000,"discount":0,"finalAmount":0,"completedDate":null}}
RESCHED_30_LARGE_26: 200 {"history":[{"id":3,"stayId":25,"oldDate":"2026-12-20","newDate":"2026-12-26","daysBefore":0,"fee":150000,"createdAt":"2026-12-20"}],"fee":150000,"stay":{"id":25,"petName":"Test30","ownerName":"Tester","kennelType":"LARGE","checkInDate":"2026-12-26","nights":2,"totalPrice":500000,"status":"BOOKED","rescheduleCount":1,"totalFee":150000,"discount":0,"finalAmount":0,"completedDate":null}}
RESCHED_OVER2: 409 {"error":"Maximum reschedule limit (2) reached"}
RESCHED_BAD_DATE: 400 {"error":"newDate is not a valid calendar date"}
RESCHED_PAST_CHECKIN: 409 {"error":"Cannot reschedule a stay whose check-in date has passed"}
HISTORY_15: 200 {"history":[{"id":2,"stayId":15,"oldDate":"2026-12-21","newDate":"2026-12-28","daysBefore":1,"fee":60000,"createdAt":"2026-12-20"}]}
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Hoàn tất đơn và báo cáo)

Ghi các ca: hoàn tất có `PAW10`, giảm chạm mức 100.000, không nhập mã, mã sai hoặc đơn 1 đêm, đơn chưa tới ngày nhận chuồng, đổi/huỷ sau khi hoàn tất, báo cáo một ngày, báo cáo thiếu ngày.

```shell
# Hoàn tất có PAW10 (#16), giảm chạm mức 100.000 (#14), không nhập mã (#12)
curl.exe -i -X POST http://localhost:8080/api/stays/16/complete -H "Content-Type: application/json" -d "{\"loyaltyCode\":\"PAW10\"}"
curl.exe -i -X POST http://localhost:8080/api/stays/14/complete -H "Content-Type: application/json" -d "{\"loyaltyCode\":\"PAW10\"}"
curl.exe -i -X POST http://localhost:8080/api/stays/12/complete -H "Content-Type: application/json" -d "{}"

# Mã sai (#13), PAW10 cho đơn 1 đêm (#13), chưa tới ngày nhận chuồng (#17)
curl.exe -i -X POST http://localhost:8080/api/stays/13/complete -H "Content-Type: application/json" -d "{\"loyaltyCode\":\"WRONG\"}"
curl.exe -i -X POST http://localhost:8080/api/stays/13/complete -H "Content-Type: application/json" -d "{\"loyaltyCode\":\"PAW10\"}"
curl.exe -i -X POST http://localhost:8080/api/stays/17/complete -H "Content-Type: application/json" -d "{}"

# Huỷ / đổi lịch sau khi đã hoàn tất (#16)
curl.exe -i -X POST http://localhost:8080/api/stays/16/cancel
curl.exe -i -X POST http://localhost:8080/api/stays/16/reschedule -H "Content-Type: application/json" -d "{\"newDate\":\"2026-12-29\"}"

# Báo cáo một ngày (2026-12-19) & báo cáo thiếu ngày
curl.exe -i "http://localhost:8080/api/reports/daily?date=2026-12-19"
curl.exe -i "http://localhost:8080/api/reports/daily"
```

```text
COMPLETE_PAW10: 200 {"stay":{"id":16,"petName":"Pi","ownerName":"Duong Thu Trang","kennelType":"SMALL","checkInDate":"2026-12-17","nights":2,"totalPrice":400000,"status":"COMPLETED","rescheduleCount":1,"totalFee":60000,"discount":40000,"finalAmount":420000,"completedDate":"2026-12-20"}}
COMPLETE_CAP100K: 200 {"stay":{"id":14,"petName":"Rex","ownerName":"Cao Minh Tri","kennelType":"LARGE","checkInDate":"2026-12-16","nights":5,"totalPrice":1250000,"status":"COMPLETED","rescheduleCount":0,"totalFee":0,"discount":100000,"finalAmount":1150000,"completedDate":"2026-12-20"}}
COMPLETE_NOCODE: 200 {"stay":{"id":12,"petName":"Gau","ownerName":"Trinh Van Long","kennelType":"LARGE","checkInDate":"2026-12-18","nights":3,"totalPrice":750000,"status":"COMPLETED","rescheduleCount":0,"totalFee":0,"discount":0,"finalAmount":750000,"completedDate":"2026-12-20"}}
COMPLETE_BADCODE: 400 {"error":"Invalid loyaltyCode"}
COMPLETE_1NIGHT_PAW10: 400 {"error":"PAW10 requires at least 2 nights"}
COMPLETE_FUTURE: 409 {"error":"Cannot complete a stay before check-in date"}
CANCEL_COMPLETED: 409 {"error":"Only BOOKED stays can be cancelled"}
RESCHED_COMPLETED: 409 {"error":"Only BOOKED stays can be rescheduled"}
REPORT_DAY: 200 {"date":"2026-12-19","capacityPerType":4,"smallBooked":1,"largeBooked":1,"smallAvailable":3,"largeAvailable":3,"completedCount":2,"totalPrice":650000,"totalFee":60000,"totalDiscount":40000,"totalFinalAmount":670000}
REPORT_MISSING: 400 {"error":"date must be a valid YYYY-MM-DD date"}
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `cancelStay` (dòng 18–20): xóa bỏ kiểm tra `if (stay.getStatus() != StayStatus.BOOKED) throw new ApiException(HttpStatus.CONFLICT, ...)` | Đơn đã `CANCELLED` hoặc `COMPLETED` vẫn bị huỷ đè (`200 OK` thay vì `409`). VD: huỷ đơn `#4` (`CANCELLED`) hoặc đơn `#5` (`Max`, `COMPLETED`, `final_amount = 500000`) làm mất trạng thái hoàn tất và sai lệch doanh thu. | Khôi phục kiểm tra `if (stay.getStatus() != StayStatus.BOOKED) { throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled"); }`. |
| 2 | `rescheduleStay` (dòng 45–48): `long daysBefore = ChronoUnit.DAYS.between(stay.getCheckInDate(), newDate);` | Tính sai `daysBefore` theo `newDate - oldDate` thay vì `oldDate - today`: (a) đơn `#16` (`Pi`, `2026-12-17 < TODAY`) đổi sang `2026-12-24` cho `daysBefore = 7` nên vẫn đổi được thay vì `409`; (b) đơn `#1` (`Milo`, `2026-12-25`) đổi sang `2026-12-26` bị tính phí 15% (`60.000`) thay vì 0%, hoặc đổi sang `2026-12-22` bị chặn nhầm `409` do `daysBefore = -3`. | Sửa thành `long daysBefore = ChronoUnit.DAYS.between(today, stay.getCheckInDate());`. |
| 3 | `rescheduleStay` (dòng 8 và 50–53): `stayRepository.countByCheckInDateAndStatus(newDate, StayStatus.BOOKED)` | Đếm gộp cả `SMALL` và `LARGE` thay vì tách riêng từng loại chuồng. VD: ngày `2026-12-26` có 4 đơn `SMALL` (`#6`–`#9`) và 0 đơn `LARGE`; nếu đổi đơn `#3` (`Lucky`, `LARGE`) sang `2026-12-26`, hệ thống trả `409` dù chuồng `LARGE` vẫn trống `0/4`. | Dùng `stayRepository.countByCheckInDateAndKennelTypeAndStatus(newDate, stay.getKennelType(), StayStatus.BOOKED)`. |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
> git log --oneline
828c23e feat: add stay completion and daily reports
5ccbfe8 feat: add stay rescheduling and history
0627eae feat: add stay filtering and cancellation
7bd6fb0 first commit

> git diff --stat 7bd6fb0 HEAD
 pawcare-clinic/AGENTS.md                           |  66 ++++
 .../com/pawcare/controller/ReportController.java   |  23 ++
 .../com/pawcare/controller/StayController.java     |  33 +-
 .../java/com/pawcare/dto/CompleteStayRequest.java  |  13 +
 .../com/pawcare/dto/RescheduleStayRequest.java     |  13 +
 .../main/java/com/pawcare/model/RescheduleLog.java |  51 +++
 .../repository/RescheduleLogRepository.java        |   9 +
 .../com/pawcare/repository/StayRepository.java     |   1 +
 .../main/java/com/pawcare/service/StayService.java | 176 ++++++++-
 .../src/main/resources/application.properties      |   2 +-
 .../pawcare/controller/ReportControllerTest.java   |  59 +++
 .../com/pawcare/controller/StayControllerTest.java | 210 +++++++++++
 .../java/com/pawcare/service/StayServiceTest.java  | 398 +++++++++++++++++++++
 pawcare-clinic/docs/plan.md                        | 248 +++++++++++++
 .../docs/specs/stay-completion-report.md           | 124 +++++++
 pawcare-clinic/docs/specs/stay-filter-cancel.md    | 109 ++++++
 pawcare-clinic/docs/specs/stay-reschedule.md       | 123 +++++++
 pawcare-clinic/frontend/src/App.jsx                | 329 ++++++++++++++++-
 pawcare-clinic/frontend/src/api/staysApi.js        |  44 ++-
 pawcare-clinic/frontend/src/styles.css             |   3 +
 20 files changed, 2020 insertions(+), 14 deletions(-)

> git status --short
 M submission.md
?? pawcare-clinic/docs/sample-agent-review.md

> npm run build (trong pawcare-clinic/frontend/)
vite v5.4.21 building for production...
transforming...
✓ 32 modules transformed.
rendering chunks...
computing gzip size...
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-CSNx-tCu.css    1.20 kB │ gzip:  0.54 kB
dist/assets/index-BfPE68ZU.js   154.14 kB │ gzip: 49.26 kB
✓ built in 515ms
```

**Nhận xét phạm vi sửa:** Không có tệp nào bị sửa ngoài phạm vi; `database/init.sql`, `TODAY = 2026-12-20`, `sample-agent.diff` được giữ nguyên, và `.env`, `build/`, `.gradle/`, `node_modules/` không bị commit.
