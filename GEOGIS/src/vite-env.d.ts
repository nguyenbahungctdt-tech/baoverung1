/// <reference types="vite/client" />

declare module 'shpjs' {
  const shp: (buffer: ArrayBuffer | Uint8Array | string) => Promise<any>;
  export function parseShp(buffer: ArrayBuffer | Uint8Array, prj?: string): any[];
  export function parseDbf(buffer: ArrayBuffer | Uint8Array, cpg?: ArrayBuffer | Uint8Array): Record<string, any>[];
  export default shp;
}

declare module 'dxf-parser' {
  export default class DxfParser {
    parseSync(dxfString: string): any;
  }
}

declare module 'sql.js' {
  export interface Statement {
    bind(values?: any[] | Record<string, any>): boolean;
    step(): boolean;
    run(values?: any[] | Record<string, any>): void;
    reset(): void;
    get(params?: any[] | Record<string, any>): any[];
    getAsObject(params?: any[] | Record<string, any>): Record<string, any>;
    free(): boolean;
  }
  export interface Database {
    exec(sql: string, params?: any[]): Array<{ columns: string[]; values: any[][] }>;
    run(sql: string, params?: any[]): Database;
    prepare(sql: string, params?: any[]): Statement;
    export(): Uint8Array;
    close(): void;
  }
  export interface SqlJsStatic {
    Database: new (data?: ArrayLike<number> | Buffer | null) => Database;
  }
  const initSqlJs: (config?: { locateFile?: (file: string) => string }) => Promise<SqlJsStatic>;
  export default initSqlJs;
}
