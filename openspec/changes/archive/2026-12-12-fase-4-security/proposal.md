# Proposta: Fase 4 — Segurança

## Porque

O PIN parental é hoje guardado como SHA-256 sem sal (`SHA256("libretv-pin:"+pin)`),
com comparação comum (`==`) e bloqueio apenas em memória: um PIN de 4 dígitos
brute-força-se offline em segundos e o bloqueio desaparece ao fechar a app.

O backup em claro inclui o hash do PIN e os logins das playlists sem qualquer
protecção, e `restore()` engole silenciosamente as falhas de recarga de
playlists (`runCatching` sem resultado).

## O que muda

1. **PIN/recovery com sal aleatório por segredo e comparação constant-time.**
   Novo formato auto-contido `v2:<sal-hex>:<hash-hex>` nos próprios campos
   `pinHash`/`pinRecoveryHash`; SHA-256(sal‖segredo) com `MessageDigest.isEqual`.
   Hashes legados (hex sem prefixo) são aceites uma vez e re-gravados no
   formato novo logo após um match bem-sucedido. `hash()`/`recoveryHash()`
   unificados num único helper.
2. **PinGuard persistente com backoff exponencial** em chaves DataStore novas:
   5 falhas → 60 s; cada novo ciclo duplica (120/240/480…) até 15 min;
   sucesso reseta falhas e nível. A flag `pinLockout` mantém o comportamento
   actual (desligado = sem contagem). O singleton em memória sai; o
   `PinDialog` lê/escreve o estado das settings que já observa.
3. **Backup FORMAT 2 com encriptação opcional por password.**
   - Em claro: formato 2 **sem** `parental_pin_hash`/`parental_recovery_hash`
     nas settings exportadas (os logins das playlists ficam sempre).
   - Encriptado: embrulho `{app, format:2, encrypted:true, kdf, iterations,
     salt, iv, ciphertext}`; o interior é o JSON actual completo (com hashes).
   - **PBKDF2-HMAC-SHA256 implementado à mão com `javax.crypto.Mac`** (API 1+,
     sem depender de `SecretKeyFactory` no minSdk 24). AES-256-GCM, sal 16 B,
     IV 12 B, 210 000 iterações. Sem libs novas.
   - Restauro em claro **força pin nulo** mesmo para formato 1 antigos; a UI
     mostra "PIN não restaurado, define um novo". Restauro de encriptado
     pede password; errada → erro claro.
   - `restore()` devolve os **nomes das playlists que falharam** no reload
     (mapeados do JSON antes de apagar) e continua as restantes; a UI mostra
     o resumo. `AppMove` usa o formato claro (mesma política, sem pin hash).
4. **PRIVACY.md** passa a dizer que o ficheiro de backup contém os logins e
   que só o backup encriptado contém o hash do PIN. **`docs/privacy.html`**
   passa a ser gerado de `PRIVACY.md` por `tools/gen_privacy.py`.
5. **Testes** JVM: `ParentalTest` (formato v2, sal diferente → hash diferente,
   legado aceite/migrado, backoff exponencial com clock falso),
   `PlayerControllerTest` actualizado, `BackupTest` (encriptado roundtrip,
   password errada, claro sem pin, formato 1 restaura, reload com falha
   devolve nomes).

## Fora de âmbito

- Restore entre dispositivos/sync (removido antes); nenhuma feature nova.
- Alteração visível de comportamento para além do descrito (prompts de
  password no backup/restauro são parte do plano).
- `LICENSE`/`NOTICE` intactos (não sai nenhuma dependência).

## Riscos

- Um backup encriptado com password esquecida é irrecuperável (por desenho do
  AES-GCM); a UI deve deixar isso claro ao encriptar.
- Apps já instaladas com PIN legado: a migração só acontece no primeiro
  desbloqueio bem-sucedido — aceitável (D12=A).
