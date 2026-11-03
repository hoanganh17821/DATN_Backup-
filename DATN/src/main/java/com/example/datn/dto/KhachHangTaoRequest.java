package com.example.datn.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;

public record KhachHangTaoRequest(
        @NotBlank(message = "Nhập họ và tên") @Size(max = 100) String hoVaTen,
        @NotBlank(message = "Nhập tên tài khoản") @Size(max = 120) String tenTaiKhoan,
        @NotBlank(message = "Nhập mật khẩu") @Size(min = 6, max = 72, message = "Mật khẩu từ 6 đến 72 ký tự") String matKhau,
        @NotBlank(message = "Nhập email") @Email(message = "Email không hợp lệ") @Size(max = 120) String email,
        @NotBlank(message = "Nhập số điện thoại")
        @Pattern(regexp = "^(0|\\+84)\\d{9}$", message = "Số điện thoại không hợp lệ") String soDienThoai,
        @Past(message = "Ngày sinh phải ở quá khứ") LocalDate ngaySinh,
        @Pattern(regexp = "Nam|Nữ|Khác", message = "Giới tính không hợp lệ") String gioiTinh,
        @NotNull(message = "Vui lòng nhập địa chỉ nhận hàng") @Valid DiaChiRequest diaChi
) {}
