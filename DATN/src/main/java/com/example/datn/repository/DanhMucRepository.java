package com.example.datn.repository;

import com.example.datn.entity.DanhMuc;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DanhMucRepository extends JpaRepository<DanhMuc, Integer> {
    boolean existsByMaDanhMucIgnoreCase(String maDanhMuc);
    boolean existsByMaDanhMucIgnoreCaseAndIdNot(String maDanhMuc, Integer id);
    boolean existsByTenDanhMucIgnoreCase(String tenDanhMuc);
    boolean existsByTenDanhMucIgnoreCaseAndIdNot(String tenDanhMuc, Integer id);
}
