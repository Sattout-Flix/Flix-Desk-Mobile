# Builds the library for the phone and for the emulator, and puts it into the app.
# Needs Rust (rustup target add aarch64-linux-android x86_64-linux-android) and the Android NDK.
$ErrorActionPreference = 'Stop'
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
$ndk = Get-ChildItem "$sdk\ndk" | Sort-Object { [version]$_.Name } | Select-Object -Last 1
$bin = "$($ndk.FullName)\toolchains\llvm\prebuilt\windows-x86_64\bin"
$env:CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER = "$bin\aarch64-linux-android31-clang.cmd"
$env:CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER = "$bin\x86_64-linux-android31-clang.cmd"
# Pages of 16 KB, as newer phones have them. And no folders of this computer inside the library.
$cargo = if ($env:CARGO_HOME) { $env:CARGO_HOME } else { "$env:USERPROFILE\.cargo" }
$env:CARGO_ENCODED_RUSTFLAGS = @('-C', 'link-arg=-Wl,-z,max-page-size=16384', "--remap-path-prefix=$cargo=cargo", "--remap-path-prefix=$PSScriptRoot=native") -join [char]0x1f
foreach ($one in @(@('aarch64-linux-android', 'arm64-v8a'), @('x86_64-linux-android', 'x86_64'))) {
    cargo build --release --lib --target $one[0] --manifest-path "$PSScriptRoot\Cargo.toml"
    if ($LASTEXITCODE -ne 0) { exit 1 }
    $to = "$PSScriptRoot\..\app\src\main\jniLibs\$($one[1])"
    New-Item -ItemType Directory -Force $to | Out-Null
    Copy-Item "$PSScriptRoot\target\$($one[0])\release\libmishmish.so" $to
}
