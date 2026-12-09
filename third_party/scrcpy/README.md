# Bundled scrcpy server

ScrcpyDroid builds its server from Genymobile scrcpy v3.1 (commit
`0e2d084751b0513f5db1b7e7afc5460766f4b5c7`) with [one capture patch](high-refresh.patch).
For capture caps of 90 FPS or higher on Android 14+, the patch requests a matching
virtual-display refresh rate. If Android rejects the request, the server uses the
original display creation path. The v3.1 wire protocol is unchanged.

To rebuild, run `git apply --unidiff-zero /path/to/high-refresh.patch` from the
scrcpy source root, create an output directory, then run upstream's `server/build_without_gradle.sh` with Android SDK
platform 35, build tools 35.0.0, and `BUILD_DIR` set to the output directory.
Copy the resulting `scrcpy-server` to the app's `scrcpy-server.jar` asset.
