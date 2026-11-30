package com.example.datn.dto;

import java.math.BigDecimal;

public record QrThanhToanResponse(
        String maHoaDon,
        BigDecimal soTien,
        String nganHang,
        String soTaiKhoan,
        String chuTaiKhoan,
        String noiDung,
        String qrUrl,
        String trangThaiThanhToan,
        boolean daThanhToan,
        boolean daHuy,
        long conLaiGiay,
        boolean choPhepGiaLap
) {}