package com.example.datn.controller;

import com.example.datn.dto.SepayWebhookRequest;
import com.example.datn.service.ThanhToanService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

// Nằm dưới /api/public/** nên không cần JWT; được bảo vệ bằng khóa SePay trong header Authorization
@RestController
@RequestMapping("/api/public/thanh-toan")
@RequiredArgsConstructor
public class SepayWebhookController {
    private final ThanhToanService service;

    @PostMapping("/sepay")
    public ResponseEntity<Map<String, Object>> sepay(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody SepayWebhookRequest body) {
        if (!service.khoaHopLe(authorization)) {
            return ResponseEntity.status(401).body(Map.of("success", false));
        }
        service.xuLyWebhook(body);
        return ResponseEntity.ok(Map.of("success", true));   // SePay cần HTTP 200 + success=true để không gọi lại
    }
}