package com.example.datn.dto;

public record DanhMucRequest(
        String maDanhMuc,
        String tenDanhMuc,
        String moTa,
        Boolean trangThai
) {}
