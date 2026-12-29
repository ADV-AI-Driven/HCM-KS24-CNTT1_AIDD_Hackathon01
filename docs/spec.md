# Đặc tả nghiệp vụ — BookNest Library (Đề 04)

## 1. Bối cảnh và quy ước nền

- Hệ thống quản lý phiếu mượn sách nội bộ gồm Backend Spring Boot 3 (MySQL, cổng `8080`) và Frontend React + Vite (cổng `5173`).
- Ngày hiện tại của hệ thống là `TODAY`, đọc từ biến môi trường `BOOKNEST_TODAY` (mặc định `2026-12-22`). Không sửa giá trị này trong `.env`.
- Phiếu mượn có `borrowDate` (với `RESERVED` là ngày hẹn lấy sách) và `dueDate = borrowDate + 14` ngày.
- Trạng thái phiếu: `RESERVED`, `BORROWED`, `RETURNED`, `CANCELLED`.
  - Phiếu đang giữ: `RESERVED` hoặc `BORROWED`. Mỗi thành viên giữ tối đa `3` phiếu.
- Số ngày trễ: `lateDays = max(TODAY - dueDate, 0)`. Trả hoặc gia hạn đúng ngày `dueDate` là trễ `0` ngày.
- **Công thức phạt trễ dùng chung (mục 4.2 và 4.3):**
  - Ngày trễ thứ 1, 2, 3: `1 × dailyFine` mỗi ngày.
  - Từ ngày trễ thứ 4 trở đi: `2 × dailyFine` mỗi ngày.
  - Trần phạt cho **mỗi lần tính** (lúc gia hạn hoặc lúc trả) là `book.price`.
  - Kiểm chứng: `dailyFine = 4000`, trễ `5` ngày → `3 × 4000 + 2 × 8000 = 28000`.
- Tiền là số nguyên VND. Điểm thưởng thành viên là số nguyên `>= 0`.
- Phản hồi lỗi theo dạng `{ "error": "..." }` với mã `400`, `404`, `409`.

## 2. Phạm vi không làm (Out of Scope)

- Không quản lý số bản sách còn trong kho (mỗi đầu sách coi như có nhiều bản).
- Không xây dựng đăng nhập/phân quyền, thanh toán trực tuyến hay gửi thông báo/email.
- Không thêm CRUD sách hoặc thành viên ngoài các API đọc hiện có (`GET /api/books`, `GET /api/members`).
- Không làm chức năng huỷ phiếu (`CANCELLED`), xoá phiếu hoặc xếp hạng thành viên trong báo cáo.
- Không sửa `database/init.sql`, `.env`, `sample-agent.diff` và không cài thêm thư viện ngoài trong `build.gradle` hay `package.json`.

## 3. Chi tiết yêu cầu nghiệp vụ và trường hợp biên

### 3.1. Tìm sách, lọc theo thành viên và nhận sách (Mục 4.1)

#### `GET /api/loans?status=&keyword=&memberId=`
- Kết hợp đồng thời cả 3 bộ lọc `status`, `keyword`, `memberId`; giữ thứ tự sắp xếp tăng dần theo `id`.
- `status`: rỗng/thiếu → không lọc; sai giá trị enum `LoanStatus` → `400`.
- `keyword`: cắt khoảng trắng ở hai đầu (`trim()`), so sánh không phân biệt chữ hoa/chữ thường (`Locale.ROOT`) trên tên sách (`book.title`). Từ khoá chỉ gồm khoảng trắng → coi như không lọc.
- `memberId`: rỗng/thiếu → không lọc; không phải số nguyên dương (`^[1-9]\d{0,17}$`, ví dụ `0`, `-1`, `abc`, `1.5`, có khoảng trắng) → `400`; thành viên không tồn tại → `404`.
- **Trường hợp biên:**
  - `keyword=harry` khớp phiếu `#1` và `#6` (cũng khớp các phiếu có chữ "Harry").
  - `keyword="  Clean Code  "` khớp phiếu `#2` (và các phiếu Clean Code khác).
  - `keyword="   "` trả danh sách như khi không truyền `keyword`.
  - Kết hợp `memberId=1&status=RESERVED&keyword=harry` trả đúng phiếu `#1`.

#### `POST /api/loans/{id}/pickup`
- Chuyển phiếu từ `RESERVED` sang `BORROWED`, giữ nguyên `borrowDate` và `dueDate`.
- Phản hồi `200`: `{ "loan": <Loan> }`.
- Kiểm tra theo thứ tự:
  1. Phiếu không tồn tại → `404`.
  2. Trạng thái khác `RESERVED` (`BORROWED`, `RETURNED`, `CANCELLED`) → `409`.
  3. Ngoài cửa sổ giữ sách 3 ngày (`TODAY < borrowDate` hoặc `TODAY > borrowDate + 2`) → `409`.
- **Trường hợp biên (với `TODAY = 2026-12-22`):**
  - Phiếu `#1` (`borrowDate = 2026-12-22`) → nhận được (`200`).
  - Phiếu `#4` (`borrowDate = 2026-12-20`, ngày giữ cuối `2026-12-22`) → nhận được (`200`).
  - Phiếu `#2` (`borrowDate = 2026-12-24`, chưa tới ngày) → `409`.
  - Phiếu `#3` (`borrowDate = 2026-12-18`, hết hạn `2026-12-20`) → `409`.
  - Phiếu `#5` (`BORROWED`), `#12` (`CANCELLED`), `#13` (`RETURNED`) → `409`.
  - Phiếu `#999` → `404`.

#### Giao diện (React)
- Thêm ô chọn thành viên (`<select>`) kết hợp với ô trạng thái và ô tìm tên sách.
- Thêm nút **Nhận sách** cho các phiếu `RESERVED` (để thao tác kiểm thử được cả ca hợp lệ lẫn ca chưa tới ngày / hết hạn giữ và thấy lỗi từ server).

### 3.2. Gia hạn phiếu mượn có phạt trễ và lưu lịch sử (Mục 4.2)

#### Bảng MySQL mới: `renewal_logs`
Tạo tự động bởi JPA Entity `RenewalLog` (Hibernate `ddl-auto=update`):

| Cột | Kiểu | Ràng buộc | Ý nghĩa |
|---|---|---|---|
| `id` | `BIGINT` | PK, AUTO_INCREMENT | Mã dòng lịch sử |
| `loan_id` | `BIGINT` | NOT NULL | Khóa phiếu mượn (`loans.id`) |
| `old_due_date` | `DATE` | NOT NULL | Hạn trả trước khi gia hạn |
| `new_due_date` | `DATE` | NOT NULL | Hạn trả sau khi gia hạn |
| `extra_days` | `INT` | NOT NULL | Số ngày gia hạn thêm (1–7) |
| `fine` | `INT` | NOT NULL | Phạt trễ của riêng lần gia hạn này (VND) |
| `created_at` | `DATE` | NOT NULL | Ngày thực hiện (`TODAY`) |

#### `GET /api/loans/{id}`
- Phản hồi `200`: `{ "loan": <Loan>, "history": [<RenewalLog>, ...] }` (sắp xếp `history` tăng dần theo `id`).
- Phiếu không tồn tại → `404`.

#### `POST /api/loans/{id}/renew`
- Body JSON: `{ "extraDays": <số nguyên 1..7> }`.
- Kiểm tra theo thứ tự:
  1. Body thiếu, sai JSON, thiếu `extraDays`, `extraDays` không phải số nguyên JSON thực sự (`2.5`, `3.0`, `"3"`, `"abc"`, `true`, `null`, tràn số `int`), hoặc `< 1` / `> 7` → `400`.
  2. Phiếu không tồn tại → `404`.
  3. Trạng thái khác `BORROWED` (`RESERVED`, `RETURNED`, `CANCELLED`) → `409`.
  4. `overdueDays = max(TODAY - oldDueDate, 0) > 5` (tức từ 6 ngày trở lên) → `409`.
  5. `loan.renewalCount >= 2` (từ lần gia hạn thứ 3) → `409`.
  6. Tổng `renewedDays` của mọi phiếu `BORROWED` thuộc thành viên đó + `extraDays` `> 10` → `409`. (Phiếu `RETURNED`, `CANCELLED` không tính; đúng bằng `10` vẫn được phép.)
- Xử lý trong `@Transactional`:
  - Lưu `oldDueDate = loan.getDueDate()` **trước khi** cập nhật.
  - `fine = calculateLateFine(book.dailyFine, book.price, overdueDays)` (0 nếu `overdueDays == 0`).
  - `baseDate = overdueDays > 0 ? TODAY : oldDueDate`.
  - `newDueDate = baseDate.plusDays(extraDays)`.
  - Cập nhật `loan`: `dueDate = newDueDate`, `renewalCount += 1`, `renewedDays += extraDays`, `renewalFine += fine`.
  - Ghi bản ghi `RenewalLog` với `oldDueDate` (giá trị cũ), `newDueDate`, `extraDays`, `fine`, `createdAt = TODAY`.
- Phản hồi `200`: `{ "loan": <Loan>, "fine": <int>, "history": [<RenewalLog>, ...] }`.
- **Trường hợp biên (với `TODAY = 2026-12-22`):**
  - Phiếu `#5` (hạn `2026-12-24`, chưa quá hạn), `extraDays = 3` → hạn mới `2026-12-27`, `fine = 0`.
  - Phiếu `#6` (hạn `2026-12-19`, quá hạn 3 ngày, `dailyFine = 5000`), `extraDays = 7` → hạn mới `2026-12-29`, `fine = 15000`.
  - Phiếu quá hạn 4–5 ngày (ví dụ hạn `2026-12-17` hoặc `2026-12-18`): vẫn gia hạn được, tính phạt ngày 1–3 mức 1x, ngày 4–5 mức 2x, trần giá sách.
  - Phiếu `#7` (hạn `2026-12-15`, quá hạn 7 ngày > 5) → `409`.
  - Phiếu `#9` (`renewalCount = 2`, lần 3) → `409`.
  - Thành viên 3 có `#9` (`BORROWED`, `renewedDays = 7`) và `#10` (`BORROWED`, `renewedDays = 0`): `#10` thêm `3` ngày → `7 + 3 = 10` (`200`); thêm `4` ngày → `11 > 10` (`409`).
  - Lần gia hạn thứ 2 trên cùng một phiếu khi tổng `<= 10` và chưa quá hạn > 5 ngày → vẫn thành công (`200`).

#### Giao diện (React)
- Có nút **Gia hạn** trên dòng phiếu `BORROWED` (cho nhập số ngày `extraDays` từ 1–7, có thể gửi để thấy cả lỗi biên nếu người dùng nhập sai).
- Có nút **Lịch sử** trên từng phiếu mở khu vực hiển thị lịch sử gia hạn đọc từ `GET /api/loans/{id}` (dữ liệu từ MySQL, không mất khi tải lại trang).

### 3.3. Trả sách, điểm thưởng và báo cáo theo thành viên (Mục 4.3)

#### `POST /api/loans/{id}/return`
- Body JSON (không bắt buộc): `{ "condition": "GOOD" | "MINOR_DAMAGE" }`.
  - Thiếu body, `{}` hoặc `condition` là `null` → mặc định `"GOOD"`.
  - `condition` có giá trị khác `"GOOD"` và `"MINOR_DAMAGE"` (kể cả chuỗi rỗng, chữ thường, số, boolean) → `400`.
- Kiểm tra theo thứ tự:
  1. `condition` không hợp lệ → `400`.
  2. Phiếu không tồn tại → `404`.
  3. Trạng thái khác `BORROWED` → `409`.
- Tính toán:
  - `lateDays = max(TODAY - loan.dueDate, 0)`.
  - `lateFine = calculateLateFine(book.dailyFine, book.price, lateDays)`.
  - Nếu `condition == "GOOD"`:
    - `damageFee = 0`.
    - Điểm thưởng mục tiêu: `lateDays == 0` → `+10`; `1 <= lateDays <= 3` → `0`; `lateDays >= 4` → `-10`.
  - Nếu `condition == "MINOR_DAMAGE"`: áp dụng quy tắc tự quyết tại mục 3.4 bên dưới.
  - Cập nhật điểm thành viên không âm: `newPoints = Math.max(oldPoints + delta, 0)`, `pointsChange = newPoints - oldPoints`.
- Lưu trong `@Transactional`: `lateFine`, `damageFee`, `pointsChange`, `returnCondition`, `status = RETURNED`, `returnedDate = TODAY`, và cập nhật `member.points = newPoints`.
- Phản hồi `200`: `{ "loan": <Loan> }`.
- Sau khi `RETURNED`, gọi `/pickup`, `/renew` hoặc `/return` lại trên phiếu đó đều trả `409`.
- **Trường hợp biên (với `TODAY = 2026-12-22`):**
  - Phiếu `#8` (hạn `2026-11-30`, trễ 22 ngày, sách `#1` giá `79000`, `dailyFine = 3000`): tính `3 × 3000 + 19 × 6000 = 123000` → chạm trần giá sách `79000`.
  - Phiếu `#7` (thành viên 5 có `8` điểm, hạn `2026-12-15`, trễ 7 ngày): điểm về `0`, `pointsChange = -8`.
  - Phiếu `#20` (hạn `2026-12-22`, trễ 0 ngày), `GOOD` → `+10` điểm, `lateFine = 0`.
  - Phiếu `#6` (hạn `2026-12-19`, trễ 3 ngày), `GOOD` → `0` điểm, `lateFine = 15000`.

### 3.4. Quy tắc tự quyết: Xử lý trả sách bị hỏng nhẹ (`MINOR_DAMAGE`)

- **Câu hỏi chưa được đề quy định:** Khi thành viên trả sách có tình trạng `MINOR_DAMAGE` (hỏng nhẹ), hệ thống có thu phí hư hại không, thu bao nhiêu, và có cộng/trừ điểm thưởng khác với sách `GOOD` hay không?
- **Quyết định:**
  1. **Phí hư hại (`damageFee`):** Có thu phí bằng **20% giá sách**, tính bằng công thức số nguyên `book.price * 20 / 100` (làm tròn xuống VND). Phí này lưu riêng ở cột `loans.damage_fee`, **không cộng** vào `lateFine` và **không cộng** vào tổng phạt của báo cáo thành viên.
  2. **Ảnh hưởng điểm thưởng:**
     - **Không cộng điểm thưởng** dù trả đúng hạn hay trễ 1–3 ngày (`lateDays <= 3` → `delta = 0`).
     - **Vẫn trừ 10 điểm** nếu trả trễ từ 4 ngày trở lên (`lateDays >= 4` → `delta = -10`, sàn điểm `0`).
- **Lý do:** Mức 20% giá sách đủ bù chi phí sửa chữa/đóng gáy nhẹ nhưng không nặng như đền 100% khi làm mất hoặc hỏng nặng. Việc không cộng `+10` điểm đảm bảo công bằng với thành viên giữ sách nguyên vẹn, đồng thời không trừ điểm kép khi trả đúng hạn vì người mượn đã chịu phí hư hại; chỉ trừ điểm khi vừa làm hỏng sách vừa trễ hạn nặng (`>= 4` ngày).
- **Ca kiểm cụ thể (trên `init.sql`, `TODAY = 2026-12-22`):**
  - Phiếu `#20` (thành viên 5 — Vo Thanh Tam có `8` điểm, sách `#7` *Harry Potter and the Prisoner of Azkaban* giá `160.000` VND, hạn `2026-12-22` → trễ `0` ngày), gọi `POST /api/loans/20/return` với `{ "condition": "MINOR_DAMAGE" }`:
    - `status = "RETURNED"`, `returnCondition = "MINOR_DAMAGE"`, `returnedDate = "2026-12-22"`.
    - `lateFine = 0`.
    - `damageFee = 160000 * 20 / 100 = 32000`.
    - `pointsChange = 0` (không được `+10`).
    - Điểm thành viên 5 sau trả vẫn là `8`.
    - Trên báo cáo thành viên có chứa ngày `2026-12-22`, khoản `damageFee = 32000` không được cộng vào `totalFine`.

### 3.5. Báo cáo theo thành viên (`GET /api/reports/members?from=YYYY-MM-DD&to=YYYY-MM-DD`)

- Tham số `from` và `to` bắt buộc, định dạng `YYYY-MM-DD` hợp lệ trên lịch.
- Trả `400` khi: thiếu `from` hoặc `to`, sai định dạng, ngày không tồn tại (ví dụ `2026-02-30`), hoặc `from > to`.
- Lấy các phiếu có `status == RETURNED` và `from <= returnedDate <= to` (tính cả 2 đầu mút).
- Gom nhóm theo thành viên (chỉ hiển thị thành viên có ít nhất 1 phiếu trả trong khoảng):
  - `memberId`, `memberName`
  - `returnedCount`: số phiếu đã trả
  - `lateCount`: số phiếu trả trễ (`returnedDate > dueDate`)
  - `totalFine`: tổng `renewalFine + lateFine` (không cộng `damageFee`).
- Sắp xếp tăng dần theo `memberId`, không xếp hạng.
- Phản hồi `200`: `{ "from": "...", "to": "...", "rows": [...] }`.
- **Kiểm chứng trên `init.sql` (`from=2026-12-01&to=2026-12-21`):**
  - TV 1: `returnedCount = 1`, `lateCount = 0`, `totalFine = 0` (phiếu `#16`).
  - TV 2: `returnedCount = 1`, `lateCount = 1`, `totalFine = 70000` (phiếu `#15`).
  - TV 3: `returnedCount = 1`, `lateCount = 1`, `totalFine = 56000` (phiếu `#17`: `16000 + 40000`).
  - TV 4: `returnedCount = 1`, `lateCount = 1`, `totalFine = 10000` (phiếu `#14`).
  - (Phiếu `#13` trả ngày `2026-11-30` nằm ngoài khoảng nên không tính.)

#### Giao diện (React)
- Có nút **Trả sách** trên dòng phiếu `BORROWED` với lựa chọn tình trạng (`GOOD` / `MINOR_DAMAGE`).
- Có khu vực **Báo cáo theo thành viên** với ô chọn `from`, `to`, nút **Xem báo cáo** và bảng kết quả.
