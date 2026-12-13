//! Opções de ligação da biblioteca nativa carregada pelo Android.
//! `rustc-link-arg` só vale para o próprio pacote, por isso fica aqui e não em `core/build.rs`.
fn main() {
    if std::env::var("CARGO_CFG_TARGET_OS").as_deref() == Ok("android") {
        // Alinhamento de 16 KB exigido por aparelhos Android 15+ com páginas de 16 KB.
        println!("cargo:rustc-link-arg=-Wl,-z,max-page-size=16384");
    }
}
