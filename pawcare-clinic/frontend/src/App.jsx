import { useEffect, useState } from "react";
import {
  cancelStay,
  completeStay,
  createStay,
  fetchDailyReport,
  fetchHealth,
  fetchRescheduleHistory,
  fetchStays,
  rescheduleStay,
} from "./api/staysApi";

const ERROR_MESSAGES_VI = {
  "Stay not found": "Không tìm thấy đơn lưu trú.",
  "Only BOOKED stays can be cancelled": "Chỉ có thể huỷ đơn đang ở trạng thái BOOKED.",
  "Only BOOKED stays can be rescheduled": "Chỉ có thể đổi ngày cho đơn đang ở trạng thái BOOKED.",
  "Only BOOKED stays can be completed": "Chỉ có thể hoàn tất đơn đang ở trạng thái BOOKED.",
  "Cannot complete a stay before check-in date":
    "Chưa tới ngày nhận chuồng, không thể hoàn tất đơn.",
  "Invalid loyaltyCode": "Mã giảm giá không hợp lệ.",
  "PAW10 requires at least 2 nights": "Mã PAW10 chỉ áp dụng cho đơn từ 2 đêm trở lên.",
  "date must be a valid YYYY-MM-DD date": "Vui lòng chọn ngày báo cáo hợp lệ (YYYY-MM-DD).",
  "date is not a valid calendar date": "Ngày báo cáo không phải ngày hợp lệ trên lịch.",
  "status must be BOOKED, CANCELLED, or COMPLETED":
    "Trạng thái lọc không hợp lệ (chỉ chấp nhận BOOKED, CANCELLED, COMPLETED).",
  "petName and ownerName are required": "Vui lòng nhập đầy đủ tên thú cưng và tên chủ nuôi.",
  "kennelType must be SMALL or LARGE": "Loại chuồng phải là SMALL hoặc LARGE.",
  "Cannot book a date in the past": "Không thể đặt ngày nhận chuồng trong quá khứ.",
  "nights must be between 1 and 30": "Số đêm lưu trú phải từ 1 đến 30.",
  "No available kennels for this date": "Không còn chuồng trống cho ngày này.",
  "newDate must be a valid YYYY-MM-DD date": "Ngày mới phải đúng định dạng YYYY-MM-DD.",
  "newDate is not a valid calendar date": "Ngày mới không phải là ngày hợp lệ trên lịch.",
  "Cannot reschedule to a date in the past": "Không thể đổi sang ngày trong quá khứ (trước TODAY).",
  "newDate must differ from current checkInDate": "Ngày mới phải khác ngày nhận chuồng hiện tại.",
  "Maximum reschedule limit (2) reached": "Đơn đã đạt giới hạn tối đa 2 lần đổi lịch.",
  "Cannot reschedule a stay whose check-in date has passed":
    "Không thể đổi lịch cho đơn đã qua ngày nhận chuồng.",
  "No available kennels of this type on the new date":
    "Không còn chuồng trống loại này vào ngày mới.",
};

function toVietnameseError(message) {
  return ERROR_MESSAGES_VI[message] || `Có lỗi xảy ra: ${message}`;
}

const INITIAL_FORM = {
  petName: "",
  ownerName: "",
  kennelType: "SMALL",
  checkInDate: "2026-12-24",
  nights: 2,
};

export default function App() {
  const [today, setToday] = useState("...");
  const [stays, setStays] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [statusFilter, setStatusFilter] = useState("");
  const [nameQuery, setNameQuery] = useState("");
  const [rescheduleTarget, setRescheduleTarget] = useState(null);
  const [newDate, setNewDate] = useState("");
  const [historyTarget, setHistoryTarget] = useState(null);
  const [historyLogs, setHistoryLogs] = useState([]);
  const [completeTarget, setCompleteTarget] = useState(null);
  const [loyaltyCode, setLoyaltyCode] = useState("");
  const [reportDate, setReportDate] = useState("2026-12-20");
  const [report, setReport] = useState(null);
  const [banner, setBanner] = useState(null);

  async function refreshList(nextStatus = statusFilter, nextQuery = nameQuery) {
    try {
      const [healthData, staysData] = await Promise.all([
        fetchHealth(),
        fetchStays({ status: nextStatus, q: nextQuery }),
      ]);
      setToday(healthData.today);
      setStays(staysData.stays);
    } catch (err) {
      setBanner({ type: "err", text: toVietnameseError(err.message) });
    }
  }

  useEffect(() => {
    refreshList();
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createStay({ ...form, nights: Number(form.nights) });
      setBanner({ type: "ok", text: `Đã tạo đơn #${data.stay.id}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: toVietnameseError(err.message) });
    }
  }

  async function handleCancel(stayId) {
    try {
      const data = await cancelStay(stayId);
      setBanner({
        type: "ok",
        text: `Đã huỷ đơn #${data.stay.id} (${data.stay.petName})`,
      });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: toVietnameseError(err.message) });
    }
  }

  function openReschedule(stay) {
    setRescheduleTarget(stay);
    setNewDate(stay.checkInDate);
  }

  async function handleRescheduleSubmit(event) {
    event.preventDefault();
    if (!rescheduleTarget) return;
    try {
      const data = await rescheduleStay(rescheduleTarget.id, newDate);
      setBanner({
        type: "ok",
        text: `Đã đổi ngày đơn #${data.stay.id} sang ${data.stay.checkInDate}. Phí đổi lịch: ${data.fee.toLocaleString("vi-VN")} VND`,
      });
      if (historyTarget && historyTarget.id === data.stay.id) {
        setHistoryLogs(data.history || []);
      }
      setRescheduleTarget(null);
      setNewDate("");
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: toVietnameseError(err.message) });
    }
  }

  async function handleViewHistory(stay) {
    try {
      const data = await fetchRescheduleHistory(stay.id);
      setHistoryTarget(stay);
      setHistoryLogs(data.history || []);
    } catch (err) {
      setBanner({ type: "err", text: toVietnameseError(err.message) });
    }
  }

  function openComplete(stay) {
    setCompleteTarget(stay);
    setLoyaltyCode("");
  }

  async function handleCompleteSubmit(event) {
    event.preventDefault();
    if (!completeTarget) return;
    try {
      const data = await completeStay(completeTarget.id, loyaltyCode);
      setBanner({
        type: "ok",
        text: `Đã hoàn tất đơn #${data.stay.id} (${data.stay.petName}). Giảm giá: ${(data.stay.discount || 0).toLocaleString("vi-VN")} VND, Thực thu: ${(data.stay.finalAmount || 0).toLocaleString("vi-VN")} VND`,
      });
      setCompleteTarget(null);
      setLoyaltyCode("");
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: toVietnameseError(err.message) });
    }
  }

  async function handleFetchReport(event) {
    event.preventDefault();
    try {
      const data = await fetchDailyReport(reportDate);
      setReport(data);
    } catch (err) {
      setReport(null);
      setBanner({ type: "err", text: toVietnameseError(err.message) });
    }
  }

  return (
    <div>
      <h1>PawCare - Quản lý lịch lưu trú thú cưng</h1>
      <div className="meta">Ngày hệ thống (TODAY): {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn lưu trú mới</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <input
            placeholder="Tên thú cưng"
            value={form.petName}
            onChange={(e) => setForm({ ...form, petName: e.target.value })}
            required
          />
          <input
            placeholder="Tên chủ nuôi"
            value={form.ownerName}
            onChange={(e) => setForm({ ...form, ownerName: e.target.value })}
            required
          />
          <select
            value={form.kennelType}
            onChange={(e) => setForm({ ...form, kennelType: e.target.value })}
          >
            <option value="SMALL">Chuồng SMALL (200.000/đêm)</option>
            <option value="LARGE">Chuồng LARGE (250.000/đêm)</option>
          </select>
          <input
            type="date"
            value={form.checkInDate}
            onChange={(e) => setForm({ ...form, checkInDate: e.target.value })}
            required
          />
          <input
            type="number"
            min="1"
            max="30"
            value={form.nights}
            onChange={(e) => setForm({ ...form, nights: e.target.value })}
            required
          />
          <button type="submit">Đặt lịch</button>
        </form>
      </div>

      <div className="card">
        <h3>Danh sách đơn lưu trú</h3>
        <div className="filter-row">
          <input
            placeholder="Tìm theo tên thú cưng..."
            value={nameQuery}
            onChange={(e) => setNameQuery(e.target.value)}
          />
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            <option value="BOOKED">BOOKED</option>
            <option value="CANCELLED">CANCELLED</option>
            <option value="COMPLETED">COMPLETED</option>
          </select>
          <button type="button" onClick={() => refreshList(statusFilter, nameQuery)}>
            Lọc
          </button>
        </div>

        <table>
          <thead>
            <tr>
              <th>ID</th>
              <th>Thú cưng</th>
              <th>Chủ nuôi</th>
              <th>Chuồng</th>
              <th>Ngày nhận</th>
              <th>Số đêm</th>
              <th>Tổng tiền</th>
              <th>Phí đổi</th>
              <th>Giảm giá</th>
              <th>Thực thu</th>
              <th>Số lần đổi</th>
              <th>Trạng thái</th>
              <th>Ngày hoàn tất</th>
              <th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {stays.map((stay) => (
              <tr key={stay.id}>
                <td>{stay.id}</td>
                <td>{stay.petName}</td>
                <td>{stay.ownerName}</td>
                <td>{stay.kennelType}</td>
                <td>{stay.checkInDate}</td>
                <td>{stay.nights}</td>
                <td>{stay.totalPrice.toLocaleString("vi-VN")}</td>
                <td>{(stay.totalFee || 0).toLocaleString("vi-VN")}</td>
                <td>{(stay.discount || 0).toLocaleString("vi-VN")}</td>
                <td>{(stay.finalAmount || 0).toLocaleString("vi-VN")}</td>
                <td>{stay.rescheduleCount || 0}</td>
                <td>{stay.status}</td>
                <td>{stay.completedDate || "—"}</td>
                <td>
                  <div className="action-group">
                    {stay.status === "BOOKED" && (
                      <>
                        <button
                          type="button"
                          className="secondary"
                          onClick={() => openReschedule(stay)}
                        >
                          Đổi ngày
                        </button>
                        <button
                          type="button"
                          onClick={() => openComplete(stay)}
                        >
                          Hoàn tất
                        </button>
                        <button
                          type="button"
                          className="secondary"
                          onClick={() => handleCancel(stay.id)}
                        >
                          Huỷ
                        </button>
                      </>
                    )}
                    <button
                      type="button"
                      className="secondary"
                      onClick={() => handleViewHistory(stay)}
                    >
                      Lịch sử
                    </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {rescheduleTarget && (
        <div className="card">
          <h3>
            Đổi ngày nhận chuồng cho đơn #{rescheduleTarget.id} ({rescheduleTarget.petName})
          </h3>
          <form className="filter-row" onSubmit={handleRescheduleSubmit}>
            <input
              type="date"
              value={newDate}
              onChange={(e) => setNewDate(e.target.value)}
              required
            />
            <button type="submit">Xác nhận đổi ngày</button>
            <button
              type="button"
              className="secondary"
              onClick={() => {
                setRescheduleTarget(null);
                setNewDate("");
              }}
            >
              Đóng
            </button>
          </form>
        </div>
      )}

      {historyTarget && (
        <div className="card">
          <div className="card-header">
            <h3>
              Lịch sử đổi lịch đơn #{historyTarget.id} ({historyTarget.petName})
            </h3>
            <button
              type="button"
              className="secondary"
              onClick={() => {
                setHistoryTarget(null);
                setHistoryLogs([]);
              }}
            >
              Đóng
            </button>
          </div>
          {historyLogs.length === 0 ? (
            <p>Chưa có lịch sử đổi lịch được ghi nhận cho đơn này.</p>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Lần</th>
                  <th>Ngày cũ</th>
                  <th>Ngày mới</th>
                  <th>Báo trước (ngày)</th>
                  <th>Phí đổi (VND)</th>
                  <th>Ngày thực hiện</th>
                </tr>
              </thead>
              <tbody>
                {historyLogs.map((log, idx) => (
                  <tr key={log.id}>
                    <td>{idx + 1}</td>
                    <td>{log.oldDate}</td>
                    <td>{log.newDate}</td>
                    <td>{log.daysBefore}</td>
                    <td>{(log.fee || 0).toLocaleString("vi-VN")}</td>
                    <td>{log.createdAt}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}

      {completeTarget && (
        <div className="card">
          <h3>
            Hoàn tất đơn #{completeTarget.id} ({completeTarget.petName})
          </h3>
          <form className="filter-row" onSubmit={handleCompleteSubmit}>
            <input
              placeholder="Mã giảm giá (VD: PAW10, không bắt buộc)"
              value={loyaltyCode}
              onChange={(e) => setLoyaltyCode(e.target.value)}
            />
            <button type="submit">Xác nhận hoàn tất</button>
            <button
              type="button"
              className="secondary"
              onClick={() => {
                setCompleteTarget(null);
                setLoyaltyCode("");
              }}
            >
              Đóng
            </button>
          </form>
        </div>
      )}

      <div className="card">
        <h3>Báo cáo theo ngày</h3>
        <form className="filter-row" onSubmit={handleFetchReport}>
          <input
            type="date"
            value={reportDate}
            onChange={(e) => setReportDate(e.target.value)}
          />
          <button type="submit">Xem báo cáo</button>
        </form>
        {report && (
          <div className="report-grid">
            <div>
              <strong>Công suất SMALL:</strong> {report.smallBooked} / {report.capacityPerType} (Trống: {report.smallAvailable})
            </div>
            <div>
              <strong>Công suất LARGE:</strong> {report.largeBooked} / {report.capacityPerType} (Trống: {report.largeAvailable})
            </div>
            <div>
              <strong>Số đơn COMPLETED:</strong> {report.completedCount}
            </div>
            <div>
              <strong>Tổng tiền gốc:</strong> {(report.totalPrice || 0).toLocaleString("vi-VN")} VND
            </div>
            <div>
              <strong>Tổng phí đổi lịch:</strong> {(report.totalFee || 0).toLocaleString("vi-VN")} VND
            </div>
            <div>
              <strong>Tổng giảm giá:</strong> {(report.totalDiscount || 0).toLocaleString("vi-VN")} VND
            </div>
            <div>
              <strong>Tổng thực thu:</strong> {(report.totalFinalAmount || 0).toLocaleString("vi-VN")} VND
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
