package com.example.datn.controller;

import com.example.datn.dto.QrThanhToanResponse;
import com.example.datn.service.ThanhToanService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/user/thanh-toan")
@RequiredArgsConstructor
public class ThanhToanController {
    private final ThanhToanService service;

    // Thông tin mã QR và trạng thái thanh toán (trang thanh toán gọi định kỳ để biết đã trả tiền chưa)
    @GetMapping("/{ma}")
    public QrThanhToanResponse thongTin(@AuthenticationPrincipal Jwt jwt, @PathVariable String ma) {
        return service.thongTin(Integer.valueOf(jwt.getSubject()), ma);
    }

    // Chỉ hoạt động khi app.payment.demo=true
    @PostMapping("/{ma}/gia-lap")
    public void giaLap(@AuthenticationPrincipal Jwt jwt, @PathVariable String ma) {
        service.giaLap(Integer.valueOf(jwt.getSubject()), ma);
    }
}