package com.booknest.dto;

public class MemberReportRow {
  private final Long memberId;
  private final String memberName;
  private int returnedCount;
  private int lateCount;
  private int totalFine;

  public MemberReportRow(Long memberId, String memberName) {
    this.memberId = memberId;
    this.memberName = memberName;
  }

  public void addLoan(boolean late, int fine) {
    this.returnedCount++;
    if (late) {
      this.lateCount++;
    }
    this.totalFine += fine;
  }

  public Long getMemberId() { return memberId; }
  public String getMemberName() { return memberName; }
  public int getReturnedCount() { return returnedCount; }
  public int getLateCount() { return lateCount; }
  public int getTotalFine() { return totalFine; }
}
