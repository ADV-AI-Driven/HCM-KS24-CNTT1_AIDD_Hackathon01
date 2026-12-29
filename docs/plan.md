# Kế hoạch triển khai — BookNest Library (Đề 04)

Mỗi bước bám đúng phạm vi tối thiểu, có lệnh kiểm chứng rõ ràng và tương ứng một mốc commit sạch.

## Bước 1 — Chuẩn bị tài liệu & quy ước (Commit 2)
- **Tệp tạo:** `AGENTS.md`, `docs/spec.md`, `docs/plan.md`.
- **Nội dung:** Quy ước dự án, đặc tả API, trường hợp biên, phạm vi không làm, quy tắc tự quyết `MINOR_DAMAGE`, kế hoạch triển khai.
- **Cách kiểm:** Rà soát chéo đủ các mục 4.1–4.5 của đề, kiểm tra `git status` chỉ có 3 tệp tài liệu mới và không đụng `starter-kit/`.

## Bước 2 — Backend mục 4.1 và 4.2 (Commit 3)
- **Tệp tạo:**
  - `starter-kit/booknest-library/backend/src/main/java/com/booknest/model/RenewalLog.java`
  - `starter-kit/booknest-library/backend/src/main/java/com/booknest/repository/RenewalLogRepository.java`
  - `starter-kit/booknest-library/backend/src/test/java/com/booknest/service/LoanServiceTest.java` (unit test dùng JUnit 5 + Mockito theo mô hình AAA, có thể chạy không phụ thuộc MySQL).
- **Tệp sửa:**
  - `starter-kit/booknest-library/backend/src/main/java/com/booknest/repository/LoanRepository.java` (thêm `findByMemberIdAndStatus`)
  - `starter-kit/booknest-library/backend/src/main/java/com/booknest/service/LoanService.java` (hàm `calculateLateFine`, sửa `listLoans` thêm trim/lowercase + lọc `memberId`, thêm `getLoanDetail`, `pickUpLoan`, `renewLoan` có `@Transactional`)
  - `starter-kit/booknest-library/backend/src/main/java/com/booknest/controller/LoanController.java` (thêm query param `memberId`, `GET /api/loans/{id}`, `POST /api/loans/{id}/pickup`, `POST /api/loans/{id}/renew` kiểm số nguyên chặt qua `JsonNode`)
- **Cách kiểm:**
  1. Chạy `.\gradlew.bat test` trong `backend/` đảm bảo unit test các ca biên 4.1 & 4.2 pass (không phân biệt hoa/thường, trim, whitespace, `memberId` sai/404, pickup trong/ngoài 3 ngày giữ, gia hạn chưa quá hạn / quá hạn 1–3 ngày / 4–5 ngày / >5 ngày, lần 2 / lần 3, hạn mức 10 ngày loại phiếu RETURNED, `oldDueDate` đúng trong `RenewalLog`, `extraDays` sai).
  2. Chạy Backend với MySQL thật (`init.sql` gốc) và gọi thử `curl.exe` cho các API 4.1 & 4.2.

## Bước 3 — Backend mục 4.3 (Commit 4)
- **Tệp tạo:**
  - `starter-kit/booknest-library/backend/src/main/java/com/booknest/dto/MemberReportRow.java`
  - `starter-kit/booknest-library/backend/src/main/java/com/booknest/controller/ReportController.java`
- **Tệp sửa:**
  - `starter-kit/booknest-library/backend/src/main/java/com/booknest/service/LoanService.java` (thêm `returnLoan` có quy tắc `MINOR_DAMAGE` và `@Transactional`, thêm `getMemberReport`)
  - `starter-kit/booknest-library/backend/src/main/java/com/booknest/controller/LoanController.java` (thêm `POST /api/loans/{id}/return` kiểm `condition` chặt qua `JsonNode`)
  - `starter-kit/booknest-library/backend/src/test/java/com/booknest/service/LoanServiceTest.java` (bổ sung unit test cho `returnLoan` và `getMemberReport`)
- **Cách kiểm:**
  1. Chạy `.\gradlew.bat test` (bao phủ trả đúng hạn +10, trễ 1–3 ngày, trễ >= 4 ngày, trần giá sách, điểm sàn 0, `MINOR_DAMAGE` theo quy tắc tự quyết, `condition` sai, sai trạng thái, báo cáo `from`/`to` hợp lệ & sai tham số, không cộng `damageFee`).
  2. Chạy Backend với MySQL thật và gọi thử `curl.exe` (bao gồm kiểm chứng `#7`, `#8`, `#20`, báo cáo `2026-12-01` đến `2026-12-21`, rồi chặn gia hạn/nhận sách sau khi `RETURNED`).

## Bước 4 — Frontend React mục 4.1–4.3 (Commit 5)
- **Tệp sửa:**
  - `starter-kit/booknest-library/frontend/src/api/loansApi.js` (thêm `memberId` cho `fetchLoans`, thêm `fetchLoanDetail`, `pickUpLoan`, `renewLoan`, `returnLoan`, `fetchMemberReport`)
  - `starter-kit/booknest-library/frontend/src/App.jsx` (ô lọc thành viên, nút Nhận sách, thao tác Gia hạn + ô nhập `extraDays`, khu vực Lịch sử gia hạn, thao tác Trả sách + chọn tình trạng `GOOD`/`MINOR_DAMAGE`, khu vực Báo cáo theo khoảng ngày)
  - `starter-kit/booknest-library/frontend/src/styles.css` (bổ sung style tối thiểu cho cột thao tác, panel lịch sử/báo cáo)
- **Cách kiểm:**
  1. Chạy `npm run build` trong `starter-kit/booknest-library/frontend/` không lỗi.
  2. Chạy thử Backend + Frontend và xác nhận luồng thao tác 4.1–4.3, tải lại trang dữ liệu vẫn còn (lịch sử gia hạn từ MySQL), chức năng cũ vẫn hoạt động bình thường.

## Bước 5 — Phản biện, bằng chứng chạy thật và bàn giao (Commit 6)
- **Tệp sửa:** `starter-kit/submission.md`.
- **Nội dung:**
  - Ghi đường dẫn `AGENTS.md`, `docs/spec.md`, `docs/plan.md` và mục chứa quy tắc `MINOR_DAMAGE`.
  - Ghi kết quả chạy thật (đầu vào + đầu ra) cho mục 4.1, 4.2, 4.3 sau khi reset `init.sql` gốc khi cần.
  - Hoàn thành bảng 3 lỗi trong `sample-agent.diff` (đoạn mã lỗi, hậu quả + ví dụ dữ liệu mẫu, cách sửa đúng).
  - Dán kết quả `git log --oneline`, `git diff --stat 1ff549a HEAD`, `git status` và `npm run build`, kèm nhận xét phạm vi sửa.
- **Cách kiểm:** Đối chiếu toàn bộ số liệu trong `submission.md` với output thực tế, đảm bảo không có tệp nhạy cảm hoặc build artifact nào được tracked.
