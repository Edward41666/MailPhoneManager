# Mail & Phone Manager 1.0.0

App Android nativo em Kotlin + Jetpack Compose (Material 3) para gerenciar contas do Gmail, números de telefone, SMS do próprio aparelho, números virtuais Twilio (opcional), e-mail e telefone temporários, cofre pessoal e backup criptografado local/Google Drive.

Não há servidor próprio, recursos simulados ou credenciais embutidas. As integrações usam as APIs do Google e da Twilio com credenciais fornecidas pelo próprio usuário, além de endpoints públicos sem chave para e-mail e telefone temporários.

## Funcionalidades

### E-mail (Gmail API + OAuth 2.0)
- Múltiplas contas Google conectadas via Google Identity Services (Authorization API), com botão para criar conta Google.
- Caixa de entrada, enviados, rascunhos, arquivados, spam e lixeira.
- Sincronização manual e em segundo plano (WorkManager), busca por assunto/remetente/destinatário/corpo.
- Visualização do corpo completo (texto ou HTML convertido), anexos listados (nome, tipo e tamanho), marcação de lida/não lida.
- Arquivar, marcar/desmarcar spam, mover/restaurar da lixeira, excluir definitivamente.
- Redação, resposta e encaminhamento com Cc, anexos (limite de 20 MB no total), salvar/editar/descartar rascunhos.
- Salvar qualquer mensagem no cofre.
- Notificações de novas mensagens encontradas pela sincronização em segundo plano.
- Remover conta apaga dados em cache e token local.

### Telefone
- Cadastro de números internacionais com validação e formatação por `libphonenumber`, seletor de país, categoria, descrição, observações e marcação de verificado.
- Busca, filtro por categoria, cópia do número, abrir no discador do sistema, editar e excluir.
- Guardar número no cofre.
- Aba SMS com duas origens:
  - **SMS do aparelho**: leitura autorizada via provedor oficial do Android (`Telephony.Sms`), com permissão `READ_SMS`.
  - **Provedor (Twilio)**: mensagens recebidas nos números virtuais da conta Twilio conectada (somente leitura).
- Não há interceptação de SMS, envio de SMS da Twilio, alteração de chamadas ou número ilimitado.

### E-mail temporário (descartável, sem conta Google)
- Gera um endereço descartável na hora via `api.internal.temp-mail.io` (API pública do temp-mail.io, sem chave e sem login).
- Caixa de entrada com remetente, assunto, data e corpo completo (texto ou HTML limpo); anexos listados.
- Copiar endereço, atualizar caixa, gerar novo endereço, remover do app.
- Endereço e token ficam cifrados pelo Android Keystore; a caixa vive no provedor e expira por inatividade.

### Telefone temporário (números públicos)
- Lista números públicos com SMS recebidas via `getvirtualphonenumber.com/api/v1` (API aberta, sem chave e sem conta).
- Filtro por país, cópia do número, atualização da lista e das SMS, exibição de remetente, texto e código de verificação detectado.
- Números compartilhados: servem para cadastros descartáveis e testes, não para contas importantes.

### Cofre
- Itens dos tipos E-mail, Telefone, Contato e Nota, com título, conteúdo, categoria e favorito.
- Busca, filtros por tipo/categoria/favoritos, cópia do conteúdo, edição e exclusão.
- Itens salvos automaticamente a partir de e-mails e números.

### Backup criptografado
- Formato próprio `MPMBK1`: salt 16 bytes + IV 12 bytes + AES-256-GCM, chave derivada da senha com PBKDF2-HMAC-SHA256 (210 mil iterações).
- Exportação/importação por arquivo local (SAF) e pelo Google Drive (escopo `drive.file`).
- Tokens de acesso nunca são exportados. Contas restauradas aparecem sem token e precisam ser reconectadas.
- Importação faz mesclagem: números por E.164 são atualizados, cofre ignora duplicados idênticos.

### Segurança
- Tokens, credenciais Twilio e PIN ficam em `SharedPreferences` privadas cifradas com chave AES-GCM do Android Keystore.
- PIN de bloqueio com 4 a 6 dígitos armazenado só como hash PBKDF2 (120 mil iterações, salt aleatório).
- Desbloqueio por biometria forte via `BiometricPrompt`; PIN como alternativa.
- Bloqueio automático ao voltar do segundo plano após 15 segundos.
- `allowBackup=false`; dados excluídos de backup do sistema e transferência entre dispositivos.
- HTTPS obrigatório (`usesCleartextTraffic=false`).
- Acesso ao Gmail usa apenas escopos `gmail.modify`, `userinfo.email`, `userinfo.profile` e `drive.file`.

### Ajustes
- Tema sistema/claro/escuro, idioma pt-BR/en (AppCompat per-app locales), bloqueio, biometria, notificações.
- Gerenciamento de contas Google, backup, integrações Twilio, estatísticas de armazenamento local, limpeza de cache de e-mails e tela de privacidade.

## Arquitetura

MVVM + repositórios, injeção manual via `AppContainer`, corrotinas e Flow.

```
app/src/main/java/com/mailphonemanager/app/
├── MainActivity.kt            # entrada, edge-to-edge, refresh de tokens, ciclo de bloqueio
├── MpmApplication.kt          # inicializa AppContainer e agendamento do WorkManager
├── authentication/            # Google OAuth 2.0 (Authorization API)
├── core/                      # utilitários: MIME, backup cipher, PIN hash, telefone, extensões
├── data/
│   ├── database/              # Room: entidades, DAOs, conversores, banco
│   ├── prefs/                 # DataStore de configurações
│   ├── repository/            # Mail, Phone, Vault, Twilio
│   └── temp/                  # TempMailRepository, TempPhoneRepository
├── di/AppContainer.kt         # grafo de dependências
├── mail/                      # mapper Gmail, WorkManager worker e scheduler
├── network/                   # Retrofit: Gmail, Drive/UserInfo, Twilio, temp-mail.io, getvirtualphonenumber
├── notifications/             # canais e notificações
├── phone/                     # leitura de SMS do aparelho
├── security/                  # Keystore, prefs cifradas, token vault, PIN, bloqueio
├── storage/                   # BackupManager e DriveBackupClient
└── ui/                        # Compose Material 3: tema, telas, ViewModels, navegação
```

## Compilação

Requisitos: JDK 21, Android SDK Platform 37.2 (compileSdk 37 + minor 2) e Build-Tools 36/37, Gradle 9.9.2 (use o wrapper gerado ou `gradle` 9.9.2).

```bash
export JAVA_HOME=/caminho/para/jdk-21
export ANDROID_HOME=/caminho/para/android-sdk
cd MailPhoneManager

# Debug
./gradlew :app:assembleDebug

# Testes unitários
./gradlew :app:testDebugUnitTest

# Release assinado (requer keystore.properties — veja docs/INSTALACAO.md)
./gradlew :app:assembleRelease
```

Saídas:
- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk` (quando assinado)

## CI (GitHub Actions)

O workflow `.github/workflows/android.yml` roda testes unitários, gera o APK debug e publica os dois como artefatos a cada push ou pull request na `main`. Para o APK release assinado, configure os segredos do repositório:

| Segredo | Conteúdo |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | keystore `.jks` em base64 (`base64 -w0 release.jks`) |
| `ANDROID_STORE_PASSWORD` | senha do keystore |
| `ANDROID_KEY_ALIAS` | alias da chave |
| `ANDROID_KEY_PASSWORD` | senha da chave |

Sem esses segredos o job de release apenas registra um aviso e não falha.

## Documentação
- [docs/INSTALACAO.md](docs/INSTALACAO.md) — ambiente, build, assinatura release e instalação.
- [docs/CREDENCIAIS.md](docs/CREDENCIAIS.md) — configuração do Google Cloud (Gmail/Drive) e Twilio.
- [docs/PRIVACIDADE.md](docs/PRIVACIDADE.md) — política de privacidade e permissões.

## Limitações conhecidas
- A Authorization API do Google devolve apenas access tokens (~1 hora), sem refresh token. O app renova silenciosamente enquanto está em primeiro plano; o WorkManager usa o último token válido. Se o token expirar com o app fechado, a sincronização falha até o usuário reabrir o app (renovação automática) ou reconectar a conta.
- A integração Twilio é opcional e somente leitura (números virtuais e SMS recebidas). Envio de SMS não é feito.
- A leitura de SMS do aparelho exige a permissão `READ_SMS` concedida pelo usuário e funciona apenas enquanto o app está em primeiro plano.
- O bloqueio por PIN não tem recuperação; esquecendo o PIN, limpe os dados do app no Android.
- E-mail temporário depende do backend interno do temp-mail.io (sem contrato público; pode mudar ou limitar taxa sem aviso) e expira por inatividade — não use para contas que importam.
- Telefone temporário usa números públicos compartilhados: qualquer pessoa lê as mesmas SMS. Não há envio de SMS nem chamadas por esses números.
