export type GeocodeSource = 'sovereign' | 'photon' | 'arcgis';

export interface GeocodeResultItem {
  id: string;
  label: string;
  mainTitle: string;
  subTitle: string;
  lat: number;
  lon: number;
  zoom?: number;
  source: GeocodeSource;
}

export interface GeocodeSearchResponse {
  source: Exclude<GeocodeSource, 'sovereign'>;
  results: GeocodeResultItem[];
}

interface PhotonFeatureProperties {
  osm_id?: number | string;
  osm_type?: string;
  name?: string;
  housenumber?: string;
  street?: string;
  district?: string;
  city?: string;
  state?: string;
  country?: string;
  countrycode?: string;
  country_code?: string;
}

interface PhotonFeature {
  properties?: PhotonFeatureProperties;
  geometry?: {
    coordinates?: [number, number];
  };
}

interface PhotonApiResponse {
  features?: PhotonFeature[];
}

interface ArcgisCandidate {
  address?: string;
  score?: number;
  location?: {
    x?: number;
    y?: number;
  };
  attributes?: {
    PlaceName?: string;
    Place_addr?: string;
    City?: string;
    Region?: string;
  };
}

interface ArcgisApiResponse {
  candidates?: ArcgisCandidate[];
  error?: {
    code?: number;
    message?: string;
  };
}

const PHOTON_SEARCH_URL = 'https://photon.komoot.io/api/';
const ARCGIS_GEOCODE_URL =
  'https://geocode.arcgis.com/arcgis/rest/services/World/GeocodeServer/findAddressCandidates';

// Khung giới hạn lãnh thổ & vùng biển đảo Việt Nam (Đất liền + Hoàng Sa + Trường Sa)
const VIETNAM_BBOX = '102.0,6.0,118.0,23.6';
const PHOTON_FETCH_LIMIT = 14;
const MAX_RESULTS = 8;
const PHOTON_TIMEOUT_MS = 5000;
const ARCGIS_TIMEOUT_MS = 8000;
const CACHE_TTL_MS = 30 * 1000;
const CACHE_MAX_ENTRIES = 200;

const SOVEREIGNTY_BLOCK_REGEX = /sansha|xisha|nansha|tam sa|tây sa|nam sa/i;

const geocodeCache = new Map<
  string,
  { expiresAt: number; response: GeocodeSearchResponse }
>();

export function normalizeSearchVi(value: string): string {
  return String(value || '')
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/\s+/g, ' ')
    .trim();
}

function normalizeQuery(value: string): string {
  return String(value || '').trim().replace(/\s+/g, ' ').slice(0, 200);
}

function setGeocodeCache(cacheKey: string, response: GeocodeSearchResponse): void {
  const now = Date.now();
  for (const [key, entry] of geocodeCache) {
    if (entry.expiresAt <= now) {
      geocodeCache.delete(key);
    }
  }

  if (geocodeCache.size >= CACHE_MAX_ENTRIES) {
    const oldestKey = geocodeCache.keys().next().value;
    if (oldestKey !== undefined) {
      geocodeCache.delete(oldestKey);
    }
  }

  geocodeCache.set(cacheKey, {
    expiresAt: now + CACHE_TTL_MS,
    response,
  });
}

function isVietnamResult(properties: PhotonFeatureProperties): boolean {
  const countryCode = normalizeSearchVi(
    properties.countrycode || properties.country_code || ''
  );
  if (countryCode === 'vn') return true;

  const country = normalizeSearchVi(properties.country || '');
  return country === 'vietnam' || country === 'viet nam';
}

function formatCountryDisplay(country?: string): string {
  const norm = normalizeSearchVi(country || '');
  if (norm === 'vietnam' || norm === 'viet nam') {
    return 'Việt Nam';
  }
  return String(country || '').trim();
}

function uniqueParts(parts: Array<string | undefined | null>): string[] {
  const seen = new Set<string>();
  const result: string[] = [];

  for (const raw of parts) {
    const trimmed = String(raw || '').trim();
    const key = normalizeSearchVi(trimmed);
    if (!key || seen.has(key)) continue;
    seen.add(key);
    result.push(trimmed);
  }

  return result;
}

function splitLabelParts(label: string): { mainTitle: string; subTitle: string } {
  const parts = label
    .split(',')
    .map((p) => p.trim())
    .filter(Boolean);
  return {
    mainTitle: parts[0] || label,
    subTitle: parts.slice(1).join(', '),
  };
}

function photonLabel(properties: PhotonFeatureProperties): string {
  const street = [properties.housenumber, properties.street]
    .filter(Boolean)
    .join(' ')
    .trim();

  return uniqueParts([
    properties.name,
    street,
    properties.district,
    properties.city,
    properties.state,
    formatCountryDisplay(properties.country),
  ]).join(', ');
}

function dedupeResults(items: GeocodeResultItem[]): GeocodeResultItem[] {
  const kept: GeocodeResultItem[] = [];

  for (const item of items) {
    const normLabel = normalizeSearchVi(item.label);
    const isDuplicate = kept.some(
      (existing) =>
        normalizeSearchVi(existing.label) === normLabel &&
        Math.abs(existing.lat - item.lat) < 0.02 &&
        Math.abs(existing.lon - item.lon) < 0.02
    );
    if (!isDuplicate) {
      kept.push(item);
      if (kept.length >= MAX_RESULTS) break;
    }
  }

  return kept;
}

function isAbortError(error: unknown): boolean {
  return (
    typeof error === 'object' &&
    error !== null &&
    'name' in error &&
    (error as { name?: string }).name === 'AbortError'
  );
}

async function fetchJsonWithTimeout<T>(
  url: string,
  timeoutMs: number,
  externalSignal?: AbortSignal
): Promise<T> {
  if (externalSignal?.aborted) {
    throw new DOMException('Aborted', 'AbortError');
  }

  const controller = new AbortController();
  let timedOut = false;

  const onExternalAbort = () => {
    controller.abort();
  };

  externalSignal?.addEventListener('abort', onExternalAbort, { once: true });

  const timer = setTimeout(() => {
    timedOut = true;
    controller.abort();
  }, timeoutMs);

  try {
    const response = await fetch(url, {
      signal: controller.signal,
      headers: {
        Accept: 'application/json',
      },
    });

    if (!response.ok) {
      throw new Error(`HTTP ${response.status}`);
    }

    return (await response.json()) as T;
  } catch (err) {
    if (timedOut && !externalSignal?.aborted) {
      throw new Error(`Timeout after ${timeoutMs}ms`);
    }
    throw err;
  } finally {
    clearTimeout(timer);
    externalSignal?.removeEventListener('abort', onExternalAbort);
  }
}

function normalizePhotonResults(data: PhotonApiResponse): GeocodeResultItem[] {
  const features = Array.isArray(data?.features) ? data.features : [];
  const mapped: GeocodeResultItem[] = [];

  features.forEach((feature, idx) => {
    const properties = feature?.properties || {};
    const coords = feature?.geometry?.coordinates;
    if (!isVietnamResult(properties) || !Array.isArray(coords)) return;

    const lon = Number(coords[0]);
    const lat = Number(coords[1]);
    if (
      !Number.isFinite(lon) ||
      !Number.isFinite(lat) ||
      lon < -180 ||
      lon > 180 ||
      lat < -90 ||
      lat > 90
    ) {
      return;
    }

    const label = photonLabel(properties);
    if (!label || SOVEREIGNTY_BLOCK_REGEX.test(label)) return;

    const { mainTitle, subTitle } = splitLabelParts(label);
    const osmKey = properties.osm_id
      ? `photon-${properties.osm_type || 'N'}-${properties.osm_id}`
      : `photon-${idx}-${lat.toFixed(5)}-${lon.toFixed(5)}`;

    mapped.push({
      id: osmKey,
      label,
      mainTitle,
      subTitle,
      lat,
      lon,
      source: 'photon',
    });
  });

  return dedupeResults(mapped);
}

function normalizeArcgisResults(data: ArcgisApiResponse): GeocodeResultItem[] {
  const candidates = Array.isArray(data?.candidates) ? data.candidates : [];
  const mapped: GeocodeResultItem[] = [];

  candidates.forEach((candidate, idx) => {
    const score = Number(candidate?.score ?? 0);
    const lon = Number(candidate?.location?.x);
    const lat = Number(candidate?.location?.y);

    if (
      score < 70 ||
      !Number.isFinite(lon) ||
      !Number.isFinite(lat) ||
      lon < -180 ||
      lon > 180 ||
      lat < -90 ||
      lat > 90
    ) {
      return;
    }

    const attrs = candidate.attributes || {};
    const name = String(attrs.PlaceName || candidate.address || '').trim();
    const addrParts = String(attrs.Place_addr || '')
      .split(',')
      .map((p) => p.trim())
      .filter(Boolean);

    const label = uniqueParts([name, ...addrParts]).join(', ');
    if (!label || SOVEREIGNTY_BLOCK_REGEX.test(label)) return;

    const { mainTitle, subTitle } = splitLabelParts(label);

    mapped.push({
      id: `arcgis-${idx}-${lat.toFixed(5)}-${lon.toFixed(5)}`,
      label,
      mainTitle,
      subTitle,
      lat,
      lon,
      source: 'arcgis',
    });
  });

  return dedupeResults(mapped);
}

async function searchPhoton(
  query: string,
  signal?: AbortSignal
): Promise<GeocodeResultItem[]> {
  const params = new URLSearchParams({
    q: query,
    limit: String(PHOTON_FETCH_LIMIT),
    bbox: VIETNAM_BBOX,
  });

  const data = await fetchJsonWithTimeout<PhotonApiResponse>(
    `${PHOTON_SEARCH_URL}?${params.toString()}`,
    PHOTON_TIMEOUT_MS,
    signal
  );

  return normalizePhotonResults(data);
}

async function searchArcGIS(
  query: string,
  signal?: AbortSignal
): Promise<GeocodeResultItem[]> {
  const params = new URLSearchParams({
    SingleLine: query,
    f: 'json',
    maxLocations: String(MAX_RESULTS),
    countryCode: 'VNM',
    langCode: 'vi',
    outFields: 'PlaceName,Place_addr,City,Region',
  });

  const apiKey = String(import.meta.env.VITE_ARCGIS_API_KEY || '').trim();
  if (apiKey) {
    params.set('token', apiKey);
  }

  const data = await fetchJsonWithTimeout<ArcgisApiResponse>(
    `${ARCGIS_GEOCODE_URL}?${params.toString()}`,
    ARCGIS_TIMEOUT_MS,
    signal
  );

  if (data?.error) {
    throw new Error(
      `ArcGIS ${data.error.code || ''}: ${data.error.message || 'Unknown error'}`
    );
  }

  return normalizeArcgisResults(data);
}

/**
 * Tìm kiếm địa danh Việt Nam đồng bộ cơ chế của hệ sinh thái gis.vn:
 * 1. Ưu tiên Photon (Komoot Elasticsearch) có lọc lãnh thổ Việt Nam + RAM Cache 30s.
 * 2. Tự động dự phòng sang Esri ArcGIS World Geocoder (countryCode=VNM) khi Photon lỗi/timeout hoặc không có kết quả.
 */
export async function searchVietnamPlaces(
  rawQuery: string,
  signal?: AbortSignal
): Promise<GeocodeSearchResponse> {
  const query = normalizeQuery(rawQuery);
  if (query.length < 2) {
    return { source: 'photon', results: [] };
  }

  const cacheKey = normalizeSearchVi(query);
  const cached = geocodeCache.get(cacheKey);
  if (cached && cached.expiresAt > Date.now()) {
    return cached.response;
  }
  if (cached) {
    geocodeCache.delete(cacheKey);
  }

  let photonFailed = false;
  try {
    const photonResults = await searchPhoton(query, signal);
    if (photonResults.length > 0) {
      const response: GeocodeSearchResponse = {
        source: 'photon',
        results: photonResults,
      };
      setGeocodeCache(cacheKey, response);
      return response;
    }
  } catch (err) {
    if (isAbortError(err) || signal?.aborted) {
      throw err;
    }
    photonFailed = true;
  }

  // Dự phòng sang ArcGIS khi Photon lỗi/timeout hoặc khi Photon trả rỗng (ví dụ tìm số nhà cụ thể)
  try {
    const arcgisResults = await searchArcGIS(query, signal);
    const response: GeocodeSearchResponse = {
      source: 'arcgis',
      results: arcgisResults,
    };
    if (arcgisResults.length > 0 || !photonFailed) {
      setGeocodeCache(cacheKey, response);
    }
    return response;
  } catch (err) {
    if (isAbortError(err) || signal?.aborted) {
      throw err;
    }
    if (!photonFailed) {
      return { source: 'photon', results: [] };
    }
    throw err;
  }
}
