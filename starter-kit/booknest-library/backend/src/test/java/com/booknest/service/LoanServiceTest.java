package com.booknest.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.booknest.exception.ApiException;
import com.booknest.model.Book;
import com.booknest.model.Loan;
import com.booknest.model.LoanStatus;
import com.booknest.model.Member;
import com.booknest.model.RenewalLog;
import com.booknest.repository.BookRepository;
import com.booknest.repository.LoanRepository;
import com.booknest.repository.MemberRepository;
import com.booknest.repository.RenewalLogRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class LoanServiceTest {
  private static final String TODAY = "2026-12-22";

  @Mock
  private LoanRepository loanRepository;

  @Mock
  private BookRepository bookRepository;

  @Mock
  private MemberRepository memberRepository;

  @Mock
  private RenewalLogRepository renewalLogRepository;

  private LoanService loanService;

  @BeforeEach
  void setUp() {
    loanService = new LoanService(loanRepository, bookRepository, memberRepository, renewalLogRepository, TODAY);
  }

  private Book book(Long id, String title, int price, int dailyFine) {
    Book b = new Book();
    b.setId(id);
    b.setTitle(title);
    b.setAuthor("Author");
    b.setPrice(price);
    b.setDailyFine(dailyFine);
    return b;
  }

  private Member member(Long id, String name, int points) {
    Member m = new Member();
    m.setId(id);
    m.setFullName(name);
    m.setPoints(points);
    return m;
  }

  private Loan loan(Long id, Book book, Member member, String borrowDate, String dueDate, LoanStatus status) {
    Loan l = new Loan();
    l.setId(id);
    l.setBook(book);
    l.setMember(member);
    l.setBorrowDate(LocalDate.parse(borrowDate));
    l.setDueDate(LocalDate.parse(dueDate));
    l.setStatus(status);
    return l;
  }

  @Test
  void calculateLateFine_shouldFollowTieredFormulaAndCapAtBookPrice() {
    // Arrange & Act & Assert
    assertEquals(0, LoanService.calculateLateFine(5000, 150000, 0));
    assertEquals(0, LoanService.calculateLateFine(5000, 150000, -3));
    assertEquals(15000, LoanService.calculateLateFine(5000, 160000, 3));
    assertEquals(28000, LoanService.calculateLateFine(4000, 200000, 5));
    assertEquals(79000, LoanService.calculateLateFine(3000, 79000, 22));
  }

  @Test
  void listLoans_shouldIgnoreCaseTrimKeywordAndCombineMemberAndStatus() {
    // Arrange
    Member m1 = member(1L, "Member One", 40);
    Member m2 = member(2L, "Member Two", 15);
    Book harry = book(3L, "Harry Potter and the Chamber of Secrets", 150000, 5000);
    Book clean = book(5L, "Clean Code", 320000, 10000);
    Loan l1 = loan(1L, harry, m1, "2026-12-22", "2027-01-05", LoanStatus.RESERVED);
    Loan l2 = loan(2L, clean, m2, "2026-12-24", "2027-01-07", LoanStatus.RESERVED);
    Loan l6 = loan(6L, harry, m2, "2026-12-05", "2026-12-19", LoanStatus.BORROWED);
    when(loanRepository.findAllByOrderByIdAsc()).thenReturn(List.of(l1, l2, l6));
    when(memberRepository.existsById(1L)).thenReturn(true);

    // Act
    List<Loan> lowerHarry = loanService.listLoans(null, "harry", null);
    List<Loan> trimmedClean = loanService.listLoans(null, "  Clean Code  ", null);
    List<Loan> whitespaceOnly = loanService.listLoans(null, "   ", null);
    List<Loan> combined = loanService.listLoans("RESERVED", "  HARRY ", "1");

    // Assert
    assertEquals(List.of(1L, 6L), lowerHarry.stream().map(Loan::getId).toList());
    assertEquals(List.of(2L), trimmedClean.stream().map(Loan::getId).toList());
    assertEquals(3, whitespaceOnly.size());
    assertEquals(List.of(1L), combined.stream().map(Loan::getId).toList());
  }

  @Test
  void listLoans_shouldRejectInvalidMemberIdWith400AndMissingMemberWith404() {
    // Arrange
    when(memberRepository.existsById(999L)).thenReturn(false);

    // Act & Assert
    for (String bad : List.of("0", "-1", "abc", "1.5", " 1")) {
      ApiException ex = assertThrows(ApiException.class, () -> loanService.listLoans(null, null, bad));
      assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    ApiException notFound = assertThrows(ApiException.class, () -> loanService.listLoans(null, null, "999"));
    assertEquals(HttpStatus.NOT_FOUND, notFound.getStatus());
  }

  @Test
  void pickUpLoan_shouldAllowReservedWithinThreeDayHoldWindowAndKeepDates() {
    // Arrange
    Loan lastDay = loan(4L, book(4L, "Sapiens", 240000, 8000), member(4L, "Huy", 25),
        "2026-12-20", "2027-01-03", LoanStatus.RESERVED);
    when(loanRepository.findById(4L)).thenReturn(Optional.of(lastDay));
    when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

    // Act
    Loan result = loanService.pickUpLoan(4L);

    // Assert
    assertEquals(LoanStatus.BORROWED, result.getStatus());
    assertEquals(LocalDate.parse("2026-12-20"), result.getBorrowDate());
    assertEquals(LocalDate.parse("2027-01-03"), result.getDueDate());
  }

  @Test
  void pickUpLoan_shouldRejectTooEarlyExpiredWrongStatusAndMissingLoan() {
    // Arrange
    Loan tooEarly = loan(2L, book(5L, "Clean Code", 320000, 10000), member(2L, "Khoa", 15),
        "2026-12-24", "2027-01-07", LoanStatus.RESERVED);
    Loan expired = loan(3L, book(1L, "The Alchemist", 79000, 3000), member(3L, "Ngoc", 5),
        "2026-12-18", "2027-01-01", LoanStatus.RESERVED);
    Loan returned = loan(13L, book(3L, "Harry Potter", 150000, 5000), member(1L, "Trang", 40),
        "2026-11-20", "2026-12-04", LoanStatus.RETURNED);
    when(loanRepository.findById(2L)).thenReturn(Optional.of(tooEarly));
    when(loanRepository.findById(3L)).thenReturn(Optional.of(expired));
    when(loanRepository.findById(13L)).thenReturn(Optional.of(returned));
    when(loanRepository.findById(999L)).thenReturn(Optional.empty());

    // Act & Assert
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.pickUpLoan(2L)).getStatus());
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.pickUpLoan(3L)).getStatus());
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.pickUpLoan(13L)).getStatus());
    assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> loanService.pickUpLoan(999L)).getStatus());
  }

  @Test
  void renewLoan_shouldExtendFromOldDueDateWithZeroFineAndRecordOriginalOldDueDate() {
    // Arrange
    Member m1 = member(1L, "Trang", 40);
    Loan l5 = loan(5L, book(2L, "How to Win Friends", 86000, 3000), m1,
        "2026-12-10", "2026-12-24", LoanStatus.BORROWED);
    when(loanRepository.findById(5L)).thenReturn(Optional.of(l5));
    when(loanRepository.findByMemberIdAndStatus(1L, LoanStatus.BORROWED)).thenReturn(List.of(l5));
    when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));
    when(renewalLogRepository.findByLoanIdOrderByIdAsc(5L)).thenReturn(List.of());

    // Act
    Map<String, Object> result = loanService.renewLoan(5L, 3);

    // Assert
    Loan updated = (Loan) result.get("loan");
    assertEquals(0, result.get("fine"));
    assertEquals(LocalDate.parse("2026-12-27"), updated.getDueDate());
    assertEquals(1, updated.getRenewalCount());
    assertEquals(3, updated.getRenewedDays());
    assertEquals(0, updated.getRenewalFine());

    ArgumentCaptor<RenewalLog> captor = ArgumentCaptor.forClass(RenewalLog.class);
    verify(renewalLogRepository).save(captor.capture());
    assertEquals(LocalDate.parse("2026-12-24"), captor.getValue().getOldDueDate());
    assertEquals(LocalDate.parse("2026-12-27"), captor.getValue().getNewDueDate());
    assertEquals(3, captor.getValue().getExtraDays());
    assertEquals(0, captor.getValue().getFine());
    assertEquals(LocalDate.parse(TODAY), captor.getValue().getCreatedAt());
  }

  @Test
  void renewLoan_shouldChargeOverdueThreeAndFiveDaysAndExtendFromToday() {
    // Arrange
    Member m2 = member(2L, "Khoa", 15);
    Loan overdue3 = loan(6L, book(7L, "Harry Potter 3", 160000, 5000), m2,
        "2026-12-05", "2026-12-19", LoanStatus.BORROWED);
    Loan overdue5 = loan(21L, book(4L, "Sapiens", 240000, 8000), m2,
        "2026-12-03", "2026-12-17", LoanStatus.BORROWED);
    when(loanRepository.findById(6L)).thenReturn(Optional.of(overdue3));
    when(loanRepository.findById(21L)).thenReturn(Optional.of(overdue5));
    when(loanRepository.findByMemberIdAndStatus(2L, LoanStatus.BORROWED)).thenReturn(List.of(overdue3));
    when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));
    when(renewalLogRepository.findByLoanIdOrderByIdAsc(anyLong())).thenReturn(List.of());

    // Act
    Map<String, Object> res3 = loanService.renewLoan(6L, 7);
    Map<String, Object> res5 = loanService.renewLoan(21L, 2);

    // Assert
    assertEquals(15000, res3.get("fine"));
    assertEquals(LocalDate.parse("2026-12-29"), ((Loan) res3.get("loan")).getDueDate());
    assertEquals(56000, res5.get("fine")); // 3*8000 + 2*16000 = 56000
    assertEquals(LocalDate.parse("2026-12-24"), ((Loan) res5.get("loan")).getDueDate());
  }

  @Test
  void renewLoan_shouldAllowExactTenDayQuotaAndSecondRenewalButRejectOverQuotaAndThird() {
    // Arrange
    Member m3 = member(3L, "Ngoc", 5);
    Loan l9 = loan(9L, book(5L, "Clean Code", 320000, 10000), m3,
        "2026-12-08", "2026-12-29", LoanStatus.BORROWED);
    l9.setRenewalCount(2);
    l9.setRenewedDays(7);

    Loan l10 = loan(10L, book(3L, "Harry Potter 2", 150000, 5000), m3,
        "2026-12-12", "2026-12-26", LoanStatus.BORROWED);
    l10.setRenewalCount(1);
    l10.setRenewedDays(0);

    when(loanRepository.findById(9L)).thenReturn(Optional.of(l9));
    when(loanRepository.findById(10L)).thenReturn(Optional.of(l10));
    when(loanRepository.findByMemberIdAndStatus(3L, LoanStatus.BORROWED)).thenReturn(List.of(l9, l10));
    when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));
    when(renewalLogRepository.findByLoanIdOrderByIdAsc(10L)).thenReturn(List.of());

    // Act & Assert
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.renewLoan(9L, 1)).getStatus());
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.renewLoan(10L, 4)).getStatus());

    Map<String, Object> ok = loanService.renewLoan(10L, 3);
    assertEquals(2, ((Loan) ok.get("loan")).getRenewalCount());
    assertEquals(3, ((Loan) ok.get("loan")).getRenewedDays());
  }

  @Test
  void renewLoan_shouldRejectInvalidExtraDaysNonBorrowedOverdueMoreThanFiveAndMissing() {
    // Arrange
    Loan reserved = loan(1L, book(3L, "Harry Potter", 150000, 5000), member(1L, "Trang", 40),
        "2026-12-22", "2027-01-05", LoanStatus.RESERVED);
    Loan overdue6 = loan(7L, book(6L, "The Little Prince", 45000, 3000), member(5L, "Tam", 8),
        "2026-12-01", "2026-12-16", LoanStatus.BORROWED);
    when(loanRepository.findById(1L)).thenReturn(Optional.of(reserved));
    when(loanRepository.findById(7L)).thenReturn(Optional.of(overdue6));
    when(loanRepository.findById(999L)).thenReturn(Optional.empty());

    // Act & Assert
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> loanService.renewLoan(1L, null)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> loanService.renewLoan(1L, 0)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> loanService.renewLoan(1L, 8)).getStatus());
    assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> loanService.renewLoan(999L, 2)).getStatus());
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.renewLoan(1L, 2)).getStatus());
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.renewLoan(7L, 2)).getStatus());
  }
}
