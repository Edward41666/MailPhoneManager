# Política de privacidade e permissões — Mail & Phone Manager 1.1.0

Última atualização: dezembro de 2026

O Mail & Phone Manager não opera servidor próprio. Os dados ficam no aparelho, em banco de dados privado do app, e só são transmitidos quando o usuário usa uma integração (Google ou Twilio).

## Dados tratados e finalidade

| Dado | Onde fica | Finalidade |
|---|---|---|
| Conta Google (e-mail, nome, foto) | Banco local | Identificar a conta conectada. |
| Token de acesso Google | Prefs cifradas (Android Keystore) | Acessar Gmail e Drive em nome do usuário. |
| Metadados e conteúdo de e-mails | Banco local | Listar, ler, buscar, responder, encaminhar, gerenciar pastas e salvar no cofre. |
| Números cadastrados | Banco local | Exibir, editar, copiar, discar e salvar no cofre. |
| SMS do aparelho | Somente exibição (não é copiado para o banco) | Mostrar as mensagens da caixa do dispositivo sob permissão `READ_SMS`. |
| Números virtuais e SMS recebidas da Twilio | Banco local | Exibir números virtuais e mensagens recebidas (somente leitura). |
| Endereço e token de e-mail temporário | Prefs cifradas (Android Keystore) | Acessar a caixa descartável criada no temp-mail.io. |
| Mensagens da caixa temporária | Somente exibição (buscadas do provedor) | Ler códigos e mensagens do endereço descartável. |
| Número temporário selecionado | Somente exibição | Consultar SMS públicas no getvirtualphonenumber.com. |
| Credenciais Twilio | Prefs cifradas (Android Keystore) | Autenticar chamadas de leitura à API da Twilio. |
| Itens do cofre | Banco local | Organizar e-mails, telefones, contatos e notas. |
| PIN | Hash PBKDF2 com salt | Desbloquear o app por PIN. |
| Preferências (tema, idioma, toggles) | DataStore local | Comportamento do app. |
| Backup criptografado | Arquivo escolhido pelo usuário ou Google Drive | Cópia de segurança de contas (sem tokens), números e cofre. |

## Permissões Android

| Permissão | Uso |
|---|---|
| `INTERNET` | Acesso às APIs do Google (Gmail, Drive, userinfo) e da Twilio. |
| `ACCESS_NETWORK_STATE` | Respeitar modo offline e restrições de rede do WorkManager. |
| `POST_NOTIFICATIONS` | Avisar sobre novos e-mails e mensagens do provedor (opcional, solicitada quando o usuário ativa). |
| `READ_SMS` | Ler a caixa de SMS do próprio aparelho pelo provedor oficial do Android, somente quando o usuário abre a aba SMS e concede a permissão. |
| `USE_BIOMETRIC` | Desbloquear o app com biometria forte via BiometricPrompt do sistema. |

Não são solicitadas permissões de contatos, armazenamento, câmera, microfone, localização, telefone ou envio de SMS. A leitura de SMS não intercepta, bloqueia nem envia mensagens.

## Compartilhamento com terceiros

Os dados só são enviados aos seguintes destinatários, quando o usuário usa a função correspondente:

- **Google (Gmail API)** — leitura, envio, arquivamento, spam, lixeira, exclusão e rascunhos das contas autorizadas.
- **Google (Drive API)** — apenas arquivos de backup criados pelo app (escopo `drive.file`), já cifrados com a senha do usuário.
- **Twilio API** — leitura de números virtuais e mensagens recebidas, com credenciais fornecidas pelo usuário.
- **temp-mail.io (api.internal.temp-mail.io)** — criação do endereço descartável e leitura da caixa temporária, sem chave.
- **getvirtualphonenumber.com** — lista de números públicos, filtro por país e leitura das SMS recebidas, sem chave.

Nenhum dado é vendido, alugado ou compartilhado para publicidade. Não há SDKs de análise, rastreamento ou anúncios.

## Retenção e exclusão

- Remover uma conta do Gmail apaga token, e-mails em cache e o registro da conta no aparelho.
- Limpar o cache de e-mails remove apenas as cópias locais; as mensagens permanecem na conta do Gmail.
- Desconectar a Twilio apaga credenciais, números virtuais e mensagens do provedor armazenadas.
- Remover o endereço temporário do app apaga endereço e token locais; a caixa no temp-mail.io expira por inatividade.
- Números temporários e SMS públicas não são gravados no aparelho; ficam no provedor.
- Excluir um item do cofre ou um número remove o registro do banco local.
- Desinstalar o app remove banco, prefs e chaves do Keystore. Backups exportados pelo usuário permanecem onde foram salvos.

## Segurança

- Tokens e credenciais: Android Keystore, AES-256-GCM, prefs privadas do app.
- PIN: PBKDF2-HMAC-SHA256, 120 mil iterações, salt aleatório de 16 bytes; nunca armazenado em claro.
- Biometria: processada pelo sistema operacional; dados biométricos nunca saem do aparelho.
- Backup: `MPMBK1` + salt 16 bytes + IV 12 bytes + AES-256-GCM, chave derivada com PBKDF2-HMAC-SHA256, 210 mil iterações. Tokens não são incluídos.
- Comunicação exclusivamente HTTPS (`usesCleartextTraffic=false`).
- `allowBackup=false`: dados excluídos do backup automático do Android e da transferência entre aparelhos.

## Responsabilidades do usuário

- A senha do backup não é armazenada; sem ela o arquivo não é recuperável.
- O PIN não tem recuperação; esquecendo-o, é necessário limpar os dados do app.
- O uso das APIs do Google está sujeito aos termos e políticas do Google; o uso da Twilio, aos termos da Twilio.
- Backups contêm dados pessoais cifrados; guarde o arquivo e a senha em local seguro.

## Contato

Para dúvidas sobre privacidade, abra uma issue no repositório do projeto ou contate o desenvolvedor responsável pela distribuição do app.
