# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 04
- **Họ và tên:** Lâm Gia Huy
- **Lớp:** HCM-K24-CNTT1
- **Link repository GitHub:**  https://github.com/ADV-AI-Driven/HCM-KS24-CNTT1_AIDD_Hackathon01.git
- **Hệ điều hành:** Windows
- **Phiên bản Java, Node.js:** Java 17.0.12, Node.js v22.18.0

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về trường hợp trả sách bị hỏng nhẹ (mục 4.3):

```text
- Quy ước dự án: AGENTS.md
- Đặc tả nghiệp vụ, trường hợp biên, phạm vi không làm: docs/spec.md
- Kế hoạch triển khai theo từng bước có cách kiểm: docs/plan.md
- Quyết định về trả sách bị hỏng nhẹ (MINOR_DAMAGE): docs/spec.md — mục "3.4. Quy tắc tự quyết: Xử lý trả sách bị hỏng nhẹ (MINOR_DAMAGE)"
  (Thu phí hư hại 20% giá sách vào loans.damage_fee, không cộng vào tổng phạt báo cáo;
   trễ 0–3 ngày thì pointsChange = 0, trễ từ 4 ngày trở lên trừ 10 điểm sàn 0; ca kiểm phiếu #20).
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Tìm sách, lọc theo thành viên, nhận sách)

Chạy thật trên Backend Spring Boot (`http://localhost:8080`, `TODAY = 2026-12-22`) kết nối MySQL `booknest_db` vừa nạp từ `starter-kit/booknest-library/database/init.sql` gốc:

```shell
GET /api/health
GET /api/loans?keyword=harry
GET /api/loans?keyword=%20%20Clean%20Code%20%20
GET /api/loans?keyword=%20%20%20
GET /api/loans?memberId=1&status=RESERVED&keyword=harry
GET /api/loans?memberId=abc
GET /api/loans?memberId=0
GET /api/loans?memberId=999
POST /api/loans/2/pickup
POST /api/loans/3/pickup
POST /api/loans/13/pickup
POST /api/loans/999/pickup
POST /api/loans/4/pickup
```

```text
[200] GET /api/health
  => {"ok":true,"today":"2026-12-22"}
[200] GET /api/loans?keyword=harry
  => ["#1(m=1,RESERVED,Harry Potter and the Chamber of Secrets)","#6(m=2,BORROWED,Harry Potter and the Prisoner of Azkaban)","#10(m=3,BORROWED,Harry Potter and the Chamber of Secrets)","#13(m=1,RETURNED,Harry Potter and the Chamber of Secrets)","#14(m=4,RETURNED,Harry Potter and the Prisoner of Azkaban)","#20(m=5,BORROWED,Harry Potter and the Prisoner of Azkaban)"]
[200] GET /api/loans?keyword=%20%20Clean%20Code%20%20
  => ["#2(m=2,RESERVED,Clean Code)","#9(m=3,BORROWED,Clean Code)","#15(m=2,RETURNED,Clean Code)"]
[200] GET /api/loans?keyword=%20%20%20
  => 20 phiếu (coi như không lọc)
[200] GET /api/loans?memberId=1&status=RESERVED&keyword=harry
  => ["#1(m=1,RESERVED,Harry Potter and the Chamber of Secrets)"]
[400] GET /api/loans?memberId=abc
  => {"error":"memberId must be a positive whole number"}
[400] GET /api/loans?memberId=0
  => {"error":"memberId must be a positive whole number"}
[404] GET /api/loans?memberId=999
  => {"error":"Member not found"}
[409] POST /api/loans/2/pickup (borrowDate 2026-12-24, chưa tới ngày)
  => {"error":"Pick-up is only allowed from borrowDate to borrowDate + 2 days"}
[409] POST /api/loans/3/pickup (borrowDate 2026-12-18, hết hạn giữ)
  => {"error":"Pick-up is only allowed from borrowDate to borrowDate + 2 days"}
[409] POST /api/loans/13/pickup (đã RETURNED)
  => {"error":"Only RESERVED loans can be picked up"}
[404] POST /api/loans/999/pickup
  => {"error":"Loan not found"}
[200] POST /api/loans/4/pickup (borrowDate 2026-12-20, ngày giữ cuối 2026-12-22)
  => {"id":4,"status":"BORROWED","borrowDate":"2026-12-20","dueDate":"2027-01-03","lateFine":0,"damageFee":0,"pointsChange":0,"memberPoints":25,"returnCondition":null,"returnedDate":null}
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Gia hạn và lịch sử)

Ghi chú: Dữ liệu `init.sql` gốc không có phiếu `BORROWED` nào đang quá hạn đúng 4–5 ngày tại `TODAY = 2026-12-22`, nên ca quá hạn 5 ngày được kiểm chứng bằng unit test JUnit 5 (`renewLoan_shouldChargeOverdueThreeAndFiveDaysAndExtendFromToday`, `BUILD SUCCESSFUL`, `tests="15" failures="0"`). Tất cả các ca còn lại chạy thật trực tiếp trên Backend + MySQL (bảng `renewal_logs` tự tạo qua Hibernate):

```shell
POST /api/loans/5/renew {"extraDays":2.5}
POST /api/loans/5/renew {"extraDays":"3"}
POST /api/loans/5/renew {"extraDays":8}
POST /api/loans/5/renew {"extraDays":0}
POST /api/loans/5/renew {}
POST /api/loans/999/renew {"extraDays":2}
POST /api/loans/1/renew {"extraDays":2}
POST /api/loans/13/renew {"extraDays":2}
POST /api/loans/7/renew {"extraDays":2}
POST /api/loans/9/renew {"extraDays":1}
POST /api/loans/10/renew {"extraDays":4}
POST /api/loans/10/renew {"extraDays":3}
POST /api/loans/5/renew {"extraDays":3}
POST /api/loans/5/renew {"extraDays":2}
POST /api/loans/5/renew {"extraDays":1}
POST /api/loans/6/renew {"extraDays":7}
GET /api/loans/5
GET /api/loans/6
```

```text
[400] POST /api/loans/5/renew {"extraDays":2.5} => {"error":"extraDays must be a whole number from 1 to 7"}
[400] POST /api/loans/5/renew {"extraDays":"3"} => {"error":"extraDays must be a whole number from 1 to 7"}
[400] POST /api/loans/5/renew {"extraDays":8} => {"error":"extraDays must be a whole number from 1 to 7"}
[400] POST /api/loans/5/renew {"extraDays":0} => {"error":"extraDays must be a whole number from 1 to 7"}
[400] POST /api/loans/5/renew {} => {"error":"extraDays must be a whole number from 1 to 7"}
[404] POST /api/loans/999/renew {"extraDays":2} => {"error":"Loan not found"}
[409] POST /api/loans/1/renew {"extraDays":2} => {"error":"Only BORROWED loans can be renewed"}
[409] POST /api/loans/13/renew {"extraDays":2} => {"error":"Only BORROWED loans can be renewed"}
[409] POST /api/loans/7/renew {"extraDays":2} => {"error":"Loan is more than 5 days overdue; return the book instead"}
[409] POST /api/loans/9/renew {"extraDays":1} => {"error":"Maximum renewal limit (2) reached"}
[409] POST /api/loans/10/renew {"extraDays":4} => {"error":"Member renewal quota (10 days on BORROWED loans) exceeded"}
[200] POST /api/loans/10/renew {"extraDays":3} (TV 3: 7 + 3 = 10 ngày hợp lệ)
  => {"dueDate":"2026-12-29","renewalCount":1,"renewedDays":3,"renewalFine":0,"fine":0,"history":[{"id":1,"loanId":10,"oldDueDate":"2026-12-26","newDueDate":"2026-12-29","extraDays":3,"fine":0,"createdAt":"2026-12-22"}]}
[200] POST /api/loans/5/renew {"extraDays":3} (chưa quá hạn, lần 1)
  => {"dueDate":"2026-12-27","renewalCount":1,"renewedDays":3,"renewalFine":0,"fine":0,"history":[{"id":2,"loanId":5,"oldDueDate":"2026-12-24","newDueDate":"2026-12-27","extraDays":3,"fine":0,"createdAt":"2026-12-22"}]}
[200] POST /api/loans/5/renew {"extraDays":2} (chưa quá hạn, lần 2)
  => {"dueDate":"2026-12-29","renewalCount":2,"renewedDays":5,"renewalFine":0,"fine":0,"history":[{"id":2,"loanId":5,"oldDueDate":"2026-12-24","newDueDate":"2026-12-27","extraDays":3,"fine":0,"createdAt":"2026-12-22"},{"id":3,"loanId":5,"oldDueDate":"2026-12-27","newDueDate":"2026-12-29","extraDays":2,"fine":0,"createdAt":"2026-12-22"}]}
[409] POST /api/loans/5/renew {"extraDays":1} (lần 3 bị chặn)
  => {"error":"Maximum renewal limit (2) reached"}
[200] POST /api/loans/6/renew {"extraDays":7} (quá hạn 3 ngày, phạt 3 * 5000 = 15000)
  => {"dueDate":"2026-12-29","renewalCount":1,"renewedDays":7,"renewalFine":15000,"fine":15000,"history":[{"id":4,"loanId":6,"oldDueDate":"2026-12-19","newDueDate":"2026-12-29","extraDays":7,"fine":15000,"createdAt":"2026-12-22"}]}
[200] GET /api/loans/5
  => {"dueDate":"2026-12-29","renewalCount":2,"renewedDays":5,"renewalFine":0,"history":[{"id":2,"loanId":5,"oldDueDate":"2026-12-24","newDueDate":"2026-12-27","extraDays":3,"fine":0,"createdAt":"2026-12-22"},{"id":3,"loanId":5,"oldDueDate":"2026-12-27","newDueDate":"2026-12-29","extraDays":2,"fine":0,"createdAt":"2026-12-22"}]}
[200] GET /api/loans/6
  => {"dueDate":"2026-12-29","renewalCount":1,"renewedDays":7,"renewalFine":15000,"history":[{"id":4,"loanId":6,"oldDueDate":"2026-12-19","newDueDate":"2026-12-29","extraDays":7,"fine":15000,"createdAt":"2026-12-22"}]}

Unit test (.\gradlew.bat test --no-daemon):
- renewLoan_shouldChargeOverdueThreeAndFiveDaysAndExtendFromToday: PASSED
  (phiếu quá hạn 5 ngày, dailyFine 8000 -> fine = 56000, newDueDate = 2026-12-24)
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Trả sách và báo cáo)

Ghi chú: Vì phiếu `#6` đã được gia hạn ở mục 4.2 phía trên, ca trả trễ đúng 1–3 ngày (không cộng/trừ điểm, `lateFine = 15000`) được kiểm chứng trong unit test `returnLoan_shouldHandleLateTiersPriceCapAndPointFloorAtZero` (PASSED). Các ca còn lại chạy thật trực tiếp trên Backend + MySQL (chạy `#20` `MINOR_DAMAGE` trước `#7` để kiểm tra khi TV 5 đang có 8 điểm):

```shell
GET /api/reports/members?from=2026-12-01&to=2026-12-21
GET /api/reports/members?from=2026-12-01
GET /api/reports/members?from=2026-02-30&to=2026-12-21
GET /api/reports/members?from=2026-12-22&to=2026-12-21
POST /api/loans/1/return {"condition":"GOOD"}
POST /api/loans/999/return {"condition":"GOOD"}
POST /api/loans/8/return {"condition":"BROKEN"}
POST /api/loans/20/return {"condition":"MINOR_DAMAGE"}
POST /api/loans/8/return {"condition":"GOOD"}
POST /api/loans/7/return {"condition":"GOOD"}
POST /api/loans/11/return {"condition":"GOOD"}
POST /api/loans/8/renew {"extraDays":1}
POST /api/loans/8/pickup
GET /api/reports/members?from=2026-12-22&to=2026-12-22
POST /api/loans {"memberId":1,"bookId":1,"borrowDate":"2026-12-24"}
POST /api/loans {"memberId":2,"bookId":1,"borrowDate":"2026-12-24"}
```

```text
[200] GET /api/reports/members?from=2026-12-01&to=2026-12-21
  => {"to":"2026-12-21","rows":[{"memberId":1,"memberName":"Nguyen Thu Trang","returnedCount":1,"lateCount":0,"totalFine":0},{"memberId":2,"memberName":"Le Minh Khoa","returnedCount":1,"lateCount":1,"totalFine":70000},{"memberId":3,"memberName":"Pham Bao Ngoc","returnedCount":1,"lateCount":1,"totalFine":56000},{"memberId":4,"memberName":"Tran Duc Huy","returnedCount":1,"lateCount":1,"totalFine":10000}],"from":"2026-12-01"}
[400] GET /api/reports/members?from=2026-12-01 => {"error":"to must be a valid YYYY-MM-DD date"}
[400] GET /api/reports/members?from=2026-02-30&to=2026-12-21 => {"error":"from is not a valid calendar date"}
[400] GET /api/reports/members?from=2026-12-22&to=2026-12-21 => {"error":"from date cannot be after to date"}
[409] POST /api/loans/1/return {"condition":"GOOD"} => {"error":"Only BORROWED loans can be returned"}
[404] POST /api/loans/999/return {"condition":"GOOD"} => {"error":"Loan not found"}
[400] POST /api/loans/8/return {"condition":"BROKEN"} => {"error":"condition must be GOOD or MINOR_DAMAGE"}
[200] POST /api/loans/20/return {"condition":"MINOR_DAMAGE"} (quy tắc tự quyết, TV 5 đang 8 điểm, giá sách 160000)
  => {"id":20,"status":"RETURNED","borrowDate":"2026-12-08","dueDate":"2026-12-22","lateFine":0,"damageFee":32000,"pointsChange":0,"memberPoints":8,"returnCondition":"MINOR_DAMAGE","returnedDate":"2026-12-22"}
[200] POST /api/loans/8/return {"condition":"GOOD"} (trễ 22 ngày, trần giá sách 79000)
  => {"id":8,"status":"RETURNED","borrowDate":"2026-11-16","dueDate":"2026-11-30","lateFine":79000,"damageFee":0,"pointsChange":-10,"memberPoints":15,"returnCondition":"GOOD","returnedDate":"2026-12-22"}
[200] POST /api/loans/7/return {"condition":"GOOD"} (trễ 7 ngày, TV 5 điểm về 0)
  => {"id":7,"status":"RETURNED","borrowDate":"2026-12-01","dueDate":"2026-12-15","lateFine":33000,"damageFee":0,"pointsChange":-8,"memberPoints":0,"returnCondition":"GOOD","returnedDate":"2026-12-22"}
[200] POST /api/loans/11/return {"condition":"GOOD"} (đúng hạn, cộng 10 điểm)
  => {"id":11,"status":"RETURNED","borrowDate":"2026-12-14","dueDate":"2026-12-28","lateFine":0,"damageFee":0,"pointsChange":10,"memberPoints":10,"returnCondition":"GOOD","returnedDate":"2026-12-22"}
[409] POST /api/loans/8/renew {"extraDays":1} => {"error":"Only BORROWED loans can be renewed"}
[409] POST /api/loans/8/pickup => {"error":"Only RESERVED loans can be picked up"}
[200] GET /api/reports/members?from=2026-12-22&to=2026-12-22 (kiểm chứng không cộng damageFee 32000 vào totalFine)
  => {"to":"2026-12-22","rows":[{"memberId":4,"memberName":"Tran Duc Huy","returnedCount":1,"lateCount":1,"totalFine":79000},{"memberId":5,"memberName":"Vo Thanh Tam","returnedCount":3,"lateCount":1,"totalFine":33000}],"from":"2026-12-22"}
[409] POST /api/loans {"memberId":1,"bookId":1,"borrowDate":"2026-12-24"} (chức năng cũ: TV 1 giữ đủ 3 phiếu)
  => {"error":"A member holds at most 3 loans (RESERVED or BORROWED)"}
[201] POST /api/loans {"memberId":2,"bookId":1,"borrowDate":"2026-12-24"}
  => {"id":21,"status":"RESERVED","borrowDate":"2026-12-24","dueDate":"2027-01-07","lateFine":0,"damageFee":0,"pointsChange":0,"memberPoints":15,"returnCondition":null,"returnedDate":null}
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `LoanService.renewLoan()` thiếu kiểm tra trạng thái `BORROWED` ngay sau `Loan loan = findLoan(loanId);` | Phiếu không ở trạng thái `BORROWED` nhưng chưa quá hạn > 5 ngày vẫn gia hạn được (`200`) thay vì bị chặn `409`. Ví dụ: phiếu `#1` (`RESERVED`, `dueDate = 2027-01-05`) hoặc phiếu `#12` (`CANCELLED`, `dueDate = 2026-12-29`) đều bị gia hạn sai nghiệp vụ. | Thêm kiểm tra ngay sau `findLoan(loanId)`: `if (loan.getStatus() != LoanStatus.BORROWED) { throw new ApiException(HttpStatus.CONFLICT, "Only BORROWED loans can be renewed"); }` |
| 2 | `if (usedDays + extraDays >= MEMBER_RENEWAL_DAY_QUOTA)` trong `LoanService.renewLoan()` | Chặn oan trường hợp tổng số ngày gia hạn **đúng bằng 10** (sai quy tắc "tổng không vượt quá 10 ngày"). Ví dụ: thành viên 3 có phiếu `#9` (`BORROWED`, `renewedDays = 7`); gia hạn phiếu `#10` (`BORROWED`, `renewedDays = 0`) thêm `extraDays = 3` (`7 + 3 = 10`) phải thành công (`200`), nhưng mã lỗi lại trả `409`. | Đổi toán tử `>=` thành `>`: `if (usedDays + extraDays > MEMBER_RENEWAL_DAY_QUOTA)` |
| 3 | `log.setOldDueDate(loan.getDueDate());` đặt **sau** lệnh `loan.setDueDate(newDueDate);` trong `LoanService.renewLoan()` | Ghi sai lịch sử gia hạn vào bảng `renewal_logs`: `old_due_date` bị ghi đè thành `new_due_date`, làm mất hạn trả ban đầu. Ví dụ: gia hạn phiếu `#5` (`dueDate = 2026-12-24`) thêm `3` ngày → `newDueDate = 2026-12-27`, nhưng dòng log lưu `old_due_date = 2026-12-27` và `new_due_date = 2026-12-27`. | Dùng biến `oldDueDate` đã lưu trước khi sửa `loan`: `log.setOldDueDate(oldDueDate);` |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
$ git log --oneline
b735eb9 feat(frontend): add member filter, pickup, renew, history, return, and report UI
1187604 feat(backend): add loan return, minor damage rule, and member report
be31194 feat(backend): fix search, add member filter, pickup, and renewal with history
bf7eae1 docs: add AGENTS.md, spec, and implementation plan
1ff549a chore: import unmodified starter-kit

$ git diff --stat 1ff549a HEAD
 AGENTS.md                                          |  72 ++++
 docs/plan.md                                       |  51 +++
 docs/spec.md                                       | 176 +++++++++
 .../com/booknest/controller/LoanController.java    |  43 +-
 .../com/booknest/controller/ReportController.java  |  25 ++
 .../java/com/booknest/dto/MemberReportRow.java     |  28 ++
 .../main/java/com/booknest/model/RenewalLog.java   |  51 +++
 .../com/booknest/repository/LoanRepository.java    |   2 +
 .../booknest/repository/RenewalLogRepository.java  |   9 +
 .../java/com/booknest/service/LoanService.java     | 213 +++++++++-
 .../java/com/booknest/service/LoanServiceTest.java | 439 +++++++++++++++++++++
 starter-kit/booknest-library/frontend/src/App.jsx  | 386 ++++++++++++++++--
 .../booknest-library/frontend/src/api/loansApi.js  |  43 +-
 .../booknest-library/frontend/src/styles.css       |  30 +-
 14 files changed, 1534 insertions(+), 34 deletions(-)

$ npm run build (trong starter-kit/booknest-library/frontend)
> booknest-frontend@1.0.0 build
> vite build

vite v5.4.21 building for production...
✓ 32 modules transformed.
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-Bh2K4CGN.css    1.36 kB │ gzip:  0.61 kB
dist/assets/index-Dp2TcYe2.js   153.99 kB │ gzip: 49.15 kB
✓ built in 492ms

$ .\gradlew.bat test --no-daemon (trong starter-kit/booknest-library/backend)
BUILD SUCCESSFUL in 12s
TEST-com.booknest.service.LoanServiceTest: tests="15" skipped="0" failures="0" errors="0"

$ git status (trước Commit 6)
Chỉ có starter-kit/submission.md được sửa. Sau khi commit 6 sẽ sạch (working tree clean).
```

**Nhận xét phạm vi sửa:** Không có tệp nào bị sửa ngoài phạm vi đề bài; các tệp cấm (`starter-kit/booknest-library/.env`, `starter-kit/booknest-library/database/init.sql`, `starter-kit/sample-agent.diff`) đều được giữ nguyên và không đưa vào Git. Các thư mục build/phụ thuộc (`backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`) được `.gitignore` loại trừ hoàn toàn.
