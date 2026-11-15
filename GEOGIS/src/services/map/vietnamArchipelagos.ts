export interface VietnamArchipelagoItem {
  id: 'HOANGSA' | 'TRUONGSA';
  lat: number;
  lng: number;
  name: string;
  countrySuffix: string;
  adminFullTitle: string;
  searchKeywords: string[];
  flyZoom: number;
}

/**
 * Chuẩn dữ liệu chủ quyền biển đảo Việt Nam đồng bộ từ DM_TOADO_QUANDAO.json của hệ sinh thái gis.vn
 */
export const VIETNAM_ARCHIPELAGOS: readonly VietnamArchipelagoItem[] = [
  {
    id: 'HOANGSA',
    lat: 16.7595989,
    lng: 111.464294,
    name: 'Hoàng Sa',
    countrySuffix: '(Việt Nam)',
    adminFullTitle: 'Quần đảo Hoàng Sa, thành phố Đà Nẵng, Việt Nam',
    searchKeywords: ['hoang sa', 'hoàng sa', 'quan dao hoang sa', 'quần đảo hoàng sa'],
    flyZoom: 8,
  },
  {
    id: 'TRUONGSA',
    lat: 9.2651468,
    lng: 113.876461,
    name: 'Trường Sa',
    countrySuffix: '(Việt Nam)',
    adminFullTitle: 'Quần đảo Trường Sa, tỉnh Khánh Hòa, Việt Nam',
    searchKeywords: ['truong sa', 'trường sa', 'quan dao truong sa', 'quần đảo trường sa'],
    flyZoom: 7.5,
  },
];
