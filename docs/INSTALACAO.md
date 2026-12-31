# Instalação e compilação

## Requisitos

| Item | Versão |
|---|---|
| JDK | 21 (o app compila com `sourceCompatibility`/`targetCompatibility` 17) |
| Android SDK Platform | 37.2 (`compileSdk = 37`, `compileSdkMinor = 2`, `targetSdk = 37`) |
| Android Build-Tools | 36 ou 37 |
| Gradle | 9.9.2 (AGP 9.5.2, Kotlin 2.4.21, KSP 2.3.16) |
| Dispositivo | Android 8.0 (API 26) ou superior |

Variáveis de ambiente:

```bash
export JAVA_HOME="$HOME/tools/jdk-21.0.13.1+2"
export ANDROID_HOME="$HOME/tools/sdk"
export PATH="$JAVA_HOME/bin:$PATH"
```

Aceite as licenças do SDK, se necessário:

```bash
yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --licenses
```

## Compilar

Na raiz do projeto (`MailPhoneManager`):

```bash
./gradlew :app:assembleDebug        # APK debug
./gradlew :app:testDebugUnitTest    # testes unitários
./gradlew :app:assembleRelease      # APK release (assinado se keystore.properties existir)
```

O wrapper (`gradlew`, `gradle/wrapper/`) está incluído. Sem ele, use um Gradle 9.9.2 instalado:

```bash
gradle :app:assembleDebug
```

Saídas:

- Debug: `app/build/outputs/apk/debug/app-debug.apk` (applicationId `com.mailphonemanager.app.debug`)
- Release: `app/build/outputs/apk/release/app-release.apk` (applicationId `com.mailphonemanager.app`)

## Instalar no aparelho

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

O aparelho precisa ter Google Play Services atualizado (login Google via Authorization API).

## Assinatura release

1. Gere um keystore (guarde o arquivo e as senhas):

```bash
keytool -genkeypair -v \
  -keystore ~/keys/mpm-release.jks \
  -alias mpm \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -storepass 'SENHA_DA_KEYSTORE' -keypass 'SENHA_DA_CHAVE' \
  -dname "CN=Mail Phone Manager, OU=Mobile, O=Seu Nome, L=Cidade, ST=Estado, C=BR"
```

2. Crie `keystore.properties` na raiz do projeto (não versionar):

```properties
storeFile=/home/seu_usuario/keys/mpm-release.jks
storePassword=SENHA_DA_KEYSTORE
keyAlias=mpm
keyPassword=SENHA_DA_CHAVE
```

`storeFile` relativo é resolvido a partir da raiz do projeto; caminho absoluto também funciona.

3. Compile:

```bash
./gradlew :app:assembleRelease
```

O release usa R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) com regras em `app/proguard-rules.pro` que preservam os modelos Gson da API e do backup.

Sem `keystore.properties`, o release é gerado sem assinatura (`app-release-unsigned.apk`) e deve ser assinado manualmente com `apksigner`.

## Impressão digital SHA-1 (necessária para OAuth Google)

Debug:

```bash
keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android | grep SHA1
```

Release:

```bash
keytool -list -v -keystore ~/keys/mpm-release.jks -alias mpm -storepass 'SENHA_DA_KEYSTORE' | grep SHA1
```

Cadastre as duas impressões digitais nos clientes OAuth Android correspondentes — veja `docs/CREDENCIAIS.md`.

## Testes

Testes unitários JVM puros (sem aparelho):

- `BackupCipherTest` — roundtrip AES-256-GCM + PBKDF2, senha errada, adulteração, formato inválido.
- `PinHasherTest` — verificação de PIN, salt aleatório, registro malformado.
- `MimeBuilderTest` — cabeçalhos MIME, encoded-words, base64url sem padding, anexos, In-Reply-To/References.
- `PhoneUtilsTest` — parsing BR/internacional, rejeição de inválidos, E.164.
- `MailFolderTest` — regras de pastas (entrada, arquivados, spam, lixeira etc.).

```bash
./gradlew :app:testDebugUnitTest
# relatório: app/build/reports/tests/testDebugUnitTest/index.html
```

## Solução de problemas

- **`SDK location not found`**: defina `ANDROID_HOME` ou crie `local.properties` com `sdk.dir=...`.
- **`Failed to install SDK Platform 37`**: instale `platforms;android-37.2` (ou `platforms;android-37.1`) e `build-tools;37.0.0` pelo `sdkmanager`.
- **Login Google retorna `DEVELOPER_ERROR` (código 10)**: pacote/SHA-1 do build não cadastrados no Google Cloud; veja `docs/CREDENCIAIS.md`.
- **`ACCESS_BLOCKED` / `USER_RECOVERABLE_ERROR`**: conta precisa estar nos usuários de teste do consent screen (modo Testing) ou o app precisa estar publicado.
- **Token expirado no Drive/WorkManager**: reabra o app (renova os tokens em primeiro plano) ou reconecte a conta em Ajustes → Contas do Gmail.
- **`Room schema export`**: esquemas são gravados em `app/schemas/` a cada build.
