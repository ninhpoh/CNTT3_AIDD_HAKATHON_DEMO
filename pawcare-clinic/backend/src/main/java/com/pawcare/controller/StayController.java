package com.pawcare.controller;

import com.pawcare.dto.CompleteStayRequest;
import com.pawcare.dto.CreateStayRequest;
import com.pawcare.dto.RescheduleStayRequest;
import com.pawcare.model.RescheduleLog;
import com.pawcare.model.Stay;
import com.pawcare.service.StayService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/stays")
public class StayController {
  private final StayService stayService;

  public StayController(StayService stayService) {
    this.stayService = stayService;
  }

  @GetMapping
  public Map<String, List<Stay>> listStays(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String q) {
    return Map.of("stays", stayService.listStays(status, q));
  }

  @PostMapping
  public ResponseEntity<Map<String, Stay>> createStay(@RequestBody CreateStayRequest request) {
    Stay created = stayService.createStay(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("stay", created));
  }

  @PostMapping("/{id}/cancel")
  public Map<String, Stay> cancelStay(@PathVariable Long id) {
    return Map.of("stay", stayService.cancelStay(id));
  }

  @PostMapping("/{id}/reschedule")
  public Map<String, Object> rescheduleStay(
      @PathVariable Long id,
      @RequestBody(required = false) RescheduleStayRequest request) {
    return stayService.rescheduleStay(id, request != null ? request.getNewDate() : null);
  }

  @GetMapping("/{id}/reschedules")
  public Map<String, List<RescheduleLog>> getRescheduleHistory(@PathVariable Long id) {
    return Map.of("history", stayService.getRescheduleHistory(id));
  }

  @PostMapping("/{id}/complete")
  public Map<String, Stay> completeStay(
      @PathVariable Long id,
      @RequestBody(required = false) CompleteStayRequest request) {
    return Map.of("stay", stayService.completeStay(id, request));
  }
}
