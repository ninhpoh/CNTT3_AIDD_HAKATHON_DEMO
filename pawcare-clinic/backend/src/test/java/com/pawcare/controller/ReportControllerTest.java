package com.pawcare.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pawcare.exception.ApiException;
import com.pawcare.exception.GlobalExceptionHandler;
import com.pawcare.service.StayService;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ReportController.class)
@Import(GlobalExceptionHandler.class)
class ReportControllerTest {
  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private StayService stayService;

  @Test
  void getDailyReport_returns200ForValidDate() throws Exception {
    when(stayService.getDailyReport("2026-12-19")).thenReturn(Map.of(
        "date", "2026-12-19",
        "smallBooked", 1L,
        "largeBooked", 1L,
        "smallAvailable", 3L,
        "largeAvailable", 3L,
        "completedCount", 2,
        "totalPrice", 650000,
        "totalFee", 60000,
        "totalDiscount", 40000,
        "totalFinalAmount", 670000
    ));

    mockMvc.perform(get("/api/reports/daily").param("date", "2026-12-19"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completedCount").value(2))
        .andExpect(jsonPath("$.totalFinalAmount").value(670000));
  }

  @Test
  void getDailyReport_returns400WhenDateMissingOrInvalid() throws Exception {
    when(stayService.getDailyReport(null))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "date must be a valid YYYY-MM-DD date"));

    mockMvc.perform(get("/api/reports/daily"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
  }
}
