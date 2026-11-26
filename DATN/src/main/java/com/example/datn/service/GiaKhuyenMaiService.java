package com.example.datn.service;

import com.example.datn.entity.KhuyenMai;
import com.example.datn.entity.SanPhamChiTiet;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/** Quy đổi giá bán hiện tại sang giá thanh toán khi biến thể thuộc một đợt khuyến mãi hợp lệ.
 * Không ghi giá khuyến mãi ngược vào SanPhamChiTiet.giaBan.
 */
public final class GiaKhuyenMaiService {
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private GiaKhuyenMaiService() {}

    public static boolean dangApDung(KhuyenMai km, LocalDate today) {
        return km != null
                && Boolean.TRUE.equals(km.getTrangThai())
                && km.getNgayBatDau() != null
                && km.getNgayKetThuc() != null
                && !today.isBefore(km.getNgayBatDau())
                && !today.isAfter(km.getNgayKetThuc())
                && km.getPhanTramGiam() != null
                && km.getPhanTramGiam().compareTo(BigDecimal.ZERO) > 0;
    }

    public static BigDecimal giaSauKhuyenMai(SanPhamChiTiet variant, LocalDate today) {
        BigDecimal giaBanHienTai = variant.getGiaBan() == null ? BigDecimal.ZERO : variant.getGiaBan();
        KhuyenMai km = variant.getKhuyenMai();
        if (!dangApDung(km, today)) return giaBanHienTai;

        BigDecimal tienGiam = giaBanHienTai.multiply(km.getPhanTramGiam())
                .divide(ONE_HUNDRED, 0, RoundingMode.HALF_UP);
        return giaBanHienTai.subtract(tienGiam).max(BigDecimal.ZERO);
    }
}
