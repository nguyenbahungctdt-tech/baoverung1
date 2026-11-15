@echo off
title Web Quan Tri Bao Ve Rung (GEOGIS)
cd /d "%~dp0"
echo Dang khoi dong may chu Web Quan Tri tai http://localhost:8090/quantri.html ...
where node >nul 2>&1
if %errorlevel%==0 (
  start "" cmd /c "timeout /t 1 /nobreak >nul && start http://localhost:8090/quantri.html"
  node -e "const http=require('http'),fs=require('fs'),path=require('path');const m={'.html':'text/html;charset=utf-8','.js':'application/javascript;charset=utf-8','.css':'text/css;charset=utf-8','.json':'application/json','.svg':'image/svg+xml','.png':'image/png','.wasm':'application/wasm','.ico':'image/x-icon'};http.createServer((q,s)=>{const u=decodeURIComponent(q.url.split('?')[0]);let f=path.join(process.cwd(),u==='/'?'quantri.html':u);if(fs.existsSync(f)&&fs.statSync(f).isDirectory())f=path.join(f,'index.html');if(!fs.existsSync(f)){s.writeHead(404);return s.end('Not found');}s.writeHead(200,{'Content-Type':m[path.extname(f)]||'application/octet-stream'});fs.createReadStream(f).pipe(s);}).listen(8090,()=>console.log('San sang tai: http://localhost:8090/quantri.html'));"
) else (
  start "" "http://localhost:8090/quantri.html"
  python -m http.server 8090 || npx --yes serve -l 8090 .
)
pause
