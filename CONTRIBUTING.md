# Como contribuir · Obra no Bolso

Obrigado pelo interesse em melhorar o **Obra no Bolso**!

## Estrutura do repositório
- `core/`: núcleo comum em Rust (`obra_core`), regras de negócio, JPEG XL, SQLite, envio e sincronização.
- `core-ffi/`: camada UniFFI que expõe o núcleo ao Kotlin/Android.
- `i18n/`: arquivos de tradução (`pt-BR.json`, `pt-PT.json`, `en-GB.json`, `es-ES.json`) e gerador `generator/generate.py`.
- `desktop/`: aplicativo de computador em Tauri 2 + React + TypeScript + Tailwind (Etapa 1B).
- `android/`: aplicativo Android em Kotlin + Jetpack Compose (Etapa 1B).
- `docs/`: decisões técnicas e modelo de ameaças.

## Como compilar e testar o núcleo (ambiente local)
1. Instale Rust (stable), Python 3.10+, CMake e compilador C++ (MSVC no Windows, GCC/Clang no Linux).
2. Baixe o código-fonte de `libjxl` v0.11.1 (BSD-3-Clause) com os submódulos `third_party/brotli`, `third_party/highway` e `third_party/skcms` e aponte `LIBJXL_SRC_DIR`.
3. Execute:
   - `cargo clippy --workspace --all-targets -- -D warnings`
   - `cargo test --workspace --release`
   - `python i18n/generator/generate.py`

## Padrões para Pull Requests
- Toda mudança de lógica deve incluir testes automatizados.
- Mensagens de commit em português do Brasil seguindo Conventional Commits (`feat:`, `fix:`, `docs:`, `test:`, `refactor:`).
- Nunca commite chaves, arquivos `*.keystore`, `config/google.local.toml` ou binários de build.
