#!/usr/bin/env python3
"""Read-only diff checker comparing Android changes against SYNC_MANIFEST.md.

Usage:
    python scripts/check_android_diff.py
    python scripts/check_android_diff.py --target HEAD
    python scripts/check_android_diff.py --base <commit_sha>
"""

from __future__ import annotations

import argparse
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MANIFEST_PATH = ROOT / "SYNC_MANIFEST.md"


def parse_manifest(path: Path) -> tuple[str | None, dict[str, tuple[str, str, str]]]:
    if not path.exists():
        raise FileNotFoundError(f"Không tìm thấy manifest: {path}")

    base_commit: str | None = None
    mapping: dict[str, tuple[str, str, str]] = {}

    for raw_line in path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if line.startswith("BASE_ANDROID_COMMIT:"):
            base_commit = line.split(":", 1)[1].strip()
            continue

        if not line.startswith("|") or line.startswith("| File Android") or line.startswith("| :---"):
            continue

        parts = [cell.strip() for cell in line.strip("|").split("|")]
        if len(parts) >= 4:
            android_path, ios_path, status, note = parts[0], parts[1], parts[2], parts[3]
            mapping[android_path.replace("\\", "/")] = (ios_path, status, note)

    return base_commit, mapping


def run_git_diff(base_commit: str, target_ref: str) -> list[tuple[str, str]]:
    cmd = ["git", "diff", "--name-status", base_commit, target_ref, "--", "app/"]
    result = subprocess.run(
        cmd,
        cwd=str(ROOT),
        capture_output=True,
        text=True,
        encoding="utf-8",
        check=False,
    )
    if result.returncode != 0:
        raise RuntimeError(f"Lệnh git diff thất bại: {result.stderr.strip()}")

    changes: list[tuple[str, str]] = []
    for raw_line in result.stdout.splitlines():
        if not raw_line.strip():
            continue
        cols = raw_line.split("\t")
        status_code = cols[0]
        # Rename/copy entries have old_path and new_path
        file_path = cols[-1].replace("\\", "/")
        changes.append((status_code, file_path))
    return changes


def status_label(code: str) -> str:
    if code.startswith("A"):
        return "THÊM MỚI"
    if code.startswith("M"):
        return "ĐÃ SỬA"
    if code.startswith("D"):
        return "ĐÃ XÓA"
    if code.startswith("R"):
        return "ĐỔI TÊN"
    if code.startswith("C"):
        return "SAO CHÉP"
    return code


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Kiểm tra thay đổi bên Android (chỉ đọc) và liệt kê file iOS cần cập nhật."
    )
    parser.add_argument("--base", help="Ghi đè BASE_ANDROID_COMMIT trong SYNC_MANIFEST.md")
    parser.add_argument("--target", default="HEAD", help="Commit/branch đích (mặc định: HEAD)")
    args = parser.parse_args()

    try:
        manifest_base, mapping = parse_manifest(MANIFEST_PATH)
        base_commit = args.base or manifest_base
        if not base_commit or not re.fullmatch(r"[0-9a-fA-F]{7,40}|[A-Za-z0-9._/-]+", base_commit):
            print("LỖI: BASE_ANDROID_COMMIT không hợp lệ trong SYNC_MANIFEST.md", file=sys.stderr)
            return 2

        changes = run_git_diff(base_commit, args.target)
    except Exception as exc:
        print(f"LỖI: {exc}", file=sys.stderr)
        return 1

    print("=" * 72)
    print("KIỂM TRA ĐỒNG BỘ ANDROID -> iOS (READ-ONLY)")
    print(f"Mốc chuẩn (BASE_ANDROID_COMMIT): {base_commit}")
    print(f"So sánh đến: {args.target}")
    print(f"Tổng số file ánh xạ trong SYNC_MANIFEST.md: {len(mapping)}")
    print("=" * 72)

    if not changes:
        print("OK: Không có thay đổi nào trong thư mục app/ kể từ mốc chuẩn.")
        return 0

    ios_updates: list[tuple[str, str, str, str]] = []
    unmapped: list[tuple[str, str]] = []

    for code, android_file in changes:
        if android_file in mapping:
            ios_file, sync_status, note = mapping[android_file]
            ios_updates.append((status_label(code), android_file, ios_file, f"{sync_status} | {note}"))
        else:
            unmapped.append((status_label(code), android_file))

    print(f"\nPhát hiện {len(changes)} thay đổi bên Android:\n")

    if ios_updates:
        print("[1] FILE iOS CẦN CẬP NHẬT:")
        for lbl, a_file, i_file, info in ios_updates:
            print(f"  - [{lbl}] {a_file}")
            print(f"      => iOS: {i_file} ({info})")

    if unmapped:
        print("\n[2] FILE ANDROID MỚI/CHƯA ÁNH XẠ TRONG SYNC_MANIFEST.md:")
        for lbl, a_file in unmapped:
            print(f"  - [{lbl}] {a_file}")
            print("      => Cần đánh giá & bổ sung vào SYNC_MANIFEST.md nếu cần port sang iOS.")

    print("\nGợi ý: Sau khi cập nhật xong mã nguồn iOS, hãy cập nhật BASE_ANDROID_COMMIT trong SYNC_MANIFEST.md.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
