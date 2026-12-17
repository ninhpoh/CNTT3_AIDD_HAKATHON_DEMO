package com.pawcare.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pawcare.exception.ApiException;
import com.pawcare.exception.GlobalExceptionHandler;
import com.pawcare.model.KennelType;
import com.pawcare.model.RescheduleLog;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
import com.pawcare.service.StayService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(StayController.class)
@Import(GlobalExceptionHandler.class)
class StayControllerTest {
  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private StayService stayService;

  @Test
  void listStays_returns400ForUnknownStatus() throws Exception {
    when(stayService.listStays("UNKNOWN", null))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "status must be BOOKED, CANCELLED, or COMPLETED"));

    mockMvc.perform(get("/api/stays").param("status", "UNKNOWN"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
  }

  @Test
  void listStays_returns200WithQueryAndStatus() throws Exception {
    Stay milo = new Stay();
    milo.setId(1L);
    milo.setPetName("Milo");
    milo.setOwnerName("Nguyen Minh Anh");
    milo.setKennelType(KennelType.SMALL);
    milo.setCheckInDate(LocalDate.of(2026, 12, 25));
    milo.setNights(2);
    milo.setTotalPrice(400000);
    milo.setStatus(StayStatus.BOOKED);

    when(stayService.listStays("BOOKED", " milo ")).thenReturn(List.of(milo));

    mockMvc.perform(get("/api/stays").param("status", "BOOKED").param("q", " milo "))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stays[0].petName").value("Milo"));
  }

  @Test
  void cancelStay_returns200WhenBooked() throws Exception {
    Stay cancelled = new Stay();
    cancelled.setId(1L);
    cancelled.setPetName("Milo");
    cancelled.setStatus(StayStatus.CANCELLED);

    when(stayService.cancelStay(1L)).thenReturn(cancelled);

    mockMvc.perform(post("/api/stays/1/cancel"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stay.status").value("CANCELLED"));
  }

  @Test
  void cancelStay_returns404WhenMissing() throws Exception {
    when(stayService.cancelStay(999L))
        .thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));

    mockMvc.perform(post("/api/stays/999/cancel"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").value("Stay not found"));
  }

  @Test
  void cancelStay_returns409WhenNotBooked() throws Exception {
    when(stayService.cancelStay(4L))
        .thenThrow(new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled"));

    mockMvc.perform(post("/api/stays/4/cancel"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value("Only BOOKED stays can be cancelled"));
  }

  @Test
  void rescheduleStay_returns200WithStayFeeAndHistory() throws Exception {
    Stay updated = new Stay();
    updated.setId(2L);
    updated.setCheckInDate(LocalDate.of(2026, 12, 29));
    updated.setRescheduleCount(1);
    updated.setTotalFee(90000);

    RescheduleLog log = new RescheduleLog();
    log.setId(1L);
    log.setStayId(2L);
    log.setFee(90000);

    when(stayService.rescheduleStay(2L, "2026-12-29"))
        .thenReturn(Map.of("stay", updated, "fee", 90000, "history", List.of(log)));

    mockMvc.perform(post("/api/stays/2/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newDate\":\"2026-12-29\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(90000))
        .andExpect(jsonPath("$.stay.rescheduleCount").value(1))
        .andExpect(jsonPath("$.history[0].fee").value(90000));
  }

  @Test
  void rescheduleStay_returns400_404_409() throws Exception {
    when(stayService.rescheduleStay(1L, "2026-12-19"))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "Cannot reschedule to a date in the past"));
    when(stayService.rescheduleStay(999L, "2026-12-29"))
        .thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));
    when(stayService.rescheduleStay(10L, "2026-12-29"))
        .thenThrow(new ApiException(HttpStatus.CONFLICT, "Maximum reschedule limit (2) reached"));

    mockMvc.perform(post("/api/stays/1/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newDate\":\"2026-12-19\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());

    mockMvc.perform(post("/api/stays/999/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newDate\":\"2026-12-29\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").exists());

    mockMvc.perform(post("/api/stays/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newDate\":\"2026-12-29\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").exists());
  }

  @Test
  void getRescheduleHistory_returns200() throws Exception {
    RescheduleLog log = new RescheduleLog();
    log.setId(1L);
    log.setStayId(2L);
    log.setOldDate(LocalDate.of(2026, 12, 22));
    log.setNewDate(LocalDate.of(2026, 12, 29));
    log.setDaysBefore(2);
    log.setFee(90000);
    log.setCreatedAt(LocalDate.of(2026, 12, 20));

    when(stayService.getRescheduleHistory(2L)).thenReturn(List.of(log));

    mockMvc.perform(get("/api/stays/2/reschedules"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.history[0].daysBefore").value(2));
  }

  @Test
  void completeStay_returns200And400_404_409() throws Exception {
    Stay completed = new Stay();
    completed.setId(16L);
    completed.setStatus(StayStatus.COMPLETED);
    completed.setDiscount(40000);
    completed.setFinalAmount(420000);

    when(stayService.completeStay(eq(16L), any())).thenReturn(completed);
    when(stayService.completeStay(eq(13L), any()))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "PAW10 requires at least 2 nights"));
    when(stayService.completeStay(eq(999L), any()))
        .thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));
    when(stayService.completeStay(eq(1L), any()))
        .thenThrow(new ApiException(HttpStatus.CONFLICT, "Cannot complete a stay before check-in date"));

    mockMvc.perform(post("/api/stays/16/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"loyaltyCode\":\"PAW10\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stay.status").value("COMPLETED"))
        .andExpect(jsonPath("$.stay.finalAmount").value(420000));

    mockMvc.perform(post("/api/stays/13/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"loyaltyCode\":\"PAW10\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());

    mockMvc.perform(post("/api/stays/999/complete"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").exists());

    mockMvc.perform(post("/api/stays/1/complete"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").exists());
  }
}
