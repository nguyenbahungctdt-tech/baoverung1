import os
import shutil
import subprocess
import tempfile
from fastapi import FastAPI, File, HTTPException, UploadFile
from fastapi.responses import FileResponse
from starlette.background import BackgroundTask

app = FastAPI(title="BVR DWG to DXF Converter", version="1.0.0")

MAX_UPLOAD_BYTES = 64 * 1024 * 1024  # 64 MB


@app.get("/health")
def health():
    return {"status": "ok", "dwg2dxf": shutil.which("dwg2dxf") is not None}


@app.post("/convert")
async def convert_dwg_to_dxf(file: UploadFile = File(...)):
    if not file.filename:
        raise HTTPException(status_code=400, detail="Missing filename")

    raw = await file.read()
    if not raw or len(raw) > MAX_UPLOAD_BYTES:
        raise HTTPException(status_code=400, detail="Invalid or oversized DWG file")

    tmpdir = tempfile.mkdtemp(prefix="dwg_conv_")
    in_path = os.path.join(tmpdir, "input.dwg")
    out_path = os.path.join(tmpdir, "output.dxf")

    try:
        with open(in_path, "wb") as f:
            f.write(raw)

        proc = subprocess.run(
            ["dwg2dxf", "--as", "r2000", "-y", "-o", out_path, in_path],
            capture_output=True,
            text=True,
            timeout=60,
        )
        if not os.path.exists(out_path) or os.path.getsize(out_path) < 32:
            err = (proc.stderr or proc.stdout or "dwg2dxf failed").strip()
            shutil.rmtree(tmpdir, ignore_errors=True)
            raise HTTPException(status_code=422, detail=f"Conversion failed: {err[:300]}")

        return FileResponse(
            out_path,
            media_type="application/dxf",
            filename=os.path.splitext(file.filename)[0] + ".dxf",
            background=BackgroundTask(shutil.rmtree, tmpdir, True),
        )
    except HTTPException:
        raise
    except Exception as exc:
        shutil.rmtree(tmpdir, ignore_errors=True)
        raise HTTPException(status_code=500, detail=str(exc))
