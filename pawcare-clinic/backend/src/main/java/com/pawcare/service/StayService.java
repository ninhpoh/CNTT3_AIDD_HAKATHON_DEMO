package com.pawcare.service;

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
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StayService {
  public static final int MAX_CAPACITY_PER_TYPE = 4;
  public static final int MAX_RESCHEDULE_COUNT = 2;

  private final StayRepository stayRepository;
  private final RescheduleLogRepository rescheduleLogRepository;
  private final String configuredToday;

  public StayService(
      StayRepository stayRepository,
      RescheduleLogRepository rescheduleLogRepository,
      @Value("${pawcare.today:2026-12-20}") String configuredToday) {
    this.stayRepository = stayRepository;
    this.rescheduleLogRepository = rescheduleLogRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  public List<Stay> listStays(String statusFilter, String petNameQuery) {
    List<Stay> stays = stayRepository.findAllByOrderByIdAsc();
    if (statusFilter != null && !statusFilter.trim().isEmpty()) {
      StayStatus targetStatus;
      try {
        targetStatus = StayStatus.valueOf(statusFilter.trim());
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "status must be BOOKED, CANCELLED, or COMPLETED");
      }
      stays = stays.stream().filter(stay -> stay.getStatus() == targetStatus).toList();
    }
    if (petNameQuery != null && !petNameQuery.trim().isEmpty()) {
      String normalizedQuery = petNameQuery.trim().toLowerCase(Locale.ROOT);
      stays = stays.stream()
          .filter(stay -> stay.getPetName() != null
              && stay.getPetName().toLowerCase(Locale.ROOT).contains(normalizedQuery))
          .toList();
    }
    return stays;
  }

  public Stay cancelStay(Long stayId) {
    Stay stay = stayRepository.findById(stayId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled");
    }
    stay.setStatus(StayStatus.CANCELLED);
    return stayRepository.save(stay);
  }

  public Stay createStay(CreateStayRequest request) {
    if (request == null || request.getPetName() == null || request.getPetName().isBlank()
        || request.getOwnerName() == null || request.getOwnerName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "petName and ownerName are required");
    }
    KennelType kennelType;
    try {
      kennelType = KennelType.valueOf(request.getKennelType());
    } catch (Exception ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "kennelType must be SMALL or LARGE");
    }
    LocalDate checkInDate = parseStrictDate(request.getCheckInDate(), "checkInDate");
    if (checkInDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot book a date in the past");
    }
    if (request.getNights() == null || request.getNights() < 1 || request.getNights() > 30) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "nights must be between 1 and 30");
    }
    long usedCapacity = stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        checkInDate, kennelType, StayStatus.BOOKED);
    if (usedCapacity >= MAX_CAPACITY_PER_TYPE) {
      throw new ApiException(HttpStatus.CONFLICT, "No available kennels for this date");
    }

    Stay stay = new Stay();
    stay.setPetName(request.getPetName().trim());
    stay.setOwnerName(request.getOwnerName().trim());
    stay.setKennelType(kennelType);
    stay.setCheckInDate(checkInDate);
    stay.setNights(request.getNights());
    stay.setTotalPrice(kennelType.getPricePerNight() * request.getNights());
    stay.setStatus(StayStatus.BOOKED);
    return stayRepository.save(stay);
  }

  public List<RescheduleLog> getRescheduleHistory(Long stayId) {
    if (!stayRepository.existsById(stayId)) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Stay not found");
    }
    return rescheduleLogRepository.findByStayIdOrderByIdAsc(stayId);
  }

  @Transactional
  public Map<String, Object> rescheduleStay(Long stayId, String rawNewDate) {
    LocalDate newDate = parseStrictDate(rawNewDate, "newDate");
    LocalDate today = getToday();
    if (newDate.isBefore(today)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot reschedule to a date in the past");
    }

    Stay stay = stayRepository.findById(stayId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be rescheduled");
    }
    if (newDate.equals(stay.getCheckInDate())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate must differ from current checkInDate");
    }
    if (stay.getRescheduleCount() >= MAX_RESCHEDULE_COUNT) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum reschedule limit (2) reached");
    }

    long daysBefore = ChronoUnit.DAYS.between(today, stay.getCheckInDate());
    if (daysBefore < 0) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot reschedule a stay whose check-in date has passed");
    }

    long usedCapacity = stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        newDate, stay.getKennelType(), StayStatus.BOOKED);
    if (usedCapacity >= MAX_CAPACITY_PER_TYPE) {
      throw new ApiException(HttpStatus.CONFLICT, "No available kennels of this type on the new date");
    }

    LocalDate oldDate = stay.getCheckInDate();
    int fee = calculateRescheduleFee(stay.getTotalPrice(), daysBefore);
    stay.setCheckInDate(newDate);
    stay.setRescheduleCount(stay.getRescheduleCount() + 1);
    stay.setTotalFee(stay.getTotalFee() + fee);
    Stay savedStay = stayRepository.save(stay);

    RescheduleLog log = new RescheduleLog();
    log.setStayId(stayId);
    log.setOldDate(oldDate);
    log.setNewDate(newDate);
    log.setDaysBefore((int) daysBefore);
    log.setFee(fee);
    log.setCreatedAt(today);
    rescheduleLogRepository.save(log);

    List<RescheduleLog> history = rescheduleLogRepository.findByStayIdOrderByIdAsc(stayId);
    return Map.of("stay", savedStay, "fee", fee, "history", history);
  }

  private int calculateRescheduleFee(int totalPrice, long daysBefore) {
    if (daysBefore >= 3) {
      return 0;
    }
    if (daysBefore >= 1) {
      return (int) Math.round(totalPrice * 0.15);
    }
    return (int) Math.round(totalPrice * 0.30);
  }

  @Transactional
  public Stay completeStay(Long stayId, CompleteStayRequest request) {
    Stay stay = stayRepository.findById(stayId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be completed");
    }
    LocalDate today = getToday();
    if (stay.getCheckInDate().isAfter(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot complete a stay before check-in date");
    }

    int discount = calculateLoyaltyDiscount(stay, request != null ? request.getLoyaltyCode() : null);
    int finalAmount = stay.getTotalPrice() + stay.getTotalFee() - discount;

    stay.setStatus(StayStatus.COMPLETED);
    stay.setDiscount(discount);
    stay.setFinalAmount(finalAmount);
    stay.setCompletedDate(today);
    return stayRepository.save(stay);
  }

  private int calculateLoyaltyDiscount(Stay stay, String rawLoyaltyCode) {
    if (rawLoyaltyCode == null || rawLoyaltyCode.trim().isEmpty()) {
      return 0;
    }
    String code = rawLoyaltyCode.trim();
    if (!"PAW10".equalsIgnoreCase(code)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid loyaltyCode");
    }
    if (stay.getNights() < 2) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "PAW10 requires at least 2 nights");
    }
    int rawDiscount = (int) Math.round(stay.getTotalPrice() * 0.10);
    return Math.min(rawDiscount, 100000);
  }

  public Map<String, Object> getDailyReport(String rawDate) {
    LocalDate date = parseStrictDate(rawDate, "date");
    long smallBooked = stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        date, KennelType.SMALL, StayStatus.BOOKED);
    long largeBooked = stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        date, KennelType.LARGE, StayStatus.BOOKED);
    long smallAvailable = Math.max(0, MAX_CAPACITY_PER_TYPE - smallBooked);
    long largeAvailable = Math.max(0, MAX_CAPACITY_PER_TYPE - largeBooked);

    List<Stay> completedStays = stayRepository.findByCompletedDateAndStatus(date, StayStatus.COMPLETED);
    int completedCount = completedStays.size();
    int totalPrice = completedStays.stream().mapToInt(Stay::getTotalPrice).sum();
    int totalFee = completedStays.stream().mapToInt(Stay::getTotalFee).sum();
    int totalDiscount = completedStays.stream().mapToInt(Stay::getDiscount).sum();
    int totalFinalAmount = completedStays.stream().mapToInt(Stay::getFinalAmount).sum();

    Map<String, Object> report = new LinkedHashMap<>();
    report.put("date", date.toString());
    report.put("capacityPerType", MAX_CAPACITY_PER_TYPE);
    report.put("smallBooked", smallBooked);
    report.put("largeBooked", largeBooked);
    report.put("smallAvailable", smallAvailable);
    report.put("largeAvailable", largeAvailable);
    report.put("completedCount", completedCount);
    report.put("totalPrice", totalPrice);
    report.put("totalFee", totalFee);
    report.put("totalDiscount", totalDiscount);
    report.put("totalFinalAmount", totalFinalAmount);
    return report;
  }
}
