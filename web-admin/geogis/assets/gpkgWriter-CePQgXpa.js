import{a as k}from"./wktWkbUtils-B_BK3Y1k.js";import{s as Y}from"./index-KTZqwxfI.js";import{b as $}from"./turf-BUdmVg5p.js";import"./maplibre-BhfqkIys.js";const x='GEOGCS["WGS 84",DATUM["WGS_1984",SPHEROID["WGS 84",6378137,298.257223563,AUTHORITY["EPSG","7030"]],AUTHORITY["EPSG","6326"]],PRIMEM["Greenwich",0,AUTHORITY["EPSG","8901"]],UNIT["degree",0.0174532925199433,AUTHORITY["EPSG","9122"]],AUTHORITY["EPSG","4326"]]';function B(E,i,e){let s=E.normalize("NFD").replace(/[\u0300-\u036f]/g,"").replace(/đ/g,"d").replace(/Đ/g,"D").replace(/[^a-zA-Z0-9_]/g,"_").replace(/^_+|_+$/g,"").toLowerCase();(!s||/^[0-9]/.test(s)||s.startsWith("gpkg_")||s.startsWith("sqlite_"))&&(s=`layer_${i+1}_${s}`);let T=s.slice(0,50)||`layer_${i+1}`,N=2;for(;e.has(T);)T=`${s.slice(0,45)}_${N++}`;return e.add(T),T}function M(E){var e;const i=new Set;for(const s of E)(e=s.geometry)!=null&&e.type&&i.add(s.geometry.type.toUpperCase());return i.size===1?Array.from(i)[0]:"GEOMETRY"}async function F(E){var s,T;const i=await Y(),e=new i.Database;try{e.run(`
      PRAGMA application_id = 1196444487;
      PRAGMA user_version = 10200;

      CREATE TABLE gpkg_spatial_ref_sys (
        srs_name TEXT NOT NULL,
        srs_id INTEGER NOT NULL PRIMARY KEY,
        organization TEXT NOT NULL,
        organization_coordsys_id INTEGER NOT NULL,
        definition TEXT NOT NULL,
        description TEXT
      );

      INSERT INTO gpkg_spatial_ref_sys VALUES
        ('Undefined Cartesian SRS', -1, 'NONE', -1, 'undefined', 'undefined cartesian coordinate reference system'),
        ('Undefined Geographic SRS', 0, 'NONE', 0, 'undefined', 'undefined geographic coordinate reference system'),
        ('WGS 84 geodetic', 4326, 'EPSG', 4326, '${x}', 'WGS 84 geographic 2D');

      CREATE TABLE gpkg_contents (
        table_name TEXT NOT NULL PRIMARY KEY,
        data_type TEXT NOT NULL,
        identifier TEXT UNIQUE,
        description TEXT DEFAULT '',
        last_change DATETIME NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
        min_x DOUBLE,
        min_y DOUBLE,
        max_x DOUBLE,
        max_y DOUBLE,
        srs_id INTEGER,
        CONSTRAINT fk_gc_r_srs_id FOREIGN KEY (srs_id) REFERENCES gpkg_spatial_ref_sys(srs_id)
      );

      CREATE TABLE gpkg_geometry_columns (
        table_name TEXT NOT NULL,
        column_name TEXT NOT NULL,
        geometry_type_name TEXT NOT NULL,
        srs_id INTEGER NOT NULL,
        z TINYINT NOT NULL,
        m TINYINT NOT NULL,
        CONSTRAINT pk_geom_cols PRIMARY KEY (table_name, column_name),
        CONSTRAINT fk_gc_tn FOREIGN KEY (table_name) REFERENCES gpkg_contents(table_name),
        CONSTRAINT fk_gc_srs FOREIGN KEY (srs_id) REFERENCES gpkg_spatial_ref_sys(srs_id)
      );
    `);const N=new Set,y=new Set,h=new Date().toISOString();for(let _=0;_<E.length;_++){const n=E[_],p=B(n.name,_,N),L=(n.name||p).trim()||p;let g=L,w=2;for(;y.has(g.toLowerCase());)g=`${L} (${w++})`;y.add(g.toLowerCase());const S=M(n.features),I=new Set;for(const t of n.features)if(t.properties)for(const r of Object.keys(t.properties))r!=="__geogis_id"&&I.add(r);const O=new Set(["fid","geom"]),f=[];for(const t of I){let r=t.replace(/"/g,"").trim()||"col",a=r,l=2;for(;O.has(a.toLowerCase());)a=`${r}_${l++}`;O.add(a.toLowerCase());let d=!0,c=!1;for(const m of n.features){const o=(s=m.properties)==null?void 0:s[t];if(o!=null&&o!==""&&(c=!0,typeof o!="number")){d=!1;break}}f.push({propKey:t,sqlCol:a,sqlType:c&&d?"REAL":"TEXT"})}const A=f.map(t=>`"${t.sqlCol}" ${t.sqlType}`).join(", ");e.run(`CREATE TABLE "${p}" (
          "fid" INTEGER PRIMARY KEY AUTOINCREMENT,
          "geom" ${S}${A?", "+A:""}
        );`);let U=-180,G=-90,b=180,C=90;if(n.features.length>0)try{const t=$({type:"FeatureCollection",features:n.features});t&&t.every(r=>Number.isFinite(r))&&([U,G,b,C]=t)}catch{}if(e.run(`INSERT INTO gpkg_contents (table_name, data_type, identifier, description, last_change, min_x, min_y, max_x, max_y, srs_id)
         VALUES (?, 'features', ?, 'Exported by Bao Ve Rung (BVR)', ?, ?, ?, ?, ?, 4326);`,[p,g,h,U,G,b,C]),e.run(`INSERT INTO gpkg_geometry_columns (table_name, column_name, geometry_type_name, srs_id, z, m)
         VALUES (?, 'geom', ?, 4326, 0, 0);`,[p,S]),n.features.length>0){const t=['"geom"',...f.map(l=>`"${l.sqlCol}"`)].join(", "),r=["?",...f.map(()=>"?")].join(", ");e.run("BEGIN TRANSACTION;");const a=e.prepare(`INSERT INTO "${p}" (${t}) VALUES (${r});`);try{for(const l of n.features){if(!l.geometry)continue;const c=[k(l.geometry,4326)];for(const m of f){const o=(T=l.properties)==null?void 0:T[m.propKey];o==null?c.push(null):m.sqlType==="REAL"&&typeof o=="number"?c.push(o):c.push(String(o))}a.bind(c),a.step(),a.reset()}}finally{a.free()}e.run("COMMIT;")}}const u=e.export(),R=new Uint8Array(u.byteLength);return R.set(u),new Blob([R],{type:"application/geopackage+sqlite3"})}finally{e.close()}}export{F as generateGeoPackageBlob};
