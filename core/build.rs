use std::env;
use std::path::{Path, PathBuf};

fn main() {
    println!("cargo:rerun-if-env-changed=LIBJXL_SRC_DIR");
    println!("cargo:rerun-if-env-changed=ANDROID_NDK_HOME");
    println!("cargo:rerun-if-env-changed=ANDROID_NDK_ROOT");
    println!("cargo:rerun-if-env-changed=CMAKE_MAKE_PROGRAM");

    let target_os = env::var("CARGO_CFG_TARGET_OS").unwrap_or_default();
    let target_env = env::var("CARGO_CFG_TARGET_ENV").unwrap_or_default();
    let target_arch = env::var("CARGO_CFG_TARGET_ARCH").unwrap_or_default();
    let target_vendor = env::var("CARGO_CFG_TARGET_VENDOR").unwrap_or_default();
    let target_is_windows = target_os == "windows";

    garantir_cmake_no_env();

    // Código-fonte do libjxl v0.11.1: variável LIBJXL_SRC_DIR ou a pasta third_party/libjxl do repositório.
    let src_dir = env::var("LIBJXL_SRC_DIR").map(PathBuf::from).unwrap_or_else(|_| {
        Path::new(&env::var("CARGO_MANIFEST_DIR").unwrap_or_default())
            .join("..")
            .join("third_party")
            .join("libjxl")
    });

    assert!(
        src_dir.join("CMakeLists.txt").exists(),
        "Código-fonte do libjxl não encontrado em {}. Baixe com: git clone --depth 1 --branch v0.11.1 --recursive \
         https://github.com/libjxl/libjxl third_party/libjxl (ou aponte LIBJXL_SRC_DIR para outra pasta).",
        src_dir.display()
    );

    let mut config = cmake::Config::new(&src_dir);
    config
        .profile("Release")
        .define("BUILD_TESTING", "OFF")
        .define("BUILD_SHARED_LIBS", "OFF")
        .define("JPEGXL_ENABLE_TOOLS", "OFF")
        .define("JPEGXL_ENABLE_DOXYGEN", "OFF")
        .define("JPEGXL_ENABLE_MANPAGES", "OFF")
        .define("JPEGXL_ENABLE_BENCHMARK", "OFF")
        .define("JPEGXL_ENABLE_EXAMPLES", "OFF")
        .define("JPEGXL_ENABLE_JNI", "OFF")
        .define("JPEGXL_ENABLE_SJPEG", "OFF")
        .define("JPEGXL_ENABLE_OPENEXR", "OFF")
        .define("JPEGXL_ENABLE_JPEGLI", "OFF")
        .define("JPEGXL_BUNDLE_LIBPNG", "OFF")
        .define("JPEGXL_ENABLE_TRANSCODE_JPEG", "ON")
        .define("JPEGXL_ENABLE_BOXES", "ON");

    if let Ok(p) = std::thread::available_parallelism() {
        config.env("CMAKE_BUILD_PARALLEL_LEVEL", format!("{p}"));
    }

    if target_is_windows && target_env == "msvc" {
        config.define("CMAKE_MSVC_RUNTIME_LIBRARY", "MultiThreadedDLL");
    }

    let mut android_ndk_path: Option<PathBuf> = None;
    let mut android_triple: Option<&'static str> = None;

    if target_os == "android" {
        let ndk = env::var("ANDROID_NDK_HOME")
            .or_else(|_| env::var("ANDROID_NDK_ROOT"))
            .expect("Defina ANDROID_NDK_HOME ou ANDROID_NDK_ROOT para compilar para Android.");
        let ndk_path = PathBuf::from(&ndk);
        let toolchain = ndk_path.join("build").join("cmake").join("android.toolchain.cmake");
        assert!(
            toolchain.exists(),
            "Toolchain CMake do Android NDK não encontrado em {}",
            toolchain.display()
        );

        let (abi, triple) = match target_arch.as_str() {
            "aarch64" => ("arm64-v8a", "aarch64-linux-android"),
            "x86_64" => ("x86_64", "x86_64-linux-android"),
            "arm" => ("armeabi-v7a", "arm-linux-androideabi"),
            "x86" => ("x86", "i686-linux-android"),
            outro => panic!("Arquitetura Android não suportada para libjxl: {outro}"),
        };

        config
            .generator("Ninja")
            .define("CMAKE_TOOLCHAIN_FILE", toolchain)
            .define("ANDROID_ABI", abi)
            .define("ANDROID_PLATFORM", "android-26")
            .define("ANDROID_STL", "c++_static");

        if let Some(ninja) = localizar_ninja() {
            config.define("CMAKE_MAKE_PROGRAM", ninja);
        }

        android_ndk_path = Some(ndk_path);
        android_triple = Some(triple);
    }

    let out_dir = config.build();
    let lib_dir = localizar_lib_dir(&out_dir);
    println!("cargo:rustc-link-search=native={}", lib_dir.display());

    for base in [
        "jxl",
        "jxl_threads",
        "jxl_cms",
        "hwy",
        "brotlienc",
        "brotlidec",
        "brotlicommon",
    ] {
        if let Some(nome_real) = resolver_nome_lib(&lib_dir, base, target_is_windows) {
            println!("cargo:rustc-link-lib=static={nome_real}");
        }
    }

    if target_os == "android" {
        if let (Some(ndk), Some(triple)) = (android_ndk_path, android_triple) {
            if let Some(libcxx_dir) = localizar_libcxx_android(&ndk, triple) {
                // Copia só as libs C++ para o diretório do libjxl. Assim NÃO se adiciona o
                // sysroot inteiro ao caminho do linker (isso embutia a libc.a/Scudo na .so
                // e derrubava o app ao carregar a biblioteca).
                for nome in ["libc++_static.a", "libc++abi.a"] {
                    let origem = libcxx_dir.join(nome);
                    if origem.exists() {
                        let _ = std::fs::copy(&origem, lib_dir.join(nome));
                    }
                }
                println!("cargo:rustc-link-lib=static=c++_static");
                if lib_dir.join("libc++abi.a").exists() {
                    println!("cargo:rustc-link-lib=static=c++abi");
                }
            }
        }
    } else if target_os == "linux" {
        println!("cargo:rustc-link-lib=stdc++");
    } else if target_vendor == "apple" || target_os == "freebsd" {
        println!("cargo:rustc-link-lib=c++");
    }
}

fn garantir_cmake_no_env() {
    if env::var_os("CMAKE").is_some() {
        return;
    }
    let vs_cmake = PathBuf::from(
        r"C:\Program Files (x86)\Microsoft Visual Studio\2022\BuildTools\Common7\IDE\CommonExtensions\Microsoft\CMake\CMake\bin\cmake.exe",
    );
    if vs_cmake.exists() {
        env::set_var("CMAKE", vs_cmake);
    }
}

fn localizar_ninja() -> Option<PathBuf> {
    if let Ok(p) = env::var("CMAKE_MAKE_PROGRAM") {
        let path = PathBuf::from(p);
        if path.exists() {
            return Some(path);
        }
    }
    let vs_ninja = PathBuf::from(
        r"C:\Program Files (x86)\Microsoft Visual Studio\2022\BuildTools\Common\IDE\CommonExtensions\Microsoft\CMake\Ninja\ninja.exe",
    );
    if vs_ninja.exists() {
        return Some(vs_ninja);
    }
    None
}

fn localizar_libcxx_android(ndk: &Path, triple: &str) -> Option<PathBuf> {
    let prebuilt = ndk.join("toolchains").join("llvm").join("prebuilt");
    let entries = std::fs::read_dir(prebuilt).ok()?;
    for entry in entries.flatten() {
        let candidato = entry
            .path()
            .join("sysroot")
            .join("usr")
            .join("lib")
            .join(triple);
        if candidato.join("libc++_static.a").exists() {
            return Some(candidato);
        }
    }
    None
}

fn localizar_lib_dir(prefix: &Path) -> PathBuf {
    for sub in ["lib", "lib64"] {
        let p = prefix.join(sub);
        if p.exists() {
            return p;
        }
    }
    panic!("Diretório lib não encontrado em {}", prefix.display());
}

fn resolver_nome_lib(lib_dir: &Path, base: &str, target_is_windows: bool) -> Option<String> {
    let candidatos = [
        format!("{base}.lib"),
        format!("{base}-static.lib"),
        format!("lib{base}.a"),
    ];
    for c in candidatos {
        if lib_dir.join(&c).exists() {
            let sem_ext = c
                .strip_suffix(".lib")
                .or_else(|| c.strip_suffix(".a"))
                .unwrap_or(&c);
            let final_nome = if target_is_windows {
                sem_ext
            } else {
                sem_ext.strip_prefix("lib").unwrap_or(sem_ext)
            };
            return Some(final_nome.to_string());
        }
    }
    None
}
