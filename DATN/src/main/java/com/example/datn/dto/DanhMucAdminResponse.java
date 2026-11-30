package com.example.datn.dto;

public record DanhMucAdminResponse(
        Integer id,
        String maDanhMuc,
        String tenDanhMuc,
        String moTa,
        Boolean trangThai
) {}
