# Max OS 27 — notas do projeto (ler antes de mexer)

Launcher Android estilo iOS, sem anúncios. Responder em português; o dono usa só o celular.

## Código (app/src/main/java/com/hkfatalx/maxos)
- MainActivity.kt: ciclo de vida, lista de apps, fila de "forçar parada"
- Launcher.kt: páginas, dock, biblioteca, menus, central de controle, foguete
- SetupActivity.kt: ícone do app; pede ROLE_HOME e guarda as configurações
- Panels.kt: central de controle, foguete, menus
- Widgets.kt: relógio, bateria, calendário, data
- Usage.kt: acesso ao uso, apps protegidos · GameService.kt: botão no jogo · Tools.kt: ferramentas e VPN
- tests/smoke.sh + workflow Test: emulador; prints no branch ci-screens
- Update.kt/UpdateUi.kt: atualização pelo GitHub Releases (aviso só com chave fixa) · Weather.kt: Open-Meteo · Search.kt: busca
- Data.kt: apps, ícones e layout salvo · System.kt: chamadas ao Android
- Textos: res/values (en), values-pt, values-es

## Build
GitHub Actions gera o APK e publica em Releases. Sem SDK local no ambiente do Claude.
Gradle 8.10.2, AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01, SDK 35, min 26.

## Formas corretas
- Android 14+: app não encerra outros apps; abrir ACTION_APPLICATION_DETAILS_SETTINGS. Nunca prometer ganho de RAM falso.
- Listar apps com LauncherApps + <queries>, sem QUERY_ALL_PACKAGES.
- Não commitar chave de assinatura (secrets KEYSTORE_B64, KEYSTORE_PASSWORD, KEY_ALIAS).
- Sem ícones, logos ou nomes da Apple como marca.
- Sem desfoque ao vivo: vidro translúcido, por desempenho.

## Estrutura pedida
- MainActivity só com categoria HOME; o ícone abre SetupActivity.
- Páginas: widgets (esquerda), início, biblioteca (direita); dock só no início.
- Seguir tema claro/escuro, tamanho da fonte e idioma do Android.

## Pendências
Arrastar ícones, pastas, widgets de terceiros, mais idiomas, chave de assinatura fixa.
