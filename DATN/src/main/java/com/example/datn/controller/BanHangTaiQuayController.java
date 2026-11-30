package com.example.datn.controller;

import com.example.datn.service.BanHangTaiQuayService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/hoa-don/ban-hang-tai-quay")
@RequiredArgsConstructor
public class BanHangTaiQuayController {
    private final BanHangTaiQuayService service;
    @GetMapping("/san-pham") public Object products() { return service.products(); }
    @GetMapping("/khach-hang") public Object customers(@RequestParam(defaultValue = "") String keyword) { return service.searchCustomers(keyword); }
    @PostMapping("/bao-gia") public Object quote(@RequestBody BanHangTaiQuayService.Request request) { return service.quote(request); }
    @PostMapping("/thanh-toan") public Object checkout(@AuthenticationPrincipal Jwt jwt, @RequestBody BanHangTaiQuayService.Request request) {
        return service.checkout(Integer.valueOf(jwt.getSubject()), request);
    }
    @ExceptionHandler(IllegalArgumentException.class) public ResponseEntity<?> invalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
    }
}
