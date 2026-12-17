package com.pawcare.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.pawcare.dto.CreateStayRequest;
import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
import com.pawcare.repository.StayRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class StayServiceTest {
  @Mock
  private StayRepository stayRepository;

  private StayService stayService;

  @BeforeEach
  void setUp() {
    stayService = new StayService(stayRepository, "2026-12-20");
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
}
