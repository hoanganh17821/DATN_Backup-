package com.example.datn.service;

import com.example.datn.dto.DanhMucAdminResponse;
import com.example.datn.dto.DanhMucRequest;
import com.example.datn.entity.DanhMuc;
import com.example.datn.repository.DanhMucRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DanhMucAdminService {
    private final DanhMucRepository repository;

    @Transactional(readOnly = true)
    public List<DanhMucAdminResponse> all() {
        return repository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional
    public DanhMucAdminResponse create(DanhMucRequest input) {
        validate(input);
        String ma = input.maDanhMuc().trim();
        String ten = input.tenDanhMuc().trim();
        if (repository.existsByMaDanhMucIgnoreCase(ma)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Mã danh mục đã tồn tại");
        }
        if (repository.existsByTenDanhMucIgnoreCase(ten)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tên danh mục đã tồn tại");
        }

        DanhMuc item = new DanhMuc();
        apply(item, input);
        return toResponse(repository.save(item));
    }

    @Transactional
    public DanhMucAdminResponse update(Integer id, DanhMucRequest input) {
        validate(input);
        DanhMuc item = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy danh mục"));
        String ma = input.maDanhMuc().trim();
        String ten = input.tenDanhMuc().trim();
        if (repository.existsByMaDanhMucIgnoreCaseAndIdNot(ma, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Mã danh mục đã tồn tại");
        }
        if (repository.existsByTenDanhMucIgnoreCaseAndIdNot(ten, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tên danh mục đã tồn tại");
        }

        apply(item, input);
        return toResponse(repository.save(item));
    }

    private void validate(DanhMucRequest input) {
        if (input == null || input.maDanhMuc() == null || input.maDanhMuc().isBlank()
                || input.tenDanhMuc() == null || input.tenDanhMuc().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã và tên danh mục không được để trống");
        }
        if (input.maDanhMuc().trim().length() > 20) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã danh mục không được vượt quá 20 ký tự");
        }
        if (input.tenDanhMuc().trim().length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tên danh mục không được vượt quá 100 ký tự");
        }
        if (input.moTa() != null && input.moTa().length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mô tả không được vượt quá 255 ký tự");
        }
    }

    private void apply(DanhMuc item, DanhMucRequest input) {
        item.setMaDanhMuc(input.maDanhMuc().trim());
        item.setTenDanhMuc(input.tenDanhMuc().trim());
        item.setMoTa(input.moTa() == null ? null : input.moTa().trim());
        item.setTrangThai(input.trangThai() == null ? true : input.trangThai());
    }

    private DanhMucAdminResponse toResponse(DanhMuc item) {
        return new DanhMucAdminResponse(
                item.getId(), item.getMaDanhMuc(), item.getTenDanhMuc(), item.getMoTa(), item.getTrangThai()
        );
    }
}
