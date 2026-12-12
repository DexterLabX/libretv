# Design: Fase 4 — Segurança

## 1. Parental

Formato guardado nos campos existentes `pinHash`/`pinRecoveryHash`:

```text
v2:<salHex>:<hashHex>    sal = 16 bytes aleatórios (SecureRandom), hex minúsculo
                         hashHex = hex(SHA-256(salBytes ‖ utf8(segredo)))
```

- `Parental.hashSecret(secret, prefix)` — helper único; `hash(pin)` e
  `recoveryHash(word)` passam a delegar nele com prefixo distinto. Cada
  chamada gera sal fresco, logo definir/alatterar um segredo produz sempre
  um valor novo. Um sal por segredo (PIN e recovery independentes).
- Normalização da recovery word (trim + lowercase) antes de hashear,
  como hoje.
- `matches(settings, pin)` / `recovers(settings, word)`:
  - `v2:` → decodifica sal, recalcula, compara com `MessageDigest.isEqual`.
  - hex 64 (legado) → recalcula com a fórmula antiga
    (`"libretv-pin:"+pin` / `"libretv-recovery:"+wordNormalizada`),
    compara com `isEqual`. Sem escrita (funções puras).
- Migração do legado: centralizada num helper
  `Parental.migratedHash(settings, secret): String?` (ou equivalente) —
  se o stored é legado e bate, devolve o novo valor `v2:`; os call sites
  que já têm `graph.settings.update` re-gravam após match:
  - `AppRoot.unlock()` (cobre channel lock, grown-ups, settings lock)
  - `ContextSheet.kt:112`, `ProfilePicker.kt:36`, `SettingsScreen.kt:584`
  - Recovery no `PinDialog`: após `recovers` o PIN é apagado — sem migração
    necessária (o hash de recovery apagado também).
- `locked()` e restantes leituras de `pinHash != null` ficam iguais.

## 2. PinGuard persistente

Estado novo em `AppSettings` + DataStore (chaves novas, sem tocar nas
existentes):

```text
parental_pin_failures          Int   falhas seguidas (0..4)
parental_pin_blocked_until_ms  Long  epoch ms até quando está bloqueado
parental_pin_backoff_level     Int   0 = 60s, 1 = 120s, ... máx 900s (15 min)
```

- Lógica pura mantém-se testável: `PinGuard` como classe com clock
  injectável que opera sobre um estado `(failures, blockedUntil, level)`
  e devolve o próximo estado — sem singleton global nem memória escondida.
- Semântica (D12): falha \(\to\) `failures+1`; ao chegar a 5 \(\to\)
  `blockedUntil = now + min(60s * 2^level, 900s)`, `level+1`,
  `failures=0`. Sucesso \(\to\) falhas e nível a 0, `blockedUntil=0`.
- `PinDialog`: `produceState` passa a ler `wait = max(0,
  prefs.pinBlockedUntilMs - now)` das settings observadas; `onResult`
  escreve via `graph.settings.update`. A flag `pinLockout` desligada =
  comportamento actual (sem contagem, sem bloqueio).
- Testes: clock falso, 5 falhas → 60 s; novo ciclo → 120 s; …teto 15 min;
  sucesso reseta nível.

## 3. Backup FORMAT 2

`Backup.FORMAT = 2`. `toJson(nowMs, password: String? = null)`:

- **Claro** (`password == null`): JSON actual, mas `encodeSettings` recebe
  o export **filtrado** — removem-se as chaves `parental_pin_hash` e
  `parental_recovery_hash` antes do encode. `format: 2`, sem campo
  `encrypted`. Logins das playlists intactos (rows de `playlist`).
- **Encriptado**: constrói o JSON claro completo (**inclui** pin hashes,
  sem filtro) e embrulha:

```json
{"app":"LibreTV","format":2,"createdAt":0,"encrypted":true,
 "kdf":"PBKDF2-HMAC-SHA256","iterations":210000,
 "salt":"<b64 16B>","iv":"<b64 12B>","ciphertext":"<b64>"}
```

`restore(json, password: String? = null, reloadPlaylist)`:

- `checkHeader` aceita `format in 1..2` e `app == APP_NAME`.
- Se `encrypted:true`: exige password; decifra (PBKDF2 manual + AES-GCM).
  Password errada/tag inválida \(\to\) lança (a UI já mostra
  "Couldn't read this backup").
- Import de settings, depois:
  - se veio **em claro** (novo ou formato 1 antigo): força
    `copy(pinHash=null, pinRecoveryHash=null)` — D14=B; a UI avisa.
  - se veio **encriptado**: mantém o pin hash restaurado.
- Reload de playlists: captura o mapa id→nome do JSON **antes** de
  apagar; `try/catch` por playlist recolhe nomes falhados e continua.
  Devolve `RestoreResult(failedPlaylists: List<String>)` (data class).
  Compatível com o teste existente "provider unreachable não aborta".
- `pbkdf2HmacSha256(password, salt, iterations, keyLenBytes)`: implementado
  à mão sobre `Mac.getInstance("HmacSHA256")` (API 1+) — sem
  `SecretKeyFactory`/`PBKDF2WithHmacSHA256` (disponibilidade no API 24/25
  incerta). AES via `Cipher.getInstance("AES/GCM/NoPadding")` +
  `GCMParameterSpec(128, iv)` (API 19+). Parâmetros: chave 256 bit, sal
  16 B, IV 12 B, 210 000 iterações (documentado no código).

### UI

- `BackupRows` (SettingsScreen): "Back up now" abre um prompt opcional de
  password (diálogo de texto existente, ex. `TextInputDialog`); vazio =
  claro. Mantém `Saved to %s` com o sítio. Se encriptado, aviso de que
  esquecer a password perde o backup.
- Restauro: ao ler um backup com `encrypted:true`, pedir password antes
  de restaurar (`restoreBackup`/`restoreJson` passam `password` e
  propagam o `RestoreResult`).
- Pós-restauro claro: mostrar "PIN não restaurado, define um novo" +
  resumo `"N playlists falharam: nomes"` quando aplicável (D14/D15).
  Strings novas entram no `pt-PT.json` (inglês como chave, padrão i18n já
  usado — `tf()`).
- `AppMove`: continua a receber `toJson()` claro (agora já sem pin hash
  por política D14) — `newPackage` já é `null`, sem alteração de fluxo.

## 4. PRIVACY

- `PRIVACY.md`: frase nova na secção de dados/backup — o ficheiro de
  backup contém logins de playlist; em claro **não** contém o hash do
  PIN; encriptado contém tudo. Português (o doc está em PT).
- `tools/gen_privacy.py`: converte o markdown simples (headings, parágrafos,
  listas, negrito/itálico, links) em HTML mínimo completo; correr uma vez,
  HTML commitado. Sem dependências novas (só stdlib).

## 5. Testes JVM (./gradlew test; nunca instrumentados)

- `ParentalTest`: formato `v2:`, mesmo PIN duas vezes → `pinHash`
  diferente (sal distinto) mas `matches` verdade; sal diferente p/ mesmo
  segredo falha com outro PIN; legado hex aceita; migração devolve `v2:`.
- Backoff: 5 falhas → 60 s; segundo ciclo → 120 s; teto 15 min; sucesso
  reseta.
- `PlayerControllerTest:222`: passa a usar o novo `Parental.hash`.
- `BackupTest`: claro não contém pin hash; encriptado roundtrip com
  password; password errada lança; formato 1 antigo (com pin hash) restaura
  e limpa o pin; reload com falha devolve nomes e restaura o resto.
