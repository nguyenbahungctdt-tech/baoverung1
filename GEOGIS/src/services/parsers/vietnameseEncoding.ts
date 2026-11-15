/**
 * Bộ giải mã tiếng Việt chuyên dụng cho dữ liệu GIS / CAD Việt Nam:
 * - TCVN3 (ABC - .VnTime / .VnArial)
 * - VNI-Windows (VNI-Times / VNI-Helve)
 * - Windows-1258 / Windows-1252 / UTF-8 / UTF-16LE
 * - Chuỗi AutoCAD (\U+XXXX, MTEXT {\f...;}, \P, %%c, %%d, %%p)
 * - Đọc nhị phân trực tiếp bảng thuộc tính ESRI .DBF & MapInfo .DAT (hỗ trợ cả kiểu Integer nhị phân 4-byte của MapInfo)
 */

const TCVN3_CHAR_MAP: Record<number, string> = {
  0xa1: 'Ă',
  0xa2: 'Â',
  0xa3: 'Ê',
  0xa4: 'Ô',
  0xa5: 'Ơ',
  0xa6: 'Ư',
  0xa7: 'Đ',
  0xa8: 'ă',
  0xa9: 'â',
  0xaa: 'ê',
  0xab: 'ô',
  0xac: 'ơ',
  0xad: 'ư',
  0xae: 'đ',
  0xb5: 'à',
  0xb6: 'ả',
  0xb7: 'ã',
  0xb8: 'á',
  0xb9: 'ạ',
  0xbb: 'ằ',
  0xbc: 'ẳ',
  0xbd: 'ẵ',
  0xbe: 'ắ',
  0xc6: 'ặ',
  0xc7: 'ầ',
  0xc8: 'ẩ',
  0xc9: 'ẫ',
  0xca: 'ấ',
  0xcb: 'ậ',
  0xcc: 'è',
  0xce: 'ẻ',
  0xcf: 'ẽ',
  0xd0: 'é',
  0xd1: 'ẹ',
  0xd2: 'ề',
  0xd3: 'ể',
  0xd4: 'ễ',
  0xd5: 'ế',
  0xd6: 'ệ',
  0xd7: 'ì',
  0xd8: 'ỉ',
  0xdc: 'ĩ',
  0xdd: 'í',
  0xde: 'ị',
  0xdf: 'ò',
  0xe1: 'ỏ',
  0xe2: 'õ',
  0xe3: 'ó',
  0xe4: 'ọ',
  0xe5: 'ồ',
  0xe6: 'ổ',
  0xe7: 'ỗ',
  0xe8: 'ố',
  0xe9: 'ộ',
  0xea: 'ờ',
  0xeb: 'ở',
  0xec: 'ỡ',
  0xed: 'ớ',
  0xee: 'ợ',
  0xef: 'ù',
  0xf1: 'ủ',
  0xf2: 'ũ',
  0xf3: 'ú',
  0xf4: 'ụ',
  0xf5: 'ừ',
  0xf6: 'ử',
  0xf7: 'ữ',
  0xf8: 'ứ',
  0xf9: 'ự',
  0xfa: 'ỳ',
  0xfb: 'ỷ',
  0xfc: 'ỹ',
  0xfd: 'ý',
  0xfe: 'ỵ',
};

const VNI_COMPOSED: Record<string, Record<number, string>> = {
  a: {
    0xf9: 'à', 0xf8: 'á', 0xfb: 'ả', 0xf5: 'ã', 0xfa: 'ạ',
    0xe2: 'ầ', 0xe1: 'ấ', 0xe5: 'ẩ', 0xe3: 'ẫ', 0xe4: 'ậ', 0xe6: 'â',
    0xea: 'ằ', 0xe9: 'ắ', 0xeb: 'ẳ', 0xec: 'ẵ', 0xed: 'ặ', 0xee: 'ă',
  },
  A: {
    0xd9: 'À', 0xd8: 'Á', 0xdb: 'Ả', 0xd5: 'Ã', 0xda: 'Ạ',
    0xc2: 'Ầ', 0xc1: 'Ấ', 0xc5: 'Ẩ', 0xc3: 'Ẫ', 0xc4: 'Ậ', 0xc6: 'Â',
    0xca: 'Ằ', 0xc9: 'Ắ', 0xcb: 'Ẳ', 0xcc: 'Ẵ', 0xcd: 'Ặ', 0xce: 'Ă',
  },
  e: {
    0xf9: 'è', 0xf8: 'é', 0xfb: 'ẻ', 0xf5: 'ẽ', 0xfa: 'ẹ',
    0xe2: 'ề', 0xe1: 'ế', 0xe5: 'ể', 0xe3: 'ễ', 0xe4: 'ệ', 0xe6: 'ê',
  },
  E: {
    0xd9: 'È', 0xd8: 'É', 0xdb: 'Ẻ', 0xd5: 'Ẽ', 0xda: 'Ẹ',
    0xc2: 'Ề', 0xc1: 'Ế', 0xc5: 'Ể', 0xc3: 'Ễ', 0xc4: 'Ệ', 0xc6: 'Ê',
  },
  o: {
    0xf9: 'ò', 0xf8: 'ó', 0xfb: 'ỏ', 0xf5: 'õ', 0xfa: 'ọ',
    0xe2: 'ồ', 0xe1: 'ố', 0xe5: 'ổ', 0xe3: 'ỗ', 0xe4: 'ộ', 0xe6: 'ô',
  },
  O: {
    0xd9: 'Ò', 0xd8: 'Ó', 0xdb: 'Ỏ', 0xd5: 'Õ', 0xda: 'Ọ',
    0xc2: 'Ồ', 0xc1: 'Ố', 0xc5: 'Ổ', 0xc3: 'Ỗ', 0xc4: 'Ộ', 0xc6: 'Ô',
  },
  u: { 0xf9: 'ù', 0xf8: 'ú', 0xfb: 'ủ', 0xf5: 'ũ', 0xfa: 'ụ' },
  U: { 0xd9: 'Ù', 0xd8: 'Ú', 0xdb: 'Ủ', 0xd5: 'Ũ', 0xda: 'Ụ' },
  y: { 0xf9: 'ỳ', 0xf8: 'ý', 0xfb: 'ỷ', 0xf5: 'ỹ', 0xfa: 'ỵ' },
  Y: { 0xd9: 'Ỳ', 0xd8: 'Ý', 0xdb: 'Ỷ', 0xd5: 'Ỹ', 0xda: 'Ỵ' },
  'ơ': { 0xf9: 'ờ', 0xf8: 'ớ', 0xfb: 'ở', 0xf5: 'ỡ', 0xfa: 'ợ' },
  'Ơ': { 0xd9: 'Ờ', 0xd8: 'Ớ', 0xdb: 'Ở', 0xd5: 'Ỡ', 0xda: 'Ợ' },
  'ư': { 0xf9: 'ừ', 0xf8: 'ứ', 0xfb: 'ử', 0xf5: 'ữ', 0xfa: 'ự' },
  'Ư': { 0xd9: 'Ừ', 0xd8: 'Ứ', 0xdb: 'Ử', 0xd5: 'Ữ', 0xda: 'Ự' },
  'í': { 0xf9: 'ì', 0xf8: 'í', 0xfb: 'ỉ', 0xf5: 'ĩ', 0xfa: 'ị' },
};

const VNI_STANDALONE: Record<number, string> = {
  0xf4: 'ơ',
  0xd4: 'Ơ',
  0xf6: 'ư',
  0xd6: 'Ư',
  0xf1: 'đ',
  0xd1: 'Đ',
  0xec: 'ì',
  0xed: 'í',
  0xe6: 'ỉ',
  0xf3: 'ĩ',
  0xf2: 'ị',
  0xcc: 'Ì',
  0xcd: 'Í',
  0xc6: 'Ỉ',
  0xd3: 'Ĩ',
  0xd2: 'Ị',
};

export type VietEncodingMode = 'utf8' | 'tcvn3' | 'vni' | 'cp1258' | 'latin1';

const TCVN3_UPPER_PAIR_BASES: Record<number, { range: [number, number] }> = {
  0x41: { range: [0xb5, 0xb9] }, // 'A' + à..ạ -> À..Ạ
  0xa1: { range: [0xbb, 0xc6] }, // 'Ă' + ằ..ặ -> Ằ..Ặ
  0xa2: { range: [0xc7, 0xcb] }, // 'Â' + ầ..ậ -> Ầ..Ậ
  0x45: { range: [0xcc, 0xd1] }, // 'E' + è..ẹ -> È..Ẹ
  0xa3: { range: [0xd2, 0xd6] }, // 'Ê' + ề..ệ -> Ề..Ệ
  0x49: { range: [0xd7, 0xde] }, // 'I' + ì..ị -> Ì..Ị
  0x4f: { range: [0xdf, 0xe4] }, // 'O' + ò..ọ -> Ò..Ọ
  0xa4: { range: [0xe5, 0xe9] }, // 'Ô' + ồ..ộ -> Ồ..Ộ
  0xa5: { range: [0xea, 0xee] }, // 'Ơ' + ờ..ợ -> Ờ..Ợ
  0x55: { range: [0xef, 0xf4] }, // 'U' + ù..ụ -> Ù..Ụ
  0xa6: { range: [0xf5, 0xf9] }, // 'Ư' + ừ..ự -> Ừ..Ự
  0x59: { range: [0xfa, 0xfe] }, // 'Y' + ỳ..ỵ -> Ỳ..Ỵ
};

export function convertTcvn3Bytes(bytes: Uint8Array): string {
  let out = '';
  for (let i = 0; i < bytes.length; i++) {
    const b = bytes[i];
    if (b === 0) break;

    // Support Unikey/VietKey 2-byte TCVN3 uppercase vowel sequences (e.g. 'Â'(0xA2) + 'ấ'(0xCA) -> 'Ấ')
    const pairRule = TCVN3_UPPER_PAIR_BASES[b];
    if (pairRule && i + 1 < bytes.length) {
      const next = bytes[i + 1];
      if (next >= pairRule.range[0] && next <= pairRule.range[1] && TCVN3_CHAR_MAP[next]) {
        out += TCVN3_CHAR_MAP[next].toUpperCase();
        i++;
        continue;
      }
    }

    if (b < 0x80) {
      out += String.fromCharCode(b);
      continue;
    }
    const mapped = TCVN3_CHAR_MAP[b];
    out += mapped ?? String.fromCharCode(b);
  }
  return out.normalize('NFC');
}

export function convertVniBytes(bytes: Uint8Array): string {
  let out = '';
  let i = 0;
  while (i < bytes.length) {
    const b = bytes[i];
    if (b === 0) break;

    if (b < 0x80) {
      const base = String.fromCharCode(b);
      const next = i + 1 < bytes.length ? bytes[i + 1] : 0;
      const table = VNI_COMPOSED[base];
      if (table && table[next]) {
        out += table[next];
        i += 2;
        continue;
      }
      out += base;
      i++;
      continue;
    }

    const stand = VNI_STANDALONE[b];
    if (stand) {
      const next = i + 1 < bytes.length ? bytes[i + 1] : 0;
      const table = VNI_COMPOSED[stand];
      if (table && table[next]) {
        out += table[next];
        i += 2;
        continue;
      }
      out += stand;
      i++;
      continue;
    }

    out += String.fromCharCode(b);
    i++;
  }
  return out.normalize('NFC');
}

function isValidUtf8(bytes: Uint8Array): boolean {
  let i = 0;
  let sawMultiByte = false;
  while (i < bytes.length) {
    const b = bytes[i];
    if (b === 0) break;
    if (b < 0x80) {
      i++;
      continue;
    }
    if ((b & 0xe0) === 0xc0) {
      if (i + 1 >= bytes.length || (bytes[i + 1] & 0xc0) !== 0x80 || b < 0xc2) return false;
      sawMultiByte = true;
      i += 2;
    } else if ((b & 0xf0) === 0xe0) {
      if (
        i + 2 >= bytes.length ||
        (bytes[i + 1] & 0xc0) !== 0x80 ||
        (bytes[i + 2] & 0xc0) !== 0x80
      ) {
        return false;
      }
      sawMultiByte = true;
      i += 3;
    } else if ((b & 0xf8) === 0xf0) {
      if (
        i + 3 >= bytes.length ||
        (bytes[i + 1] & 0xc0) !== 0x80 ||
        (bytes[i + 2] & 0xc0) !== 0x80 ||
        (bytes[i + 3] & 0xc0) !== 0x80
      ) {
        return false;
      }
      sawMultiByte = true;
      i += 4;
    } else {
      return false;
    }
  }
  return sawMultiByte;
}

/**
 * Chấm điểm khả năng văn bản là tiếng Việt chuẩn (TCVN3 vs VNI)
 */
function scoreVietnamesePlausibility(text: string): number {
  let score = 0;
  // Common Vietnamese vowels & đ/Đ
  const vietChars = text.match(/[àáảãạăằắẳẵặâầấẩẫậèéẻẽẹêềếểễệìíỉĩịòóỏõọôồốổỗộơờớởỡợùúủũụưừứửữựỳýỷỹỵđĐĂÂÊÔƠƯ]/g);
  if (vietChars) score += vietChars.length * 3;

  // Penalize leftover raw Latin-1 / control garbage that never appears in Vietnamese
  const weirdChars = text.match(/[\u0080-\u00bf×÷þÿµ¶·¸¹»¼½¾¿ÆÇÈÉËÌÎÏÐÑÒÓÕÖØÙÚÛÜÝÞß]/g);
  if (weirdChars) score -= weirdChars.length * 4;

  // Bonus for valid Vietnamese syllables (consonant + Vietnamese vowel + optional coda)
  const validSyllables = text.match(
    /\b(?:ngh|ng|nh|ch|gh|gi|kh|ph|qu|th|tr|[bcdđghklmnpqrstvx])?[aăâeêioôơuưyàáảãạằắẳẵặầấẩẫậèéẻẽẹềếểễệìíỉĩịòóỏõọồốổỗộờớởỡợùúủũụừứửữựỳýỷỹỵ]{1,3}(?:ng|nh|ch|[cmnpt])?\b/gi
  );
  if (validSyllables) score += validSyllables.length * 2;

  return score;
}

const utf8Decoder = new TextDecoder('utf-8', { fatal: false });
const cp1258Decoder = (() => {
  try {
    return new TextDecoder('windows-1258', { fatal: false });
  } catch {
    return new TextDecoder('windows-1252', { fatal: false });
  }
})();

export function decodeVietnameseBytes(
  rawBytes: Uint8Array,
  hint?: VietEncodingMode
): string {
  // Trim trailing nulls and spaces
  let end = rawBytes.length;
  while (end > 0 && rawBytes[end - 1] === 0) end--;
  if (end === 0) return '';
  const slice = rawBytes.subarray(0, end);

  // Fast ASCII path
  let hasHighByte = false;
  for (let i = 0; i < slice.length; i++) {
    if (slice[i] >= 0x80) {
      hasHighByte = true;
      break;
    }
  }
  if (!hasHighByte) {
    let s = '';
    for (let i = 0; i < slice.length; i++) s += String.fromCharCode(slice[i]);
    return s.trim();
  }

  // Valid multi-byte UTF-8 always wins unless explicit TCVN3/VNI hint
  if ((hint === 'utf8' || !hint) && isValidUtf8(slice)) {
    return utf8Decoder.decode(slice).normalize('NFC').trim();
  }

  if (hint === 'tcvn3') return convertTcvn3Bytes(slice).trim();
  if (hint === 'vni') return convertVniBytes(slice).trim();
  if (hint === 'cp1258') return cp1258Decoder.decode(slice).normalize('NFC').trim();

  // Auto-detect between TCVN3, VNI, and CP1258
  const asTcvn3 = convertTcvn3Bytes(slice).trim();
  const asVni = convertVniBytes(slice).trim();
  const asCp1258 = cp1258Decoder.decode(slice).normalize('NFC').trim();

  const sTcvn3 = scoreVietnamesePlausibility(asTcvn3);
  const sVni = scoreVietnamesePlausibility(asVni);
  const sCp1258 = scoreVietnamesePlausibility(asCp1258);

  if (sVni > sTcvn3 && sVni >= sCp1258 && sVni > 0) return asVni;
  if (sTcvn3 >= sCp1258 && sTcvn3 > 0) return asTcvn3;
  if (sCp1258 > 0) return asCp1258;
  return asTcvn3;
}

/**
 * Làm sạch chuỗi CAD (DWG / DXF / DGN): giải mã \U+XXXX, bóc mã MTEXT, chuyển đổi TCVN3 / VNI nếu là chuỗi Latin1
 */
export function cleanCadText(raw: string | null | undefined, styleOrLayerHint = ''): string {
  if (!raw) return '';

  // 1. Decode AutoCAD Unicode escapes \U+XXXX
  let s = raw.replace(/\\U\+([0-9A-Fa-f]{4})/g, (_, hex) =>
    String.fromCharCode(parseInt(hex, 16))
  );

  // 2. Strip AutoCAD MTEXT formatting codes
  s = s
    .replace(/\\P/g, ' ')
    .replace(/\\~/g, ' ')
    .replace(/%%[cC]/g, 'Ø')
    .replace(/%%[dD]/g, '°')
    .replace(/%%[pP]/g, '±')
    .replace(/%%[uUoO]/g, '')
    .replace(/\\[fFHWTQACpLloOkS][^;]*;/g, '')
    .replace(/[{}]/g, '')
    .replace(/\u0000/g, '')
    .trim();

  if (!s) return '';

  // 3. Check if string consists solely of single-byte codes 0x00..0xFF with high bytes (legacy TCVN3 / VNI)
  let hasHighLatin1 = false;
  let hasUnicodeAbove255 = false;
  for (let i = 0; i < s.length; i++) {
    const code = s.charCodeAt(i);
    if (code > 0xff) {
      hasUnicodeAbove255 = true;
      break;
    }
    if (code >= 0x80) {
      hasHighLatin1 = true;
    }
  }

  if (hasHighLatin1 && !hasUnicodeAbove255) {
    const bytes = new Uint8Array(s.length);
    for (let i = 0; i < s.length; i++) bytes[i] = s.charCodeAt(i) & 0xff;
    const upperHint = styleOrLayerHint.toUpperCase();
    const hint: VietEncodingMode | undefined = upperHint.includes('VNI')
      ? 'vni'
      : upperHint.includes('.VN') || upperHint.includes('ABC') || upperHint.includes('TCVN')
      ? 'tcvn3'
      : undefined;
    return decodeVietnameseBytes(bytes, hint);
  }

  return s.normalize('NFC');
}

// ---------------------------------------------------------------------------
// Binary ESRI .DBF & MapInfo .DAT Reader (Supports MapInfo Binary Integer / Float + Vietnamese)
// ---------------------------------------------------------------------------

export interface TabFieldSpec {
  name: string;
  /** 'char' | 'integer' | 'smallint' | 'decimal' | 'float' | 'date' | 'logical' */
  tabType: string;
}

export function parseDbfOrDatBinary(
  buffer: ArrayBuffer,
  options?: {
    cpgText?: string | null;
    charsetHint?: string | null;
    tabFields?: TabFieldSpec[];
  }
): Record<string, any>[] {
  const bytes = new Uint8Array(buffer);
  if (bytes.length < 32) return [];

  const view = new DataView(buffer);
  const numRecords = view.getUint32(4, true);
  const headerBytes = view.getUint16(8, true);
  const recordBytes = view.getUint16(10, true);

  if (numRecords === 0 || recordBytes <= 0 || headerBytes >= bytes.length) {
    return [];
  }

  // Determine explicit encoding hint from .cpg or .tab Charset if unambiguous
  const hintRaw = `${options?.cpgText || ''} ${options?.charsetHint || ''}`.toUpperCase();
  let explicitHint: VietEncodingMode | undefined;
  if (hintRaw.includes('UTF-8') || hintRaw.includes('UTF8') || hintRaw.includes('65001')) {
    explicitHint = 'utf8';
  } else if (hintRaw.includes('TCVN') || hintRaw.includes('ABC')) {
    explicitHint = 'tcvn3';
  } else if (hintRaw.includes('VNI')) {
    explicitHint = 'vni';
  } else if (hintRaw.includes('1258')) {
    explicitHint = 'cp1258';
  }
  // Note: MapInfo files in Vietnam almost always declare `WindowsLatin1` in .TAB even when storing TCVN3/VNI/UTF-8!
  // So we leave explicitHint undefined for WindowsLatin1/1252 to let auto-detection decode TCVN3/VNI/UTF-8 accurately.

  interface DbfCol {
    name: string;
    typeChar: string;
    length: number;
    decimals: number;
    tabType?: string;
  }

  const cols: DbfCol[] = [];
  let pos = 32;
  let colIdx = 0;
  while (pos + 32 <= headerBytes && bytes[pos] !== 0x0d) {
    const nameBytes = bytes.subarray(pos, pos + 11);
    const rawName = decodeVietnameseBytes(nameBytes, 'utf8') || `COL_${colIdx + 1}`;
    const typeChar = String.fromCharCode(bytes[pos + 11]);
    const length = bytes[pos + 16];
    const decimals = bytes[pos + 17];
    const tabField = options?.tabFields?.[colIdx];

    cols.push({
      name: tabField?.name || rawName,
      typeChar,
      length,
      decimals,
      tabType: tabField?.tabType?.toLowerCase(),
    });
    colIdx++;
    pos += 32;
  }

  // Detect dominant dataset encoding from sample string fields if no explicit hint
  let datasetHint = explicitHint;
  if (!datasetHint) {
    let utf8Hits = 0;
    let tcvn3Score = 0;
    let vniScore = 0;
    let sampled = 0;

    for (let r = 0; r < numRecords && sampled < 60; r++) {
      const recOff = headerBytes + r * recordBytes;
      if (recOff + recordBytes > bytes.length) break;
      if (bytes[recOff] === 0x2a) continue; // deleted record
      let fOff = recOff + 1;
      for (const col of cols) {
        if (col.typeChar === 'C' && (!col.tabType || col.tabType === 'char')) {
          const slice = bytes.subarray(fOff, fOff + col.length);
          if (slice.some((b) => b >= 0x80)) {
            if (isValidUtf8(slice)) {
              utf8Hits++;
            } else {
              tcvn3Score += scoreVietnamesePlausibility(convertTcvn3Bytes(slice));
              vniScore += scoreVietnamesePlausibility(convertVniBytes(slice));
            }
            sampled++;
          }
        }
        fOff += col.length;
      }
    }

    if (utf8Hits > 0 && utf8Hits >= sampled * 0.5) {
      datasetHint = 'utf8';
    } else if (vniScore > tcvn3Score && vniScore > 4) {
      datasetHint = 'vni';
    } else if (tcvn3Score > 4) {
      datasetHint = 'tcvn3';
    }
  }

  const rows: Record<string, any>[] = [];

  for (let r = 0; r < numRecords; r++) {
    const recOff = headerBytes + r * recordBytes;
    if (recOff + recordBytes > bytes.length) break;
    // Note: In MapInfo .DAT, deleted rows have 0x2A, while .ID still has a slot (ptr=0) for every physical row!
    // Keeping alignment with .ID when tabFields is provided, or skipping deleted rows in pure .DBF
    const isDeleted = bytes[recOff] === 0x2a;
    if (isDeleted && !options?.tabFields) continue;

    const row: Record<string, any> = {};
    let fOff = recOff + 1;

    for (const col of cols) {
      if (fOff + col.length > bytes.length) break;
      const slice = bytes.subarray(fOff, fOff + col.length);

      const isMapInfoInt =
        col.typeChar === 'I' || (col.tabType === 'integer' && col.length === 4);
      const isMapInfoSmallInt =
        col.tabType === 'smallint' && col.length === 2;
      const isMapInfoBinFloat =
        (col.typeChar === 'B' || col.tabType === 'float') && col.length === 8;

      if (isMapInfoInt) {
        row[col.name] = view.getInt32(fOff, true);
      } else if (isMapInfoSmallInt) {
        row[col.name] = view.getInt16(fOff, true);
      } else if (isMapInfoBinFloat) {
        // Check if ASCII digits or IEEE-754 binary float64
        const allAsciiNum = slice.every(
          (b) => b === 0x20 || b === 0x2d || b === 0x2e || (b >= 0x30 && b <= 0x39)
        );
        if (allAsciiNum) {
          const txt = String.fromCharCode(...slice).trim();
          row[col.name] = txt === '' ? null : Number(txt);
        } else {
          const val = view.getFloat64(fOff, true);
          row[col.name] = Number.isFinite(val) ? val : null;
        }
      } else if (col.typeChar === 'N' || col.typeChar === 'F') {
        let s = '';
        for (let k = 0; k < slice.length; k++) {
          if (slice[k] === 0) break;
          s += String.fromCharCode(slice[k]);
        }
        const trimmed = s.trim();
        if (trimmed === '' || trimmed === '*') {
          row[col.name] = null;
        } else {
          const n = Number(trimmed);
          row[col.name] = Number.isFinite(n) ? n : trimmed;
        }
      } else if (col.typeChar === 'L') {
        const ch = String.fromCharCode(slice[0] || 0x20).toUpperCase();
        row[col.name] = ch === 'T' || ch === 'Y' || ch === '1' ? true : ch === 'F' || ch === 'N' || ch === '0' ? false : null;
      } else if (col.typeChar === 'D' && col.length === 8) {
        const rawDate = String.fromCharCode(...slice).trim();
        if (/^\d{8}$/.test(rawDate) && rawDate !== '00000000') {
          row[col.name] = `${rawDate.slice(0, 4)}-${rawDate.slice(4, 6)}-${rawDate.slice(6, 8)}`;
        } else {
          row[col.name] = rawDate || '';
        }
      } else {
        row[col.name] = decodeVietnameseBytes(slice, datasetHint);
      }

      fOff += col.length;
    }

    rows.push(row);
  }

  return rows;
}
