"""Exercise the exact executable extracted from the APK under Linux user-mode QEMU."""
from pathlib import Path
import subprocess
import zipfile
import sys

with zipfile.ZipFile(sys.argv[1] if len(sys.argv)>1 else 'app/build/outputs/apk/debug/app-debug.apk') as apk:
    engine = Path('build/android-stockfish')
    engine.write_bytes(apk.read('lib/arm64-v8a/libstockfish.so'))
    engine.chmod(0o755)

with subprocess.Popen(['qemu-aarch64', str(engine)], stdin=subprocess.PIPE,
                      stdout=subprocess.PIPE, text=True, bufsize=1) as process:
    def exchange(commands, expected):
        print(commands, file=process.stdin, flush=True)
        for response in process.stdout:
            print(response.rstrip())
            if response.strip() == expected:
                return
        raise RuntimeError(f'Stockfish stopped before {expected}')

    exchange('uci', 'uciok')
    exchange('isready', 'readyok')
    exchange('position startpos moves f2f3 e7e5 g2g4\ngo depth 4', 'bestmove d8h4')
    print('quit', file=process.stdin, flush=True)
    assert process.wait(timeout=10) == 0
