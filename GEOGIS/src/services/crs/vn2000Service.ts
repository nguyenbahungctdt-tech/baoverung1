import type { Geometry, Position } from 'geojson';
import type { GisFeature, GisFeatureCollection, Vn2000LayerMeta } from '../../types/gis';

/**
 * Hệ quy chiếu và Hệ tọa độ Quốc gia VN-2000 <-> WGS84
 * Tham số chuyển đổi 7 tham số Helmert 3D theo Quyết định 05/2007/QĐ-BTNMT ngày 27/02/2007
 * của Bộ Tài nguyên và Môi trường (cùng công thức chuẩn từ GlobalFunctionDoitoado.js - GIS_BANCUOI)
 * kết hợp phép chiếu Transverse Mercator chuỗi bậc 8 theo EPSG Guidance Note 7-2.
 */

export interface DatumShiftParams {
  dx: number;
  dy: number;
  dz: number;
  /** Arc-seconds (theo quy ước Coordinate Frame / Position Vector của GlobalFunctionDoitoado.js) */
  wxArcsec: number;
  wyArcsec: number;
  wzArcsec: number;
  scalePpm: number;
  is7Param: boolean;
}

export type Vn2000PresetGroup = '3deg_after' | '3deg_before' | '6deg_common';

export interface Vn2000Preset {
  id: string;
  province: string;
  centralMeridian: number;
  meridianDms: string;
  zoneDegrees: 3 | 6;
  group: Vn2000PresetGroup;
  subLabel?: string;
}

const WGS84_A = 6378137.0;
const WGS84_INV_F = 298.257223563;
const WGS84_F = 1.0 / WGS84_INV_F;
const WGS84_B = WGS84_A * (1.0 - WGS84_F);
const WGS84_E2 = 2.0 * WGS84_F - WGS84_F * WGS84_F;
const WGS84_EP2 = WGS84_E2 / (1.0 - WGS84_E2);

const FALSE_EASTING = 500000.0;
const FALSE_NORTHING = 0.0;

/**
 * Bộ 7 tham số chuẩn QĐ 05/2007/QĐ-BTNMT (khớp chính xác GlobalFunctionDoitoado.js)
 */
export const DEFAULT_VN2000_SHIFT: DatumShiftParams = {
  dx: -191.90441429,
  dy: -39.30318279,
  dz: -111.45032835,
  wxArcsec: -0.00928836,
  wyArcsec: 0.01975479,
  wzArcsec: -0.00427372,
  scalePpm: 0.252906278,
  is7Param: true,
};

/**
 * Danh mục đầy đủ Kinh tuyến trục VN-2000 chia thành 3 nhóm chuẩn nghiệp vụ:
 * 1. Múi 3° Sau sáp nhập (34 tỉnh/thành phố từ 01/07/2025 — Thông tư 24/2025/TT-BNNMT)
 * 2. Múi 3° Trước sáp nhập (63 tỉnh/thành phố cũ — phục vụ đọc hồ sơ lịch sử)
 * 3. Múi 6° Dùng chung toàn quốc (UTM Múi 48N / 49N / 50N)
 */
export const VN2000_PRESETS: Vn2000Preset[] = [
  // ============================================================================
  // 1. MÚI 6° DÙNG CHUNG TOÀN QUỐC (k0 = 0.9996 — Không phụ thuộc sáp nhập tỉnh)
  // ============================================================================
  {
    id: 'UTM48',
    province: 'Múi 48N — Dùng chung (102°Đ–108°Đ)',
    subLabel: 'Bắc Bộ, Bắc Trung Bộ, Đông & Tây Nam Bộ',
    centralMeridian: 105.0,
    meridianDms: "105°00'",
    zoneDegrees: 6,
    group: '6deg_common',
  },
  {
    id: 'UTM49',
    province: 'Múi 49N — Dùng chung (108°Đ–114°Đ)',
    subLabel: 'Nam Trung Bộ, Tây Nguyên, Quần đảo Hoàng Sa',
    centralMeridian: 111.0,
    meridianDms: "111°00'",
    zoneDegrees: 6,
    group: '6deg_common',
  },
  {
    id: 'UTM50',
    province: 'Múi 50N — Dùng chung (114°Đ–120°Đ)',
    subLabel: 'Biển Đông, Quần đảo Trường Sa',
    centralMeridian: 117.0,
    meridianDms: "117°00'",
    zoneDegrees: 6,
    group: '6deg_common',
  },

  // ============================================================================
  // 2. MÚI 3° SAU SÁP NHẬP — 34 TỈNH / THÀNH PHỐ (Từ 01/07/2025 • TT 24/2025)
  // ============================================================================
  { id: 'N01', province: 'TP. Hà Nội', subLabel: 'Giữ nguyên', centralMeridian: 105.0, meridianDms: "105°00'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N02', province: 'TP. Hồ Chí Minh', subLabel: 'TP.HCM + Bình Dương + Bà Rịa - Vũng Tàu', centralMeridian: 105.75, meridianDms: "105°45'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N03', province: 'TP. Đà Nẵng', subLabel: 'Đà Nẵng + Quảng Nam', centralMeridian: 107.75, meridianDms: "107°45'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N04', province: 'TP. Hải Phòng', subLabel: 'Hải Phòng + Hải Dương', centralMeridian: 105.75, meridianDms: "105°45'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N05', province: 'TP. Cần Thơ', subLabel: 'Cần Thơ + Hậu Giang + Sóc Trăng', centralMeridian: 105.0, meridianDms: "105°00'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N06', province: 'TP. Huế', subLabel: 'Giữ nguyên (Thừa Thiên Huế)', centralMeridian: 107.0, meridianDms: "107°00'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N07', province: 'An Giang', subLabel: 'An Giang + Kiên Giang', centralMeridian: 104.75, meridianDms: "104°45'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N08', province: 'Bắc Ninh', subLabel: 'Bắc Ninh + Bắc Giang', centralMeridian: 107.0, meridianDms: "107°00'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N09', province: 'Cà Mau', subLabel: 'Cà Mau + Bạc Liêu', centralMeridian: 104.5, meridianDms: "104°30'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N10', province: 'Cao Bằng', subLabel: 'Giữ nguyên', centralMeridian: 105.75, meridianDms: "105°45'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N11', province: 'Đắk Lắk', subLabel: 'Đắk Lắk + Phú Yên', centralMeridian: 108.5, meridianDms: "108°30'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N12', province: 'Điện Biên', subLabel: 'Giữ nguyên', centralMeridian: 103.0, meridianDms: "103°00'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N13', province: 'Đồng Nai', subLabel: 'Đồng Nai + Bình Phước', centralMeridian: 107.75, meridianDms: "107°45'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N14', province: 'Đồng Tháp', subLabel: 'Đồng Tháp + Tiền Giang', centralMeridian: 105.0, meridianDms: "105°00'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N15', province: 'Gia Lai', subLabel: 'Gia Lai + Bình Định', centralMeridian: 108.25, meridianDms: "108°15'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N16', province: 'Hà Tĩnh', subLabel: 'Giữ nguyên', centralMeridian: 105.5, meridianDms: "105°30'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N17', province: 'Hưng Yên', subLabel: 'Hưng Yên + Thái Bình', centralMeridian: 105.5, meridianDms: "105°30'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N18', province: 'Khánh Hòa', subLabel: 'Khánh Hòa + Ninh Thuận', centralMeridian: 108.25, meridianDms: "108°15'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N19', province: 'Lai Châu', subLabel: 'Giữ nguyên', centralMeridian: 103.0, meridianDms: "103°00'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N20', province: 'Lạng Sơn', subLabel: 'Giữ nguyên', centralMeridian: 107.25, meridianDms: "107°15'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N21', province: 'Lào Cai', subLabel: 'Lào Cai + Yên Bái', centralMeridian: 104.75, meridianDms: "104°45'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N22', province: 'Lâm Đồng', subLabel: 'Lâm Đồng + Đắk Nông + Bình Thuận', centralMeridian: 107.75, meridianDms: "107°45'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N23', province: 'Nghệ An', subLabel: 'Giữ nguyên', centralMeridian: 104.75, meridianDms: "104°45'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N24', province: 'Ninh Bình', subLabel: 'Ninh Bình + Hà Nam + Nam Định', centralMeridian: 105.0, meridianDms: "105°00'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N25', province: 'Phú Thọ', subLabel: 'Phú Thọ + Vĩnh Phúc + Hòa Bình', centralMeridian: 104.75, meridianDms: "104°45'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N26', province: 'Quảng Ngãi', subLabel: 'Quảng Ngãi + Kon Tum', centralMeridian: 108.0, meridianDms: "108°00'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N27', province: 'Quảng Ninh', subLabel: 'Giữ nguyên', centralMeridian: 107.75, meridianDms: "107°45'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N28', province: 'Quảng Trị', subLabel: 'Quảng Trị + Quảng Bình', centralMeridian: 106.0, meridianDms: "106°00'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N29', province: 'Sơn La', subLabel: 'Giữ nguyên', centralMeridian: 104.0, meridianDms: "104°00'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N30', province: 'Tây Ninh', subLabel: 'Tây Ninh + Long An', centralMeridian: 105.75, meridianDms: "105°45'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N31', province: 'Thái Nguyên', subLabel: 'Thái Nguyên + Bắc Kạn', centralMeridian: 106.5, meridianDms: "106°30'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N32', province: 'Thanh Hóa', subLabel: 'Giữ nguyên', centralMeridian: 105.0, meridianDms: "105°00'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N33', province: 'Tuyên Quang', subLabel: 'Tuyên Quang + Hà Giang', centralMeridian: 106.0, meridianDms: "106°00'", zoneDegrees: 3, group: '3deg_after' },
  { id: 'N34', province: 'Vĩnh Long', subLabel: 'Vĩnh Long + Bến Tre + Trà Vinh', centralMeridian: 105.5, meridianDms: "105°30'", zoneDegrees: 3, group: '3deg_after' },

  // ============================================================================
  // 3. MÚI 3° TRƯỚC SÁP NHẬP — 63 TỈNH / THÀNH PHỐ CŨ (Hồ sơ trước 01/07/2025)
  // ============================================================================
  { id: 'DC24', province: 'Hà Nội', subLabel: 'Trước sáp nhập', centralMeridian: 105.0, meridianDms: "105°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC29', province: 'TP. Hồ Chí Minh', subLabel: 'Trước sáp nhập', centralMeridian: 105.75, meridianDms: "105°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC15', province: 'Đà Nẵng', subLabel: 'Trước sáp nhập', centralMeridian: 107.75, meridianDms: "107°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC27', province: 'Hải Phòng', subLabel: 'Trước sáp nhập', centralMeridian: 105.75, meridianDms: "105°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC13', province: 'Cần Thơ', subLabel: 'Trước sáp nhập', centralMeridian: 105.0, meridianDms: "105°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC01', province: 'An Giang', subLabel: 'Trước sáp nhập', centralMeridian: 104.75, meridianDms: "104°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC02', province: 'Bà Rịa - Vũng Tàu', subLabel: 'Trước sáp nhập (nay thuộc TP.HCM)', centralMeridian: 107.75, meridianDms: "107°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC03', province: 'Bạc Liêu', subLabel: 'Trước sáp nhập (nay thuộc Cà Mau)', centralMeridian: 105.0, meridianDms: "105°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC04', province: 'Bắc Giang', subLabel: 'Trước sáp nhập (nay thuộc Bắc Ninh)', centralMeridian: 107.0, meridianDms: "107°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC05', province: 'Bắc Kạn', subLabel: 'Trước sáp nhập (nay thuộc Thái Nguyên)', centralMeridian: 106.5, meridianDms: "106°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC06', province: 'Bắc Ninh', subLabel: 'Trước sáp nhập (KTT cũ 105°30\')', centralMeridian: 105.5, meridianDms: "105°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC07', province: 'Bến Tre', subLabel: 'Trước sáp nhập (nay thuộc Vĩnh Long)', centralMeridian: 105.75, meridianDms: "105°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC08', province: 'Bình Dương', subLabel: 'Trước sáp nhập (nay thuộc TP.HCM)', centralMeridian: 105.75, meridianDms: "105°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC09', province: 'Bình Định', subLabel: 'Trước sáp nhập (nay thuộc Gia Lai)', centralMeridian: 108.25, meridianDms: "108°15'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC10', province: 'Bình Phước', subLabel: 'Trước sáp nhập (nay thuộc Đồng Nai)', centralMeridian: 106.25, meridianDms: "106°15'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC11', province: 'Bình Thuận', subLabel: 'Trước sáp nhập (nay thuộc Lâm Đồng)', centralMeridian: 108.5, meridianDms: "108°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC12', province: 'Cà Mau', subLabel: 'Trước sáp nhập', centralMeridian: 104.5, meridianDms: "104°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC14', province: 'Cao Bằng', subLabel: 'Trước sáp nhập', centralMeridian: 105.75, meridianDms: "105°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC16', province: 'Đắk Lắk', subLabel: 'Trước sáp nhập', centralMeridian: 108.5, meridianDms: "108°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC17', province: 'Đắk Nông', subLabel: 'Trước sáp nhập (KTT cũ 108°30\')', centralMeridian: 108.5, meridianDms: "108°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC18', province: 'Điện Biên', subLabel: 'Trước sáp nhập', centralMeridian: 103.0, meridianDms: "103°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC19', province: 'Đồng Nai', subLabel: 'Trước sáp nhập', centralMeridian: 107.75, meridianDms: "107°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC20', province: 'Đồng Tháp', subLabel: 'Trước sáp nhập', centralMeridian: 105.0, meridianDms: "105°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC21', province: 'Gia Lai', subLabel: 'Trước sáp nhập (KTT cũ 108°30\')', centralMeridian: 108.5, meridianDms: "108°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC22', province: 'Hà Giang', subLabel: 'Trước sáp nhập (nay thuộc Tuyên Quang)', centralMeridian: 105.5, meridianDms: "105°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC23', province: 'Hà Nam', subLabel: 'Trước sáp nhập (nay thuộc Ninh Bình)', centralMeridian: 105.0, meridianDms: "105°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC25', province: 'Hà Tĩnh', subLabel: 'Trước sáp nhập', centralMeridian: 105.5, meridianDms: "105°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC26', province: 'Hải Dương', subLabel: 'Trước sáp nhập (nay thuộc Hải Phòng)', centralMeridian: 105.5, meridianDms: "105°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC28', province: 'Hậu Giang', subLabel: 'Trước sáp nhập (nay thuộc Cần Thơ)', centralMeridian: 105.0, meridianDms: "105°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC30', province: 'Hòa Bình', subLabel: 'Trước sáp nhập (nay thuộc Phú Thọ)', centralMeridian: 106.0, meridianDms: "106°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC31', province: 'Hưng Yên', subLabel: 'Trước sáp nhập', centralMeridian: 105.5, meridianDms: "105°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC32', province: 'Khánh Hòa', subLabel: 'Trước sáp nhập', centralMeridian: 108.25, meridianDms: "108°15'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC33', province: 'Kiên Giang', subLabel: 'Trước sáp nhập (nay thuộc An Giang)', centralMeridian: 104.5, meridianDms: "104°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC34', province: 'Kon Tum', subLabel: 'Trước sáp nhập (nay thuộc Quảng Ngãi)', centralMeridian: 107.5, meridianDms: "107°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC35', province: 'Lai Châu', subLabel: 'Trước sáp nhập', centralMeridian: 103.0, meridianDms: "103°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC36', province: 'Lạng Sơn', subLabel: 'Trước sáp nhập', centralMeridian: 107.25, meridianDms: "107°15'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC37', province: 'Lào Cai', subLabel: 'Trước sáp nhập', centralMeridian: 104.75, meridianDms: "104°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC38', province: 'Lâm Đồng', subLabel: 'Trước sáp nhập', centralMeridian: 107.75, meridianDms: "107°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC39', province: 'Long An', subLabel: 'Trước sáp nhập (nay thuộc Tây Ninh)', centralMeridian: 105.75, meridianDms: "105°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC40', province: 'Nam Định', subLabel: 'Trước sáp nhập (nay thuộc Ninh Bình)', centralMeridian: 105.5, meridianDms: "105°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC41', province: 'Nghệ An', subLabel: 'Trước sáp nhập', centralMeridian: 104.75, meridianDms: "104°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC42', province: 'Ninh Bình', subLabel: 'Trước sáp nhập', centralMeridian: 105.0, meridianDms: "105°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC43', province: 'Ninh Thuận', subLabel: 'Trước sáp nhập (nay thuộc Khánh Hòa)', centralMeridian: 108.25, meridianDms: "108°15'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC44', province: 'Phú Thọ', subLabel: 'Trước sáp nhập', centralMeridian: 104.75, meridianDms: "104°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC45', province: 'Phú Yên', subLabel: 'Trước sáp nhập (nay thuộc Đắk Lắk)', centralMeridian: 108.5, meridianDms: "108°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC46', province: 'Quảng Bình', subLabel: 'Trước sáp nhập (nay thuộc Quảng Trị)', centralMeridian: 106.0, meridianDms: "106°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC47', province: 'Quảng Nam', subLabel: 'Trước sáp nhập (nay thuộc Đà Nẵng)', centralMeridian: 107.75, meridianDms: "107°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC48', province: 'Quảng Ngãi', subLabel: 'Trước sáp nhập', centralMeridian: 108.0, meridianDms: "108°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC49', province: 'Quảng Ninh', subLabel: 'Trước sáp nhập', centralMeridian: 107.75, meridianDms: "107°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC50', province: 'Quảng Trị', subLabel: 'Trước sáp nhập (KTT cũ 106°15\')', centralMeridian: 106.25, meridianDms: "106°15'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC51', province: 'Sóc Trăng', subLabel: 'Trước sáp nhập (nay thuộc Cần Thơ)', centralMeridian: 105.5, meridianDms: "105°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC52', province: 'Sơn La', subLabel: 'Trước sáp nhập', centralMeridian: 104.0, meridianDms: "104°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC53', province: 'Tây Ninh', subLabel: 'Trước sáp nhập (KTT cũ 105°30\')', centralMeridian: 105.5, meridianDms: "105°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC54', province: 'Thái Bình', subLabel: 'Trước sáp nhập (nay thuộc Hưng Yên)', centralMeridian: 105.5, meridianDms: "105°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC55', province: 'Thái Nguyên', subLabel: 'Trước sáp nhập', centralMeridian: 106.5, meridianDms: "106°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC56', province: 'Thanh Hóa', subLabel: 'Trước sáp nhập', centralMeridian: 105.0, meridianDms: "105°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC57', province: 'Thừa Thiên Huế', subLabel: 'Trước sáp nhập', centralMeridian: 107.0, meridianDms: "107°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC58', province: 'Tiền Giang', subLabel: 'Trước sáp nhập (nay thuộc Đồng Tháp)', centralMeridian: 105.75, meridianDms: "105°45'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC59', province: 'Trà Vinh', subLabel: 'Trước sáp nhập (nay thuộc Vĩnh Long)', centralMeridian: 105.5, meridianDms: "105°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC60', province: 'Tuyên Quang', subLabel: 'Trước sáp nhập', centralMeridian: 106.0, meridianDms: "106°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC61', province: 'Vĩnh Long', subLabel: 'Trước sáp nhập', centralMeridian: 105.5, meridianDms: "105°30'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC62', province: 'Vĩnh Phúc', subLabel: 'Trước sáp nhập (nay thuộc Phú Thọ)', centralMeridian: 105.0, meridianDms: "105°00'", zoneDegrees: 3, group: '3deg_before' },
  { id: 'DC63', province: 'Yên Bái', subLabel: 'Trước sáp nhập (nay thuộc Lào Cai)', centralMeridian: 104.75, meridianDms: "104°45'", zoneDegrees: 3, group: '3deg_before' },
];

const VN2000_STORAGE_KEY = 'geogis_vn2000_preset';

export function getSavedVn2000Preset(): Vn2000Preset {
  try {
    if (typeof window !== 'undefined' && window.localStorage) {
      const savedId = window.localStorage.getItem(VN2000_STORAGE_KEY);
      if (savedId) {
        const found = VN2000_PRESETS.find((p) => p.id === savedId);
        if (found) return found;
      }
    }
  } catch {
    // Ignore storage errors
  }
  return VN2000_PRESETS.find((p) => p.id === 'N03') || VN2000_PRESETS[0];
}

export function saveVn2000PresetId(presetId: string): Vn2000Preset {
  const found = VN2000_PRESETS.find((p) => p.id === presetId) || getSavedVn2000Preset();
  try {
    if (typeof window !== 'undefined' && window.localStorage) {
      window.localStorage.setItem(VN2000_STORAGE_KEY, found.id);
    }
  } catch {
    // Ignore
  }
  return found;
}

export function findPresetForParams(cm: number, zoneDegrees: 3 | 6): Vn2000Preset | undefined {
  return VN2000_PRESETS.find(
    (p) => p.zoneDegrees === zoneDegrees && Math.abs(p.centralMeridian - cm) < 1e-4
  );
}

export function formatMeridianDms(deg: number): string {
  const sign = deg < 0 ? '-' : '';
  const absDeg = Math.abs(deg);
  let d = Math.floor(absDeg);
  let m = Math.round((absDeg - d) * 60);
  if (m >= 60) {
    d += 1;
    m = 0;
  }
  return `${sign}${d}°${String(m).padStart(2, '0')}'`;
}

// ---------------------------------------------------------------------------
// Exact Geodetic Math (Ported from GlobalFunctionDoitoado.js - GIS_BANCUOI)
// ---------------------------------------------------------------------------

function meridionalArcConstants(a: number, b: number) {
  const n = (a - b) / (a + b);
  const n2 = n * n;
  const n3 = n2 * n;
  const n4 = n2 * n2;
  const ap = a * (1.0 - n + 1.25 * (n2 - n3) + (81.0 / 64.0) * (n4 - n4 * n));
  const bp = 1.5 * a * (n - n2 + 0.875 * (n3 - n4));
  const cp = (15.0 / 16.0) * a * (n2 - n3 + 0.75 * n4);
  const dp = (35.0 / 48.0) * a * (n3 - n4);
  const ep = (315.0 / 512.0) * a * n4;
  return { ap, bp, cp, dp, ep };
}

const ARC_CONST = meridionalArcConstants(WGS84_A, WGS84_B);

function meridionalArc(phi: number): number {
  return (
    ARC_CONST.ap * phi -
    ARC_CONST.bp * Math.sin(2.0 * phi) +
    ARC_CONST.cp * Math.sin(4.0 * phi) -
    ARC_CONST.dp * Math.sin(6.0 * phi) +
    ARC_CONST.ep * Math.sin(8.0 * phi)
  );
}

function latLonHToXyz(latRad: number, lonRad: number, h = 0): [number, number, number] {
  const sinLat = Math.sin(latRad);
  const cosLat = Math.cos(latRad);
  const v = WGS84_A / Math.sqrt(1.0 - WGS84_E2 * sinLat * sinLat);
  const x = (v + h) * cosLat * Math.cos(lonRad);
  const y = (v + h) * cosLat * Math.sin(lonRad);
  const z = ((1.0 - WGS84_E2) * v + h) * sinLat;
  return [x, y, z];
}

function xyzToLatLonH(x: number, y: number, z: number): [number, number, number] {
  const p = Math.hypot(x, y);
  if (p < 1e-12) {
    const lat = z >= 0 ? Math.PI / 2 : -Math.PI / 2;
    return [lat, 0, Math.abs(z) - WGS84_B];
  }
  const lon = Math.atan2(y, x);
  let lat = Math.atan2(z, p * (1.0 - WGS84_E2));
  for (let i = 0; i < 10; i++) {
    const sinLat = Math.sin(lat);
    const v = WGS84_A / Math.sqrt(1.0 - WGS84_E2 * sinLat * sinLat);
    const nextLat = Math.atan2(z + WGS84_E2 * v * sinLat, p);
    if (Math.abs(nextLat - lat) < 1e-14) {
      lat = nextLat;
      break;
    }
    lat = nextLat;
  }
  const sinLat = Math.sin(lat);
  const v = WGS84_A / Math.sqrt(1.0 - WGS84_E2 * sinLat * sinLat);
  const h = p / Math.cos(lat) - v;
  return [lat, lon, h];
}

function helmertTransformXyz(
  x: number,
  y: number,
  z: number,
  shift: DatumShiftParams,
  inverseToVn2000: boolean
): [number, number, number] {
  const arcsecToRad = Math.PI / (180.0 * 3600.0);
  if (!inverseToVn2000) {
    // VN-2000 ECEF -> WGS84 ECEF (exact GlobalFunctionDoitoado.js Helmert_VN2000_to_WGS84)
    const s = 1.0 + shift.scalePpm * 1e-6;
    if (!shift.is7Param) {
      return [x + shift.dx, y + shift.dy, z + shift.dz];
    }
    const rx = shift.wxArcsec * arcsecToRad;
    const ry = shift.wyArcsec * arcsecToRad;
    const rz = shift.wzArcsec * arcsecToRad;
    const xOut = shift.dx + s * (x + rz * y - ry * z);
    const yOut = shift.dy + s * (-rz * x + y + rx * z);
    const zOut = shift.dz + s * (ry * x - rx * y + z);
    return [xOut, yOut, zOut];
  } else {
    // WGS84 ECEF -> VN-2000 ECEF (exact inverse of above)
    const dx = x - shift.dx;
    const dy = y - shift.dy;
    const dz = z - shift.dz;
    if (!shift.is7Param) {
      return [dx, dy, dz];
    }
    const invS = 1.0 / (1.0 + shift.scalePpm * 1e-6);
    const rx = shift.wxArcsec * arcsecToRad;
    const ry = shift.wyArcsec * arcsecToRad;
    const rz = shift.wzArcsec * arcsecToRad;
    const xOut = invS * (dx - rz * dy + ry * dz);
    const yOut = invS * (rz * dx + dy - rx * dz);
    const zOut = invS * (-ry * dx + rx * dy + dz);
    return [xOut, yOut, zOut];
  }
}

function inverseTransverseMercator(
  easting: number,
  northing: number,
  centralMeridianDeg: number,
  k0: number
): [number, number] {
  const lam0 = (centralMeridianDeg * Math.PI) / 180.0;
  const dE = easting - FALSE_EASTING;
  const dN = northing - FALSE_NORTHING;

  // Footpoint latitude via Newton iteration on exact meridional arc (matches GlobalFunctionDoitoado.js)
  let phi = dN / (WGS84_A * k0);
  for (let i = 0; i < 12; i++) {
    const m = k0 * meridionalArc(phi);
    const sinPhi = Math.sin(phi);
    const rho =
      (WGS84_A * (1.0 - WGS84_E2)) / Math.pow(1.0 - WGS84_E2 * sinPhi * sinPhi, 1.5);
    const dPhi = (dN - m) / (k0 * rho);
    phi += dPhi;
    if (Math.abs(dPhi) < 1e-14) break;
  }

  const sinPhi = Math.sin(phi);
  const cosPhi = Math.cos(phi);
  const tanPhi = Math.tan(phi);
  const t2 = tanPhi * tanPhi;
  const t4 = t2 * t2;
  const t6 = t4 * t2;

  const nu = WGS84_A / Math.sqrt(1.0 - WGS84_E2 * sinPhi * sinPhi);
  const rho = (WGS84_A * (1.0 - WGS84_E2)) / Math.pow(1.0 - WGS84_E2 * sinPhi * sinPhi, 1.5);
  const eta2 = nu / rho - 1.0; // = ep2 * cos^2(phi)

  const q = dE / (k0 * nu);
  const q2 = q * q;
  const q3 = q2 * q;
  const q4 = q2 * q2;
  const q5 = q4 * q;
  const q6 = q4 * q2;
  const q7 = q6 * q;
  const q8 = q4 * q4;

  const latFactor = (nu * tanPhi) / rho;
  const latRad =
    phi -
    latFactor *
      (0.5 * q2 -
        ((5.0 + 3.0 * t2 + eta2 - 4.0 * eta2 * eta2 - 9.0 * t2 * eta2) / 24.0) * q4 +
        ((61.0 + 90.0 * t2 + 45.0 * t4 + 46.0 * eta2 - 252.0 * t2 * eta2 - 3.0 * eta2 * eta2) /
          720.0) *
          q6 -
        ((1385.0 + 3633.0 * t2 + 4095.0 * t4 + 1575.0 * t6) / 40320.0) * q8);

  const lonRad =
    lam0 +
    (q -
      ((1.0 + 2.0 * t2 + eta2) / 6.0) * q3 +
      ((5.0 + 6.0 * eta2 + 28.0 * t2 - 3.0 * eta2 * eta2 + 8.0 * t2 * eta2 + 24.0 * t4) /
        120.0) *
        q5 -
      ((61.0 + 662.0 * t2 + 1320.0 * t4 + 720.0 * t6) / 5040.0) * q7) /
      cosPhi;

  return [latRad, lonRad];
}

function forwardTransverseMercator(
  latRad: number,
  lonRad: number,
  centralMeridianDeg: number,
  k0: number
): [number, number] {
  const lam0 = (centralMeridianDeg * Math.PI) / 180.0;
  const dLam = lonRad - lam0;

  const sinPhi = Math.sin(latRad);
  const cosPhi = Math.cos(latRad);
  const tanPhi = Math.tan(latRad);
  const t2 = tanPhi * tanPhi;
  const t4 = t2 * t2;
  const t6 = t4 * t2;

  const nu = WGS84_A / Math.sqrt(1.0 - WGS84_E2 * sinPhi * sinPhi);
  const eta2 = WGS84_EP2 * cosPhi * cosPhi;
  const m = meridionalArc(latRad);

  const a = dLam * cosPhi;
  const a2 = a * a;
  const a3 = a2 * a;
  const a4 = a2 * a2;
  const a5 = a4 * a;
  const a6 = a4 * a2;
  const a7 = a6 * a;
  const a8 = a4 * a4;

  const easting =
    FALSE_EASTING +
    k0 *
      nu *
      (a +
        ((1.0 - t2 + eta2) / 6.0) * a3 +
        ((5.0 - 18.0 * t2 + t4 + 14.0 * eta2 - 58.0 * t2 * eta2) / 120.0) * a5 +
        ((61.0 - 479.0 * t2 + 179.0 * t4 - t6) / 5040.0) * a7);

  const northing =
    FALSE_NORTHING +
    k0 *
      (m +
        nu *
          tanPhi *
          (0.5 * a2 +
            ((5.0 - t2 + 9.0 * eta2 + 4.0 * eta2 * eta2) / 24.0) * a4 +
            ((61.0 - 58.0 * t2 + t4 + 270.0 * eta2 - 330.0 * t2 * eta2) / 720.0) * a6 +
            ((1385.0 - 3111.0 * t2 + 543.0 * t4 - t6) / 40320.0) * a8));

  return [easting, northing];
}

/**
 * Chuyển đổi tọa độ phẳng VN-2000 (Easting X_trắc_địa_GIS, Northing Y_trắc_địa_GIS) -> WGS84 [lng, lat]
 * Lưu ý: Trong GIS/CAD (SHP, MapInfo, DGN, DWG), trục hoành X = Easting (~400,000..600,000 m),
 * trục tung Y = Northing (~800,000..2,600,000 m).
 */
export function vn2000ToWgs84(
  easting: number,
  northing: number,
  centralMeridian = 108.5,
  zoneDegrees: 3 | 6 = 3,
  shift: DatumShiftParams = DEFAULT_VN2000_SHIFT
): [number, number] {
  const k0 = zoneDegrees === 6 ? 0.9996 : 0.9999;
  const [vnLatRad, vnLonRad] = inverseTransverseMercator(easting, northing, centralMeridian, k0);
  const [vx, vy, vz] = latLonHToXyz(vnLatRad, vnLonRad, 0);
  const [wx, wy, wz] = helmertTransformXyz(vx, vy, vz, shift, false);
  const [wLatRad, wLonRad] = xyzToLatLonH(wx, wy, wz);
  const lng = Number(((wLonRad * 180.0) / Math.PI).toFixed(8));
  const lat = Number(((wLatRad * 180.0) / Math.PI).toFixed(8));
  return [lng, lat];
}

/**
 * Chuyển đổi ngược WGS84 (lng, lat) -> VN-2000 [easting, northing]
 */
export function wgs84ToVn2000(
  lng: number,
  lat: number,
  centralMeridian = 108.5,
  zoneDegrees: 3 | 6 = 3,
  shift: DatumShiftParams = DEFAULT_VN2000_SHIFT
): [number, number] {
  const k0 = zoneDegrees === 6 ? 0.9996 : 0.9999;
  const wLatRad = (lat * Math.PI) / 180.0;
  const wLonRad = (lng * Math.PI) / 180.0;
  const [wx, wy, wz] = latLonHToXyz(wLatRad, wLonRad, 0);
  const [vx, vy, vz] = helmertTransformXyz(wx, wy, wz, shift, true);
  const [vnLatRad, vnLonRad] = xyzToLatLonH(vx, vy, vz);
  return forwardTransverseMercator(vnLatRad, vnLonRad, centralMeridian, k0);
}

// ---------------------------------------------------------------------------
// PRJ / MapInfo CoordSys Metadata Parsers
// ---------------------------------------------------------------------------

export interface ParsedCrsInfo {
  type: 'wgs84' | 'web_mercator' | 'vn2000';
  centralMeridian?: number;
  zoneDegrees?: 3 | 6;
  shift?: DatumShiftParams;
  hasEmbeddedCrs: boolean;
}

export function parsePrjText(prjText: string | null | undefined): ParsedCrsInfo | null {
  if (!prjText || !prjText.trim()) return null;
  const upper = prjText.toUpperCase();

  if (
    upper.includes('PSEUDO-MERCATOR') ||
    upper.includes('WEB_MERCATOR') ||
    upper.includes('3857') ||
    upper.includes('900913')
  ) {
    return { type: 'web_mercator', hasEmbeddedCrs: true };
  }

  const hasProjection = upper.includes('PROJCS') || upper.includes('PROJECTION');
  if (!hasProjection && (upper.includes('WGS_1984') || upper.includes('WGS 84') || upper.includes('4326'))) {
    return { type: 'wgs84', hasEmbeddedCrs: true };
  }

  if (hasProjection) {
    const cmMatch = prjText.match(
      /PARAMETER\s*\[\s*"(?:Central_Meridian|longitude_of_center|Longitude_Of_Origin)"\s*,\s*([-+]?\d+(?:\.\d+)?)\s*\]/i
    );
    const k0Match = prjText.match(
      /PARAMETER\s*\[\s*"Scale_Factor"\s*,\s*([-+]?\d+(?:\.\d+)?)\s*\]/i
    );

    let cm = cmMatch ? parseFloat(cmMatch[1]) : NaN;
    let zoneDegrees: 3 | 6 = 3;
    if (k0Match) {
      const k0 = parseFloat(k0Match[1]);
      if (Number.isFinite(k0) && k0 < 0.99975) zoneDegrees = 6;
    } else if (upper.includes('ZONE_48') || upper.includes('ZONE 48')) {
      cm = 105.0;
      zoneDegrees = 6;
    } else if (upper.includes('ZONE_49') || upper.includes('ZONE 49')) {
      cm = 111.0;
      zoneDegrees = 6;
    }

    if (Number.isFinite(cm) && cm >= 99 && cm <= 120) {
      return {
        type: 'vn2000',
        centralMeridian: cm,
        zoneDegrees,
        hasEmbeddedCrs: true,
      };
    }
  }

  return null;
}

export function parseMapInfoCoordSys(coordSysLine: string | null | undefined): ParsedCrsInfo | null {
  if (!coordSysLine || !coordSysLine.trim()) return null;
  const upper = coordSysLine.toUpperCase().replace(/\s+/g, ' ');

  if (upper.includes('PROJECTION 1,') || upper.endsWith('PROJECTION 1')) {
    return { type: 'wgs84', hasEmbeddedCrs: true };
  }
  if (upper.includes('PROJECTION 10,')) {
    return { type: 'web_mercator', hasEmbeddedCrs: true };
  }

  const p8Match = upper.indexOf('PROJECTION 8');
  if (p8Match === -1) return null;

  const after = upper
    .slice(p8Match)
    .replace(/BOUNDS\s*\(.*$/i, '')
    .split(',')
    .map((s) => s.trim().replace(/^["']|["']$/g, ''));

  // after[0] = "PROJECTION 8", after[1] = datumCode
  let cur = 1;
  if (cur >= after.length) return null;
  const datumCode = parseInt(after[cur++], 10);
  let shift: DatumShiftParams = DEFAULT_VN2000_SHIFT;

  if (datumCode === 999 && cur + 4 <= after.length) {
    // 999, ellipsoid, dx, dy, dz
    const dx = parseFloat(after[cur + 1]);
    const dy = parseFloat(after[cur + 2]);
    const dz = parseFloat(after[cur + 3]);
    if (Number.isFinite(dx) && Number.isFinite(dy) && Number.isFinite(dz)) {
      shift = { ...DEFAULT_VN2000_SHIFT, dx, dy, dz, is7Param: false };
    }
    cur += 4;
  } else if (datumCode >= 9999 || datumCode === 9999 || (datumCode >= 1000 && cur + 8 <= after.length)) {
    // 9999, ellipsoid, dx, dy, dz, ex, ey, ez, m, primeMeridian
    const dx = parseFloat(after[cur + 1]);
    const dy = parseFloat(after[cur + 2]);
    const dz = parseFloat(after[cur + 3]);
    const wx = parseFloat(after[cur + 4]);
    const wy = parseFloat(after[cur + 5]);
    const wz = parseFloat(after[cur + 6]);
    const ppm = parseFloat(after[cur + 7]);
    if (Number.isFinite(dx) && Number.isFinite(dy) && Number.isFinite(dz)) {
      shift = {
        dx,
        dy,
        dz,
        wxArcsec: Number.isFinite(wx) ? -wx : DEFAULT_VN2000_SHIFT.wxArcsec,
        wyArcsec: Number.isFinite(wy) ? -wy : DEFAULT_VN2000_SHIFT.wyArcsec,
        wzArcsec: Number.isFinite(wz) ? -wz : DEFAULT_VN2000_SHIFT.wzArcsec,
        scalePpm: Number.isFinite(ppm) ? ppm : DEFAULT_VN2000_SHIFT.scalePpm,
        is7Param: true,
      };
    }
    cur += datumCode === 9999 ? 9 : 8;
  }

  // Units (e.g. "m" or 7)
  cur++;
  if (cur >= after.length) return null;

  const cm = parseFloat(after[cur]);
  const k0 = cur + 2 < after.length ? parseFloat(after[cur + 2]) : 0.9999;

  if (Number.isFinite(cm) && cm >= 99 && cm <= 120) {
    return {
      type: 'vn2000',
      centralMeridian: cm,
      zoneDegrees: Number.isFinite(k0) && k0 < 0.99975 ? 6 : 3,
      shift,
      hasEmbeddedCrs: true,
    };
  }

  return null;
}

// ---------------------------------------------------------------------------
// Dataset-Wide Coordinate Regime Resolver (Ported & Enhanced from CadCoordinateResolver.kt)
// ---------------------------------------------------------------------------

export function isPlausibleVn2000(easting: number, northing: number): boolean {
  return easting >= 100_000 && easting <= 950_000 && northing >= 700_000 && northing <= 2_650_000;
}

export function isPlausibleWgs84Vietnam(lng: number, lat: number): boolean {
  return lng >= 100.0 && lng <= 118.5 && lat >= 4.0 && lat <= 25.5;
}

export function isValidWgs84Global(lng: number, lat: number): boolean {
  return (
    Number.isFinite(lng) &&
    Number.isFinite(lat) &&
    lng >= -180 &&
    lng <= 180 &&
    lat >= -90 &&
    lat <= 90
  );
}

function epsg3857ToWgs84(x: number, y: number): [number, number] {
  const lng = (x * 180) / 20037508.342789244;
  const lat =
    (Math.atan(Math.exp((y * Math.PI) / 20037508.342789244)) * 360) / Math.PI - 90;
  return [Number(lng.toFixed(8)), Number(lat.toFixed(8))];
}

export interface CoordinateResolution {
  mode:
    | 'wgs84'
    | 'wgs84_swapped'
    | 'web_mercator'
    | 'vn2000'
    | 'vn2000_swapped'
    | 'local_cad_meters';
  transformPoint: (x: number, y: number) => [number, number];
  vn2000Meta?: Vn2000LayerMeta;
}

export interface Vn2000ResolveOptions {
  centralMeridian?: number;
  zoneDegrees?: 3 | 6;
  presetId?: string;
  label?: string;
  embeddedCrs?: ParsedCrsInfo | null;
}

export function collectGeometrySamples(
  geometries: Array<Geometry | null | undefined>,
  maxSamples = 400
): Array<[number, number]> {
  const samples: Array<[number, number]> = [];

  const visit = (coords: any) => {
    if (samples.length >= maxSamples || !Array.isArray(coords)) return;
    if (typeof coords[0] === 'number' && typeof coords[1] === 'number') {
      if (Number.isFinite(coords[0]) && Number.isFinite(coords[1])) {
        samples.push([coords[0], coords[1]]);
      }
      return;
    }
    for (const item of coords) {
      visit(item);
      if (samples.length >= maxSamples) break;
    }
  };

  for (const g of geometries) {
    if (!g) continue;
    if (g.type === 'GeometryCollection') {
      for (const sub of g.geometries) {
        if ('coordinates' in sub) visit(sub.coordinates);
      }
    } else if ('coordinates' in g) {
      visit(g.coordinates);
    }
    if (samples.length >= maxSamples) break;
  }

  return samples;
}

export function resolveDatasetCoordinateTransform(
  samples: Array<[number, number]>,
  options?: Vn2000ResolveOptions
): CoordinateResolution {
  const preset = getSavedVn2000Preset();
  const embedded = options?.embeddedCrs;

  const cm =
    embedded?.centralMeridian ??
    options?.centralMeridian ??
    preset.centralMeridian;
  const zoneDegrees: 3 | 6 =
    embedded?.zoneDegrees ??
    options?.zoneDegrees ??
    preset.zoneDegrees;
  const shift = embedded?.shift ?? DEFAULT_VN2000_SHIFT;
  const explicitPreset =
    !embedded && options?.presetId
      ? VN2000_PRESETS.find(
          (p) =>
            p.id === options.presetId &&
            p.zoneDegrees === zoneDegrees &&
            Math.abs(p.centralMeridian - cm) < 1e-4
        )
      : undefined;
  const matchedPreset = explicitPreset ?? findPresetForParams(cm, zoneDegrees);
  const label =
    (!embedded ? options?.label : undefined) ??
    matchedPreset?.province ??
    `VN-2000 (${formatMeridianDms(cm)} / Múi ${zoneDegrees}°)`;

  const makeVn2000Meta = (hasEmbedded: boolean): Vn2000LayerMeta => ({
    centralMeridian: cm,
    zoneDegrees,
    presetId: matchedPreset?.id,
    label,
    hasEmbeddedCrs: hasEmbedded,
    shift,
  });

  if (embedded?.type === 'wgs84') {
    return {
      mode: 'wgs84',
      transformPoint: (x, y) => [x, y],
    };
  }
  if (embedded?.type === 'web_mercator') {
    return {
      mode: 'web_mercator',
      transformPoint: (x, y) => epsg3857ToWgs84(x, y),
    };
  }
  if (embedded?.type === 'vn2000') {
    // Still check if X/Y are swapped N/E vs E/N
    let normalCount = 0;
    let swappedCount = 0;
    for (const [x, y] of samples) {
      if (isPlausibleVn2000(x, y)) normalCount++;
      else if (isPlausibleVn2000(y, x)) swappedCount++;
    }
    if (swappedCount > normalCount && swappedCount > 0) {
      return {
        mode: 'vn2000_swapped',
        transformPoint: (x, y) => vn2000ToWgs84(y, x, cm, zoneDegrees, shift),
        vn2000Meta: makeVn2000Meta(true),
      };
    }
    return {
      mode: 'vn2000',
      transformPoint: (x, y) => vn2000ToWgs84(x, y, cm, zoneDegrees, shift),
      vn2000Meta: makeVn2000Meta(true),
    };
  }

  if (samples.length === 0) {
    return {
      mode: 'wgs84',
      transformPoint: (x, y) => [x, y],
    };
  }

  let vnWgsLonLat = 0;
  let vnWgsLatLon = 0;
  let globalWgs = 0;
  let vn2000EN = 0;
  let vn2000NE = 0;
  let webMercatorVn = 0;

  for (const [x, y] of samples) {
    if (isPlausibleWgs84Vietnam(x, y)) vnWgsLonLat++;
    else if (isPlausibleWgs84Vietnam(y, x)) vnWgsLatLon++;

    if (isValidWgs84Global(x, y)) globalWgs++;

    if (isPlausibleVn2000(x, y)) vn2000EN++;
    else if (isPlausibleVn2000(y, x)) vn2000NE++;

    // Vietnam Web Mercator EPSG:3857 roughly X: 11.3M..13.2M, Y: 0.5M..2.8M
    if (x >= 11_000_000 && x <= 13_500_000 && y >= 500_000 && y <= 3_000_000) {
      webMercatorVn++;
    }
  }

  const n = samples.length;

  if (vnWgsLonLat >= n * 0.6) {
    return { mode: 'wgs84', transformPoint: (x, y) => [x, y] };
  }
  if (vnWgsLatLon >= n * 0.6) {
    return { mode: 'wgs84_swapped', transformPoint: (x, y) => [y, x] };
  }
  if (vn2000EN >= n * 0.4 || (vn2000EN > 0 && vn2000EN >= vn2000NE && globalWgs < n * 0.5)) {
    return {
      mode: 'vn2000',
      transformPoint: (x, y) => vn2000ToWgs84(x, y, cm, zoneDegrees, shift),
      vn2000Meta: makeVn2000Meta(false),
    };
  }
  if (vn2000NE >= n * 0.4) {
    return {
      mode: 'vn2000_swapped',
      transformPoint: (x, y) => vn2000ToWgs84(y, x, cm, zoneDegrees, shift),
      vn2000Meta: makeVn2000Meta(false),
    };
  }
  if (webMercatorVn >= n * 0.5) {
    return { mode: 'web_mercator', transformPoint: (x, y) => epsg3857ToWgs84(x, y) };
  }
  if (globalWgs === n) {
    return { mode: 'wgs84', transformPoint: (x, y) => [x, y] };
  }

  // Fallback for Global WebMercator (|x| <= 20037508, |y| <= 20037508 with large meter coords)
  const allInMercator = samples.every(
    ([x, y]) => Math.abs(x) <= 20037508.35 && Math.abs(y) <= 20037508.35
  );
  const anyLarge = samples.some(([x, y]) => Math.abs(x) > 100000 || Math.abs(y) > 100000);
  if (allInMercator && anyLarge) {
    // Check if closer to VN2000 than WebMercator
    if (vn2000EN > 0) {
      return {
        mode: 'vn2000',
        transformPoint: (x, y) => vn2000ToWgs84(x, y, cm, zoneDegrees, shift),
        vn2000Meta: makeVn2000Meta(false),
      };
    }
    return { mode: 'web_mercator', transformPoint: (x, y) => epsg3857ToWgs84(x, y) };
  }

  // Local un-georeferenced CAD drawing (e.g., coordinates around 0..50,000 meters):
  // Anchor cleanly at central Vietnam / active KTT around 12.5°N so drawing remains inspectable on map
  let sumX = 0;
  let sumY = 0;
  for (const [x, y] of samples) {
    sumX += x;
    sumY += y;
  }
  const cx = sumX / n;
  const cy = sumY / n;
  return {
    mode: 'local_cad_meters',
    transformPoint: (x, y) =>
      vn2000ToWgs84(500_000 + (x - cx), 1_385_000 + (y - cy), cm, zoneDegrees, shift),
    vn2000Meta: makeVn2000Meta(false),
  };
}

export function transformGeometryCoordinates(
  geom: Geometry,
  fn: (x: number, y: number) => [number, number]
): Geometry {
  const mapCoords = (coords: any): any => {
    if (!Array.isArray(coords)) return coords;
    if (typeof coords[0] === 'number' && typeof coords[1] === 'number') {
      const [nx, ny] = fn(coords[0], coords[1]);
      return coords.length > 2 ? ([nx, ny, coords[2]] as Position) : ([nx, ny] as Position);
    }
    return coords.map(mapCoords);
  };

  if (geom.type === 'GeometryCollection') {
    return {
      type: 'GeometryCollection',
      geometries: geom.geometries.map((g) => transformGeometryCoordinates(g, fn)),
    };
  }

  return {
    ...geom,
    coordinates: mapCoords(geom.coordinates),
  } as Geometry;
}

export function convertFeatureCollectionToWgs84(
  fc: GisFeatureCollection,
  options?: Vn2000ResolveOptions
): { data: GisFeatureCollection; vn2000Meta?: Vn2000LayerMeta; mode: CoordinateResolution['mode'] } {
  const samples = collectGeometrySamples(fc.features.map((f) => f.geometry));
  const resolution = resolveDatasetCoordinateTransform(samples, options);

  if (resolution.mode === 'wgs84') {
    return { data: fc, mode: 'wgs84' };
  }

  const transformedFeatures: GisFeature[] = fc.features.map((f) => ({
    ...f,
    geometry: f.geometry
      ? transformGeometryCoordinates(f.geometry, resolution.transformPoint)
      : f.geometry,
  }));

  return {
    data: {
      type: 'FeatureCollection',
      features: transformedFeatures,
    },
    vn2000Meta: resolution.vn2000Meta,
    mode: resolution.mode,
  };
}

/**
 * Đổi trực tiếp Kinh tuyến trục / Múi chiếu cho một lớp VN-2000 đang mở trên bản đồ
 * (khôi phục chính xác E, N gốc từ thông số cũ rồi chiếu sang thông số mới).
 */
export function reprojectVn2000FeatureCollection(
  fc: GisFeatureCollection,
  oldMeta: Vn2000LayerMeta,
  newCentralMeridian: number,
  newZoneDegrees: 3 | 6,
  newLabel?: string,
  newPresetId?: string
): { data: GisFeatureCollection; vn2000Meta: Vn2000LayerMeta } {
  const activeShift = oldMeta.shift ?? DEFAULT_VN2000_SHIFT;
  const reprojectPt = (lng: number, lat: number): [number, number] => {
    const [easting, northing] = wgs84ToVn2000(
      lng,
      lat,
      oldMeta.centralMeridian,
      oldMeta.zoneDegrees,
      activeShift
    );
    return vn2000ToWgs84(easting, northing, newCentralMeridian, newZoneDegrees, activeShift);
  };

  const features: GisFeature[] = fc.features.map((f) => ({
    ...f,
    geometry: f.geometry ? transformGeometryCoordinates(f.geometry, reprojectPt) : f.geometry,
  }));

  const matched =
    (newPresetId ? VN2000_PRESETS.find((p) => p.id === newPresetId) : undefined) ??
    findPresetForParams(newCentralMeridian, newZoneDegrees);
  return {
    data: {
      type: 'FeatureCollection',
      features,
    },
    vn2000Meta: {
      centralMeridian: newCentralMeridian,
      zoneDegrees: newZoneDegrees,
      presetId: newPresetId ?? matched?.id,
      label:
        newLabel ??
        matched?.province ??
        `VN-2000 (${formatMeridianDms(newCentralMeridian)} / Múi ${newZoneDegrees}°)`,
      hasEmbeddedCrs: false,
      shift: activeShift,
    },
  };
}
