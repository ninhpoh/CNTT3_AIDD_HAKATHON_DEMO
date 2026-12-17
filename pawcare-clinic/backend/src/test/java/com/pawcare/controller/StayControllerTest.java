package com.pawcare.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pawcare.exception.ApiException;
import com.pawcare.exception.GlobalExceptionHandler;
import com.pawcare.model.KennelType;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
import com.pawcare.service.StayService;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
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
}
