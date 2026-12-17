package com.pawcare.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.pawcare.dto.CompleteStayRequest;
import com.pawcare.dto.CreateStayRequest;
import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.RescheduleLog;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
import com.pawcare.repository.RescheduleLogRepository;
import com.pawcare.repository.StayRepository;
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
class StayServiceTest {
  @Mock
  private StayRepository stayRepository;

  @Mock
  private RescheduleLogRepository rescheduleLogRepository;

  private StayService stayService;

  @BeforeEach
  void setUp() {
    stayService = new StayService(stayRepository, rescheduleLogRepository, "2026-12-20");
  }

  private Stay buildStay(Long id, String petName, StayStatus status) {
    Stay stay = new Stay();
    stay.setId(id);
    stay.setPetName(petName);
    stay.setOwnerName("Owner " + id);
    stay.setKennelType(KennelType.SMALL);
    stay.setCheckInDate(LocalDate.of(2026, 12, 25));
    stay.setNights(2);
    stay.setTotalPrice(400000);
    stay.setStatus(status);
    return stay;
  }

  @Test
  void listStays_filtersByTrimmedCaseInsensitivePetNameAndStatus() {
    Stay milo = buildStay(1L, "Milo", StayStatus.BOOKED);
    Stay miloCancelled = buildStay(2L, "Milo Jr", StayStatus.CANCELLED);
    Stay bong = buildStay(3L, "Bong", StayStatus.BOOKED);
    when(stayRepository.findAllByOrderByIdAsc()).thenReturn(List.of(milo, miloCancelled, bong));

    List<Stay> result = stayService.listStays("BOOKED", "  MILO  ");

    assertEquals(1, result.size());
    assertEquals(1L, result.get(0).getId());
  }

  @Test
  void listStays_throws400WhenStatusIsUnknown() {
    when(stayRepository.findAllByOrderByIdAsc()).thenReturn(List.of());

    ApiException ex = assertThrows(ApiException.class, () -> stayService.listStays("UNKNOWN", null));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void cancelStay_updatesBookedStayToCancelledWithoutDeleting() {
    Stay booked = buildStay(1L, "Milo", StayStatus.BOOKED);
    when(stayRepository.findById(1L)).thenReturn(Optional.of(booked));
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    Stay cancelled = stayService.cancelStay(1L);

    assertEquals(StayStatus.CANCELLED, cancelled.getStatus());
    verify(stayRepository).save(booked);
    verify(stayRepository, never()).delete(any());
    verify(stayRepository, never()).deleteById(any());
  }

  @Test
  void cancelStay_throws404WhenNotFound() {
    when(stayRepository.findById(999L)).thenReturn(Optional.empty());

    ApiException ex = assertThrows(ApiException.class, () -> stayService.cancelStay(999L));
    assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
  }

  @Test
  void cancelStay_throws409WhenAlreadyCancelledOrCompleted() {
    Stay cancelled = buildStay(4L, "Kiki", StayStatus.CANCELLED);
    Stay completed = buildStay(5L, "Max", StayStatus.COMPLETED);
    when(stayRepository.findById(4L)).thenReturn(Optional.of(cancelled));
    when(stayRepository.findById(5L)).thenReturn(Optional.of(completed));

    ApiException ex1 = assertThrows(ApiException.class, () -> stayService.cancelStay(4L));
    ApiException ex2 = assertThrows(ApiException.class, () -> stayService.cancelStay(5L));

    assertEquals(HttpStatus.CONFLICT, ex1.getStatus());
    assertEquals(HttpStatus.CONFLICT, ex2.getStatus());
  }

  @Test
  void createStay_stillCreatesBookedStay() {
    CreateStayRequest req = new CreateStayRequest();
    req.setPetName("Lua");
    req.setOwnerName("Nguyen An");
    req.setKennelType("LARGE");
    req.setCheckInDate("2026-12-24");
    req.setNights(2);

    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        LocalDate.of(2026, 12, 24), KennelType.LARGE, StayStatus.BOOKED)).thenReturn(0L);
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    Stay created = stayService.createStay(req);

    assertEquals(StayStatus.BOOKED, created.getStatus());
    assertEquals(500000, created.getTotalPrice());
  }

  @Test
  void rescheduleStay_zeroFeeWhen3OrMoreDaysBefore_andSavesLog() {
    Stay stay = buildStay(11L, "Mun", StayStatus.BOOKED);
    stay.setCheckInDate(LocalDate.of(2026, 12, 23));
    stay.setTotalPrice(200000);
    LocalDate newDate = LocalDate.of(2026, 12, 27);

    when(stayRepository.findById(11L)).thenReturn(Optional.of(stay));
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        newDate, KennelType.SMALL, StayStatus.BOOKED)).thenReturn(0L);
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleLogRepository.findByStayIdOrderByIdAsc(11L)).thenReturn(List.of(new RescheduleLog()));

    Map<String, Object> result = stayService.rescheduleStay(11L, "2026-12-27");

    assertEquals(0, result.get("fee"));
    assertEquals(newDate, stay.getCheckInDate());
    assertEquals(1, stay.getRescheduleCount());
    assertEquals(0, stay.getTotalFee());

    ArgumentCaptor<RescheduleLog> logCaptor = ArgumentCaptor.forClass(RescheduleLog.class);
    verify(rescheduleLogRepository).save(logCaptor.capture());
    RescheduleLog savedLog = logCaptor.getValue();
    assertEquals(11L, savedLog.getStayId());
    assertEquals(LocalDate.of(2026, 12, 23), savedLog.getOldDate());
    assertEquals(newDate, savedLog.getNewDate());
    assertEquals(3, savedLog.getDaysBefore());
    assertEquals(0, savedLog.getFee());
    assertEquals(LocalDate.of(2026, 12, 20), savedLog.getCreatedAt());
  }

  @Test
  void rescheduleStay_15PercentFeeWhen1To2DaysBefore_accumulatesTotalFee() {
    Stay stay = buildStay(2L, "Bong", StayStatus.BOOKED);
    stay.setCheckInDate(LocalDate.of(2026, 12, 22));
    stay.setTotalPrice(600000);
    stay.setTotalFee(30000);
    stay.setRescheduleCount(1);
    LocalDate newDate = LocalDate.of(2026, 12, 29);

    when(stayRepository.findById(2L)).thenReturn(Optional.of(stay));
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        newDate, KennelType.SMALL, StayStatus.BOOKED)).thenReturn(2L);
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleLogRepository.findByStayIdOrderByIdAsc(2L)).thenReturn(List.of());

    Map<String, Object> result = stayService.rescheduleStay(2L, "2026-12-29");

    assertEquals(90000, result.get("fee"));
    assertEquals(120000, stay.getTotalFee());
    assertEquals(2, stay.getRescheduleCount());
  }

  @Test
  void rescheduleStay_30PercentFeeWhen0DaysBefore() {
    Stay stay = buildStay(3L, "Lucky", StayStatus.BOOKED);
    stay.setKennelType(KennelType.LARGE);
    stay.setCheckInDate(LocalDate.of(2026, 12, 20));
    stay.setTotalPrice(500000);
    LocalDate newDate = LocalDate.of(2026, 12, 26);

    when(stayRepository.findById(3L)).thenReturn(Optional.of(stay));
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        newDate, KennelType.LARGE, StayStatus.BOOKED)).thenReturn(0L);
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleLogRepository.findByStayIdOrderByIdAsc(3L)).thenReturn(List.of());

    Map<String, Object> result = stayService.rescheduleStay(3L, "2026-12-26");

    assertEquals(150000, result.get("fee"));
    assertEquals(150000, stay.getTotalFee());
  }

  @Test
  void rescheduleStay_throws400ForInvalidOrPastOrSameDate() {
    Stay booked = buildStay(1L, "Milo", StayStatus.BOOKED);
    when(stayRepository.findById(1L)).thenReturn(Optional.of(booked));

    ApiException badFormat = assertThrows(ApiException.class, () -> stayService.rescheduleStay(1L, "2026-02-30"));
    ApiException pastDate = assertThrows(ApiException.class, () -> stayService.rescheduleStay(1L, "2026-12-19"));
    ApiException sameDate = assertThrows(ApiException.class, () -> stayService.rescheduleStay(1L, "2026-12-25"));

    assertEquals(HttpStatus.BAD_REQUEST, badFormat.getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, pastDate.getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, sameDate.getStatus());
  }

  @Test
  void rescheduleStay_throws404WhenNotFound() {
    when(stayRepository.findById(999L)).thenReturn(Optional.empty());

    ApiException ex = assertThrows(ApiException.class, () -> stayService.rescheduleStay(999L, "2026-12-25"));
    assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
  }

  @Test
  void rescheduleStay_throws409ForNonBookedOrMaxLimitOrPastCheckInOrFullCapacity() {
    Stay cancelled = buildStay(4L, "Kiki", StayStatus.CANCELLED);
    Stay completed = buildStay(5L, "Max", StayStatus.COMPLETED);
    Stay maxed = buildStay(10L, "Tom", StayStatus.BOOKED);
    maxed.setRescheduleCount(2);
    Stay pastCheckIn = buildStay(16L, "Pi", StayStatus.BOOKED);
    pastCheckIn.setCheckInDate(LocalDate.of(2026, 12, 17));
    Stay booked = buildStay(1L, "Milo", StayStatus.BOOKED);

    when(stayRepository.findById(4L)).thenReturn(Optional.of(cancelled));
    when(stayRepository.findById(5L)).thenReturn(Optional.of(completed));
    when(stayRepository.findById(10L)).thenReturn(Optional.of(maxed));
    when(stayRepository.findById(16L)).thenReturn(Optional.of(pastCheckIn));
    when(stayRepository.findById(1L)).thenReturn(Optional.of(booked));
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        LocalDate.of(2026, 12, 26), KennelType.SMALL, StayStatus.BOOKED)).thenReturn(4L);

    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> stayService.rescheduleStay(4L, "2026-12-29")).getStatus());
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> stayService.rescheduleStay(5L, "2026-12-29")).getStatus());
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> stayService.rescheduleStay(10L, "2026-12-29")).getStatus());
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> stayService.rescheduleStay(16L, "2026-12-29")).getStatus());
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> stayService.rescheduleStay(1L, "2026-12-26")).getStatus());
  }

  @Test
  void getRescheduleHistory_returnsLogsOrThrows404() {
    when(stayRepository.existsById(1L)).thenReturn(true);
    when(rescheduleLogRepository.findByStayIdOrderByIdAsc(1L)).thenReturn(List.of());
    when(stayRepository.existsById(999L)).thenReturn(false);

    assertTrue(stayService.getRescheduleHistory(1L).isEmpty());
    assertEquals(HttpStatus.NOT_FOUND,
        assertThrows(ApiException.class, () -> stayService.getRescheduleHistory(999L)).getStatus());
  }

  @Test
  void completeStay_noCode_setsDiscountZeroAndCompletedToday() {
    Stay stay = buildStay(3L, "Lucky", StayStatus.BOOKED);
    stay.setCheckInDate(LocalDate.of(2026, 12, 20));
    stay.setTotalPrice(500000);
    stay.setTotalFee(60000);
    when(stayRepository.findById(3L)).thenReturn(Optional.of(stay));
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    Stay completed = stayService.completeStay(3L, new CompleteStayRequest());

    assertEquals(StayStatus.COMPLETED, completed.getStatus());
    assertEquals(0, completed.getDiscount());
    assertEquals(560000, completed.getFinalAmount());
    assertEquals(LocalDate.of(2026, 12, 20), completed.getCompletedDate());
  }

  @Test
  void completeStay_paw10_applies10PercentAndCapsAt100000() {
    Stay pi = buildStay(16L, "Pi", StayStatus.BOOKED);
    pi.setCheckInDate(LocalDate.of(2026, 12, 17));
    pi.setNights(2);
    pi.setTotalPrice(400000);
    pi.setTotalFee(60000);

    Stay rex = buildStay(14L, "Rex", StayStatus.BOOKED);
    rex.setCheckInDate(LocalDate.of(2026, 12, 16));
    rex.setNights(5);
    rex.setTotalPrice(1250000);
    rex.setTotalFee(0);

    when(stayRepository.findById(16L)).thenReturn(Optional.of(pi));
    when(stayRepository.findById(14L)).thenReturn(Optional.of(rex));
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    CompleteStayRequest req = new CompleteStayRequest();
    req.setLoyaltyCode("PAW10");

    Stay completedPi = stayService.completeStay(16L, req);
    Stay completedRex = stayService.completeStay(14L, req);

    assertEquals(40000, completedPi.getDiscount());
    assertEquals(420000, completedPi.getFinalAmount());
    assertEquals(100000, completedRex.getDiscount());
    assertEquals(1150000, completedRex.getFinalAmount());
  }

  @Test
  void completeStay_throws400ForInvalidCodeOrSingleNightPaw10() {
    Stay singleNight = buildStay(13L, "Coco", StayStatus.BOOKED);
    singleNight.setCheckInDate(LocalDate.of(2026, 12, 18));
    singleNight.setNights(1);
    singleNight.setTotalPrice(200000);
    when(stayRepository.findById(13L)).thenReturn(Optional.of(singleNight));

    CompleteStayRequest badCode = new CompleteStayRequest();
    badCode.setLoyaltyCode("WRONG");
    CompleteStayRequest paw10 = new CompleteStayRequest();
    paw10.setLoyaltyCode("PAW10");

    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> stayService.completeStay(13L, badCode)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> stayService.completeStay(13L, paw10)).getStatus());
  }

  @Test
  void completeStay_throws404WhenNotFound_and409ForNonBookedOrFutureCheckIn() {
    Stay cancelled = buildStay(4L, "Kiki", StayStatus.CANCELLED);
    Stay completed = buildStay(5L, "Max", StayStatus.COMPLETED);
    Stay future = buildStay(1L, "Milo", StayStatus.BOOKED);
    future.setCheckInDate(LocalDate.of(2026, 12, 25));

    when(stayRepository.findById(999L)).thenReturn(Optional.empty());
    when(stayRepository.findById(4L)).thenReturn(Optional.of(cancelled));
    when(stayRepository.findById(5L)).thenReturn(Optional.of(completed));
    when(stayRepository.findById(1L)).thenReturn(Optional.of(future));

    assertEquals(HttpStatus.NOT_FOUND,
        assertThrows(ApiException.class, () -> stayService.completeStay(999L, null)).getStatus());
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> stayService.completeStay(4L, null)).getStatus());
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> stayService.completeStay(5L, null)).getStatus());
    assertEquals(HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> stayService.completeStay(1L, null)).getStatus());
  }

  @Test
  void getDailyReport_returnsCapacityAndCompletedTotals() {
    LocalDate date = LocalDate.of(2026, 12, 19);
    Stay s1 = buildStay(18L, "Mochi", StayStatus.COMPLETED);
    s1.setTotalPrice(400000);
    s1.setTotalFee(60000);
    s1.setDiscount(40000);
    s1.setFinalAmount(420000);
    Stay s2 = buildStay(19L, "Bo", StayStatus.COMPLETED);
    s2.setTotalPrice(250000);
    s2.setTotalFee(0);
    s2.setDiscount(0);
    s2.setFinalAmount(250000);

    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(date, KennelType.SMALL, StayStatus.BOOKED))
        .thenReturn(1L);
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(date, KennelType.LARGE, StayStatus.BOOKED))
        .thenReturn(2L);
    when(stayRepository.findByCompletedDateAndStatus(date, StayStatus.COMPLETED))
        .thenReturn(List.of(s1, s2));

    Map<String, Object> report = stayService.getDailyReport("2026-12-19");

    assertEquals("2026-12-19", report.get("date"));
    assertEquals(1L, report.get("smallBooked"));
    assertEquals(2L, report.get("largeBooked"));
    assertEquals(3L, report.get("smallAvailable"));
    assertEquals(2L, report.get("largeAvailable"));
    assertEquals(2, report.get("completedCount"));
    assertEquals(650000, report.get("totalPrice"));
    assertEquals(60000, report.get("totalFee"));
    assertEquals(40000, report.get("totalDiscount"));
    assertEquals(670000, report.get("totalFinalAmount"));
  }

  @Test
  void getDailyReport_throws400WhenMissingOrInvalidDate() {
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> stayService.getDailyReport(null)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> stayService.getDailyReport("2026-02-30")).getStatus());
  }
}
