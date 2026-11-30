package com.example.datn.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tính phí vận chuyển theo khoảng cách từ cửa hàng đến địa chỉ giao hàng.
 *
 * Quy trình: địa chỉ -> tọa độ (Nominatim/OpenStreetMap) -> quãng đường lái xe (OSRM) -> phí.
 * Không tính được (mất mạng, không tìm thấy địa chỉ) thì dùng phí cố định app.shipping.fee và báo "tạm tính".
 */
@Service
public class ShippingService {
    private static final Logger log = LoggerFactory.getLogger(ShippingService.class);

    private static final Pattern LAT = Pattern.compile("\"lat\"\\s*:\\s*\"?(-?\\d+(?:\\.\\d+)?)");
    private static final Pattern LON = Pattern.compile("\"lon\"\\s*:\\s*\"?(-?\\d+(?:\\.\\d+)?)");
    private static final Pattern DIST = Pattern.compile("\"distance\"\\s*:\\s*(\\d+(?:\\.\\d+)?)");
    // Photon (GeoJSON): "coordinates":[kinh độ, vĩ độ]
    private static final Pattern PHOTON = Pattern.compile("\"coordinates\"\\s*:\\s*\\[\\s*(-?\\d+(?:\\.\\d+)?)\\s*,\\s*(-?\\d+(?:\\.\\d+)?)");
    private static final Pattern TIEN_TO = Pattern.compile(
            "^(thành phố|tỉnh|phường|xã|thị trấn|đặc khu|quận|huyện|thị xã|tp\\.?)\\s+",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final long NGAN_SACH_MS = 9000;                // tổng thời gian tối đa để tìm một địa chỉ

    private static final long TTL_OK_MS = 24L * 3600 * 1000;      // nhớ kết quả tìm được 24 giờ
    private static final long TTL_FAIL_MS = 10L * 60 * 1000;      // nhớ kết quả không tìm thấy 10 phút
    private static final long NOMINATIM_GAP_MS = 1100;            // Nominatim công cộng: tối đa 1 yêu cầu/giây

    @Value("${app.shipping.fee:30000}")
    private BigDecimal phiCoDinh;
    @Value("${app.shipping.free-from:500000}")
    private BigDecimal freeFrom;
    @Value("${app.shipping.store-lat:21.0285}")
    private double storeLat;
    @Value("${app.shipping.store-lng:105.8542}")
    private double storeLng;
    @Value("${app.shipping.base-km:3}")
    private double baseKm;
    @Value("${app.shipping.base-fee:15000}")
    private BigDecimal baseFee;
    @Value("${app.shipping.per-km:1000}")
    private BigDecimal perKm;
    @Value("${app.shipping.max-fee:50000}")
    private BigDecimal maxFee;
    @Value("${app.shipping.road-factor:1.3}")
    private double roadFactor;
    @Value("${app.shipping.geocode-url:https://nominatim.openstreetmap.org/search}")
    private String geocodeUrl;
    @Value("${app.shipping.photon-url:https://photon.komoot.io/api/}")
    private String photonUrl;
    @Value("${app.shipping.route-url:https://router.project-osrm.org/route/v1/driving}")
    private String routeUrl;
    @Value("${app.shipping.user-agent:DATN-SD024-shop/1.0}")
    private String userAgent;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final ConcurrentHashMap<String, Cached<double[]>> geoCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Cached<Double>> kmCache = new ConcurrentHashMap<>();
    private final Object nominatimLock = new Object();
    private long lastNominatim = 0;

    private record Cached<T>(T value, long time) {
        boolean fresh(long ttl) { return System.currentTimeMillis() - time < ttl; }
    }

    /** Kết quả: phi = số tiền ship; km = quãng đường (null nếu không tính được); tamTinh = đang dùng phí cố định. */
    public record PhiShip(BigDecimal phi, Double km, boolean tamTinh) {}

    public PhiShip tinhPhi(BigDecimal tienHang, String duong, String xaPhuong, String quanHuyen, String tinhThanhPho) {
        if (tienHang.compareTo(freeFrom) >= 0) return new PhiShip(BigDecimal.ZERO, null, false);   // đủ điều kiện miễn phí
        if (blank(tinhThanhPho)) return new PhiShip(phiCoDinh, null, true);                         // chưa có địa chỉ

        double[] diem = layToaDo(duong, xaPhuong, quanHuyen, tinhThanhPho);
        if (diem == null) return new PhiShip(phiCoDinh, null, true);

        double km = quangDuong(diem[0], diem[1]);
        BigDecimal phi = phiTheoKm(km, baseKm, baseFee, perKm, maxFee);
        log.info("Phí vận chuyển đến [{}, {}, {}]: {} km -> {} đ", xaPhuong, quanHuyen, tinhThanhPho,
                String.format(Locale.ROOT, "%.1f", km), phi.toPlainString());
        return new PhiShip(phi, Math.round(km * 10) / 10.0, false);
    }

    /** Công thức phí: giá cơ bản cho {baseKm} km đầu, mỗi km (làm tròn lên) tiếp theo cộng perKm, tối đa maxFee, làm tròn lên 1.000đ. */
    static BigDecimal phiTheoKm(double km, double baseKm, BigDecimal baseFee, BigDecimal perKm, BigDecimal maxFee) {
        BigDecimal phi = baseFee;
        if (km > baseKm) phi = phi.add(perKm.multiply(BigDecimal.valueOf((long) Math.ceil(km - baseKm))));
        if (phi.compareTo(maxFee) > 0) phi = maxFee;
        return phi.divide(BigDecimal.valueOf(1000), 0, RoundingMode.CEILING).multiply(BigDecimal.valueOf(1000));
    }

    // ---------------- Địa chỉ -> tọa độ ----------------

    private double[] layToaDo(String duong, String xa, String quan, String tinh) {
        long han = System.currentTimeMillis() + NGAN_SACH_MS;
        String xaBo = boTienTo(xa), quanBo = boTienTo(quan), tinhBo = boTienTo(tinh);

        // 1) Nominatim: thử từ chi tiết đến sơ lược. OSM thường ghi tên không có tiền tố (Tỉnh/Xã...) nên thử cả hai dạng.
        LinkedHashSet<String> thu = new LinkedHashSet<>();
        thu.add(noi(duong, xaBo, quanBo, tinhBo));      // có số nhà, đường
        thu.add(noi(null, xaBo, quanBo, tinhBo));       // tâm phường/xã
        thu.add(noi(null, xa, quan, tinh));             // tâm phường/xã, giữ tiền tố
        thu.add(noi(null, null, null, tinhBo));         // tâm tỉnh/thành
        for (String q : thu) {
            if (System.currentTimeMillis() > han) break;
            Object kq = timCoCache("nominatim", q);
            if (kq == DICH_VU_LOI) break;                // dịch vụ đang lỗi: sang phương án dự phòng
            if (kq instanceof double[] p) return p;
        }

        // 2) Photon (OpenStreetMap, tìm gần đúng) làm dự phòng khi Nominatim không có tên đơn vị mới sau sáp nhập
        if (!blank(photonUrl)) {
            LinkedHashSet<String> thuP = new LinkedHashSet<>();
            thuP.add(noi(null, xaBo, null, tinhBo));
            thuP.add(noi(null, null, null, tinhBo));
            for (String q : thuP) {
                if (System.currentTimeMillis() > han) break;
                Object kq = timCoCache("photon", q);
                if (kq == DICH_VU_LOI) break;
                if (kq instanceof double[] p) return p;
            }
        }
        log.warn("Không tìm được tọa độ cho địa chỉ [{}, {}, {}], dùng phí cố định", xa, quan, tinh);
        return null;
    }

    private static final Object DICH_VU_LOI = new Object();

    /** Trả về double[] (tìm thấy), null (không có kết quả) hoặc DICH_VU_LOI (không gọi được dịch vụ). Có nhớ kết quả. */
    private Object timCoCache(String nguon, String q) {
        String key = nguon + "|" + q.toLowerCase(Locale.ROOT);
        Cached<double[]> c = geoCache.get(key);
        if (c != null && c.fresh(c.value() != null ? TTL_OK_MS : TTL_FAIL_MS)) return c.value();
        try {
            double[] p = "photon".equals(nguon) ? timPhoton(q + ", Việt Nam") : timToaDo(q + ", Việt Nam");
            log.info("Tìm tọa độ [{}] '{}' -> {}", nguon, q,
                    p == null ? "không có kết quả" : String.format(Locale.ROOT, "%.5f, %.5f", p[0], p[1]));
            geoCache.put(key, new Cached<>(p, System.currentTimeMillis()));
            return p;
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            log.warn("Không gọi được dịch vụ tìm địa chỉ [{}] cho '{}': {}", nguon, q, e.toString());
            return DICH_VU_LOI;
        }
    }

    private double[] timPhoton(String q) throws IOException, InterruptedException {
        String url = photonUrl + (photonUrl.contains("?") ? "&" : "?")
                + "q=" + URLEncoder.encode(q, StandardCharsets.UTF_8)
                + "&limit=1&bbox=102.1,8.4,109.6,23.4";        // giới hạn trong lãnh thổ Việt Nam
        String body = get(url);
        Matcher m = PHOTON.matcher(body);
        if (!m.find()) return null;
        double lng = Double.parseDouble(m.group(1)), lat = Double.parseDouble(m.group(2));
        boolean trongNuoc = lat > 8 && lat < 24.5 && lng > 102 && lng < 110.5;
        return trongNuoc ? new double[]{lat, lng} : null;
    }

    /** Bỏ tiền tố hành chính ("Tỉnh An Giang" -> "An Giang"); tên chỉ gồm số ("Phường 1") thì giữ nguyên. */
    static String boTienTo(String s) {
        if (blank(s)) return s;
        String r = TIEN_TO.matcher(s.trim()).replaceFirst("").trim();
        return r.isEmpty() || r.matches("\\d+") ? s.trim() : r;
    }

    private double[] timToaDo(String q) throws IOException, InterruptedException {
        synchronized (nominatimLock) {                       // giãn cách để không vượt giới hạn của Nominatim
            long cho = NOMINATIM_GAP_MS - (System.currentTimeMillis() - lastNominatim);
            if (cho > 0) Thread.sleep(cho);
            lastNominatim = System.currentTimeMillis();
        }
        String url = geocodeUrl + (geocodeUrl.contains("?") ? "&" : "?")
                + "q=" + URLEncoder.encode(q, StandardCharsets.UTF_8)
                + "&format=jsonv2&limit=1&countrycodes=vn&accept-language=vi";
        String body = get(url);
        Matcher la = LAT.matcher(body), lo = LON.matcher(body);
        if (!la.find() || !lo.find()) return null;
        double lat = Double.parseDouble(la.group(1)), lng = Double.parseDouble(lo.group(1));
        boolean trongNuoc = lat > 8 && lat < 24.5 && lng > 102 && lng < 110.5;   // loại kết quả nằm ngoài Việt Nam
        return trongNuoc ? new double[]{lat, lng} : null;
    }

    // ---------------- Tọa độ -> quãng đường ----------------

    private double quangDuong(double lat, double lng) {
        String key = String.format(Locale.ROOT, "%.4f,%.4f", lat, lng);
        Cached<Double> c = kmCache.get(key);
        if (c != null && c.fresh(TTL_OK_MS)) return c.value();

        double km;
        try {
            String url = routeUrl + String.format(Locale.ROOT, "/%f,%f;%f,%f?overview=false", storeLng, storeLat, lng, lat);
            String body = get(url);
            Matcher m = DIST.matcher(body);
            if (!body.contains("\"Ok\"") || !m.find()) throw new IOException("OSRM không trả về tuyến đường");
            km = Double.parseDouble(m.group(1)) / 1000.0;
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            km = duongChim(storeLat, storeLng, lat, lng) * roadFactor;      // dự phòng: đường chim bay x hệ số
            log.warn("Không tính được tuyến đường, dùng khoảng cách ước lượng {} km: {}", String.format("%.1f", km), e.toString());
            return km;                                                       // ước lượng thì không lưu cache
        }
        kmCache.put(key, new Cached<>(km, System.currentTimeMillis()));
        return km;
    }

    static double duongChim(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1), dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    // ---------------- Tiện ích ----------------

    private String get(String url) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5))
                .header("User-Agent", userAgent).header("Accept", "application/json").GET().build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() != 200) throw new IOException("HTTP " + res.statusCode());
        return res.body();
    }

    private static String noi(String... parts) {
        List<String> ok = new ArrayList<>();
        for (String p : parts) if (!blank(p)) ok.add(p.trim());
        return String.join(", ", ok);
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}