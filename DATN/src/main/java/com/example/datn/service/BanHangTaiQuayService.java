package com.example.datn.service;

import com.example.datn.entity.*;
import com.example.datn.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
public class BanHangTaiQuayService {
    private final SanPhamChiTietRepository variants;
    private final HoaDonRepository orders;
    private final HoaDonChiTietRepository details;
    private final GiamGiaRepository vouchers;
    private final KhachHangRepository customers;
    private final GiamGiaService discountService;
    private final EntityManager em;

    public record Product(Integer id, String ma, String maSP, String ten, String danhMuc, String thuongHieu,
                          String mau, String size, String anh, int ton, BigDecimal gia, BigDecimal giaGoc) {}
    public record Customer(Integer id, String ten, String sdt) {}
    public record Item(Integer id, Integer qty) {}
    public record Request(List<Item> items, Integer customerId, String voucher, String method,
                          BigDecimal received, BigDecimal expectedTotal, String requestId, String transferRef) {}
    public record Voucher(String code, String name, BigDecimal discount) {}
    public record Quote(BigDecimal subtotal, BigDecimal discount, BigDecimal total, List<Voucher> vouchers) {}
    public record Receipt(Integer id, String code, BigDecimal total) {}
    private record Line(SanPhamChiTiet variant, int qty, BigDecimal price) {}
    private record Calculation(List<Line> lines, Quote quote, GiamGia voucher) {}

    @Transactional(readOnly = true)
    public List<Product> products() {
        LocalDate today = LocalDate.now();
        return variants.findAllActive().stream().map(v -> new Product(v.getId(), v.getMaAoChiTiet(),
                v.getSanPham().getMaAo(), v.getSanPham().getTenAo(),
                v.getSanPham().getDanhMuc() == null ? "" : v.getSanPham().getDanhMuc().getTenDanhMuc(),
                v.getSanPham().getThuongHieu() == null ? "" : v.getSanPham().getThuongHieu().getTenThuongHieu(),
                v.getMauSac().getTenMau(), v.getKichThuoc().getTenKichThuoc(), v.getAnhUrl(),
                v.getSoLuong() == null ? 0 : v.getSoLuong(), GiaKhuyenMaiService.giaSauKhuyenMai(v, today), v.getGiaBan())).toList();
    }

    @Transactional(readOnly = true)
    public List<Customer> searchCustomers(String keyword) {
        String key = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        if (key.length() < 2) return List.of();
        return em.createQuery("select k from KhachHang k where k.trangThai = true and (lower(k.hoVaTen) like :key or k.soDienThoai like :key or lower(k.maKhachHang) like :key) order by k.id desc", KhachHang.class)
                .setParameter("key", "%" + key + "%").setMaxResults(25).getResultList().stream()
                .map(k -> new Customer(k.getId(), k.getHoVaTen(), k.getSoDienThoai())).toList();
    }

    @Transactional(readOnly = true)
    public Quote quote(Request request) { return calculate(request).quote(); }

    private Calculation calculate(Request r) {
        if (r == null || r.items() == null || r.items().isEmpty() || r.items().size() > 200)
            throw new IllegalArgumentException("Giỏ hàng trống hoặc quá nhiều dòng sản phẩm");
        Map<Integer, Integer> quantities = new TreeMap<>();
        for (Item i : r.items()) {
            if (i == null || i.id() == null || i.qty() == null || i.qty() < 1 || i.qty() > 99)
                throw new IllegalArgumentException("Số lượng sản phẩm không hợp lệ");
            if (quantities.merge(i.id(), i.qty(), Integer::sum) > 99)
                throw new IllegalArgumentException("Mỗi biến thể tối đa 99 sản phẩm");
        }
        LocalDate today = LocalDate.now();
        List<Line> lines = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (var e : quantities.entrySet()) {
            SanPhamChiTiet v = variants.findById(e.getKey()).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy biến thể"));
            if (!Boolean.TRUE.equals(v.getTrangThai()) || !Boolean.TRUE.equals(v.getSanPham().getTrangThai()) || v.getSoLuong() == null || v.getSoLuong() < e.getValue())
                throw new IllegalArgumentException("Không đủ tồn kho hoặc ngừng bán: " + v.getMaAoChiTiet());
            BigDecimal price = GiaKhuyenMaiService.giaSauKhuyenMai(v, today).setScale(2, RoundingMode.HALF_UP);
            if (price.signum() < 0 || v.getGiaBan() == null) throw new IllegalArgumentException("Giá bán không hợp lệ");
            lines.add(new Line(v, e.getValue(), price));
            subtotal = subtotal.add(price.multiply(BigDecimal.valueOf(e.getValue())));
        }
        final BigDecimal base = subtotal;
        List<GiamGia> available = vouchers.findAvailableVouchers(base, today);
        List<Voucher> options = available.stream().map(g -> new Voucher(g.getMaGiamGia(), g.getTenGiamGia(), discountService.calculateDiscountAmount(g, base))).toList();
        GiamGia selected = null;
        if (r.voucher() != null && !r.voucher().isBlank()) {
            selected = available.stream().filter(g -> g.getMaGiamGia().equalsIgnoreCase(r.voucher().trim())).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Phiếu giảm giá không còn đủ điều kiện"));
        }
        BigDecimal discount = selected == null ? BigDecimal.ZERO : discountService.calculateDiscountAmount(selected, base);
        return new Calculation(lines, new Quote(base, discount, base.subtract(discount), options), selected);
    }

    @Transactional
    public Receipt checkout(Integer staffId, Request r) {
        if (r == null || r.requestId() == null || !r.requestId().matches("[a-f0-9]{16}"))
            throw new IllegalArgumentException("Mã yêu cầu không hợp lệ");
        // Serialize retries by the same authenticated cashier; the code stays stable for a draft.
        NhanVien staff = em.find(NhanVien.class, staffId, LockModeType.PESSIMISTIC_WRITE);
        if (staff == null || !Boolean.TRUE.equals(staff.getTrangThai())) throw new IllegalArgumentException("Nhân viên không hợp lệ");
        String code = "POS" + r.requestId();
        List<HoaDon> existing = em.createQuery("select h from HoaDon h where h.maHoaDon = :code", HoaDon.class).setParameter("code", code).setMaxResults(1).getResultList();
        if (!existing.isEmpty()) {
            HoaDon old = existing.get(0);
            if (old.getNhanVien() == null || !staffId.equals(old.getNhanVien().getId()) || !"Tại quầy".equals(old.getHinhThucMuaHang()))
                throw new IllegalArgumentException("Mã yêu cầu bị trùng");
            return new Receipt(old.getId(), old.getMaHoaDon(), old.getTongTien());
        }
        Calculation c = calculate(r);
        Quote q = c.quote();
        if (r.expectedTotal() == null || q.total().compareTo(r.expectedTotal()) != 0)
            throw new IllegalArgumentException("Giá đã thay đổi. Vui lòng báo giá lại trước khi thanh toán");
        boolean cash = "Tiền mặt".equals(r.method());
        if (!cash && !"Chuyển khoản".equals(r.method())) throw new IllegalArgumentException("Phương thức thanh toán không hợp lệ");
        if (cash && (r.received() == null || r.received().compareTo(q.total()) < 0)) throw new IllegalArgumentException("Tiền khách đưa chưa đủ");
        if (!cash && (r.transferRef() == null || r.transferRef().isBlank() || r.transferRef().length() > 50))
            throw new IllegalArgumentException("Nhập mã giao dịch chuyển khoản đã đối soát (tối đa 50 ký tự)");
        KhachHang customer = r.customerId() == null ? null : customers.findById(r.customerId()).filter(k -> Boolean.TRUE.equals(k.getTrangThai())).orElseThrow(() -> new IllegalArgumentException("Khách hàng không hợp lệ"));
        for (Line l : c.lines()) if (variants.tryDeduct(l.variant().getId(), l.qty()) != 1)
            throw new IllegalArgumentException("Tồn kho vừa thay đổi: " + l.variant().getMaAoChiTiet());
        if (c.voucher() != null && vouchers.tryUse(c.voucher().getId()) != 1)
            throw new IllegalArgumentException("Phiếu giảm giá vừa hết lượt");
        HoaDon h = new HoaDon();
        h.setMaHoaDon(code); h.setNhanVien(staff); h.setKhachHang(customer); h.setGiamGia(c.voucher());
        h.setTenNguoiNhan(customer == null ? "Khách lẻ" : customer.getHoVaTen());
        h.setSdtNguoiNhan(
                customer == null || customer.getSoDienThoai() == null
                        ? ""
                        : customer.getSoDienThoai()
        );
        h.setDiaChiGiaoHang("Nhận hàng tại quầy"); h.setHinhThucMuaHang("Tại quầy");
        h.setPhuongThucThanhToan(r.method()); h.setTrangThaiThanhToan("Đã thanh toán");
        h.setMaGiaoDich(cash ? null : r.transferRef().trim());
        h.setTienTruocGiam(q.subtotal()); h.setTienGiamGia(q.discount()); h.setPhiGiaoHang(BigDecimal.ZERO); h.setTongTien(q.total());
        h.setTrangThai(HoaDonAdminService.DA_HOAN_THANH); h.setGhiChu("Thanh toán tại quầy");
        orders.save(h);
        for (Line l : c.lines()) {
            HoaDonChiTiet d = new HoaDonChiTiet(); d.setHoaDon(h); d.setSanPhamChiTiet(l.variant()); d.setSoLuong(l.qty()); d.setDonGia(l.price()); details.save(d);
        }
        return new Receipt(h.getId(), h.getMaHoaDon(), q.total());
    }
}
