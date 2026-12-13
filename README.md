# ZENX Chess

Offline Android chessboard and analysis workspace. Kotlin, Jetpack Compose, Material 3 and **Stockfish 19** over UCI. Android 8.0+ (API 26), target/compile SDK 36, **arm64-v8a only**. No account, Internet permission, external storage permission or remote analysis service.

## Download and releases

Download the `ZENX-Chess-vX.X.X.apk` asset from [GitHub Releases](https://github.com/Emirzxz/ZENX-Chess/releases). The APK is for ARM64 devices only. Verify it with the accompanying SHA256SUMS. Keep the matching `corresponding-source.tar.gz` alongside the APK when redistributing.

**Signing:** by default CI signs with a new RSA key in the temporary runner directory. This produces an installable, non-debuggable APK but **does not support in-place updates** between signing keys. Export games before uninstalling an older version. For a stable update identity configure all three Actions secrets before your first stable build: `ZENX_STORE_BASE64` (base64 PKCS12), `ZENX_STORE_PASSWORD` (store and key password) and `ZENX_KEY_ALIAS`. Back up the signing key securely. The workflow only supplies these to the main signing step. A partially configured key fails the build.

Successful main builds select the next unused `v1.0.x` patch version and embed the Actions run number as Android version code. Production publication is serialized and refuses existing releases, tags or previously released commits. Normal branch pushes only test and upload artifacts; an explicit `Release candidate: ` commit subject on an `arena/` branch exercises the publication path with an isolated `-rc.<run>` prerelease and a one-build key. Only the publishing job has `contents: write`. Assets are staged in a draft and their uploaded sizes and SHA-256 digests verified before publication. Inspect any failed draft before retrying; the workflow never overwrites previous releases.

## Get the debug APK

1. Open [Actions → Android](https://github.com/Emirzxz/ZENX-Chess/actions/workflows/android.yml), select the latest successful run on the desired branch and download **ZENX-Chess-arm64-debug** while signed in. Pushes to `main` and `arena/**` trigger builds. Once the workflow exists on the default branch, **Run workflow** also works.
2. Extract the artifact. Install `app/build/outputs/apk/debug/app-debug.apk` on a 64-bit ARM device (`adb install -r path/to/app-debug.apk`). `build/corresponding-source.tar.gz` contains the accompanying source. Keep it with the APK when redistributing.
3. This is a debug build, not Play Store signing. CI debug keys may differ across runners. Export games before uninstalling an older build to resolve a signature mismatch. Uninstalling removes private saves.

## Play and study

- Tap a piece, then a highlighted destination. Choose a promotion when prompted. The arrows step through individual plies; the end buttons jump to the beginning/end. Tap SAN in **Moves** to revisit a position. Making a different move replaces the redo line. The vertical arrows flip the board.
- Tap the mode name to analyze, play either color against the engine (skill 0–20), or pass the device between two players. Use the current position or start over. Undo into a computer turn pauses automatic replies so you can go back again, redo, or resume there.
- **Analysis** searches the current board automatically. Positive scores favor White. The light fraction is a nonlinear indication of advantage, not a win probability. `M` means mate. Scroll PVs horizontally (first 16 plies in SAN), or play the recommended move. Settings control depth, time per position (the first limit wins), number of lines and opponent skill. Analysis uses full strength independent of opponent skill.
- The current timeline, cursor and settings autosave privately. **⋮ → Save game** creates a separate dated snapshot. Open/delete snapshots under **Saved games**. **Import / export** accepts text or a file and exports via Android’s document picker. Choose PGN for moves to the current cursor, FEN for the displayed position.
- Standard game files: single-game mainline SAN PGN including FEN starts, up to 200,000 characters / 2,048 plies on import. Comments, annotations, variations and descriptive headers are not preserved. FEN uses six fields. Repetition and the 50-move rule are adjudicated automatically rather than requiring a claim. There is no clock or online play.

## Custom Sandbox

Open **⋮ → Custom Sandbox** or tap the mode name → **Custom Sandbox**. The sandbox starts with a copy of the displayed position, never writes to the saved game, and runs entirely offline. Back or **Return to standard chess** discards the temporary workspace after confirmation.

- **Spawn Piece**: select White or Black and a rook, knight, bishop, queen or pawn. Tap to place or replace. **Remove Piece** removes any occupant. Kings can only be moved, removed or restored via undo/reset, never spawned. **Clear Board** empties all 64 cells. **Reset Board** restores the opening arrangement. Both preserve your jump definitions. Undo/redo covers board edits, side changes, both rule toggles and patterns (512 actions).
- **Move** uses standard legal moves on compatible layouts. **Allow Illegal Moves** overrides movement rules: choose either side and relocate to any other square, jumping blockers or taking a friendly piece. Only the selected piece moves. Use Spawn to promote manually in free mode. Tap the side label to change the side to move.
- **Custom Moves** opens the pattern editor. Select a piece, then tap destinations to toggle relative jumps. Example: choose the rook on a1 and tap c3 to add a two-file, two-rank jump to all white rooks. Tap **Done editing** and try a1 → c3. Jumps work even on kingless boards. They ignore blockers and turn order but require an empty or opposing destination. Offsets use files and ranks, not screen orientation. Turn off unrestricted movement to test just your patterns plus ordinary moves.
- The compatibility gate checks kings, pawn placement, material and promotion budgets, check constraints and standard FEN parsing. It checks structural compatibility, not proof of reachability from the initial position. Manual edits discard castling and en passant rights. On rejection the app clears results and stops analysis; fixing or undoing the edit resumes standard analysis unless manually paused. Terminal positions need no search. **Stockfish only analyzes standard chess**, never the extra jump rules. Playing an engine move modifies only the sandbox.

## Reading Stockfish responses

The engine panel reports **Initializing** during the UCI handshake, **Thinking** during search, **Ready** after a valid `bestmove`, **Stopped** when inactive and **Error** on failure. It shows depth and nodes/second when available. A dash means no score was supplied. In computer games, **Last reply** refers to the position just searched, not a recommendation for your turn.

**Arrows** toggles a device-local preference without restarting a search. The primary recommendation is a thick mint arrow. Smaller arrows match the colored PV labels (up to five lines in analysis mode). During search the first PV supplies the tentative best move; final `bestmove` takes precedence. The app maps legal moves to the board itself, including the king’s castling move and the pawn’s destination on en passant. Promotions sharing a path are offset; the SAN line identifies each promoted piece. Changing the position clears the overlay immediately. No arrows are shown during local play or after a computer move has been applied.

On a timeout, disconnect or invalid final move the app closes the engine and retries the same request once. A second failure leaves the error and a manual restart button visible. If analysis is present but an arrow is absent, check **Arrows**, the current position and PV first: a missing overlay does not trigger a restart.

## Build

Linux or macOS with Bash, curl, shasum, tar, JDK 17 and the Android SDK. Set `ANDROID_HOME` (or `sdk.dir` in `local.properties`). Use the checked-in Gradle 8.11.1 wrapper; Android Gradle Plugin 8.10.1 and Kotlin 2.1.21 are pinned.

```sh
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" 'platforms;android-36' 'build-tools;35.0.0'
./gradlew :app:assembleDebug
```

First build requires network access for Gradle, Google Maven, Maven Central and GitHub releases. `preBuild` runs `tools/stockfish.sh android`, verifies the official archive against its pinned SHA-256 on every build, then extracts the unchanged executable to the ignored `app/src/main/jniLibs/arm64-v8a/libstockfish.so`. The `.so` filename is for Android packaging; this is a standalone executable, **not** a JNI library. Legacy extraction and no stripping allow execution directly from `nativeLibraryDir`, never a writable download directory. If building without GitHub access, place the verified original `stockfish-android-arm64-universal.tar.gz` in `build/` before building.

## Verification

```sh
# Linux x86_64: include real UCI integration tests
bash tools/stockfish.sh linux
STOCKFISH="$PWD/build/stockfish" ./gradlew test :app:assembleDebug :app:assembleRelease
# Requires qemu-aarch64 and Python 3
timeout 90 python3 tools/check-android-engine.py
```

Set `STOCKFISH` to a compatible host executable elsewhere. Without it the UCI test returns early locally; CI requires it. The Compose tests launch MainActivity on Robolectric Android 14, open the sandbox, tap the real board, and compare displayed cells with the ViewModel. CI requires non-skipped tests for debug and release. Tests cover reference perft counts, special moves, FEN, PGN, timeline branching, draws, mate, evaluation perspective, multiple PVs and engine restart. CI also checks the signature, compares the APK's executable byte-for-byte to the verified binary and runs a UCI mate-in-one against that executable using QEMU. QEMU is not an Android device test.

Before release, test on real ARM64 devices including API 26 and a modern 16 KB page device: verify startup, selection and promotion, switching sides, scrolling, landscape, save/relaunch, file picker round trips, background/foreground and CPU use. If the engine cannot launch, try **⋮ → Engine settings → Restart engine** or switch to local play. The app does not fabricate scores or moves.

## Architecture and licensing

- `chess/`: immutable board positions, legal move generation, check detection, FEN, SAN, PGN and branching game timeline.
- `sandbox/`: independent editable cells, relative jump rules, undo/redo and the compatibility boundary. `ui/SandboxBoard.kt` draws raw cells without requiring a legal position.
- `engine/`: one process and serialized I/O worker. `uci`/`isready` handshake, bounded search, stale request cancellation, `stop`/`bestmove` synchronization, live PV updates, one engine thread and 16 MiB hash (NNUE needs additional memory). The child shuts down on background and is recreated on demand.
- `ChessModel.kt`, `data/`: lifecycle, mode selection, engine results, app-private snapshots and document I/O. `ui/`: responsive board, controls, history, engine lines and dialogs.

ZENX Chess is licensed under [GPL-3.0](LICENSE), without warranty. See [notices](app/src/main/assets/NOTICE), [Stockfish authors](app/src/main/assets/AUTHORS) and **About & licenses**. Stockfish © 2004–2026 the Stockfish developers, GPL-3.0-or-later. [Official release sf_19](https://github.com/official-stockfish/Stockfish/releases/tag/sf_19), [source commit edb0d9d](https://github.com/official-stockfish/Stockfish/tree/edb0d9db6731067ec50ce619ff372b463bc4dd5d). Stockfish is unmodified. No engine executable or NNUE weights are checked into Git.

CI packages the app source, upstream release source, scripts, notices and verified `nn-1a298aa575a0.nnue` from [official-stockfish/networks](https://github.com/official-stockfish/networks). To build the engine separately on Linux, follow [upstream Android compilation](https://github.com/official-stockfish/Stockfish/blob/sf_19/.github/workflows/arm_compilation.yml): install QEMU user emulation, put NDK r27c LLVM binaries on PATH, then from `stockfish/src` run `LDFLAGS='-static -Wno-unused-command-line-argument' make -j4 profile-build ARCH=arm64-universal COMP=ndk RUN_PREFIX=qemu-aarch64` followed by `make strip ARCH=arm64-universal COMP=ndk`. Do not substitute this local build for the verified release in the packaging step.
