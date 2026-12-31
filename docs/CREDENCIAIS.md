# Credenciais e integrações

O app não contém nenhuma credencial no código. Toda autorização acontece em tempo de execução, com o usuário final concedendo acesso pelo fluxo oficial de cada provedor.

## 1. Google Cloud (Gmail + Drive + login)

O app usa a **Google Identity Services – Authorization API** (`Identity.getAuthorizationClient`), que emite um *access token* para os escopos solicitados sem exigir client ID no código. A vinculação é feita pelo **pacote do app + impressão digital SHA-1 do certificado de assinatura**.

### 1.1 Criar o projeto

1. Acesse <https://console.cloud.google.com/> e crie um projeto (ex.: `Mail Phone Manager`).
2. Em **APIs e serviços → Biblioteca**, ative:
   - **Gmail API**
   - **Google Drive API**
   - **Google People API** (opcional; o app usa `userinfo`, não é obrigatória)

### 1.2 Tela de consentimento OAuth

1. Em **APIs e serviços → Tela de consentimento OAuth**:
   - Tipo de usuário: **Externo**.
   - Nome do app, e-mail de suporte, e-mail do desenvolvedor, logotipo opcional, domínio autorizado (se houver) e links de política de privacidade/termos quando o app for publicado.
   - Escopos: adicione manualmente
     - `https://www.googleapis.com/auth/gmail.modify`
     - `https://www.googleapis.com/auth/drive.file`
     - `https://www.googleapis.com/auth/userinfo.email`
     - `https://www.googleapis.com/auth/userinfo.profile`
   - **Usuários de teste**: enquanto o app estiver em modo **Testing**, adicione cada conta Google que será usada (até 100 usuários de teste). Sem isso o login retorna `ACCESS_BLOCKED`.
2. Para uso por qualquer conta, publique o app (modo **Production**). Escopos restritos/sensíveis (`gmail.modify`, `drive.file`) exigem verificação do Google para publicação pública; para uso pessoal, mantenha em Testing com suas contas cadastradas como testadoras.

### 1.3 Criar os clientes OAuth Android

Em **APIs e serviços → Credenciais → Criar credenciais → ID do cliente OAuth → Aplicativo Android**:

| Build | Nome sugerido | Pacote Android | SHA-1 |
|---|---|---|---|
| Debug | MPM Debug | `com.mailphonemanager.app.debug` | SHA-1 da keystore de debug |
| Release | MPM Release | `com.mailphonemanager.app` | SHA-1 da keystore de release |

Obtenha o SHA-1:

```bash
# Debug (keystore padrão do usuário)
keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey \
  -storepass android -keypass android | grep SHA1

# Release (sua keystore de release)
keytool -list -v -keystore ~/keys/mpm-release.jks -alias mpm \
  -storepass 'SENHA_DA_KEYSTORE' | grep SHA1
```

> O `applicationId` de debug tem sufixo `.debug` (`app/build.gradle.kts`). Se você remover o sufixo, cadastre o cliente usando `com.mailphonemanager.app` também para debug.
>
> SHA-1 de debug muda se a keystore padrão for recriada (por exemplo, em outra máquina). Cadastre novamente ou use uma keystore de debug fixa.

Não é necessário baixar `google-services.json`: o app não usa Firebase e a Authorization API depende apenas do vínculo pacote + SHA-1 no Google Cloud.

### 1.4 Escopos usados

| Escopo | Uso |
|---|---|
| `gmail.modify` | Ler, enviar, responder, encaminhar, arquivar, marcar spam, mover para lixeira, excluir, gerenciar rascunhos e etiquetas. |
| `drive.file` | Enviar/listar/baixar/excluir apenas os backups criados pelo próprio app (`mpm-backup-*.mpmbak`). |
| `userinfo.email` | Identificar o endereço da conta conectada. |
| `userinfo.profile` | Nome e foto de perfil para exibição. |

### 1.5 Comportamento dos tokens

- A Authorization API devolve **access tokens** (validade aproximada de 1 hora) e não fornece refresh token.
- O app guarda o token cifrado (Android Keystore, AES-GCM) e assume validade de 55 minutos.
- Enquanto o app está em primeiro plano, `MainActivity` chama `GoogleAuthManager.refreshAll()` silenciosamente, sem abrir interface, para contas que já autorizaram.
- O `WorkManager` (sincronização periódica a cada 15 minutos quando há rede) usa o último token válido armazenado; se expirou, a conta aparece com erro de sessão e o usuário é orientado a reconectar em **Ajustes → Contas do Gmail**.
- Para revogar, remova a conta no app ou revogue o acesso em <https://myaccount.google.com/permissions>.

### 1.6 Erros comuns

| Sintoma | Causa provável |
|---|---|
| `DEVELOPER_ERROR` (código 10) | Pacote/SHA-1 ausente ou incorreto no cliente OAuth Android, ou build instalado diferente do cadastrado (debug x release). |
| `ACCESS_BLOCKED` | Conta não está na lista de usuários de teste (modo Testing) nem o app foi publicado. |
| `403` nas APIs | Escopo não concedido ou API não ativada no projeto. |
| Sessão expirada após ~1 hora | Token expirado; reabra o app ou reconecte a conta. |

## 2. Twilio (opcional)

A integração é **somente leitura** e opcional. O usuário informa as próprias credenciais em **Ajustes → Integrações**.

1. Crie/entre em <https://console.twilio.com/>.
2. No painel, copie:
   - **Account SID** — começa com `AC`, 34 caracteres.
   - **Auth Token** — visível em *Account → API keys & tokens* ou no painel principal.
3. No app: **Ajustes → Integrações → Twilio**, cole SID e Auth Token e toque em **Conectar Twilio**.
4. O app valida as credenciais chamando `GET /2010-04-01/Accounts/{AccountSid}/IncomingPhoneNumbers.json` com autenticação HTTP Basic:
   - Base: `https://api.twilio.com/`
   - `GET /2010-04-01/Accounts/{sid}/IncomingPhoneNumbers.json`
   - `GET /2010-04-01/Accounts/{sid}/Messages.json?To={numero}&PageSize=100`
5. Números virtuais importados recebem categoria `Virtual`, origem `twilio` e situação da linha (`in-use`, `pending`, etc.). Mensagens recebidas (`direction = inbound`) são guardadas com data, remetente e corpo.
6. As credenciais ficam cifradas no Keystore (prefs `mpm_integrations`), nunca em texto claro e nunca no backup. **Desconectar** apaga as credenciais, remove os números virtuais e as mensagens importadas.

Requisitos na Twilio: a conta precisa ter números comprados (incoming phone numbers). Envio de SMS, compra de números e chamadas não são feitos pelo app.

## 3. E-mail e telefone temporários (sem credenciais)

- **E-mail temporário**: `POST https://api.internal.temp-mail.io/api/v3/email/new` devolve `{ email, token }`; a caixa é lida em `GET /api/v3/email/{email}/messages`. Sem chave, sem conta. É o backend interno do temp-mail.io, sem contrato público — pode mudar ou limitar taxa sem aviso.
- **Telefone temporário**: `https://getvirtualphonenumber.com/api/v1/countries`, `/numbers?country=...` e `/sms?number=...`. API aberta, sem chave.
- Nada disso exige configuração; funciona no primeiro uso com internet.

## 4. Nenhuma credencial no repositório

- Não há chaves, tokens, `google-services.json` nem `keystore.properties` no código.
- `keystore.properties`, keystores e `local.properties` são locais e não devem ser versionados.
- Tokens OAuth e credenciais Twilio só existem em memória ou cifrados pelo Android Keystore no aparelho.
