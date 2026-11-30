package com.example.datn.dto;

import java.math.BigDecimal;

public record BaoGiaResponse(
        BigDecimal tienTruocGiam,
        BigDecimal tienGiam,
        BigDecimal phiGiaoHang,
        BigDecimal tongTien,
        String maGiamGia,
        Double khoangCachKm,      // quãng đường từ cửa hàng (null nếu chưa tính được hoặc được miễn phí)
        boolean phiTamTinh        // true: đang dùng phí cố định vì chưa có địa chỉ hoặc không tính được khoảng cách
) {}