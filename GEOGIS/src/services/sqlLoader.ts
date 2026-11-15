import type { SqlJsStatic } from 'sql.js';

let sqlJsPromise: Promise<SqlJsStatic> | null = null;

/**
 * Shared lazy singleton loader for sql.js WASM engine (used by MBTiles & GeoPackage).
 * Dynamically imports `sql.js` on demand and clears cached promise on failure so retries succeed.
 */
export async function getSqlJs(): Promise<SqlJsStatic> {
  if (!sqlJsPromise) {
    sqlJsPromise = (async () => {
      const sqlMod = await import('sql.js');
      const initSqlJs = sqlMod.default ?? (sqlMod as unknown as typeof sqlMod.default);
      const isNode =
        typeof process !== 'undefined' &&
        Boolean((process as any).versions && (process as any).versions.node) &&
        typeof window === 'undefined';

      const baseUrl = import.meta.env.BASE_URL || '/';
      const normalizedBase = baseUrl.endsWith('/') ? baseUrl : `${baseUrl}/`;

      return initSqlJs({
        locateFile: (f: string) =>
          isNode ? `./node_modules/sql.js/dist/${f}` : `${normalizedBase}sql-wasm.wasm`,
      });
    })();
  }

  try {
    return await sqlJsPromise;
  } catch (err) {
    sqlJsPromise = null;
    throw err;
  }
}
