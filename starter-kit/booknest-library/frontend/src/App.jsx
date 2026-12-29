import { useEffect, useState } from "react";
import {
  createLoan,
  fetchBooks,
  fetchHealth,
  fetchLoanDetail,
  fetchLoans,
  fetchMemberReport,
  fetchMembers,
  pickUpLoan,
  renewLoan,
  returnLoan,
} from "./api/loansApi";

const INITIAL_FORM = {
  memberId: "",
  bookId: "",
  borrowDate: "",
};

const STATUS_LABELS = {
  RESERVED: "Đã đặt",
  BORROWED: "Đang mượn",
  RETURNED: "Đã trả",
  CANCELLED: "Đã huỷ",
};

const CONDITION_LABELS = {
  GOOD: "Bình thường (GOOD)",
  MINOR_DAMAGE: "Hỏng nhẹ (MINOR_DAMAGE - phí 20% giá sách)",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

export default function App() {
  const [today, setToday] = useState("...");
  const [books, setBooks] = useState([]);
  const [members, setMembers] = useState([]);
  const [loans, setLoans] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", keyword: "", memberId: "" });
  const [banner, setBanner] = useState(null);

  const [renewTarget, setRenewTarget] = useState(null);
  const [extraDaysInput, setExtraDaysInput] = useState("3");

  const [returnTarget, setReturnTarget] = useState(null);
  const [returnCondition, setReturnCondition] = useState("GOOD");

  const [historyDetail, setHistoryDetail] = useState(null);

  const [reportRange, setReportRange] = useState({ from: "", to: "" });
  const [reportData, setReportData] = useState(null);

  async function refreshList(nextFilters = filters) {
    try {
      const [healthData, loansData, membersData] = await Promise.all([
        fetchHealth(),
        fetchLoans(nextFilters),
        fetchMembers(),
      ]);
      setToday(healthData.today);
      setLoans(loansData.loans);
      setMembers(membersData.members);
      setForm((prev) => ({
        memberId: prev.memberId || (membersData.members[0] ? String(membersData.members[0].id) : ""),
        bookId: prev.bookId,
        borrowDate: prev.borrowDate || healthData.today,
      }));
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
    fetchBooks()
      .then((data) => {
        setBooks(data.books);
        setForm((prev) => ({
          ...prev,
          bookId: prev.bookId || (data.books[0] ? String(data.books[0].id) : ""),
        }));
      })
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createLoan({
        memberId: Number(form.memberId),
        bookId: Number(form.bookId),
        borrowDate: form.borrowDate,
      });
      setBanner({ type: "ok", text: `Đã tạo phiếu mượn #${data.loan.id}, hạn trả ${data.loan.dueDate}` });
      setForm((prev) => ({ ...prev, borrowDate: today }));
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    setFilters(next);
    refreshList(next);
  }

  async function handlePickUp(loan) {
    try {
      const data = await pickUpLoan(loan.id);
      setBanner({
        type: "ok",
        text: `Đã nhận sách phiếu #${data.loan.id} (trạng thái ${data.loan.status}, hạn trả ${data.loan.dueDate})`,
      });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openRenewPanel(loan) {
    setReturnTarget(null);
    setRenewTarget(loan);
    setExtraDaysInput("3");
  }

  async function handleRenewSubmit(event) {
    event.preventDefault();
    if (!renewTarget) return;
    const raw = extraDaysInput.trim();
    const parsedExtraDays = raw !== "" && !Number.isNaN(Number(raw)) ? Number(raw) : raw;
    try {
      const data = await renewLoan(renewTarget.id, parsedExtraDays);
      setBanner({
        type: "ok",
        text: `Đã gia hạn phiếu #${data.loan.id} tới ${data.loan.dueDate}, phạt lần này ${money(data.fine)}`,
      });
      setHistoryDetail({ loan: data.loan, history: data.history });
      setRenewTarget(null);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openReturnPanel(loan) {
    setRenewTarget(null);
    setReturnTarget(loan);
    setReturnCondition("GOOD");
  }

  async function handleReturnSubmit(event) {
    event.preventDefault();
    if (!returnTarget) return;
    try {
      const data = await returnLoan(returnTarget.id, returnCondition);
      const loan = data.loan;
      setBanner({
        type: "ok",
        text: `Đã trả phiếu #${loan.id} (${loan.returnCondition}): phạt trễ ${money(loan.lateFine)}, phí hỏng ${money(loan.damageFee)}, điểm thay đổi ${loan.pointsChange >= 0 ? `+${loan.pointsChange}` : loan.pointsChange}`,
      });
      setReturnTarget(null);
      if (historyDetail?.loan?.id === loan.id) {
        const detail = await fetchLoanDetail(loan.id);
        setHistoryDetail(detail);
      }
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleShowHistory(loanId) {
    try {
      const detail = await fetchLoanDetail(loanId);
      setHistoryDetail(detail);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleLoadReport(event) {
    event.preventDefault();
    try {
      const data = await fetchMemberReport(reportRange);
      setReportData(data);
      setBanner({ type: "ok", text: `Đã tải báo cáo từ ${data.from} đến ${data.to} (${data.rows.length} thành viên)` });
    } catch (err) {
      setReportData(null);
      setBanner({ type: "err", text: err.message });
    }
  }

  return (
    <div>
      <h1>BookNest</h1>
      <div className="meta">Quản lý mượn sách thư viện · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo phiếu mượn (đặt giữ sách)</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.memberId} onChange={(e) => setForm({ ...form, memberId: e.target.value })}>
            {members.map((member) => (
              <option key={member.id} value={member.id}>
                {member.fullName} ({member.points} điểm)
              </option>
            ))}
          </select>
          <select value={form.bookId} onChange={(e) => setForm({ ...form, bookId: e.target.value })}>
            {books.map((book) => (
              <option key={book.id} value={book.id}>
                {book.title}
              </option>
            ))}
          </select>
          <label>
            Ngày hẹn lấy{" "}
            <input
              type="date"
              value={form.borrowDate}
              onChange={(e) => setForm({ ...form, borrowDate: e.target.value })}
            />
          </label>
          <button type="submit">Tạo phiếu</button>
        </form>
      </div>

      {renewTarget && (
        <div className="card">
          <div className="panel-header">
            <h3>Gia hạn phiếu #{renewTarget.id} — {renewTarget.book?.title}</h3>
            <button type="button" className="secondary small" onClick={() => setRenewTarget(null)}>Đóng</button>
          </div>
          <div className="sub-note">
            Thành viên: {renewTarget.member?.fullName} · Hạn hiện tại: {renewTarget.dueDate} · Đã gia hạn: {renewTarget.renewalCount}/2 ({renewTarget.renewedDays} ngày)
          </div>
          <form className="inline-form" onSubmit={handleRenewSubmit}>
            <label>
              Số ngày thêm (1–7){" "}
              <input
                type="number"
                step="any"
                value={extraDaysInput}
                onChange={(e) => setExtraDaysInput(e.target.value)}
              />
            </label>
            <button type="submit">Xác nhận gia hạn</button>
          </form>
        </div>
      )}

      {returnTarget && (
        <div className="card">
          <div className="panel-header">
            <h3>Trả sách phiếu #{returnTarget.id} — {returnTarget.book?.title}</h3>
            <button type="button" className="secondary small" onClick={() => setReturnTarget(null)}>Đóng</button>
          </div>
          <div className="sub-note">
            Thành viên: {returnTarget.member?.fullName} ({returnTarget.member?.points} điểm) · Hạn trả: {returnTarget.dueDate}
          </div>
          <form className="inline-form" onSubmit={handleReturnSubmit}>
            <label>
              Tình trạng sách{" "}
              <select value={returnCondition} onChange={(e) => setReturnCondition(e.target.value)}>
                {Object.entries(CONDITION_LABELS).map(([value, label]) => (
                  <option key={value} value={value}>{label}</option>
                ))}
              </select>
            </label>
            <button type="submit">Xác nhận trả</button>
          </form>
        </div>
      )}

      <div className="card">
        <div className="filter-row">
          <select value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <select value={filters.memberId} onChange={(e) => changeFilter("memberId", e.target.value)}>
            <option value="">Tất cả thành viên</option>
            {members.map((member) => (
              <option key={member.id} value={member.id}>
                #{member.id} {member.fullName} ({member.points} điểm)
              </option>
            ))}
          </select>
          <input
            placeholder="Tìm theo tên sách"
            value={filters.keyword}
            onChange={(e) => changeFilter("keyword", e.target.value)}
          />
        </div>
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>ID</th>
                <th>Sách</th>
                <th>Thành viên</th>
                <th>Ngày mượn</th>
                <th>Hạn trả</th>
                <th>Gia hạn</th>
                <th>Phạt</th>
                <th>Trạng thái</th>
                <th>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {loans.map((loan) => (
                <tr key={loan.id}>
                  <td>{loan.id}</td>
                  <td>{loan.book?.title}</td>
                  <td>{loan.member?.fullName}</td>
                  <td>{loan.borrowDate}</td>
                  <td>{loan.dueDate}</td>
                  <td>{loan.renewalCount}/2 ({loan.renewedDays} ngày)</td>
                  <td>
                    {money(loan.renewalFine + loan.lateFine)}
                    {loan.damageFee > 0 && <div className="sub-note">Phí hỏng: {money(loan.damageFee)}</div>}
                  </td>
                  <td>
                    {STATUS_LABELS[loan.status] || loan.status}
                    {loan.status === "RETURNED" && (
                      <div className="sub-note">
                        {loan.returnedDate} · {loan.returnCondition} · Điểm {loan.pointsChange >= 0 ? `+${loan.pointsChange}` : loan.pointsChange}
                      </div>
                    )}
                  </td>
                  <td>
                    <div className="actions">
                      {loan.status === "RESERVED" && (
                        <button type="button" className="small" onClick={() => handlePickUp(loan)}>
                          Nhận sách
                        </button>
                      )}
                      {loan.status === "BORROWED" && (
                        <>
                          <button type="button" className="small" onClick={() => openRenewPanel(loan)}>
                            Gia hạn
                          </button>
                          <button type="button" className="small" onClick={() => openReturnPanel(loan)}>
                            Trả sách
                          </button>
                        </>
                      )}
                      <button type="button" className="secondary small" onClick={() => handleShowHistory(loan.id)}>
                        Lịch sử
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
              {loans.length === 0 && (
                <tr>
                  <td colSpan={9}>Không có phiếu mượn phù hợp.</td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {historyDetail && (
        <div className="card">
          <div className="panel-header">
            <h3>Lịch sử gia hạn — Phiếu #{historyDetail.loan?.id} ({historyDetail.loan?.book?.title})</h3>
            <button type="button" className="secondary small" onClick={() => setHistoryDetail(null)}>Đóng</button>
          </div>
          {historyDetail.history.length === 0 ? (
            <div className="sub-note">Phiếu này chưa có lịch sử gia hạn.</div>
          ) : (
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>ID</th>
                    <th>Hạn cũ</th>
                    <th>Hạn mới</th>
                    <th>Số ngày thêm</th>
                    <th>Phạt</th>
                    <th>Ngày thực hiện</th>
                  </tr>
                </thead>
                <tbody>
                  {historyDetail.history.map((item) => (
                    <tr key={item.id}>
                      <td>{item.id}</td>
                      <td>{item.oldDueDate}</td>
                      <td>{item.newDueDate}</td>
                      <td>{item.extraDays}</td>
                      <td>{money(item.fine)}</td>
                      <td>{item.createdAt}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      <div className="card">
        <h3>Báo cáo theo thành viên</h3>
        <form className="inline-form" onSubmit={handleLoadReport}>
          <label>
            Từ ngày{" "}
            <input
              type="date"
              value={reportRange.from}
              onChange={(e) => setReportRange({ ...reportRange, from: e.target.value })}
            />
          </label>
          <label>
            Đến ngày{" "}
            <input
              type="date"
              value={reportRange.to}
              onChange={(e) => setReportRange({ ...reportRange, to: e.target.value })}
            />
          </label>
          <button type="submit">Xem báo cáo</button>
        </form>
        {reportData && (
          <div className="table-wrap report-table">
            <table>
              <thead>
                <tr>
                  <th>Mã TV</th>
                  <th>Thành viên</th>
                  <th>Số phiếu đã trả</th>
                  <th>Số phiếu trả trễ</th>
                  <th>Tổng phạt (không gồm phí hỏng)</th>
                </tr>
              </thead>
              <tbody>
                {reportData.rows.length === 0 ? (
                  <tr>
                    <td colSpan={5}>Không có phiếu trả trong khoảng {reportData.from} – {reportData.to}.</td>
                  </tr>
                ) : (
                  reportData.rows.map((row) => (
                    <tr key={row.memberId}>
                      <td>{row.memberId}</td>
                      <td>{row.memberName}</td>
                      <td>{row.returnedCount}</td>
                      <td>{row.lateCount}</td>
                      <td>{money(row.totalFine)}</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}
