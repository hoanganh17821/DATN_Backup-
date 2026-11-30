package com.example.datn.controller;

import com.example.datn.dto.DanhMucAdminResponse;
import com.example.datn.dto.DanhMucRequest;
import com.example.datn.service.DanhMucAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/quan-ly-danh-muc")
@RequiredArgsConstructor
public class QuanLyDanhMucController {
    private final DanhMucAdminService service;

    @GetMapping
    public List<DanhMucAdminResponse> all() {
        return service.all();
    }

    @PostMapping
    public DanhMucAdminResponse create(@RequestBody DanhMucRequest input) {
        return service.create(input);
    }

    @PutMapping("/{id}")
    public DanhMucAdminResponse update(@PathVariable Integer id, @RequestBody DanhMucRequest input) {
        return service.update(id, input);
    }
}
