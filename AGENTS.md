# AGENTS.md — Quy ước dự án BookNest Library

Tài liệu này quy định các nguyên tắc làm việc bắt buộc khi chỉnh sửa kho mã `booknest-library`.

## 1. Cấu trúc thư mục

- `starter-kit/booknest-library/backend/` — Spring Boot 3 (Java 17), Gradle Wrapper (`gradlew.bat` / `gradlew`), cổng `8080`.
- `starter-kit/booknest-library/frontend/` — React 18 + Vite 5, cổng `5173`, proxy `/api` về `http://localhost:8080`.
- `starter-kit/booknest-library/database/init.sql` — Script tạo lại CSDL `booknest_db` và nạp dữ liệu mẫu.
- `starter-kit/sample-agent.diff` — Tệp phục vụ phản biện mục 4.4.
- `starter-kit/submission.md` — Phiếu nộp bài và bằng chứng chạy thật.
- `docs/spec.md` — Đặc tả nghiệp vụ, trường hợp biên, phạm vi không làm và quy tắc tự quyết.
- `docs/plan.md` — Kế hoạch triển khai theo từng bước và cách kiểm chứng.

## 2. Tệp cấm sửa và cấm commit

- **Không đọc/sửa/commit** `starter-kit/booknest-library/.env` (chứa mật khẩu MySQL cá nhân).
- **Không sửa** `starter-kit/booknest-library/database/init.sql` (giảng viên nạp lại bằng tệp gốc khi chấm).
- **Không sửa** `starter-kit/sample-agent.diff`.
- **Không commit** `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`, `*.log`.

## 3. Quy ước kỹ thuật Backend (Java 17 / Spring Boot 3 / MySQL)

- Đặt tên tệp, lớp, biến, hàm, bảng, cột mới hoàn toàn bằng tiếng Anh có nghĩa (camelCase cho Java, snake_case cho bảng/cột SQL).
- **Không viết cứng** `id`, ngày hiện tại, giá sách hay điểm thưởng của dữ liệu mẫu trong logic nghiệp vụ. Luôn đọc ngày hệ thống qua `LoanService.getToday()` (lấy từ `booknest.today` / `BOOKNEST_TODAY`).
- Tiền là số nguyên VND (`int`), điểm thưởng là số nguyên không âm (`>= 0`).
- Công thức phạt trễ dùng chung qua một hàm duy nhất `LoanService.calculateLateFine(int dailyFine, int bookPrice, long lateDays)`:
  - Ngày trễ 1–3: `1 * dailyFine`/ngày.
  - Từ ngày trễ thứ 4: `2 * dailyFine`/ngày.
  - Trần phạt cho mỗi lần tính là `bookPrice`.
- Chuẩn hoá so sánh chuỗi tìm kiếm bằng `.trim().toLowerCase(Locale.ROOT)`.
- Kiểm tra đầu vào chặt chẽ:
  - Ngày `YYYY-MM-DD` dùng `LoanService.parseStrictDate(...)`.
  - Số nguyên JSON (ví dụ `extraDays`) đọc qua Jackson `JsonNode` và kiểm tra `isIntegralNumber() && canConvertToInt()` (chặn `2.5`, `3.0`, `"3"`, `true`, `null`).
  - `memberId` ở query param chỉ chấp nhận số nguyên dương khớp `^[1-9]\d{0,17}$` (nếu có truyền).
- Định dạng lỗi thống nhất `{ "error": "..." }` qua `ApiException` và `GlobalExceptionHandler`:
  - `400 Bad Request`: dữ liệu đầu vào sai định dạng, thiếu, ngoài miền giá trị.
  - `404 Not Found`: không tìm thấy phiếu mượn hoặc thành viên.
  - `409 Conflict`: vi phạm trạng thái hoặc quy tắc nghiệp vụ.
- Các thao tác ghi nhiều bản ghi (gia hạn kèm ghi lịch sử, trả sách kèm cập nhật điểm) phải bọc `@Transactional`.
- Bảng mới (`renewal_logs`) ánh xạ qua JPA `@Entity`; `spring.jpa.hibernate.ddl-auto=update` tự tạo bảng khi chạy trên `init.sql` gốc.

## 4. Quy ước kỹ thuật Frontend (React + Vite)

- Mọi lời gọi HTTP đặt trong `starter-kit/booknest-library/frontend/src/api/loansApi.js`, tái sử dụng `parseResponse`.
- Không tự đoán hoặc hardcode dữ liệu mẫu; luôn đồng bộ lại danh sách phiếu và điểm thành viên từ API sau mỗi thao tác ghi.
- Hiển thị rõ thông báo thành công/lỗi từ phản hồi server (`.banner.ok` / `.banner.err`), không để lỗi đỏ trên Console.
- Giữ giao diện đơn giản, kế thừa CSS hiện có trong `src/styles.css`, không cài thêm thư viện ngoài.

## 5. Lệnh kiểm chứng tiêu chuẩn (Windows PowerShell)

```powershell
# Kiểm tra & biên dịch Backend (trong starter-kit/booknest-library/backend)
.\gradlew.bat test
.\gradlew.bat bootRun

# Nạp lại dữ liệu mẫu (dừng Backend trước, chạy trong starter-kit/booknest-library)
Get-Content database/init.sql | mysql -u root -p

# Build Frontend (trong starter-kit/booknest-library/frontend)
npm run build

# Kiểm tra Git trước khi commit (ở thư mục gốc repo)
git status
git diff --stat
```

## 6. Nguyên tắc thay đổi và Git

- Giữ nguyên chữ ký và hành vi của các API có sẵn (`/api/health`, `/api/books`, `/api/members`, `GET /api/loans`, `POST /api/loans`).
- Mỗi bước trong `docs/plan.md` có kiểm chứng thực tế trước khi chuyển sang bước tiếp theo hoặc commit.
- Không báo hoàn thành nếu chưa chạy lệnh kiểm tra tương ứng (`gradlew test`/`bootRun`, gọi API thật, `npm run build`).
