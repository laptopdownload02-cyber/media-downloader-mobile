"""Package gallery-dl and pure Python dependencies for the existing Android Python runtime."""
import pathlib
import subprocess
import sys
import tempfile
import zipfile

output = pathlib.Path(sys.argv[1])
output.parent.mkdir(parents=True, exist_ok=True)
with tempfile.TemporaryDirectory() as directory:
    packages = pathlib.Path(directory)
    subprocess.run([
        sys.executable, "-m", "pip", "install", "--no-compile", "--only-binary=:all:",
        "--platform", "any", "--target", str(packages), "gallery-dl==1.30.10",
        "requests==2.32.5", "certifi==2025.11.12", "charset-normalizer==3.4.4",
        "urllib3==2.5.0", "idna==3.11",
    ], check=True)
    with zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED) as archive:
        for path in sorted(packages.rglob("*")):
            if path.is_file() and "bin" not in path.relative_to(packages).parts:
                archive.write(path, path.relative_to(packages).as_posix())
